package com.interview.experienced.common.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 경력 지원자의 유형 판정(`docs/db-v2/20261204/experienced-db.md` 2절 3번. 2026-12-05 결정).
 * 불러올 때 서버가 학력 · 근무경력으로 정한다. 채용 시스템의 경력유형은 받지 않는다. 처음 받을 때 한 번 정한다.
 *
 * <pre>
 * CAREER_PHD(기업경력+박사)    박사 졸업 있음              근무경력 있음
 * CAREER_MASTER(기업경력+석사) 박사 졸업 없음, 석사 졸업 있음 근무경력 있음
 * CAREER(기업경력)            박사 · 석사 졸업 없음        근무경력 있음
 * PHD(신입박사)               박사 졸업 있음              근무경력 없음
 * (유형 없음)                 박사 졸업 없음              근무경력 없음
 * </pre>
 * - 학위는 그 구분의 줄이 있고 졸업여부가 "졸업"이어야 인정한다(수료 · 재학 · 중퇴는 인정하지 않는다).
 * - 석박사통합(구분이 "석박사통합"이거나 석박사통합이 Y)은 박사로 본다.
 * - 근무경력은 줄이 하나라도 있으면 있음이다(재직 중 포함). 연구경력은 근무경력이 아니다.
 * - "구분" · "졸업여부"에 실제로 오는 글자는 뷰를 받은 뒤에 맞춘다(임시).
 *
 * 에이전트는 둘로 관리한다(2026-12-29 고객 요청. {@link #agentType}): 위의 유형은 화면에 보이는 정보이고,
 * 사전 리포트 · 질문 · 면접 일정 맞추기는 그 유형이 속한 에이전트 유형으로 한다.
 */
public final class ExpTypes {

    static final String CAREER_PHD = "CAREER_PHD";
    static final String CAREER_MASTER = "CAREER_MASTER";
    static final String CAREER = "CAREER";
    static final String PHD = "PHD";

    private static final String GRADUATED = "졸업";

    private ExpTypes() {
    }

    /** 학력 줄(edu_level, is_integrated_phd, graduation_status)과 근무경력 줄로 유형 코드를 정한다. 맞는 유형이 없으면 null. */
    public static String decide(List<ObjectNode> educations, List<ObjectNode> works) {
        boolean phd = false;
        boolean master = false;
        if (educations != null) {
            for (ObjectNode e : educations) {
                if (!GRADUATED.equals(s(e, "graduation_status"))) {
                    continue;
                }
                String level = s(e, "edu_level").replaceAll("\\s+", "");
                if ("박사".equals(level) || "석박사통합".equals(level) || "Y".equalsIgnoreCase(s(e, "is_integrated_phd"))) {
                    phd = true;
                } else if ("석사".equals(level)) {
                    master = true;
                }
            }
        }
        boolean worked = works != null && !works.isEmpty();
        if (worked) {
            return phd ? CAREER_PHD : master ? CAREER_MASTER : CAREER;
        }
        return phd ? PHD : null;
    }

    /**
     * 지원자의 유형 → 그 지원자가 쓰는 에이전트 유형(2026-12-29 고객 요청).
     * 기업경력 · 기업경력+박사 · 기업경력+석사 → CAREER(기업체), 신입박사 · 유형 없음(null · 빈 글) → PHD(신입박사(석사)). 그 밖의 값은 그대로 준다.
     */
    public static String agentType(String typeCode) {
        if (typeCode == null || typeCode.isEmpty()) {
            return PHD;
        }
        return CAREER_PHD.equals(typeCode) || CAREER_MASTER.equals(typeCode) ? CAREER : typeCode;
    }

    /** 새 Agent 의 경력 유형 코드 → 우리 코드(API 명세 18.5). 그 밖의 값은 그대로 준다. */
    public static String fromAgent(String detailType) {
        if ("CORP_CAREER".equals(detailType)) {
            return CAREER;
        }
        if ("CORP_CAREER_PHD".equals(detailType)) {
            return CAREER_PHD;
        }
        if ("CORP_CAREER_MASTER".equals(detailType)) {
            return CAREER_MASTER;
        }
        return "NEW_PHD".equals(detailType) ? PHD : detailType;
    }

    /** 우리 유형 코드 → 새 Agent 의 경력 유형 코드({@link #fromAgent} 의 거꾸로). 그 밖의 값은 그대로 준다. */
    public static String toAgent(String typeCode) {
        if (CAREER.equals(typeCode)) {
            return "CORP_CAREER";
        }
        if (CAREER_PHD.equals(typeCode)) {
            return "CORP_CAREER_PHD";
        }
        if (CAREER_MASTER.equals(typeCode)) {
            return "CORP_CAREER_MASTER";
        }
        return PHD.equals(typeCode) ? "NEW_PHD" : typeCode;
    }
}
