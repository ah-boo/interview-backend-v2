package com.interview.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.support.ApiTestSupport;

/** 리포트의 항목 이름에 평가 항목의 코드가 오면 화면 · 메일에는 한글 이름으로 나가는지 본다. */
class CriterionNamesTest extends ApiTestSupport {

    @Autowired
    private CriterionNames criterionNames;

    @Test
    void codeBecomesNameAndOtherTextStays() {
        Map<String, String> byCode = criterionNames.byCode();
        assertThat(byCode).as("처음 값으로 넣은 평가 항목").containsKey("JOB_KNOWLEDGE");
        assertThat(CriterionNames.display(byCode, "JOB_KNOWLEDGE")).isEqualTo(byCode.get("JOB_KNOWLEDGE")).isNotEqualTo("JOB_KNOWLEDGE");
        assertThat(CriterionNames.display(byCode, " JOB_KNOWLEDGE ")).isEqualTo(byCode.get("JOB_KNOWLEDGE"));
        assertThat(CriterionNames.display(byCode, "문제를 푸는 방식")).as("모델이 직접 지은 이름은 그대로").isEqualTo("문제를 푸는 방식");
        assertThat(CriterionNames.display(byCode, null)).isEmpty();
    }
}
