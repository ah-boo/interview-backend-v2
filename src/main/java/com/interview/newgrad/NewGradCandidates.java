package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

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
 * 올린 지원자 정보(8종)를 기존 면접자(IV_CANDIDATE)로 맞춘다: 기본사항의 접수번호마다 한 명, 프로필은 8종의 줄로 만든다.
 * 아직 기본 시즌의 지원자만 맞춘다(면접자에는 시즌 구분이 없다. 질문 만들기를 새 표로 옮기면 없앤다).
 * 질문과 사전 리포트를 기존 파이프라인(면접 + 브리핑 작업)으로 만들기 위한 자리다.
 * 블라인드 열의 값은 파일을 읽을 때 이미 버려져 여기까지 오지 않는다. 파일에 있었던 블라인드 항목의 이름만 blindedFields 로 남긴다.
 */
@Component
@RequiredArgsConstructor
class NewGradCandidates {

    /** IV_CANDIDATE.SOURCE_KIND 에 남는 값. 이 값인 면접자의 면접이 신입 파일로 만든 면접이다. */
    static final String SOURCE = "NG_FILE";
    /** 유형 칸이 비어 있을 때의 유형 코드. */
    static final String DEFAULT_TYPE = "OPEN";

    private final CandidateService candidateService;
    private final RecruitmentService recruitmentService;
    private final NewGradProperties props;

    /** 올린 지원자를 넣는 채용. 설정의 id → 설정의 이름 → 없으면 그 이름으로 만든다. */
    Recruitment recruitment(boolean create) {
        if (props.getRecruitmentId() != null) {
            return recruitmentService.get(props.getRecruitmentId());
        }
        for (Recruitment r : recruitmentService.list(Track.NEW_GRAD)) {
            if (props.getRecruitmentTitle().equals(r.getTitle())) {
                return r;
            }
        }
        if (!create) {
            return null;
        }
        RecruitmentRequest request = new RecruitmentRequest();
        request.setTitle(props.getRecruitmentTitle());
        request.setTrack(Track.NEW_GRAD);
        return recruitmentService.create(request);
    }

    /** 접수번호 → 면접자. 채용이 아직 없으면 빈 표. */
    Map<String, Candidate> byApplicantNo() {
        Map<String, Candidate> map = new HashMap<String, Candidate>();
        Recruitment r = recruitment(false);
        if (r != null) {
            for (Candidate c : candidateService.listOfRecruitment(r.getId())) {
                map.put(c.getApplicantNo(), c);
            }
        }
        return map;
    }

    /** 접수번호 → 면접자(그 접수번호들만). 지원자 한 명만 볼 때 쓴다. */
    Map<String, Candidate> byApplicantNo(Collection<String> applicantNos) {
        Map<String, Candidate> map = new HashMap<String, Candidate>();
        Recruitment r = recruitment(false);
        if (r != null) {
            for (Candidate c : candidateService.listOfRecruitment(r.getId(), applicantNos)) {
                map.put(c.getApplicantNo(), c);
            }
        }
        return map;
    }

    /** {@link #sync(NewGradStore.Snapshot, List)} 를 새로 알게 된 블라인드 항목 없이 부른다. */
    Map<String, Candidate> sync(NewGradStore.Snapshot data) {
        return sync(data, new ArrayList<String>());
    }

    /**
     * 기본사항의 지원자 전부를 면접자로 맞춘다(없으면 만들고, 있으면 이름 · 유형 · 프로필을 고친다). 돌려주는 값: 접수번호 → 면접자.
     * blindedNow: 방금 올린 파일에 있었던 블라인드 항목의 이름. 면접자에 이미 적힌 이름에 더한다(올린 파일은 남기지 않는다).
     * 면접자(IV_CANDIDATE)는 아직 기본 시즌의 지원자만 맞춘다(질문 만들기를 새 표로 옮길 때까지). 다른 시즌이면 빈 표.
     */
    Map<String, Candidate> sync(NewGradStore.Snapshot data, List<String> blindedNow) {
        if (!data.isDefaultSeason()) {
            return new HashMap<String, Candidate>();
        }
        List<ObjectNode> applicants = data.rows(NewGradKinds.APPLICANT);
        if (applicants.isEmpty()) {
            return byApplicantNo();
        }
        Recruitment recruitment = recruitment(true);
        Map<String, Candidate> existing = new HashMap<String, Candidate>();
        for (Candidate c : candidateService.listOfRecruitment(recruitment.getId())) {
            existing.put(c.getApplicantNo(), c);
        }
        for (ObjectNode row : applicants) {
            String no = s(row, "applicant_no");
            Candidate c = existing.get(no);
            if (c == null) {
                c = new Candidate();
                c.setRecruitmentId(recruitment.getId());
                c.setApplicantNo(cut(no, 50));
                c.setCreatedAt(Times.now());
            }
            String job = s(row, "job_category");
            c.setName(s(row, "name").isEmpty() ? no : cut(s(row, "name"), 100));
            c.setTrack(Track.NEW_GRAD);
            c.setJobCode(job.isEmpty() ? "NEW_GRAD" : cut(job, 30));
            c.setJobTitle(job.isEmpty() ? null : cut(job, 200));
            c.setApplicantType(ApplicantType.parse(typeCode(row)));
            c.setProfile(profile(data, row));
            Set<String> blinded = new LinkedHashSet<String>();
            if (c.getBlindedFields() != null) {
                blinded.addAll(c.getBlindedFields());
            }
            if (blindedNow != null) {
                blinded.addAll(blindedNow);
            }
            c.setBlindedFields(new ArrayList<String>(blinded));
            c.setSourceType(SOURCE);
            c.setUpdatedAt(Times.now());
            existing.put(no, candidateService.saveImported(c));
        }
        return existing;
    }

    /** 유형 코드(에이전트 관리의 유형 코드와 같은 값). 비어 있으면 공채. */
    static String typeCode(ObjectNode applicantRow) {
        String t = s(applicantRow, "applicant_type");
        return t.isEmpty() ? DEFAULT_TYPE : t;
    }

    /** 8종의 줄로 만든 프로필(Agent 로 가는 값). 이름 · 접수번호는 넣지 않는다. */
    static CandidateProfile profile(NewGradStore.Snapshot data, ObjectNode a) {
        String no = s(a, "applicant_no");
        CandidateProfile p = new CandidateProfile();
        for (ObjectNode e : data.of(NewGradKinds.EDUCATION, no)) {
            String gpa = s(e, "gpa_converted").isEmpty() ? "" : s(e, "gpa_converted") + (s(e, "gpa_max").isEmpty() ? "" : "/" + s(e, "gpa_max"));
            p.getEducation().add(new CandidateProfile.Education(s(e, "school_name"), s(e, "major_name"), s(e, "edu_level"), gpa));
        }
        for (ObjectNode c : data.of(NewGradKinds.COURSE, no)) {
            if (!s(c, "course_name").isEmpty()) {
                p.getCourses().add(s(c, "course_name") + (s(c, "grade").isEmpty() ? "" : "(" + s(c, "grade") + ")"));
            }
        }
        for (ObjectNode e : data.of(NewGradKinds.ESSAY, no)) {
            for (int i = 1; i <= 4; i++) {
                if (!s(e, "essay" + i).isEmpty()) {
                    p.getEssays().add(new CandidateProfile.TitledText(s(e, "essay_topic" + i), s(e, "essay" + i)));
                }
            }
        }
        for (ObjectNode x : data.of(NewGradKinds.ACTIVITY, no)) {
            String period = join(" ~ ", s(x, "start_ym"), s(x, "end_ym"));
            p.getProjects().add(new CandidateProfile.TitledText(s(x, "activity_name") + (period.isEmpty() ? "" : "(" + period + ")"),
                    s(x, "activity_detail")));
        }
        for (ObjectNode c : data.of(NewGradKinds.CAREER, no)) {
            p.getCareers().add(new CandidateProfile.Career(s(c, "company_name"), join(" ", s(c, "department"), s(c, "position")), "",
                    join(" · ", s(c, "job_duty"), s(c, "career_detail"))));
        }
        for (ObjectNode c : data.of(NewGradKinds.CERTIFICATE, no)) {
            String score = s(c, "score").isEmpty() || "0".equals(s(c, "score")) ? "" : s(c, "score") + "점";
            p.getCertificates().add(join(" ", s(c, "cert_name"), s(c, "cert_grade"), score));
        }
        List<String> awards = new ArrayList<String>();
        for (ObjectNode w : data.of(NewGradKinds.AWARD, no)) {
            awards.add(join(" · ", join(" ", s(w, "award_ym"), s(w, "award_name")), s(w, "award_org"), s(w, "award_detail")));
        }
        putExtra(p, "applyDivision", s(a, "apply_division"));
        putExtra(p, "jobGroup", s(a, "job_group"));
        putExtra(p, "jobCategory", s(a, "job_category"));
        putExtra(p, "majorField", s(a, "major_field"));
        putExtra(p, "finalEducation", s(a, "final_education"));
        putExtra(p, "mainActivities", s(a, "main_activities"));
        putExtra(p, "hobbySkill", s(a, "hobby_skill"));
        if (!awards.isEmpty()) {
            p.getExtra().put("awards", awards);
        }
        List<String> notes = new ArrayList<String>();
        List<String> theses = new ArrayList<String>();
        for (ObjectNode e : data.of(NewGradKinds.EDUCATION, no)) {
            if (!s(e, "academic_note").isEmpty()) {
                notes.add(s(e, "academic_note"));
            }
            if (!s(e, "grad_thesis_title").isEmpty()) {
                theses.add(join(" · ", s(e, "grad_detail_major"), s(e, "grad_thesis_title")));
            }
        }
        if (!notes.isEmpty()) {
            p.getExtra().put("academicNotes", notes);
        }
        if (!theses.isEmpty()) {
            p.getExtra().put("thesis", theses);
        }
        return p;
    }

    private static void putExtra(CandidateProfile p, String key, String value) {
        if (!value.isEmpty()) {
            p.getExtra().put(key, value);
        }
    }

    static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(part);
        }
        return sb.toString();
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
