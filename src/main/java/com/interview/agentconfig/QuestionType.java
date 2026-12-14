package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 질문 유형. 에이전트마다 여러 개(질문 준비 1 : N). 우선순위가 작을수록 먼저 질문을 만든다.
 * 새 DB 구상의 표 `question_type`(`agent-db.md` 3.3). ID 는 QTP + 날짜 + 번호.
 * 대상 조건은 글 한 덩이다: 대상(RULE · ALL), 「지원자 정보.항목」을 넣은 조건 글, 판단이 애매할 때(SKIP · ASK).
 * 지우면 지움 표시만 한다(이미 만든 질문이 이 ID 를 계속 가리킨다). 같은 에이전트의 지우지 않은 것끼리 이름이 겹치지 않는다(서버 검사).
 */
@Entity
@Table(name = "question_type", indexes = @Index(name = "question_type_agent_id_sort_order_index", columnList = "agent_id, sort_order"))
@Getter
@Setter
@NoArgsConstructor
public class QuestionType extends AuditedRow {

    public static final String TARGET_RULE = "RULE";
    public static final String TARGET_ALL = "ALL";
    public static final String UNSURE_SKIP = "SKIP";
    public static final String UNSURE_ASK = "ASK";

    @Id
    @GeneratedValue(generator = "questionTypeId")
    @GenericGenerator(name = "questionTypeId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "QTP") })
    @Column(name = "question_type_id", length = 20)
    private String id;

    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;

    /** 보이는 순서(1부터). 서버가 빈틈없이 다시 매긴다(2026-12-14. 전에는 priority_order 가 순서와 우선순위를 함께 했다). */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** 순위(1부터). 같은 수면 같은 순위 묶음이고 묶음 안의 차례는 뜻이 없다. sort_order 순으로 줄지 않고 하나씩만 는다(2026-12-14). */
    @Column(name = "priority_rank", nullable = false)
    private int rank;

    /** 묶음 이름(예 경험 심층형). 같은 순위의 줄은 같은 값(2026-12-14). */
    @Column(name = "group_name", length = 50)
    private String groupName;

    @Column(name = "question_type_name", nullable = false, length = 100)
    private String name;

    /** 설명(어떤 지원자에게 맞는 질문인가). */
    @Column(name = "description", nullable = false, length = 500)
    private String description;

    /** 확인하려는 것(예 개인 역할, 협업). 신입은 이 글로 지원자마다 확인할 점을 쓴다(2026-12-14). */
    @Column(name = "purpose", length = 200)
    private String purpose;

    /** 질문 생성 기준. */
    @Lob
    @Column(name = "generation_criteria", nullable = false)
    private String criteria;

    /** 질문 대상: RULE(조건에 해당하는 지원자) · ALL(모든 지원자). */
    @Column(name = "target_kind", nullable = false, length = 10)
    private String target;

    /** 대상 조건 글. ALL 이면 비어 있다. */
    @Column(name = "target_rule", length = 1000)
    private String rule;

    /** 판단이 애매하면: SKIP(질문을 만들지 않음) · ASK(질문을 만듦). */
    @Column(name = "unsure_action", nullable = false, length = 10)
    private String unsure;

    /** 마지막으로 실제 지원자로 테스트한 대상 조건 글. 지금 글과 다르면 화면이 "테스트 안 함"으로 보인다. */
    @Column(name = "tested_target_rule", length = 1000)
    private String testedRule;

    /** 질문 예시(한 줄에 하나). */
    @Column(name = "question_examples", length = 1000)
    private String examples;

    /** 대체 질문(AI 가 질문을 만들지 못했을 때 넣는다). */
    @Column(name = "fallback_question", length = 500)
    private String fallback;

    /** 이 질문 유형의 금지 질문. */
    @Column(name = "banned_question", length = 1000)
    private String ban;

    /** 모자랄 때만: 다른 질문 유형으로 최대 질문 수를 채우지 못할 때만 쓴다(2026-12-14). */
    @Convert(converter = YnConverter.class)
    @Column(name = "is_fill_only", nullable = false, length = 1)
    private Boolean fillOnly = Boolean.FALSE;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_enabled", nullable = false, length = 1)
    private Boolean enabled = Boolean.TRUE;

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isFillOnly() {
        return Boolean.TRUE.equals(fillOnly);
    }
}
