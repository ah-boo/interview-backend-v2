package com.interview.experienced.generation.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.generation.entity.ExpJobDescription;
import com.interview.experienced.generation.repository.ExpJobDescriptionRepository;

/**
 * 경력 지원자에 맞는 JD 를 찾아 Agent 로 보낼 글(4.1 의 jdText)로 만든다(2026-12-18 사용자 결정).
 * <ul>
 * <li>사업부 · 대 · 중 · 소직무 코드 넷이 모두 같은 JD 만 맞는다. 지원자의 코드가 하나라도 비면 JD 가 없다.</li>
 * <li>맞는 JD 가 없으면 null(JD 없이 지금처럼 만든다). 여럿이면 수정일이 가장 늦은 것 하나.</li>
 * <li>쓰는 곳은 사전 리포트 · 면접 종류별 리포트(확인할 점) · 질문 만들기다. 면접 중 · 면접 뒤 리포트에는 싣지 않는다.</li>
 * <li>이미 만든 리포트 · 질문은 JD 가 바뀌어도 그대로 둔다. 다음에 만들 때부터 새 JD 를 쓴다.</li>
 * </ul>
 */
@Component
public class ExpJobDescriptions {

    private final ExpApplicantRepository applicants;
    private final ExpJobDescriptionRepository jds;

    public ExpJobDescriptions(ExpApplicantRepository applicants, ExpJobDescriptionRepository jds) {
        this.applicants = applicants;
        this.jds = jds;
    }

    /** 그 지원자에 맞는 JD 의 글. 없으면 null. */
    public String textFor(String applicantNumber) {
        ExpJobDescription jd = find(applicantNumber);
        return jd == null ? null : text(jd);
    }

    /** 그 지원자에 맞는 JD. 없으면 null. */
    public ExpJobDescription find(String applicantNumber) {
        ExpApplicant a = applicantNumber == null ? null : applicants.findById(applicantNumber).orElse(null);
        if (a == null || blank(a.getDepartmentCode()) || blank(a.getLargeJobCode()) || blank(a.getMiddleJobCode())
                || blank(a.getSmallJobCode())) {
            return null;
        }
        List<ExpJobDescription> found = jds.findByDepartmentCodeAndLargeJobCodeAndMiddleJobCodeAndSmallJobCodeAndDeletedFalseOrderByUpdatedAtDescIdDesc(
                a.getDepartmentCode(), a.getLargeJobCode(), a.getMiddleJobCode(), a.getSmallJobCode());
        return found.isEmpty() ? null : found.get(0);
    }

    /**
     * JD 한 줄을 글로. 빈 칸은 머리째 뺀다.
     * <pre>
     * [직무] 소직무 이름 (사업부 이름 · 대직무 이름 · 중직무 이름)
     * [담당업무]
     * …
     * [필요역량]
     * …
     * [우대역량]
     * …
     * </pre>
     */
    static String text(ExpJobDescription jd) {
        StringBuilder out = new StringBuilder();
        section(out, "직무", title(jd), true);
        section(out, "담당업무", jd.getResponsibilities(), false);
        section(out, "필요역량", jd.getNeededCompetency(), false);
        section(out, "우대역량", jd.getPreferredCompetency(), false);
        return out.length() == 0 ? null : out.toString();
    }

    /** JD 의 제목: "소직무 이름 (사업부 이름 · 대직무 이름 · 중직무 이름)". 빈 칸은 뺀다. */
    static String title(ExpJobDescription jd) {
        StringBuilder head = new StringBuilder();
        StringBuilder path = new StringBuilder();
        for (String part : new String[] { jd.getDepartmentName(), jd.getLargeJobName(), jd.getMiddleJobName() }) {
            if (!blank(part)) {
                path.append(path.length() == 0 ? "" : " · ").append(part.trim());
            }
        }
        if (!blank(jd.getSmallJobName())) {
            head.append(jd.getSmallJobName().trim());
        }
        if (path.length() > 0) {
            head.append(head.length() == 0 ? "" : " ").append('(').append(path).append(')');
        }
        return head.toString();
    }

    private static void section(StringBuilder out, String title, String body, boolean sameLine) {
        if (blank(body)) {
            return;
        }
        if (out.length() > 0) {
            out.append('\n');
        }
        out.append('[').append(title).append(']').append(sameLine ? " " : "\n").append(body.trim());
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
