package com.interview.newgrad;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자 한 명 × 면접 종류(에이전트) 하나의 질문을 한 번 만든 것. 새 DB 구상의 표 `new_grad_question_set`
 * (`docs/db-v2/20261204/new-grad-generation-db.md` 3.2절. 2026-12-05). 기본 묶음(관리자 · 저녁 자동 생성)과 면접위원 묶음을 `creator_kind` 로 나눈다.
 * 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. 지금 쓰는 줄(`is_current` = Y)은 다 만든 줄(OK · SHORT · FALLBACK)만 될 수 있고
 * (시즌, 에이전트, 접수번호, 만든 면접위원)마다 하나다(코드가 지킨다). 질문 줄은 결과가 나올 때 한꺼번에 넣는다.
 */
@Entity
@Table(name = "new_grad_question_set", indexes = {
        @Index(name = "new_grad_question_set_recruitment_id_agent_id_applicant_number_index", columnList = "recruitment_id, agent_id, applicant_number"),
        @Index(name = "new_grad_question_set_agent_id_index", columnList = "agent_id"),
        @Index(name = "new_grad_question_set_generation_result_next_attempt_at_index", columnList = "generation_result, next_attempt_at"),
        @Index(name = "new_grad_question_set_pre_interview_report_id_index", columnList = "pre_interview_report_id"),
        @Index(name = "new_grad_question_set_kind_report_id_index", columnList = "kind_report_id"),
        @Index(name = "new_grad_question_set_base_question_set_id_index", columnList = "base_question_set_id"),
        @Index(name = "new_grad_question_set_persona_id_index", columnList = "persona_id"),
        @Index(name = "new_grad_question_set_default_question_set_id_index", columnList = "default_question_set_id") })
@Getter
@Setter
@NoArgsConstructor
public class NewGradQuestionSet extends AuditedRow {

    public static final String RUNNING = "RUNNING";
    public static final String RETRY = "RETRY";
    public static final String OK = "OK";
    public static final String SHORT = "SHORT";
    public static final String FALLBACK = "FALLBACK";
    public static final String FAILED = "FAILED";

    public static final String CREATOR_DEFAULT = "DEFAULT";
    public static final String CREATOR_INTERVIEWER = "INTERVIEWER";
    /** 페르소나 묶음(2026-12-15): 기본 묶음의 말투만 그 페르소나로 바꾼 것. 결과는 OK · FAILED 뿐이다. */
    public static final String CREATOR_PERSONA = "PERSONA";
    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_SELECTED = "SELECTED";

    /** 만든 까닭(사전 리포트도 같은 값을 쓴다). */
    public static final String CAUSE_FIRST = "FIRST";
    public static final String CAUSE_INFO_CHANGED = "APPLICANT_INFO_CHANGED";
    public static final String CAUSE_MANUAL = "MANUAL";

    @Id
    @GeneratedValue(generator = "newGradQuestionSetId")
    @GenericGenerator(name = "newGradQuestionSetId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "question_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGQ") })
    @Column(name = "question_set_id", length = 20)
    private String id;

    @Column(name = "recruitment_id", nullable = false, length = 20)
    private String recruitmentId;

    /** 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → agent.agent_id */
    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;

    @Column(name = "applicant_number", nullable = false, length = 20)
    private String applicantNumber;

    /** 만든 쪽 DEFAULT(기본) · INTERVIEWER(면접위원). */
    @Column(name = "creator_kind", nullable = false, length = 20)
    private String creatorKind = CREATOR_DEFAULT;

    /** 면접위원 묶음을 만든 면접위원의 사번. 기본 묶음은 NULL. */
    @Column(name = "interviewer_employee_number", length = 30)
    private String interviewerEmployeeNumber;

    /** 만들 때 쓴 페르소나. NULL = 페르소나 없이. */
    @Column(name = "persona_id", length = 20)
    private String personaId;

    /** 만들 때 쓴 사전 리포트(공통 부분). 리포트가 실패했으면 NULL. */
    @Column(name = "pre_interview_report_id", length = 20)
    private String preInterviewReportId;

    /** 만들 때 쓴 면접 종류별 리포트 → new_grad_interview_kind_report(2026-12-14). 없었거나 실패했으면 NULL(확인할 점 없이 만든 묶음). */
    @Column(name = "kind_report_id", length = 20)
    private String kindReportId;

    /** 만든 범위 ALL(전체) · SELECTED(고른 질문만). */
    @Column(name = "regeneration_scope", nullable = false, length = 20)
    private String regenerationScope = SCOPE_ALL;

    /** 페르소나 묶음이 말투를 바꾼 기본 묶음(2026-12-15). 페르소나 묶음만 채운다. */
    @Column(name = "default_question_set_id", length = 20)
    private String defaultQuestionSetId;

    @Column(name = "base_question_set_id", length = 20)
    private String baseQuestionSetId;

    /** 목표 질문 수(1 ~ 10). 만들기 시작할 때 에이전트의 최대 질문 수를 옮겨 적는다. */
    @Column(name = "target_question_count", nullable = false, columnDefinition = "number(2)")
    private Integer targetQuestionCount;

    /** 상태 · 결과 RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED. */
    @Column(name = "generation_result", nullable = false, length = 20)
    private String generationResult = RUNNING;

    @Column(name = "attempt_count", nullable = false, columnDefinition = "number(2)")
    private Integer attemptCount = Integer.valueOf(1);

    @Column(name = "last_attempted_at", nullable = false)
    private LocalDateTime lastAttemptedAt;

    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;

    /** 실패 까닭(마지막 오류). 개수 부족 · 대체 질문의 까닭도 적는다. */
    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "ai_model_name", length = 100)
    private String aiModelName;

    @Column(name = "creation_cause", nullable = false, length = 30)
    private String creationCause;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_current", nullable = false, length = 1)
    private Boolean current = Boolean.FALSE;

    @Convert(converter = YnConverter.class)
    @Column(name = "needs_regeneration", nullable = false, length = 1)
    private Boolean needsRegeneration = Boolean.FALSE;

    @Column(name = "needs_regeneration_cause", length = 30)
    private String needsRegenerationCause;

    @Column(name = "generated_at")
    private LocalDateTime generatedAt;

    public boolean isCurrent() {
        return Boolean.TRUE.equals(current);
    }

    public boolean isNeedsRegeneration() {
        return Boolean.TRUE.equals(needsRegeneration);
    }

    public boolean isDefaultSet() {
        return CREATOR_DEFAULT.equals(creatorKind);
    }

    public boolean isPersonaSet() {
        return CREATOR_PERSONA.equals(creatorKind);
    }

    /** 만드는 중이거나 다시 시도를 기다리는가. */
    public boolean isInFlight() {
        return RUNNING.equals(generationResult) || RETRY.equals(generationResult);
    }

    /** 다 만든 줄인가(지금 쓰는 줄이 될 수 있다). */
    public boolean isDone() {
        return OK.equals(generationResult) || SHORT.equals(generationResult) || FALLBACK.equals(generationResult);
    }
}
