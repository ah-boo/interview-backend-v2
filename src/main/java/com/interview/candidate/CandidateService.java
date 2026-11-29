package com.interview.candidate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.persistence.criteria.Predicate;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.web.PageResponse;
import com.interview.interview.Interview;
import com.interview.interview.InterviewAccess;
import com.interview.interview.InterviewAssembler;
import com.interview.interview.InterviewDto;
import com.interview.interview.InterviewRepository;
import com.interview.interview.InterviewStages;
import com.interview.interview.InterviewStatus;
import com.interview.interview.InterviewType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CandidateService {

    private final CandidateRepository candidateRepository;
    private final InterviewRepository interviewRepository;
    private final InterviewAssembler interviewAssembler;
    private final InterviewAccess interviewAccess;

    public Candidate get(Long id) {
        return candidateRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("CANDIDATE_NOT_FOUND", "면접자를 찾을 수 없습니다."));
    }

    /** 한 채용의 면접자 전부(수험번호 순). 다른 기능이 한꺼번에 읽을 때 쓴다(신입 지원자 파일). */
    public List<Candidate> listOfRecruitment(Long recruitmentId) {
        return candidateRepository.findByRecruitmentIdOrderByApplicantNoAsc(recruitmentId);
    }

    /** 한 채용의 면접자 가운데 그 수험번호들의 면접자(수험번호 순). 지원자 한 명만 볼 때 채용 전체를 읽지 않으려고 쓴다. */
    public List<Candidate> listOfRecruitment(Long recruitmentId, java.util.Collection<String> applicantNos) {
        List<Candidate> result = new java.util.ArrayList<Candidate>();
        for (List<String> chunk : com.interview.common.Chunks.of(applicantNos)) {
            result.addAll(candidateRepository.findByRecruitmentIdAndApplicantNoInOrderByApplicantNoAsc(recruitmentId, chunk));
        }
        return result;
    }

    /**
     * 다른 입력 경로(신입 지원자 파일)가 만든 면접자를 저장한다. 블라인드 항목의 값은 부르는 쪽이 이미 버린 상태여야 한다.
     * 직무 코드가 채용에 등록돼 있는지는 보지 않는다(엑셀 업로드의 검증은 candidate.imports 가 한다).
     */
    @Transactional
    public Candidate saveImported(Candidate candidate) {
        return candidateRepository.save(candidate);
    }

    /**
     * 면접자 목록. status 와 type 은 "지금 차수" 면접의 상태·종류로, applicantType 은 면접자 유형으로 거른다.
     * 지금 차수는 DB 컬럼이 아니라 계산값이라, 채용 한 건의 면접자를 모두 읽은 뒤 메모리에서 거르고 자른다
     * (채용 한 건에 수천 명 수준까지를 가정).
     * 면접관에게는 그 면접자의 면접 가운데 하나에라도 배정된 면접자만 준다. ADMIN 은 전부.
     */
    public PageResponse<CandidateDtos.ListItem> list(final Long recruitmentId, final String jobCode,
            final ApplicantType applicantType, final String q, InterviewStatus status, InterviewType type, Integer page,
            Integer size, CurrentUser user) {
        Specification<Candidate> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("recruitmentId"), recruitmentId));
            if (jobCode != null && !jobCode.trim().isEmpty()) {
                predicates.add(cb.equal(root.get("jobCode"), jobCode.trim()));
            }
            if (applicantType != null) {
                predicates.add(cb.equal(root.get("applicantType"), applicantType));
            }
            if (q != null && !q.trim().isEmpty()) {
                String like = "%" + q.trim() + "%";
                predicates.add(cb.or(cb.like(root.<String>get("name"), like),
                        cb.like(root.<String>get("applicantNo"), like)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<Candidate> candidates = candidateRepository.findAll(spec, Sort.by("applicantNo"));

        Map<Long, List<Interview>> byCandidate = new HashMap<Long, List<Interview>>();
        for (Interview i : interviewRepository.findByRecruitmentIdOrderByCandidateIdAscSeqAsc(recruitmentId)) {
            List<Interview> list = byCandidate.get(i.getCandidateId());
            if (list == null) {
                list = new ArrayList<Interview>();
                byCandidate.put(i.getCandidateId(), list);
            }
            list.add(i);
        }

        Set<Long> assigned = user.isAdmin() ? null : interviewAccess.assignedCandidateIds(recruitmentId, user.getId());
        List<Candidate> filtered = new ArrayList<Candidate>();
        Map<Long, Interview> currentByCandidate = new HashMap<Long, Interview>();
        for (Candidate c : candidates) {
            if (assigned != null && !assigned.contains(c.getId())) {
                continue;
            }
            List<Interview> list = byCandidate.get(c.getId());
            Interview current = list == null ? null : InterviewStages.current(list);
            if (status != null && (current == null || current.getStatus() != status)) {
                continue;
            }
            if (type != null && (current == null || current.getType() != type)) {
                continue;
            }
            if (current != null) {
                currentByCandidate.put(c.getId(), current);
            }
            filtered.add(c);
        }

        PageResponse<Candidate> sliced = PageResponse.slice(filtered, page, size);
        List<Interview> currentInterviews = new ArrayList<Interview>();
        for (Candidate c : sliced.getItems()) {
            Interview current = currentByCandidate.get(c.getId());
            if (current != null) {
                currentInterviews.add(current);
            }
        }
        Map<Long, InterviewDto> dtoByCandidate = new HashMap<Long, InterviewDto>();
        for (InterviewDto dto : interviewAssembler.toDtos(currentInterviews)) {
            dtoByCandidate.put(dto.getCandidate().getId(), dto);
        }

        List<CandidateDtos.ListItem> items = new ArrayList<CandidateDtos.ListItem>();
        for (Candidate c : sliced.getItems()) {
            CandidateDtos.ListItem item = new CandidateDtos.ListItem();
            item.setId(c.getId());
            item.setApplicantNo(c.getApplicantNo());
            item.setName(c.getName());
            item.setTrack(c.getTrack());
            item.setApplicantType(c.getApplicantType());
            item.setJobCode(c.getJobCode());
            item.setJobTitle(c.getJobTitle());
            InterviewDto current = dtoByCandidate.get(c.getId());
            if (current != null) {
                for (InterviewDto.InterviewerRef ref : current.getInterviewers()) {
                    item.getInterviewers().add(new CandidateDtos.PersonRef(ref.getId(), ref.getName()));
                }
                item.setBriefingStatus(current.getBriefingStatus());
                item.setCurrentStage(new CandidateDtos.Stage(current.getType(), current.getStatus()));
            }
            items.add(item);
        }
        return new PageResponse<CandidateDtos.ListItem>(items, sliced.getPage(), sliced.getSize(), sliced.getTotal());
    }

    /** 면접자 상세. 그 면접자의 면접 가운데 하나에라도 배정된 면접관 또는 ADMIN. 응답의 interviews 에는 그 면접자의 면접이 모두 들어 있다. */
    public CandidateDtos.Detail detail(Long id, CurrentUser user) {
        Candidate c = get(id);
        interviewAccess.requireCandidateReadable(id, user);
        CandidateDtos.Detail detail = new CandidateDtos.Detail();
        detail.setId(c.getId());
        detail.setApplicantNo(c.getApplicantNo());
        detail.setName(c.getName());
        detail.setTrack(c.getTrack());
        detail.setApplicantType(c.getApplicantType());
        detail.setJobCode(c.getJobCode());
        detail.setJobTitle(c.getJobTitle());
        detail.setProfile(c.getProfile() == null ? new CandidateProfile() : c.getProfile());
        detail.setBlindedFields(new ArrayList<String>(c.getBlindedFields()));
        detail.setInterviews(interviewAssembler.toDtos(interviewRepository.findByCandidateIdOrderBySeqAsc(id)));
        return detail;
    }

    /** 면접자의 진행 상황(모든 차수). 그 면접자의 면접 가운데 하나에라도 배정된 면접관 또는 ADMIN. */
    public CandidateDtos.Progress progress(Long id, CurrentUser user) {
        get(id);
        interviewAccess.requireCandidateReadable(id, user);
        List<Interview> interviews = interviewRepository.findByCandidateIdOrderBySeqAsc(id);
        Interview current = InterviewStages.current(interviews);
        CandidateDtos.Progress progress = new CandidateDtos.Progress();
        progress.setCandidateId(id);
        if (current != null) {
            progress.setCurrentStage(new CandidateDtos.Stage(current.getType(), current.getStatus()));
        }
        for (InterviewDto dto : interviewAssembler.toDtos(interviews)) {
            CandidateDtos.ProgressItem item = new CandidateDtos.ProgressItem();
            item.setInterviewId(dto.getId());
            item.setSeq(dto.getSeq());
            item.setType(dto.getType());
            item.setMode(dto.getMode());
            item.setStatus(dto.getStatus());
            item.setScheduledAt(dto.getScheduledAt());
            item.setReportStatus(dto.getReportStatus());
            item.setCurrent(current != null && current.getId().equals(dto.getId()));
            progress.getItems().add(item);
        }
        return progress;
    }
}
