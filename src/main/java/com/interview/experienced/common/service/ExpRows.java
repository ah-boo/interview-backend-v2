package com.interview.experienced.common.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.entity.ExpApplicantActivity;
import com.interview.experienced.applicant.entity.ExpApplicantCertificate;
import com.interview.experienced.applicant.entity.ExpApplicantEducation;
import com.interview.experienced.applicant.entity.ExpApplicantMotivation;
import com.interview.experienced.applicant.entity.ExpApplicantResearchCareer;
import com.interview.experienced.applicant.entity.ExpApplicantSeqRow;
import com.interview.experienced.applicant.entity.ExpApplicantWorkCareer;

/**
 * 가져온 줄(칸 이름 = 가져오는 곳의 이름) ↔ 새 표의 엔티티.
 * 경력 화면과 질문 만들기는 줄을 읽는 모양({@link ExpStore.Snapshot})을 그대로 쓰므로, 저장한 엔티티를 앞과 같은 칸 이름의 줄로 돌려준다.
 * - 날짜는 "YYYY-MM-DD" 로 받아 그 날 0시로 저장하고, 줄로 돌려줄 때 다시 "YYYY-MM-DD" 로 쓴다. 읽을 수 없는 날짜는 비운다.
 * - 글자는 칸 길이까지만 저장한다.
 * - 유형은 줄의 applicant_type 칸으로 돌려준다(값은 서버가 정한 유형 코드. 채용 시스템의 경력유형은 받지 않는다).
 * - 블라인드 칸(성별 · 국적 · 병역)은 엔티티에 칸이 없어 저장되지 않는다.
 */
public final class ExpRows {

    private ExpRows() {
    }

    /** 오류 글에 넣을 목록: 앞의 10건만 적고 나머지는 건수로 말한다(글이 끝없이 길어지지 않게. 전체 건수는 부르는 쪽이 함께 적는다). */
    public static String some(java.util.List<String> items) {
        int n = Math.min(10, items.size());
        String text = String.join(", ", items.subList(0, n));
        return items.size() > n ? text + " 외 " + (items.size() - n) + "건" : text;
    }

    // ---- 줄 → 엔티티 ----

    public static ExpApplicant applicant(ObjectNode r) {
        ExpApplicant a = new ExpApplicant();
        a.setApplicantNumber(fit(r, "applicant_id", 20));
        String name = fit(r, "name", 50);
        a.setName(name == null ? "-" : name);
        a.setSourcingChannel(fit(r, "sourcing_channel", 50));
        a.setApplyDepartmentCode(fit(r, "apply_dept_code", 30));
        a.setApplyDepartmentName(fit(r, "apply_dept_name", 100));
        // JD 를 찾을 코드 넷(2026-12-18). 아래 row(ExpApplicant) 에는 넣지 않는다(화면 · AI 로 가지 않는다)
        a.setDepartmentCode(fit(r, "dept_code", 120));
        a.setLargeJobCode(fit(r, "large_job_code", 30));
        a.setMiddleJobCode(fit(r, "middle_job_code", 30));
        a.setSmallJobCode(fit(r, "small_job_code", 30));
        // 채용담당자도 녹스아이디다(2026-12-19 확인). 가져오기가 먼저 USERS 의 값으로 바꿔 둔다(ExpStore.resolveRecruiters)
        a.setRecruiterId(fit(r, "recruiter_code", 75));
        a.setDataBaseAt(day(s(r, "data_base_date")));
        a.setSourceUpdatedAt(dateTime(s(r, "source_updated_at")));
        // 병역은 저장하고 공백 기간을 셀 때만 쓴다(2026-12-15). 아래 row(ExpApplicant) 에는 넣지 않아 화면 · AI 로 가지 않는다
        a.setMilitaryServiceStatus(fit(r, "military_status", 20));
        a.setMilitaryPeriod(fit(r, "military_period", 50));
        return a;
    }

    static ExpApplicantEducation education(ObjectNode r) {
        ExpApplicantEducation e = new ExpApplicantEducation();
        e.setEducationLevel(fit(r, "edu_level", 30));
        e.setFinalEducation(yn(s(r, "is_final_education")));
        e.setIntegratedPhd(yn(s(r, "is_integrated_phd")));
        e.setSchoolName(fit(r, "school_name", 100));
        e.setSchoolLocation(fit(r, "school_location", 100));
        e.setMajorField(fit(r, "major_field", 50));
        e.setMajorName(fit(r, "major_name", 100));
        e.setAdmissionAt(day(s(r, "admission_date")));
        e.setGraduationAt(day(s(r, "graduation_date")));
        e.setGraduationStatus(fit(r, "graduation_status", 20));
        e.setAdvisor(fit(r, "advisor", 50));
        e.setLabName(fit(r, "lab_name", 100));
        return e;
    }

    static ExpApplicantWorkCareer work(ObjectNode r) {
        ExpApplicantWorkCareer w = new ExpApplicantWorkCareer();
        w.setCompanyName(fit(r, "company_name", 100));
        w.setEmployed(yn(s(r, "is_employed")));
        w.setJoinAt(day(s(r, "join_date")));
        w.setLeaveAt(day(s(r, "leave_date")));
        w.setMainCareer(yn(s(r, "is_main_career")));
        w.setJobTitle(fit(r, "job_title", 50));
        w.setJobDuty(fit(r, "job_duty", 100));
        w.setWorkCountry(fit(r, "work_country", 50));
        w.setResponsibilities(text(s(r, "responsibilities")));
        return w;
    }

    static ExpApplicantResearchCareer research(ObjectNode r) {
        ExpApplicantResearchCareer x = new ExpApplicantResearchCareer();
        x.setResearchOrganization(fit(r, "research_org", 100));
        x.setStartAt(day(s(r, "start_date")));
        x.setEndAt(day(s(r, "end_date")));
        x.setResearchTitle(fit(r, "research_title", 300));
        x.setResearchDetail(text(s(r, "research_detail")));
        return x;
    }

    static ExpApplicantCertificate certificate(ObjectNode r) {
        ExpApplicantCertificate c = new ExpApplicantCertificate();
        c.setCategory(fit(r, "category", 20));
        c.setCertificateName(fit(r, "cert_name", 100));
        c.setLanguage(fit(r, "language", 30));
        c.setGradeScore(fit(r, "grade_score", 30));
        return c;
    }

    static ExpApplicantActivity activity(ObjectNode r) {
        ExpApplicantActivity x = new ExpApplicantActivity();
        x.setActivityType(fit(r, "activity_type", 30));
        x.setActivityName(fit(r, "activity_name", 200));
        x.setStartAt(day(s(r, "start_date")));
        x.setEndAt(day(s(r, "end_date")));
        x.setActivityDetail(text(s(r, "activity_detail")));
        return x;
    }

    static ExpApplicantMotivation motivation(ObjectNode r) {
        ExpApplicantMotivation m = new ExpApplicantMotivation();
        m.setItemName(fit(r, "item_name", 200));
        m.setContent(text(s(r, "content")));
        return m;
    }

    // ---- 엔티티 → 줄 ----

    public static ObjectNode row(ExpApplicant a) {
        ObjectNode r = Json.object();
        r.put("applicant_id", a.getApplicantNumber());
        r.put("name", a.getName());
        r.put("sourcing_channel", a.getSourcingChannel());
        r.put("apply_dept_code", a.getApplyDepartmentCode());
        r.put("apply_dept_name", a.getApplyDepartmentName());
        r.put("recruiter_code", a.getRecruiterId());
        r.put("applicant_type", a.getApplicantType());
        r.put("data_base_date", ymd(a.getDataBaseAt()));
        return r;
    }

    public static ObjectNode row(ExpApplicantEducation e) {
        ObjectNode r = head(e);
        r.put("edu_level", e.getEducationLevel());
        r.put("is_final_education", e.getFinalEducation());
        r.put("is_integrated_phd", e.getIntegratedPhd());
        r.put("school_name", e.getSchoolName());
        r.put("school_location", e.getSchoolLocation());
        r.put("major_field", e.getMajorField());
        r.put("major_name", e.getMajorName());
        r.put("admission_date", ymd(e.getAdmissionAt()));
        r.put("graduation_date", ymd(e.getGraduationAt()));
        r.put("graduation_status", e.getGraduationStatus());
        r.put("advisor", e.getAdvisor());
        r.put("lab_name", e.getLabName());
        return r;
    }

    public static ObjectNode row(ExpApplicantWorkCareer w) {
        ObjectNode r = head(w);
        r.put("company_name", w.getCompanyName());
        r.put("is_employed", w.getEmployed());
        r.put("join_date", ymd(w.getJoinAt()));
        r.put("leave_date", ymd(w.getLeaveAt()));
        r.put("is_main_career", w.getMainCareer());
        r.put("job_title", w.getJobTitle());
        r.put("job_duty", w.getJobDuty());
        r.put("work_country", w.getWorkCountry());
        r.put("responsibilities", w.getResponsibilities());
        return r;
    }

    public static ObjectNode row(ExpApplicantResearchCareer x) {
        ObjectNode r = head(x);
        r.put("research_org", x.getResearchOrganization());
        r.put("start_date", ymd(x.getStartAt()));
        r.put("end_date", ymd(x.getEndAt()));
        r.put("research_title", x.getResearchTitle());
        r.put("research_detail", x.getResearchDetail());
        return r;
    }

    public static ObjectNode row(ExpApplicantCertificate c) {
        ObjectNode r = head(c);
        r.put("category", c.getCategory());
        r.put("cert_name", c.getCertificateName());
        r.put("language", c.getLanguage());
        r.put("grade_score", c.getGradeScore());
        return r;
    }

    public static ObjectNode row(ExpApplicantActivity x) {
        ObjectNode r = head(x);
        r.put("activity_type", x.getActivityType());
        r.put("activity_name", x.getActivityName());
        r.put("start_date", ymd(x.getStartAt()));
        r.put("end_date", ymd(x.getEndAt()));
        r.put("activity_detail", x.getActivityDetail());
        return r;
    }

    public static ObjectNode row(ExpApplicantMotivation m) {
        ObjectNode r = head(m);
        r.put("item_name", m.getItemName());
        r.put("content", m.getContent());
        return r;
    }

    private static ObjectNode head(ExpApplicantSeqRow e) {
        ObjectNode r = Json.object();
        r.put("applicant_id", e.getApplicantNumber());
        r.put("seq", e.getSequenceNumber().intValue());
        return r;
    }

    // ---- 값 ----

    /** "YYYY-MM-DD"(뒤에 시각이 붙어 있어도 된다) → 그 날 0시. 읽을 수 없으면 null. */
    static LocalDateTime day(String v) {
        if (v == null || v.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(v.substring(0, 10)).atStartOfDay();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** 시각까지 있는 날짜(`YYYY-MM-DDTHH:mm:ss` · `YYYY-MM-DD HH:mm:ss[.SSS]`). 날짜만 있으면 그 날 0시. 읽지 못하면 null. */
    public static LocalDateTime dateTime(String v) {
        if (v == null || v.trim().length() < 10) {
            return null;
        }
        String t = v.trim().replace(' ', 'T');
        try {
            return t.length() == 10 ? LocalDate.parse(t).atStartOfDay() : LocalDateTime.parse(t);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static String ymd(LocalDateTime at) {
        return at == null ? null : at.toLocalDate().toString();
    }

    /** 빈 글은 null(Oracle 에서 빈 글은 NULL 이다), 길면 칸 길이까지만. */
    /**
     * 채용 시스템에서 받은 글자 값. 빈 값은 null. **자르지 않는다**(2026-12-17 사용자 결정: 뷰와 우리 칸의 크기는 사내에서 맞춘다).
     * 우리 칸(max 자)보다 길면 어느 줄의 어느 칸인지 알리고 멈춘다(불러오기가 실패로 남는다. 조용히 잘린 값이 저장되지 않게).
     */
    public static String fit(com.fasterxml.jackson.databind.JsonNode r, String column, int max) {
        String v = s(r, column);
        if (v.isEmpty()) {
            return null;
        }
        if (v.length() > max) {
            String row = !s(r, "applicant_id").isEmpty() ? "지원자 " + s(r, "applicant_id")
                    : !s(r, "interview_id").isEmpty() ? "면접 " + s(r, "interview_id") : "받은 줄";
            throw new com.interview.common.ApiException(org.springframework.http.HttpStatus.CONFLICT, "EXP_VALUE_TOO_LONG",
                    "채용 시스템의 값이 우리 칸보다 깁니다: " + row + "의 " + column + "(" + v.length() + "자, 우리 칸 " + max + "자). 자르지 않고 멈췄습니다. 칸 크기를 맞춘 뒤 다시 가져와 주세요.");
        }
        return v;
    }

    private static String text(String v) {
        return v == null || v.isEmpty() ? null : v;
    }

    /** Y · N 만 저장한다. 다른 값은 비운다. */
    private static String yn(String v) {
        return "Y".equalsIgnoreCase(v) ? "Y" : "N".equalsIgnoreCase(v) ? "N" : null;
    }
}
