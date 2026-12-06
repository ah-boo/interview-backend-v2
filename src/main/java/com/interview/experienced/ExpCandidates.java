package com.interview.experienced;

import static com.interview.experienced.ExpStore.join;
import static com.interview.experienced.ExpStore.s;
import static com.interview.experienced.ExpStore.ym;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.CandidateProfile;

/** 가져온 경력 지원자 정보의 줄에서 Agent 로 가는 프로필을 만드는 도우미(질문 만들기 {@link ExpGeneration}, 사전 리포트 {@link ExpBrief}). */
final class ExpCandidates {

    private ExpCandidates() {
    }

    /** 받았지만 저장하지 않은 블라인드 항목의 이름(겹치지 않게). */
    static List<String> blinded(ExpStore.Snapshot data) {
        return new ArrayList<String>(data.blinded());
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
        if (!s(a, "applicant_type").isEmpty()) {
            p.getExtra().put("careerType", s(a, "applicant_type"));
        }
        if (!activities.isEmpty()) {
            p.getExtra().put("activities", activities);
        }
        return p;
    }
}
