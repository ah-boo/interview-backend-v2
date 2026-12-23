package com.interview.newgrad.common.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 올리는 파일의 종류: 지원자 정보 8종(키 = 고객 DB 구조의 테이블 이름)과 면접 일정 2종. */
public final class NewGradKinds {

    public static final String APPLICANT = "applicant";
    public static final String EDUCATION = "applicant_education";
    public static final String COURSE = "applicant_course";
    public static final String CERTIFICATE = "applicant_certificate";
    public static final String AWARD = "applicant_award";
    public static final String ACTIVITY = "applicant_activity";
    public static final String CAREER = "applicant_career";
    public static final String ESSAY = "applicant_essay";

    /** 일정 파일의 저장 키(API 의 kind 는 APPLICANT · INTERVIEWER). */
    public static final String SCHEDULE_APPLICANT = "SCHEDULE_APPLICANT";
    public static final String SCHEDULE_INTERVIEWER = "SCHEDULE_INTERVIEWER";

    /** [키, 화면 이름], 올리는 순서대로. */
    public static final List<String[]> APPLICANT_TABLES = Collections.unmodifiableList(Arrays.asList(
            new String[] { APPLICANT, "기본사항" }, new String[] { EDUCATION, "학력사항" }, new String[] { COURSE, "입력과목" },
            new String[] { CERTIFICATE, "어학및자격사항" }, new String[] { AWARD, "수상경력" }, new String[] { ACTIVITY, "대내외활동" },
            new String[] { CAREER, "경력사항" }, new String[] { ESSAY, "에세이" }));

    /** [API 의 kind, 화면 이름, 저장 키]. */
    public static final List<String[]> SCHEDULE_FILES = Collections.unmodifiableList(Arrays.asList(
            new String[] { "APPLICANT", "지원자 일정", SCHEDULE_APPLICANT },
            new String[] { "INTERVIEWER", "면접위원", SCHEDULE_INTERVIEWER }));

    /** 면접 종류 [코드, 화면 이름], 화면에 보이는 차례대로(직무 → 인성. 2026-12-18. InterviewType.rank 와 같다). 일정은 면접 종류마다 따로다(일정 파일은 면접 종류 × 파일 = 네 칸). */
    public static final List<String[]> INTERVIEW_KINDS = Collections.unmodifiableList(Arrays.asList(
            new String[] { "JOB", "기술면접" }, new String[] { "PERSONALITY", "임원면접" }));
    /** 면접 종류를 주지 않은 요청이 쓰는 면접 종류(앞 판의 화면은 면접 종류를 보내지 않는다). */
    public static final String DEFAULT_INTERVIEW_KIND = "PERSONALITY";

    /** 일정 엑셀의 열(올리는 양식과 내려받는 양식이 같다): [열 이름, 행의 키]. 키가 빈 열은 양식에만 있고 값은 비운다. */
    public static final String[][] SCHEDULE_APPLICANT_COLUMNS = { { "번호", "no" }, { "이름", "name" }, { "접수번호", "applicant_no" },
            { "부문", "division" }, { "직군", "job_category" }, { "전공계열", "major_field" }, { "평가위원조", "group_code" },
            { "평가조", "order_no" }, { "면접일자", "interview_date" }, { "시간", "half" } };
    /**
     * 생년월일은 블라인드라 저장하지 않는다. 평가위원아이디 · 구분 · 최종로그아웃 · 마감여부 · 직급명도 저장하지 않는다(내려받으면 빈칸).
     * 사번도 저장하지 않는다(2026-12-18: 면접위원은 녹스아이디로 가리킨다. 내려받으면 빈칸).
     */
    public static final String[][] SCHEDULE_INTERVIEWER_COLUMNS = { { "번호", "no" }, { "평가위원조", "group_code" },
            { "평가위원번호", "member_no" }, { "평가위원아이디", "" }, { "구분", "" }, { "사번", "" },
            { "이름", "name" }, { "생년월일", "" }, { "회사명", "company" }, { "부서명", "department" }, { "직급명", "" },
            { "최종로그아웃", "" }, { "마감여부", "" }, { "녹스아이디", "knox_id" } };

    private NewGradKinds() {
    }

    /** 면접 종류의 화면 이름. 모르는 코드면 null. */
    public static String kindName(String code) {
        for (String[] k : INTERVIEW_KINDS) {
            if (k[0].equals(code)) {
                return k[1];
            }
        }
        return null;
    }

    /** 면접 종류의 순서(직무 → 인성. 2026-12-18). 모르는 코드는 맨 뒤. */
    public static int kindOrder(String code) {
        for (int i = 0; i < INTERVIEW_KINDS.size(); i++) {
            if (INTERVIEW_KINDS.get(i)[0].equals(code)) {
                return i;
            }
        }
        return INTERVIEW_KINDS.size();
    }

    public static String tableName(String key) {
        for (String[] t : APPLICANT_TABLES) {
            if (t[0].equals(key)) {
                return t[1];
            }
        }
        return null;
    }

    /** API 의 kind(APPLICANT · INTERVIEWER) → [kind, 이름, 저장 키]. 없으면 null. */
    public static String[] scheduleFile(String kind) {
        for (String[] t : SCHEDULE_FILES) {
            if (t[0].equals(kind)) {
                return t;
            }
        }
        return null;
    }
}
