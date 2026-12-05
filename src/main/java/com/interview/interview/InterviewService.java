package com.interview.interview;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import javax.persistence.criteria.Subquery;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.briefing.BriefingService;
import com.interview.candidate.Candidate;
import com.interview.candidate.CandidateRepository;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.web.PageResponse;
import com.interview.persona.Persona;
import com.interview.persona.PersonaService;
import com.interview.recruitment.Track;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InterviewService {

    private final InterviewRepository interviewRepository;
    private final InterviewAssigneeRepository assigneeRepository;
    private final CandidateRepository candidateRepository;
    private final InterviewAssembler assembler;
    private final InterviewAccess access;
    private final UserService userService;
    private final PersonaService personaService;
    private final InterviewPersonas interviewPersonas;
    private final BriefingService briefingService;
    private final InterviewProperties interviewProps;
    private final List<ScheduleSource> scheduleSources;

    /** 면접 목록. 면접관은 mine 값과 상관없이 자신이 배정된 면접만 본다. ADMIN 은 mine=true 일 때만 좁힌다. */
    public PageResponse<InterviewDto> list(final boolean mine, final LocalDate date, final InterviewStatus status,
            final Long recruitmentId, Integer page, Integer size, final CurrentUser user) {
        final boolean onlyAssigned = mine || !user.isAdmin();
        Specification<Interview> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            if (onlyAssigned) {
                Subquery<Long> sub = query.subquery(Long.class);
                Root<InterviewAssignee> a = sub.from(InterviewAssignee.class);
                sub.select(a.<Long>get("interviewId")).where(cb.equal(a.get("userId"), user.getId()));
                predicates.add(root.get("id").in(sub));
            }
            if (date != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("scheduledAt"), date.atStartOfDay()));
                predicates.add(cb.lessThan(root.get("scheduledAt"), date.plusDays(1).atStartOfDay()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (recruitmentId != null) {
                predicates.add(cb.equal(root.get("recruitmentId"), recruitmentId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        int p = PageResponse.normalizePage(page);
        int s = PageResponse.normalizeSize(size);
        Page<Interview> result = interviewRepository.findAll(spec,
                PageRequest.of(p, s, Sort.by(Sort.Order.asc("scheduledAt"), Sort.Order.asc("id"))));
        return new PageResponse<InterviewDto>(assembler.toDtos(result.getContent()), p, s, result.getTotalElements());
    }

    /**
     * 면접위원별 · 구분별 가장 늦은 면접 일정(취소된 면접과 일정이 없는 면접은 뺀다).
     * 면접위원 권한 기간(user.GrantSource)이 읽는다.
     */
    public List<AssigneeLastSchedule> lastScheduleByAssignee() {
        return assigneeRepository.findLastScheduleByAssignee(InterviewStatus.CANCELED);
    }

    public InterviewDto detail(Long id, CurrentUser user) {
        return assembler.toDto(access.requireReadable(id, user));
    }

    /** 한 채용의 면접 전부(면접자, 차수 순). 다른 기능이 한꺼번에 읽을 때 쓴다(신입 지원자의 질문 생성 결과). */
    public List<Interview> listOfRecruitment(Long recruitmentId) {
        return interviewRepository.findByRecruitmentIdOrderByCandidateIdAscSeqAsc(recruitmentId);
    }

    /** 그 면접자들의 면접 전부(면접자, 차수 순). 지원자 한 명만 볼 때 채용 전체를 읽지 않으려고 쓴다. */
    public List<Interview> listOfCandidates(java.util.Collection<Long> candidateIds) {
        List<Interview> result = new java.util.ArrayList<Interview>();
        for (List<Long> chunk : com.interview.common.Chunks.of(candidateIds)) {
            result.addAll(interviewRepository.findByCandidateIdInOrderByCandidateIdAscSeqAsc(chunk));
        }
        return result;
    }

    /** 그 id 들의 면접(없는 id 는 빠진다). */
    public List<Interview> findByIds(java.util.Collection<Long> ids) {
        List<Interview> result = new java.util.ArrayList<Interview>();
        for (List<Long> chunk : com.interview.common.Chunks.of(ids)) {
            result.addAll(interviewRepository.findAllById(chunk));
        }
        return result;
    }

    /** 한 면접자의 면접 전부(차수 순). */
    public List<Interview> listOfCandidate(Long candidateId) {
        return interviewRepository.findByCandidateIdOrderBySeqAsc(candidateId);
    }

    /**
     * 일정과 면접위원 없이 면접 한 건을 만든다(신입 지원자 × 면접 종류마다 질문과 사전 리포트를 담는 자리).
     * 차수는 그 면접자의 다음 번호다.
     * 신입 지원자는 같은 종류의 면접이 이미 있으면 새로 만들지 않고 그 면접을 돌려준다.
     */
    @Transactional
    public Interview createBare(Candidate candidate, InterviewType type) {
        List<Interview> existing = interviewRepository.findByCandidateIdOrderBySeqAsc(candidate.getId());
        // 지원자 × 면접 종류의 면접이 두 건 생기는 것을 줄인다(2026-11-29 검토): 부르는 쪽이 "면접이 없다"고 본 뒤에
        // 다른 요청이 먼저 만들었으면 그 면접을 쓴다. 만들기 직전에 다시 보는 것이라, 정확히 동시에 들어오면 여전히 두 건이 생길 수 있다.
        // 경력은 하지 않는다: 가져온 면접 일정마다 면접이 하나라, 같은 종류의 면접이 여러 건인 것이 정상이다(experienced.ExperiencedSyncService).
        if (candidate.getTrack() == Track.NEW_GRAD) {
            for (Interview i : existing) {
                if (i.getType() == type) {
                    return i;
                }
            }
        }
        return interviewRepository.save(newInterview(candidate, type, existing.size() + 1));
    }

    @Transactional
    public InterviewDto create(Long candidateId, InterviewRequests.Create request) {
        Candidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> ApiException.notFound("CANDIDATE_NOT_FOUND", "면접자를 찾을 수 없습니다."));
        List<Interview> existing = interviewRepository.findByCandidateIdOrderBySeqAsc(candidateId);
        int maxSeq = 0;
        for (Interview i : existing) {
            maxSeq = Math.max(maxSeq, i.getSeq());
            if (i.getType() == request.getType() && i.getStatus() != InterviewStatus.CANCELED) {
                throw ApiException.conflict("INTERVIEW_ALREADY_EXISTS", "같은 유형의 면접이 이미 있습니다.");
            }
        }
        Interview interview = newInterview(candidate, request.getType(), maxSeq + 1);
        if (request.getMode() != null) {
            interview.setMode(request.getMode());
        }
        if (request.getDurationMinutes() != null) {
            interview.setDurationMinutes(request.getDurationMinutes());
        }
        if (request.getScheduledAt() != null) {
            interview.setScheduledAt(Times.toLocal(request.getScheduledAt()));
            interview.setStatus(InterviewStatus.SCHEDULED);
        }
        return assembler.toDto(interviewRepository.save(interview));
    }

    /** 트랙별 기본값으로 채운 새 면접(저장 전). 신입은 대면 30분, 경력은 화상 60분. */
    public static Interview newInterview(Candidate candidate, InterviewType type, int seq) {
        Interview interview = new Interview();
        interview.setCandidateId(candidate.getId());
        interview.setRecruitmentId(candidate.getRecruitmentId());
        interview.setTrack(candidate.getTrack());
        interview.setType(type);
        interview.setSeq(seq);
        boolean newGrad = candidate.getTrack() == Track.NEW_GRAD;
        interview.setMode(newGrad ? InterviewMode.OFFLINE : InterviewMode.ONLINE);
        interview.setDurationMinutes(newGrad ? 30 : 60);
        interview.setStatus(InterviewStatus.WAITING);
        interview.setCreatedAt(Times.now());
        return interview;
    }

    @Transactional
    public InterviewDto patch(Long id, InterviewRequests.Patch request, CurrentUser user) {
        Interview interview = access.requireWritable(id, user);
        if (request.getMode() != null) {
            interview.setMode(request.getMode());
        }
        if (request.getDurationMinutes() != null) {
            interview.setDurationMinutes(request.getDurationMinutes());
        }
        if (request.getScheduledAt() != null) {
            java.time.LocalDateTime next = Times.toLocal(request.getScheduledAt());
            // 신입 파일 · 경력 가져오기로 만든 면접은 화면이 날짜를 올린 줄에서 읽는다. 여기서 바꾸면 화면과 어긋나므로 막는다(같은 값은 지나간다)
            if (!next.equals(interview.getScheduledAt()) && !interviewProps.isRescheduleFromFile() && scheduleFromFile(interview.getId())) {
                throw ApiException.conflict("INTERVIEW_SCHEDULE_FROM_FILE",
                        "파일이나 가져오기로 만든 면접의 일정은 여기서 바꿀 수 없습니다. 일정 파일을 다시 올리거나 지원자 정보를 다시 가져오세요.");
            }
            interview.setScheduledAt(next);
            if (interview.getStatus() == InterviewStatus.WAITING && request.getStatus() == null) {
                interview.setStatus(InterviewStatus.SCHEDULED);
            }
        }
        if (request.getStatus() != null) {
            interview.setStatus(request.getStatus());
        }
        return assembler.toDto(interview);
    }

    private boolean scheduleFromFile(Long interviewId) {
        for (ScheduleSource source : scheduleSources) {
            if (source.owns(interviewId)) {
                return true;
            }
        }
        return false;
    }

    /** 수동 지정: 기존 배정을 모두 지우고 주어진 면접관으로 바꾼다(matchedBy = MANUAL). */
    @Transactional
    public InterviewDto setInterviewers(Long id, List<Long> interviewerIds) {
        Interview interview = access.requireExisting(id);
        Set<Long> unique = new LinkedHashSet<Long>(interviewerIds);
        Map<Long, UserAccount> users = userService.mapByIds(unique);
        for (Long userId : unique) {
            UserAccount u = users.get(userId);
            if (u == null || !u.isActive()) {
                throw ApiException.notFound("USER_NOT_FOUND", "면접관을 찾을 수 없습니다: " + userId);
            }
        }
        assigneeRepository.deleteByInterviewId(id);
        for (Long userId : unique) {
            assigneeRepository.save(new InterviewAssignee(id, userId, MatchedBy.MANUAL));
        }
        return assembler.toDto(interview);
    }

    /**
     * 이 면접의 페르소나를 고른다(API 명세 2.5, 2.12). 배정된 면접관 또는 ADMIN.
     * 방이 LIVE·ENDED 면 바꿀 수 없다. 적용되는 페르소나가 실제로 바뀌었고 사전 리포트가 이미 있으면
     * 새 페르소나로 다시 만드는 작업을 접수한다(만드는 중이면 그대로 둔다).
     */
    @Transactional
    public InterviewDto setPersona(Long id, String personaId, CurrentUser user) {
        Interview interview = access.requireWritable(id, user);
        if (interviewPersonas.isLocked(id)) {
            throw ApiException.conflict("PERSONA_LOCKED", "면접을 시작한 뒤에는 페르소나를 바꿀 수 없습니다.");
        }
        Persona chosen = personaService.requireAvailable(personaId);
        Persona before = interviewPersonas.effective(interview);
        interview.setPersonaId(chosen.getId());
        if (before == null || !before.getId().equals(chosen.getId())) {
            briefingService.regenerateIfExists(id);
        }
        return assembler.toDto(interview);
    }

    /**
     * 다른 시스템에서 가져온 일정을 면접에 적는다(경력 지원자 정보 가져오기). 사용자 권한을 보지 않는다.
     * 일정 전(WAITING)이던 면접은 SCHEDULED 가 된다. 이미 시작했거나 끝난 면접은 부르는 쪽이 건드리지 않는다.
     */
    @Transactional
    public Interview schedule(Long interviewId, java.time.LocalDateTime scheduledAt, Integer durationMinutes) {
        Interview interview = access.requireExisting(interviewId);
        interview.setScheduledAt(scheduledAt);
        if (durationMinutes != null && durationMinutes.intValue() > 0) {
            interview.setDurationMinutes(durationMinutes);
        }
        if (scheduledAt != null && (interview.getStatus() == InterviewStatus.WAITING || interview.getStatus() == InterviewStatus.CANCELED)) {
            interview.setStatus(InterviewStatus.SCHEDULED);
        }
        return interview;
    }

    @Transactional
    public void changeStatus(Long interviewId, InterviewStatus status) {
        access.requireExisting(interviewId).setStatus(status);
    }
}
