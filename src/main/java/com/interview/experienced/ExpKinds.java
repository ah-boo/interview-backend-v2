package com.interview.experienced;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 가져오는 경력 지원자 정보의 종류(키 = 고객 DB 구조의 테이블 이름). 면접 일정은 받은 DB 구조에 없는 제안 값이다. */
final class ExpKinds {

    static final String APPLICANT = "exp_applicant";
    static final String EDUCATION = "exp_education";
    static final String WORK = "exp_work_career";
    static final String RESEARCH = "exp_research_career";
    static final String CERT = "exp_language_cert";
    static final String ACTIVITY = "exp_activity";
    static final String ATTACHMENT = "exp_attachment";
    static final String INTERVIEW = "exp_interview";

    /** [키, 화면 이름], 화면에 보이는 순서대로. */
    static final List<String[]> TABLES = Collections.unmodifiableList(Arrays.asList(new String[] { APPLICANT, "지원자 기본" },
            new String[] { EDUCATION, "학력" }, new String[] { WORK, "근무경력" }, new String[] { RESEARCH, "연구경력" },
            new String[] { CERT, "어학자격" }, new String[] { ACTIVITY, "면담/지원활동" }, new String[] { ATTACHMENT, "첨부파일" },
            new String[] { INTERVIEW, "면접 일정" }));

    private ExpKinds() {
    }
}
