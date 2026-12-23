package com.interview.newgrad.common.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.dto.NewGradApplicantRefRow;
import com.interview.newgrad.applicant.entity.NewGradApplicant;
import com.interview.newgrad.applicant.entity.NewGradApplicantBasic;
import com.interview.newgrad.applicant.entity.NewGradApplicantRow;
import com.interview.newgrad.applicant.entity.NewGradApplicantSeqRow;
import com.interview.newgrad.applicant.repository.NewGradApplicantActivityRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantAwardRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantBasicRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantCareerRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantCertificateRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantCourseRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantEducationRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantEssayRepository;
import com.interview.newgrad.applicant.repository.NewGradApplicantRepository;
import com.interview.newgrad.applicant.repository.NewGradRowRepository;
import com.interview.newgrad.applicant.service.NewGradRowMapper;
import com.interview.newgrad.schedule.entity.NewGradApplicantSchedule;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.mapper.NewGradScheduleQueryMapper;
import com.interview.newgrad.schedule.service.NewGradGroups;
import com.interview.newgrad.schedule.service.NewGradScheduleStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 신입의 지원자 정보와 면접 일정을 읽고 쓴다.
 * - 지원자 정보 8종: 새 DB 구상의 표 9개(ITV_NEW_APLCNT_MST…)에 채용 시즌마다 줄 단위로 둔다(2026-12-05).
 *   읽을 때는 앞과 같이 { 키: 값 } 줄로 돌려준다({@link NewGradRowMapper}).
 * - 면접 일정: 새 DB 구상의 표 셋(평가위원조 · 지원자 일정 · 면접위원 일정)에 채용 시즌 · 면접 종류마다 둔다({@link NewGradScheduleStore}).
 *   읽을 때는 앞과 같이 올린 파일의 줄 모양({ 키: 값 })으로도 돌려준다(조 계산 · 면접위원 화면 · 질문 만들기가 그 모양을 쓴다).
 * 요청 하나를 처리하는 동안에는 {@link Snapshot} 하나를 만들어 같은 것을 여러 번 읽지 않는다.
 */
@Component
@RequiredArgsConstructor
public class NewGradStore {

    private final NewGradScheduleStore scheduleStore;
    private final NewGradScheduleQueryMapper scheduleQueryMapper;
    private final PersonDirectory people;
    private final NewGradProperties props;
    private final NewGradSeasons seasons;
    private final NewGradRowMapper mapper;
    private final NewGradApplicantRepository applicantRepository;
    private final NewGradApplicantBasicRepository basicRepository;
    private final NewGradApplicantEducationRepository educationRepository;
    private final NewGradApplicantCourseRepository courseRepository;
    private final NewGradApplicantCertificateRepository certificateRepository;
    private final NewGradApplicantAwardRepository awardRepository;
    private final NewGradApplicantActivityRepository activityRepository;
    private final NewGradApplicantCareerRepository careerRepository;
    private final NewGradApplicantEssayRepository essayRepository;

    /** 기본 시즌의 것(옮기는 동안만: 면접 일정 · 질문 만들기 · 면접위원 화면 · 저녁 자동 생성이 쓴다). 기본 시즌이 없으면 빈 것. */
    public Snapshot snapshot() {
        NewGradRecruitment season = seasons.findDefault();
        return new Snapshot(season == null ? null : season.getId(), season != null);
    }

    /** 그 채용 시즌의 것. */
    public Snapshot snapshot(NewGradRecruitment season) {
        return new Snapshot(season.getId(), seasons.isDefault(season));
    }

    /**
     * 그 채용 시즌의 면접 일정을 볼 때와 지원자 목록의 건수를 셀 때 쓴다(2026-12-06): 지원자 줄(NewGradKinds.APPLICANT)에 좁은 칸
     * (applicant_no · name · applicant_type(채용차수로 정한 유형. 2026-12-21) · apply_division · job_category · major_field)만 있다. 조회 매퍼 NewGradScheduleQueryMapper 로 읽는다
     * (기본사항 표의 80여 칸을 읽지 않는다). 다른 칸은 빈 값으로 보이니 일정 화면 밖에서는 쓰지 않는다.
     */
    public Snapshot scheduleSnapshot(NewGradRecruitment season) {
        return new Snapshot(season.getId(), seasons.isDefault(season), true, null);
    }

    /**
     * 그 채용 시즌에서 그 지원자들의 지원자 정보만 읽는다(목록의 한 쪽처럼 몇 명만 볼 때. 2026-12-06). 다른 지원자의 줄은 없는 것으로 보인다.
     * 면접 일정은 시즌 전체를 읽는다(면접일 · 마감을 가르는 데 쓴다. 칸이 적다).
     */
    public Snapshot snapshot(NewGradRecruitment season, Collection<String> applicantNos) {
        return new Snapshot(season.getId(), seasons.isDefault(season), false, new ArrayList<String>(new java.util.TreeSet<String>(applicantNos)));
    }

    public NewGradScheduleStore schedule() {
        return scheduleStore;
    }

    // ---- 지원자 정보 8종(새 표) ----

    /** 그 종류의 표를 읽고 쓰는 곳. 기본사항은 [신입 지원자, 기본사항]. */
    @SuppressWarnings("rawtypes")
    private NewGradRowRepository[] repositories(String kind) {
        if (NewGradKinds.APPLICANT.equals(kind)) {
            return new NewGradRowRepository[] { applicantRepository, basicRepository };
        }
        if (NewGradKinds.EDUCATION.equals(kind)) {
            return new NewGradRowRepository[] { educationRepository };
        }
        if (NewGradKinds.COURSE.equals(kind)) {
            return new NewGradRowRepository[] { courseRepository };
        }
        if (NewGradKinds.CERTIFICATE.equals(kind)) {
            return new NewGradRowRepository[] { certificateRepository };
        }
        if (NewGradKinds.AWARD.equals(kind)) {
            return new NewGradRowRepository[] { awardRepository };
        }
        if (NewGradKinds.ACTIVITY.equals(kind)) {
            return new NewGradRowRepository[] { activityRepository };
        }
        if (NewGradKinds.CAREER.equals(kind)) {
            return new NewGradRowRepository[] { careerRepository };
        }
        if (NewGradKinds.ESSAY.equals(kind)) {
            return new NewGradRowRepository[] { essayRepository };
        }
        throw new IllegalArgumentException("지원자 정보가 아닙니다: " + kind);
    }

    /** 화면의 "지원자 파일" 카드 하나: 가장 늦게 넣은 줄의 때 · 사람(사번). 줄 수 · 파일 이름은 두지 않는다(API 명세 10.2). */
    public static final class Upload {
        final LocalDateTime at;
        final String by;

        public Upload(LocalDateTime at, String by) {
            this.at = at;
            this.by = by;
        }
    }

    /** 그 시즌 · 그 정보의 카드. 줄이 없으면 null(올리지 않음). */
    public Upload uploadOf(String recruitmentId, String kind) {
        NewGradRowRepository<?, ?> repository = repositories(kind)[0];
        Object last = repository.findFirstByRecruitmentIdAndDeletedFalseOrderByCreatedAtDesc(recruitmentId).orElse(null);
        if (last == null) {
            return null;
        }
        AuditedRow row = (AuditedRow) last;
        return new Upload(row.getCreatedAt(), row.getCreatedBy());
    }

    /** 그 시즌의 지원자 수(기본사항의 줄 수). */
    public int applicantCount(String recruitmentId) {
        return (int) applicantRepository.countByRecruitmentIdAndDeletedFalse(recruitmentId);
    }

    /** 기본사항에 없는 접수번호의 줄 수(다른 일곱 정보를 합쳐서). */
    public int orphanRows(String recruitmentId) {
        long count = 0;
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            if (!NewGradKinds.APPLICANT.equals(t[0])) {
                count += repositories(t[0])[0].countOrphans(recruitmentId);
            }
        }
        return (int) count;
    }

    /**
     * 그 시즌 · 그 정보의 줄을 바꾼다(다시 올리기): 지울 지원자의 줄을 실제로 지우고 새 줄을 넣는다. 부르는 쪽의 트랜잭션 안에서 한다.
     * 새 줄의 지원자는 지울 지원자에 없어도 먼저 지운다(같은 키의 줄이 두 벌이 되지 않게).
     * 지운 뒤에는 영속성 컨텍스트가 비워지므로, 앞에서 읽어 둔 엔티티(시즌 등)는 다시 읽어 쓴다.
     *
     * @param remove 줄을 지울 접수번호. null 이면 그 시즌의 그 정보 전체
     * @param rows   새 줄({ 키: 값 })
     * @param lines  rows 와 같은 순서의 엑셀 줄 번호(오류 글에 쓴다. 없으면 null)
     * @return 넣은 줄 수
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public int replaceRows(String recruitmentId, String kind, Collection<String> remove, List<ObjectNode> rows, List<Integer> lines, String who,
            LocalDateTime now) {
        NewGradRowRepository[] repositories = repositories(kind);
        boolean sequenced = NewGradRowMapper.hasSequence(kind);
        boolean fileSequence = NewGradKinds.EDUCATION.equals(kind) || NewGradKinds.AWARD.equals(kind) || NewGradKinds.ACTIVITY.equals(kind)
                || NewGradKinds.CAREER.equals(kind);
        Map<String, Set<Integer>> used = new HashMap<String, Set<Integer>>();
        Map<String, Integer> highest = new HashMap<String, Integer>();
        // 지원자당 한 줄인 정보: 같은 접수번호가 여러 줄이면 마지막 줄
        Map<String, Object[]> single = new LinkedHashMap<String, Object[]>();
        List<List<Object>> out = new ArrayList<List<Object>>();
        for (int t = 0; t < repositories.length; t++) {
            out.add(new ArrayList<Object>());
        }
        // 줄을 먼저 모두 만든다(값이 틀리면 지우기 전에 멈춘다)
        for (int i = 0; i < rows.size(); i++) {
            ObjectNode row = rows.get(i);
            String no = s(row, "applicant_no");
            int line = lines != null && i < lines.size() ? lines.get(i).intValue() : 0;
            Integer sequence = null;
            if (sequenced) {
                Set<Integer> taken = used.get(no);
                if (taken == null) {
                    taken = new HashSet<Integer>();
                    used.put(no, taken);
                }
                int top = highest.containsKey(no) ? highest.get(no).intValue() : 0;
                int wanted = fileSequence ? n(row, "seq") : 0;
                int number = wanted > 0 && !taken.contains(Integer.valueOf(wanted)) ? wanted : top + 1;
                taken.add(Integer.valueOf(number));
                highest.put(no, Integer.valueOf(Math.max(top, number)));
                sequence = Integer.valueOf(number);
            }
            Object[] entities = mapper.toEntities(kind, recruitmentId, row, sequence, line, who, now);
            if (sequenced) {
                for (int t = 0; t < entities.length; t++) {
                    out.get(t).add(entities[t]);
                }
            } else {
                single.put(no, entities);
            }
        }
        for (Object[] entities : single.values()) {
            for (int t = 0; t < entities.length; t++) {
                out.get(t).add(entities[t]);
            }
        }
        Set<String> gone = null;
        if (remove != null) {
            gone = new HashSet<String>(remove);
            for (ObjectNode r : rows) {
                gone.add(s(r, "applicant_no"));
            }
        }
        for (NewGradRowRepository repository : repositories) {
            if (gone == null) {
                repository.deleteAllOf(recruitmentId);
            } else {
                for (List<String> chunk : Chunks.of(new ArrayList<String>(gone))) {
                    repository.deleteOf(recruitmentId, chunk);
                }
            }
        }
        for (int t = 0; t < repositories.length; t++) {
            repositories[t].saveAll(out.get(t));
            repositories[t].flush();
        }
        return out.get(0).size();
    }

    /** 그 시즌 · 그 정보의 줄을 { 키: 값 } 으로 읽는다(접수번호, 순서 번호 순). */
    private List<ObjectNode> readRows(String recruitmentId, String kind) {
        return readRows(recruitmentId, kind, null);
    }

    /** 그 시즌의 줄(scope 가 있으면 그 지원자들의 것만). */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static List found(NewGradRowRepository repository, String recruitmentId, List<String> scope) {
        if (scope == null) {
            return repository.findByRecruitmentIdAndDeletedFalse(recruitmentId);
        }
        List all = new ArrayList();
        for (List<String> chunk : com.interview.common.Chunks.of(scope)) {
            all.addAll(repository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId, chunk));
        }
        return all;
    }

    /** scope: 읽을 지원자(접수번호). null 이면 시즌 전체. */
    @SuppressWarnings("unchecked")
    private List<ObjectNode> readRows(String recruitmentId, String kind, List<String> scope) {
        List<ObjectNode> list = new ArrayList<ObjectNode>();
        if (NewGradKinds.APPLICANT.equals(kind)) {
            Map<String, NewGradApplicantBasic> basics = new HashMap<String, NewGradApplicantBasic>();
            for (NewGradApplicantBasic b : (List<NewGradApplicantBasic>) found(basicRepository, recruitmentId, scope)) {
                basics.put(b.getApplicantNumber(), b);
            }
            List<NewGradApplicant> applicants = new ArrayList<NewGradApplicant>((List<NewGradApplicant>) found(applicantRepository, recruitmentId, scope));
            Collections.sort(applicants, new Comparator<NewGradApplicant>() {
                @Override
                public int compare(NewGradApplicant a, NewGradApplicant b) {
                    return a.getApplicantNumber().compareTo(b.getApplicantNumber());
                }
            });
            for (NewGradApplicant a : applicants) {
                list.add(mapper.toRow(kind, a, basics.get(a.getApplicantNumber())));
            }
            return list;
        }
        List<Object> found = new ArrayList<Object>(found(repositories(kind)[0], recruitmentId, scope));
        if (NewGradRowMapper.hasSequence(kind)) {
            Collections.sort(found, new Comparator<Object>() {
                @Override
                public int compare(Object x, Object y) {
                    NewGradApplicantSeqRow a = (NewGradApplicantSeqRow) x;
                    NewGradApplicantSeqRow b = (NewGradApplicantSeqRow) y;
                    int c = a.getApplicantNumber().compareTo(b.getApplicantNumber());
                    return c != 0 ? c : a.getSequenceNumber().compareTo(b.getSequenceNumber());
                }
            });
        } else {
            Collections.sort(found, new Comparator<Object>() {
                @Override
                public int compare(Object x, Object y) {
                    return ((NewGradApplicantRow) x).getApplicantNumber().compareTo(((NewGradApplicantRow) y).getApplicantNumber());
                }
            });
        }
        for (Object e : found) {
            list.add(mapper.toRow(kind, e));
        }
        return list;
    }

    /** 올린 것이 하나라도 있는가(어느 시즌이든 지원자). 견본을 넣을지 볼 때 쓴다. */
    boolean anyFile() {
        return applicantRepository.count() > 0;
    }

    // ---- 줄에서 값을 꺼내는 도우미 ----

    public static String s(JsonNode row, String key) {
        JsonNode v = row == null ? null : row.get(key);
        return v == null || v.isNull() ? "" : v.asText("").trim();
    }

    public static int n(JsonNode row, String key) {
        JsonNode v = row == null ? null : row.get(key);
        if (v == null || v.isNull()) {
            return 0;
        }
        if (v.isNumber()) {
            return v.asInt();
        }
        try {
            return (int) Math.round(Double.parseDouble(v.asText("").trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 요청 하나 동안 읽은 것을 들고 있는다(채용 시즌 하나의 것). */
    public class Snapshot {

        /** 채용 시즌. null 이면 빈 것(기본 시즌이 없을 때). */
        private final String recruitmentId;
        /** 기본 시즌인가. 면접 일정(과 질문 만들기)은 아직 기본 시즌에만 있다. */
        private final boolean defaultSeason;
        private NewGradScheduleStore.Data schedule;
        private final Map<String, List<ObjectNode>> rows = new HashMap<String, List<ObjectNode>>();
        private final Map<String, Map<String, List<ObjectNode>>> byApplicant = new HashMap<String, Map<String, List<ObjectNode>>>();
        /** 접수번호 → 면접 종류 → 면접일(YYYY-MM-DD) */
        private Map<String, Map<String, String>> interviewDates;

        /** 지원자 줄을 일정 화면이 쓰는 칸만 읽는가({@link NewGradStore#scheduleSnapshot}). */
        private final boolean narrowApplicants;

        /** 지원자 정보를 읽을 지원자(접수번호 순). null 이면 시즌 전체({@link NewGradStore#snapshot(NewGradRecruitment, Collection)}). */
        private final List<String> scope;

        // 지원자의 유형은 지원자 줄의 applicant_type(지원자 표의 칸. 채용차수로 정한다. 2026-12-21)이다. 2026-12-14 ~ 12-20 에는 시즌의 유형을 넣었다

        Snapshot(String recruitmentId, boolean defaultSeason) {
            this(recruitmentId, defaultSeason, false, null);
        }

        Snapshot(String recruitmentId, boolean defaultSeason, boolean narrowApplicants, List<String> scope) {
            this.recruitmentId = recruitmentId;
            this.defaultSeason = defaultSeason;
            this.narrowApplicants = narrowApplicants;
            this.scope = scope;
        }

        /** 지원자 줄(일정 화면이 쓰는 칸만), 접수번호 순. */
        private List<ObjectNode> narrowApplicantRows() {
            List<NewGradApplicantRefRow> found = new ArrayList<NewGradApplicantRefRow>(scheduleQueryMapper.findApplicants(recruitmentId));
            Collections.sort(found, new Comparator<NewGradApplicantRefRow>() {
                @Override
                public int compare(NewGradApplicantRefRow a, NewGradApplicantRefRow b) {
                    return a.getApplicantNumber().compareTo(b.getApplicantNumber());
                }
            });
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            for (NewGradApplicantRefRow a : found) {
                ObjectNode r = Json.object();
                r.put("applicant_no", a.getApplicantNumber());
                r.put("name", a.getName() == null ? "" : a.getName());
                r.put("apply_division", a.getApplyDivision() == null ? "" : a.getApplyDivision());
                r.put("job_category", a.getJobCategory() == null ? "" : a.getJobCategory());
                r.put(NewGradRowMapper.APPLICANT_TYPE, a.getApplicantType() == null ? "" : a.getApplicantType());
                r.put("major_field", a.getMajorField() == null ? "" : a.getMajorField());
                list.add(r);
            }
            return list;
        }

        public String recruitmentId() {
            return recruitmentId;
        }

        boolean isDefaultSeason() {
            return defaultSeason;
        }

        /** 그 종류의 줄(올린 적이 없으면 빈 목록). 돌려준 목록과 줄은 고치지 않는다. */
        public List<ObjectNode> rows(String kind) {
            List<ObjectNode> list = rows.get(kind);
            if (list == null && NewGradRowMapper.isApplicantKind(kind)) {
                list = recruitmentId == null ? new ArrayList<ObjectNode>()
                        : narrowApplicants && NewGradKinds.APPLICANT.equals(kind) ? narrowApplicantRows() : readRows(recruitmentId, kind, scope);
                rows.put(kind, list);
            }
            if (list == null) {
                list = NewGradKinds.SCHEDULE_APPLICANT.equals(kind) ? seatRows()
                        : NewGradKinds.SCHEDULE_INTERVIEWER.equals(kind) ? memberRows() : new ArrayList<ObjectNode>();
                rows.put(kind, list);
            }
            return list;
        }

        /** 이 시즌의 면접 일정 줄(표 셋). 요청 하나 동안 한 번만 읽는다. */
        public NewGradScheduleStore.Data schedule() {
            if (schedule == null) {
                schedule = scheduleStore.read(recruitmentId);
            }
            return schedule;
        }

        /** 면접 종류 · 조 코드 → 면접일(YYYY-MM-DD. 모르면 표에 없다). 키는 "면접 종류:조 코드". */
        private Map<String, String> groupDateOf() {
            Map<String, String> dates = new HashMap<String, String>();
            for (NewGradInterviewerGroup g : schedule().groups) {
                if (g.getInterviewAt() != null) {
                    dates.put(g.getInterviewKindCode() + ":" + g.getGroupCode(), g.getInterviewAt().toLocalDate().toString());
                }
            }
            return dates;
        }

        /**
         * 지원자 일정의 줄을 올리는 양식의 키로: interview_kind, name, applicant_no, division, job_category, major_field, group_code, order_no,
         * interview_date, half. 이름 · 부문 · 직군 · 전공계열은 신입 지원자 표에서 읽고, 그 표에 없는 접수번호는 파일에 적혔던 이름만 있다.
         * 순서: 면접 종류(인성 → 직무) → 조 코드 → 순번.
         */
        private List<ObjectNode> seatRows() {
            Map<String, String> dates = groupDateOf();
            List<NewGradApplicantSchedule> seats = new ArrayList<NewGradApplicantSchedule>(schedule().applicants);
            Collections.sort(seats, new Comparator<NewGradApplicantSchedule>() {
                @Override
                public int compare(NewGradApplicantSchedule a, NewGradApplicantSchedule b) {
                    int c = NewGradKinds.kindOrder(a.getInterviewKindCode()) - NewGradKinds.kindOrder(b.getInterviewKindCode());
                    if (c == 0) {
                        c = NewGradGroups.natural(a.getGroupCode(), b.getGroupCode());
                    }
                    return c != 0 ? c : a.getInterviewOrder().compareTo(b.getInterviewOrder());
                }
            });
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            for (NewGradApplicantSchedule a : seats) {
                List<ObjectNode> known = of(NewGradKinds.APPLICANT, a.getApplicantNumber());
                ObjectNode info = known.isEmpty() ? null : known.get(0);
                ObjectNode r = Json.object();
                r.put("interview_kind", a.getInterviewKindCode());
                r.put("no", list.size() + 1);
                r.put("name", info != null ? s(info, "name") : a.getFileApplicantName() == null ? "" : a.getFileApplicantName());
                r.put("applicant_no", a.getApplicantNumber());
                r.put("division", s(info, "apply_division"));
                r.put("job_category", s(info, "job_category"));
                r.put("major_field", s(info, "major_field"));
                r.put("group_code", a.getGroupCode());
                r.put("order_no", a.getInterviewOrder().intValue());
                String date = dates.get(a.getInterviewKindCode() + ":" + a.getGroupCode());
                r.put("interview_date", date == null ? "" : date);
                r.put("half", a.getTimeSlot() == null ? "" : a.getTimeSlot());
                list.add(r);
            }
            return list;
        }

        /**
         * 면접위원 일정의 줄을 올리는 양식의 키로: interview_kind, group_code, member_no, employee_no, name, company, department, knox_id.
         * 이름 · 부서는 사내 사람 정보(user.service.PersonDirectory)에서 읽는다(없는 사번은 이름 "-"). 평가위원번호는 조 안에서 사번 순으로 매긴다(파일의 번호는 저장하지 않는다).
         * 순서: 면접 종류 → 조 코드 → 사번.
         */
        private List<ObjectNode> memberRows() {
            List<NewGradInterviewerSchedule> members = new ArrayList<NewGradInterviewerSchedule>(schedule().members);
            Collections.sort(members, new Comparator<NewGradInterviewerSchedule>() {
                @Override
                public int compare(NewGradInterviewerSchedule a, NewGradInterviewerSchedule b) {
                    int c = NewGradKinds.kindOrder(a.getInterviewKindCode()) - NewGradKinds.kindOrder(b.getInterviewKindCode());
                    if (c == 0) {
                        c = NewGradGroups.natural(a.getGroupCode(), b.getGroupCode());
                    }
                    return c != 0 ? c : a.getUserId().compareTo(b.getUserId());
                }
            });
            // 사람은 한 명씩 찾지 않고 한 번에 읽는다(저장된 ID 는 USERS 의 값 그대로다. 2026-12-19 코드 검토)
            Set<String> ids = new HashSet<String>();
            for (NewGradInterviewerSchedule m : members) {
                ids.add(m.getUserId());
            }
            Map<String, PersonDirectory.Person> users = people.findAll(ids);
            List<ObjectNode> list = new ArrayList<ObjectNode>();
            String group = null;
            int memberNo = 0;
            for (NewGradInterviewerSchedule m : members) {
                String key = m.getInterviewKindCode() + ":" + m.getGroupCode();
                memberNo = key.equals(group) ? memberNo + 1 : 1;
                group = key;
                PersonDirectory.Person u = users.get(m.getUserId());
                ObjectNode r = Json.object();
                r.put("interview_kind", m.getInterviewKindCode());
                r.put("no", list.size() + 1);
                r.put("group_code", m.getGroupCode());
                r.put("member_no", memberNo);
                r.put("employee_no", m.getUserId());
                r.put("name", u == null || u.getName() == null ? NewGradNames.UNKNOWN : u.getName());
                r.put("company", props.getDefaultCompany() == null ? "" : props.getDefaultCompany());
                r.put("department", u == null || u.getDepartmentName() == null ? "" : u.getDepartmentName());
                r.put("knox_id", m.getUserId() == null ? "" : m.getUserId()); // 사용자 ID 가 녹스아이디다(2026-12-19)
                // 참석 여부(2026-12-18 관리자 화면에 낸다). 엑셀 양식의 열이 아니라 내려받는 파일에는 나가지 않는다
                r.put("attended", Boolean.TRUE.equals(m.getAttended()));
                list.add(r);
            }
            return list;
        }

        /** 접수번호 → 그 지원자의 줄(파일의 순서대로). */
        public Map<String, List<ObjectNode>> byApplicant(String kind) {
            Map<String, List<ObjectNode>> map = byApplicant.get(kind);
            if (map == null) {
                map = new LinkedHashMap<String, List<ObjectNode>>();
                for (ObjectNode r : rows(kind)) {
                    String no = s(r, "applicant_no");
                    List<ObjectNode> list = map.get(no);
                    if (list == null) {
                        list = new ArrayList<ObjectNode>();
                        map.put(no, list);
                    }
                    list.add(r);
                }
                byApplicant.put(kind, map);
            }
            return map;
        }

        public List<ObjectNode> of(String kind, String applicantNo) {
            List<ObjectNode> list = byApplicant(kind).get(applicantNo);
            return list == null ? new ArrayList<ObjectNode>() : list;
        }

        private Map<String, String> datesOf(String applicantNo) {
            if (interviewDates == null) {
                interviewDates = new HashMap<String, Map<String, String>>();
                for (ObjectNode r : rows(NewGradKinds.SCHEDULE_APPLICANT)) {
                    String date = s(r, "interview_date");
                    if (date.isEmpty()) {
                        continue;
                    }
                    Map<String, String> of = interviewDates.get(s(r, "applicant_no"));
                    if (of == null) {
                        of = new HashMap<String, String>();
                        interviewDates.put(s(r, "applicant_no"), of);
                    }
                    of.put(s(r, "interview_kind"), date);
                }
            }
            return interviewDates.get(applicantNo);
        }

        /** 그 면접 종류의 지원자 일정에 적힌 면접일. 다른 면접 종류의 날로 대신하지 않는다. 없으면 null(지원자 목록의 "면접 일정" 칸. 2026-12-14). */
        public String scheduledDate(String applicantNo, String interviewKind) {
            Map<String, String> of = datesOf(applicantNo);
            return of == null || interviewKind == null ? null : of.get(interviewKind);
        }

        /** 지원자의 면접일: 면접 종류가 여럿이면 가장 이른 날(그날부터 지원자의 줄을 바꾸지 않는다). 일정이 없으면 null. */
        public String interviewDate(String applicantNo) {
            Map<String, String> of = datesOf(applicantNo);
            String first = null;
            if (of != null) {
                for (String date : of.values()) {
                    first = first == null || date.compareTo(first) < 0 ? date : first;
                }
            }
            return first;
        }

        /** 그 면접 종류의 면접일. 그 면접 종류의 일정에 없으면 다른 면접 종류의 면접일을 쓴다(한 가지 일정만 올린 시즌). 일정이 없으면 null. */
        public String interviewDate(String applicantNo, String interviewKind) {
            Map<String, String> of = datesOf(applicantNo);
            String date = of == null || interviewKind == null ? null : of.get(interviewKind);
            return date != null ? date : interviewDate(applicantNo);
        }

        /** 면접일이 지났는가(면접일 다음 날부터). 일정이 없으면 지나지 않은 것이다. */
        public boolean closed(String applicantNo) {
            String date = interviewDate(applicantNo);
            return date != null && date.compareTo(Times.today().toString()) < 0;
        }

    }
}
