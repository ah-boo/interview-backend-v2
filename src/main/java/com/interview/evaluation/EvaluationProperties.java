package com.interview.evaluation;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** app.evaluation.* 설정. */
@ConfigurationProperties(prefix = "app.evaluation")
@Getter
@Setter
public class EvaluationProperties {

    /** AI 참고 평가(GET /interviews/{id}/ai-evaluation)를 볼 수 있는 사람. 기본은 ADMIN(면접관은 403). */
    private Audience aiVisibleTo = Audience.ADMIN;
    /** 평가 항목의 처음 값이 든 파일. 평가 항목 표가 비어 있을 때 한 번 읽어 넣는다(EvalCriterionInitializer). */
    private String criteriaLocation = "classpath:eval-criteria.yml";

    public enum Audience {
        /** 관리자만. */
        ADMIN,
        /** 관리자와 그 면접에 배정된 면접관. */
        ALL
    }
}
