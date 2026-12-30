package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpTypes;

/** 경력 지원자의 유형 판정(`docs/db-v2/20261204/experienced-db.md` 2절 3번). 학력의 졸업과 근무경력으로 서버가 정한다. */
class ExpTypesTest {

    private static ObjectNode edu(String level, String status, String integrated) {
        ObjectNode e = Json.object();
        e.put("edu_level", level);
        e.put("graduation_status", status);
        e.put("is_integrated_phd", integrated);
        return e;
    }

    private static List<ObjectNode> works(int n) {
        List<ObjectNode> list = new ArrayList<ObjectNode>();
        for (int i = 0; i < n; i++) {
            ObjectNode w = Json.object();
            w.put("company_name", "가상전자");
            list.add(w);
        }
        return list;
    }

    @Test
    void typeFollowsGraduatedDegreesAndWorkCareers() {
        List<ObjectNode> bachelor = Arrays.asList(edu("학사", "졸업", "N"));
        List<ObjectNode> master = Arrays.asList(edu("학사", "졸업", "N"), edu("석사", "졸업", "N"));
        List<ObjectNode> phd = Arrays.asList(edu("학사", "졸업", "N"), edu("석사", "졸업", "N"), edu("박사", "졸업", "N"));

        assertThat(ExpTypes.decide(phd, works(1))).isEqualTo("CAREER_PHD");
        assertThat(ExpTypes.decide(master, works(2))).isEqualTo("CAREER_MASTER");
        assertThat(ExpTypes.decide(bachelor, works(1))).isEqualTo("CAREER");
        assertThat(ExpTypes.decide(phd, works(0))).isEqualTo("PHD");
        // 근무경력도 박사 졸업도 없으면 유형이 없다
        assertThat(ExpTypes.decide(master, works(0))).isNull();
        assertThat(ExpTypes.decide(bachelor, null)).isNull();
        assertThat(ExpTypes.decide(null, null)).isNull();
        // 학력이 없어도 근무경력이 있으면 기업경력
        assertThat(ExpTypes.decide(null, works(1))).isEqualTo("CAREER");
    }

    /** 에이전트는 둘이다(2026-12-29 고객 요청): 신입박사 · 유형 없음 → 신입박사(석사), 기업 경력이 든 셋 → 기업체. */
    @Test
    void fourTypesAndNoTypeUseTheTwoAgentTypes() {
        assertThat(ExpTypes.agentType("PHD")).isEqualTo("PHD");
        assertThat(ExpTypes.agentType(null)).isEqualTo("PHD");
        assertThat(ExpTypes.agentType("")).isEqualTo("PHD");
        assertThat(ExpTypes.agentType("CAREER")).isEqualTo("CAREER");
        assertThat(ExpTypes.agentType("CAREER_PHD")).isEqualTo("CAREER");
        assertThat(ExpTypes.agentType("CAREER_MASTER")).isEqualTo("CAREER");
        // Agent 로 보내는 유형 코드도 둘뿐이다
        assertThat(ExpTypes.toAgent(ExpTypes.agentType("CAREER_MASTER"))).isEqualTo("CORP_CAREER");
        assertThat(ExpTypes.toAgent(ExpTypes.agentType(null))).isEqualTo("NEW_PHD");
    }

    @Test
    void onlyGraduatedDegreesCountAndIntegratedCourseIsPhd() {
        // 박사 수료 + 석사 졸업이면 석사다
        List<ObjectNode> phdCompleted = Arrays.asList(edu("석사", "졸업", "N"), edu("박사", "수료", "N"));
        assertThat(ExpTypes.decide(phdCompleted, works(1))).isEqualTo("CAREER_MASTER");
        assertThat(ExpTypes.decide(phdCompleted, works(0))).isNull();
        // 재학 · 중퇴도 인정하지 않는다
        assertThat(ExpTypes.decide(Arrays.asList(edu("박사", "재학", "N")), works(1))).isEqualTo("CAREER");
        assertThat(ExpTypes.decide(Arrays.asList(edu("석사", "중퇴", "N")), works(1))).isEqualTo("CAREER");
        // 석박사통합은 박사로 본다(구분이 석박사통합이거나 석박사통합이 Y). 졸업 조건은 같다
        assertThat(ExpTypes.decide(Arrays.asList(edu("석박사통합", "졸업", "")), works(0))).isEqualTo("PHD");
        assertThat(ExpTypes.decide(Arrays.asList(edu("석박사 통합", "졸업", "")), works(1))).isEqualTo("CAREER_PHD");
        assertThat(ExpTypes.decide(Arrays.asList(edu("석사", "졸업", "Y")), works(0))).isEqualTo("PHD");
        assertThat(ExpTypes.decide(Arrays.asList(edu("석박사통합", "수료", "Y")), works(0))).isNull();
    }
}
