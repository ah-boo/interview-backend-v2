package com.interview.experienced.common.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.interview.experienced.schedule.service.ExpInterviewSchedules;

/**
 * 가져오는 경력 지원자 정보의 종류(키 = 가져온 줄의 종류 이름).
 * 지원자 정보 일곱 가지({@link #INFO})는 새 DB 구상의 표(`ITV_EXP_APLCNT_MST` 와 그 아래 여섯 표)에 칸마다 저장한다(2026-12-05).
 * 첨부파일은 새 구상의 표 `ITV_EXP_APLCNT_ATCH` 에 저장한다(2026-12-05. 목록과 추출 결과가 한 줄에 있다).
 * 면접 일정은 새 구상의 표 둘에 저장한다({@link ExpInterviewSchedules}).
 */
public final class ExpKinds {

    public static final String APPLICANT = "exp_applicant";
    public static final String EDUCATION = "exp_education";
    public static final String WORK = "exp_work_career";
    public static final String RESEARCH = "exp_research_career";
    public static final String CERT = "exp_language_cert";
    public static final String ACTIVITY = "exp_activity";
    public static final String MOTIVATION = "exp_motivation";
    public static final String ATTACHMENT = "exp_attachment";
    public static final String INTERVIEW = "exp_interview";

    /** [키, 화면 이름], 화면에 보이는 순서대로. */
    public static final List<String[]> TABLES = Collections.unmodifiableList(Arrays.asList(new String[] { APPLICANT, "지원자 기본" },
            new String[] { EDUCATION, "학력" }, new String[] { WORK, "근무경력" }, new String[] { RESEARCH, "연구경력" },
            new String[] { CERT, "어학자격" }, new String[] { ACTIVITY, "면담/지원활동" }, new String[] { MOTIVATION, "지원동기" },
            new String[] { ATTACHMENT, "첨부파일" }, new String[] { INTERVIEW, "면접 일정" }));

    /** 새 표에 칸마다 저장하는 지원자 정보(채용 시스템에서 수정되면 다시 불러올 때 바꾼다. 2026-12-17). */
    static final List<String> INFO = Collections
            .unmodifiableList(Arrays.asList(APPLICANT, EDUCATION, WORK, RESEARCH, CERT, ACTIVITY, MOTIVATION));

    /** 기본사항 아래의 여섯 가지(지원자당 여러 줄). */
    public static final List<String> DETAILS = Collections.unmodifiableList(Arrays.asList(EDUCATION, WORK, RESEARCH, CERT, ACTIVITY, MOTIVATION));

    private ExpKinds() {
    }
}
