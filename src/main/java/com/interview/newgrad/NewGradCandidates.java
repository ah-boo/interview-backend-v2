package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.CandidateProfile;

/**
 * 올린 지원자 정보(8종)의 줄에서 Agent 로 가는 프로필을 만드는 도우미(질문 만들기 {@link NewGradGeneration}).
 * 블라인드 열의 값은 파일을 읽을 때 이미 버려져 여기까지 오지 않는다. 이름 · 접수번호는 넣지 않는다.
 */
final class NewGradCandidates {

    /** 유형 칸이 비어 있을 때의 유형 코드. */
    static final String DEFAULT_TYPE = "OPEN";

    private NewGradCandidates() {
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
}
