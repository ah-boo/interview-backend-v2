package com.interview.experienced;

import static com.interview.experienced.ExpStore.join;
import static com.interview.experienced.ExpStore.s;
import static com.interview.experienced.ExpStore.ym;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.candidate.CandidateProfile;
import com.interview.candidate.CandidateService;
import com.interview.common.Times;
import com.interview.recruitment.Recruitment;
import com.interview.recruitment.RecruitmentRequest;
import com.interview.recruitment.RecruitmentService;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 가져온 경력 지원자를 기존 면접자(IV_CANDIDATE)로 맞춘다: 지원자 기본의 지원자 ID마다 한 명, 프로필은 가져온 줄로 만든다.
 * 질문과 사전 리포트를 기존 파이프라인(면접 + 브리핑 작업)으로 만들기 위한 자리다.
 * 블라인드 칸의 값은 가져올 때 이미 버려져 여기까지 오지 않는다. 첨부파일에서 뽑은 글은 프로필에 넣지 않는다
 * (원문에 이름 같은 값이 섞여 있을 수 있어, Agent 로 보내는 방식이 정해질 때까지 보내지 않는다).
 */
@Component
@RequiredArgsConstructor
class ExpCandidates {

    /** IV_CANDIDATE.SOURCE_KIND 에 남는 값. */
    static final String SOURCE = "EX_SYNC";

    private final CandidateService candidateService;
    private final RecruitmentService recruitmentService;
    private final ExperiencedProperties props;

    /** 가져온 지원자를 넣는 채용. 설정의 id → 설정의 이름 → 없으면 그 이름으로 만든다. */
    Recruitment recruitment(boolean create) {
        if (props.getRecruitmentId() != null) {
            return recruitmentService.get(props.getRecruitmentId());
        }
        for (Recruitment r : recruitmentService.list(Track.EXPERIENCED)) {
            if (props.getRecruitmentTitle().equals(r.getTitle())) {
                return r;
            }
        }
        if (!create) {
            return null;
        }
        RecruitmentRequest request = new RecruitmentRequest();
        request.setTitle(props.getRecruitmentTitle());
        request.setTrack(Track.EXPERIENCED);
        return recruitmentService.create(request);
    }

    /** 지원자 ID → 면접자. 채용이 아직 없으면 빈 표. */
    Map<String, Candidate> byApplicantId() {
        Map<String, Candidate> map = new HashMap<String, Candidate>();
        Recruitment r = recruitment(false);
        if (r != null) {
            for (Candidate c : candidateService.listOfRecruitment(r.getId())) {
                map.put(c.getApplicantNo(), c);
            }
        }
        return map;
    }

    /** 지원자 ID → 면접자(그 지원자 ID들만). 지원자 한 명만 볼 때 쓴다. */
    Map<String, Candidate> byApplicantId(Collection<String> applicantIds) {
        Map<String, Candidate> map = new HashMap<String, Candidate>();
        Recruitment r = recruitment(false);
        if (r != null) {
            for (Candidate c : candidateService.listOfRecruitment(r.getId(), applicantIds)) {
                map.put(c.getApplicantNo(), c);
            }
        }
        return map;
    }

    /** 지원자 기본의 지원자 전부를 면접자로 맞춘다. skip 에 든 지원자(면접일이 지난 지원자)는 건드리지 않는다. */
    Map<String, Candidate> sync(ExpStore.Snapshot data, Set<String> skip) {
        List<ObjectNode> applicants = data.rows(ExpKinds.APPLICANT);
        if (applicants.isEmpty()) {
            return byApplicantId();
        }
        Recruitment recruitment = recruitment(true);
        Map<String, Candidate> existing = new HashMap<String, Candidate>();
        for (Candidate c : candidateService.listOfRecruitment(recruitment.getId())) {
            existing.put(c.getApplicantNo(), c);
        }
        List<String> blinded = blinded(data);
        for (ObjectNode row : applicants) {
            String id = s(row, "applicant_id");
            Candidate c = existing.get(id);
            if (c != null && skip.contains(id)) {
                continue;
            }
            if (c == null) {
                c = new Candidate();
                c.setRecruitmentId(recruitment.getId());
                c.setApplicantNo(cut(id, 50));
                c.setCreatedAt(Times.now());
            }
            String dept = s(row, "apply_dept_code");
            c.setName(s(row, "name").isEmpty() ? id : cut(s(row, "name"), 100));
            c.setTrack(Track.EXPERIENCED);
            c.setJobCode(dept.isEmpty() ? "EXPERIENCED" : cut(dept, 30));
            c.setJobTitle(s(row, "apply_dept_name").isEmpty() ? null : cut(s(row, "apply_dept_name"), 200));
            // 기존 면접자 유형(ApplicantType)에 없는 경력 유형 코드(예: CAREER_PHD)는 null 로 남는다. 유형 코드는 가져온 줄의 career_type 을 쓴다
            c.setApplicantType(ApplicantType.parse(s(row, "career_type")));
            c.setProfile(profile(data, row));
            c.setBlindedFields(new ArrayList<String>(blinded));
            c.setSourceType(SOURCE);
            c.setUpdatedAt(Times.now());
            existing.put(id, candidateService.saveImported(c));
        }
        return existing;
    }

    /** 받았지만 저장하지 않은 블라인드 항목의 이름(겹치지 않게). */
    static List<String> blinded(ExpStore.Snapshot data) {
        Set<String> all = new LinkedHashSet<String>();
        for (String[] t : ExpKinds.TABLES) {
            ExpTable table = data.table(t[0]);
            if (table != null && table.getBlindedFields() != null) {
                all.addAll(table.getBlindedFields());
            }
        }
        return new ArrayList<String>(all);
    }

    /** 가져온 줄로 만든 프로필(Agent 로 가는 값). 이름 · 지원자 ID는 넣지 않는다. */
    static CandidateProfile profile(ExpStore.Snapshot data, ObjectNode a) {
        String id = s(a, "applicant_id");
        CandidateProfile p = new CandidateProfile();
        for (ObjectNode e : data.of(ExpKinds.EDUCATION, id)) {
            String degree = s(e, "edu_level") + ("Y".equalsIgnoreCase(s(e, "is_integrated_phd")) ? "(석박사통합)" : "");
            p.getEducation().add(new CandidateProfile.Education(s(e, "school_name"), s(e, "major_name"), degree, ""));
        }
        for (ObjectNode w : data.of(ExpKinds.WORK, id)) {
            String period = join(" ~ ", ym(s(w, "join_date")), s(w, "leave_date").isEmpty() ? "재직 중" : ym(s(w, "leave_date")));
            p.getCareers().add(new CandidateProfile.Career(s(w, "company_name"), join(" ", s(w, "job_title"), s(w, "job_duty")), period,
                    s(w, "responsibilities")));
        }
        for (ObjectNode r : data.of(ExpKinds.RESEARCH, id)) {
            String period = join(" ~ ", ym(s(r, "start_date")), ym(s(r, "end_date")));
            p.getProjects().add(new CandidateProfile.TitledText(
                    join(" · ", s(r, "research_org"), s(r, "research_title")) + (period.isEmpty() ? "" : "(" + period + ")"),
                    s(r, "research_detail")));
        }
        for (ObjectNode c : data.of(ExpKinds.CERT, id)) {
            p.getCertificates().add(join(" ", s(c, "cert_name"), s(c, "grade_score")));
        }
        List<String> activities = new ArrayList<String>();
        for (ObjectNode x : data.of(ExpKinds.ACTIVITY, id)) {
            activities.add(join(" · ", s(x, "activity_name"), s(x, "activity_detail")));
        }
        if (!s(a, "apply_dept_name").isEmpty()) {
            p.getExtra().put("applyDeptName", s(a, "apply_dept_name"));
        }
        if (!s(a, "career_type").isEmpty()) {
            p.getExtra().put("careerType", s(a, "career_type"));
        }
        if (!activities.isEmpty()) {
            p.getExtra().put("activities", activities);
        }
        return p;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
