package com.interview.newgrad.generation.entity;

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

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자 한 명 × 면접 종류(에이전트) 하나의 질문을 한 번 만든 것. 새 DB 구상의 표 `ITV_NEW_QST_MST`
 * (`docs/db-v2/20261204/new-grad-generation-db.md` 3.2절. 2026-12-05). 기본 묶음(관리자 · 저녁 자동 생성)과 페르소나 묶음(2026-12-15)은
 * `DFLT_QST_SET_ID` 로 가른다: NULL 이면 기본 묶음, 값이 있으면 그 기본 묶음의 말투를 바꾼 페르소나 묶음(만든 쪽 칸 `creator_kind` 는 2026-12-15 에 없앴다).
 * 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. 지금 쓰는 줄(`CUR_YN` = Y)은 다 만든 줄(OK · SHORT · FALLBACK)만 될 수 있고
 * (시즌, 에이전트, 접수번호, 페르소나 묶음이면 페르소나)마다 하나다(코드가 지킨다). 질문 줄은 결과가 나올 때 한꺼번에 넣는다.
 */
@Entity
@Table(name = "ITV_NEW_QST_MST", indexes = {
        @Index(name = "IX_ITV_NEW_QST_MST_01", columnList = "RECRT_ID, AGENT_ID, APLCNT_NO"),
        @Index(name = "IX_ITV_NEW_QST_MST_02", columnList = "AGENT_ID"),
        @Index(name = "IX_ITV_NEW_QST_MST_03", columnList = "GEN_RSLT, NEXT_ATMPT_DT"),
        @Index(name = "IX_ITV_NEW_QST_MST_04", columnList = "PRE_RPT_ID"),
        @Index(name = "IX_ITV_NEW_QST_MST_05", columnList = "TYPE_RPT_ID"),
        @Index(name = "IX_ITV_NEW_QST_MST_06", columnList = "BASE_QST_SET_ID"),
        @Index(name = "IX_ITV_NEW_QST_MST_07", columnList = "PERSONA_ID"),
        @Index(name = "IX_ITV_NEW_QST_MST_08", columnList = "DFLT_QST_SET_ID") })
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

    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_SELECTED = "SELECTED";

    /** 만든 까닭(사전 리포트도 같은 값을 쓴다). */
    public static final String CAUSE_FIRST = "FIRST";
    public static final String CAUSE_INFO_CHANGED = "APPLICANT_INFO_CHANGED";
    public static final String CAUSE_MANUAL = "MANUAL";

    @Id
    @GeneratedValue(generator = "newGradQuestionSetId")
    @GenericGenerator(name = "newGradQuestionSetId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_QST_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGQ") })
    @Column(name = "QST_SET_ID", length = 20)
    private String id;

    @Column(name = "RECRT_ID", nullable = false, length = 20)
    private String recruitmentId;

    /** 어느 에이전트(유형 × 면접 종류)로 만든 질문인가 → ITV_AGENT_MST.AGENT_ID */
    @Column(name = "AGENT_ID", nullable = false, length = 20)
    private String agentId;

    @Column(name = "APLCNT_NO", nullable = false, length = 20)
    private String applicantNumber;

    /** 만들 때 쓴 페르소나. NULL = 페르소나 없이. */
    @Column(name = "PERSONA_ID", length = 20)
    private String personaId;

    /** 만들 때 쓴 사전 리포트(공통 부분). 리포트가 실패했으면 NULL. */
    @Column(name = "PRE_RPT_ID", length = 20)
    private String preInterviewReportId;

    /** 만들 때 쓴 면접 종류별 리포트 → ITV_NEW_TYPE_RPT(2026-12-14). 없었거나 실패했으면 NULL(확인할 점 없이 만든 묶음). */
    @Column(name = "TYPE_RPT_ID", length = 20)
    private String kindReportId;

    /** 만든 범위 ALL(전체) · SELECTED(고른 질문만). */
    @Column(name = "REGEN_SCOPE", nullable = false, length = 20)
    private String regenerationScope = SCOPE_ALL;

    /** 페르소나 묶음이 말투를 바꾼 기본 묶음(2026-12-15). 페르소나 묶음만 채운다. */
    @Column(name = "DFLT_QST_SET_ID", length = 20)
    private String defaultQuestionSetId;

    @Column(name = "BASE_QST_SET_ID", length = 20)
    private String baseQuestionSetId;

    /** 목표 질문 수(1 ~ 999). 만들기 시작할 때의 "사용 중인 질문 유형 수 × 에이전트의 질문 수"(2026-12-28. 앞에는 질문 수 그대로 1 ~ 10). */
    @Column(name = "TRGT_QST_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer targetQuestionCount;

    /** 상태 · 결과 RUNNING · RETRY · OK · SHORT · FALLBACK · FAILED. */
    @Column(name = "GEN_RSLT", nullable = false, length = 20)
    private String generationResult = RUNNING;

    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(1);

    @Column(name = "LAST_ATMPT_DT", nullable = false)
    private LocalDateTime lastAttemptedAt;

    @Column(name = "NEXT_ATMPT_DT")
    private LocalDateTime nextAttemptAt;

    /** 실패 까닭(마지막 오류). 개수 부족 · 대체 질문의 까닭도 적는다. */
    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    @Column(name = "AI_MODEL_NM", length = 100)
    private String aiModelName;

    /** 만들 때 쓴 지시문 판(서버가 정한 글자. 2026-12-24 부터 기본 · 페르소나 묶음 모두 new-agent-questions-v1). 시작하기 전에 실패했으면 NULL. */
    @Column(name = "PROMPT_VER", length = 30)
    private String promptVersion;

    @Column(name = "CRT_CAUSE", nullable = false, length = 30)
    private String creationCause;

    @Convert(converter = YnConverter.class)
    @Column(name = "CUR_YN", nullable = false, length = 1)
    private Boolean current = Boolean.FALSE;

    @Convert(converter = YnConverter.class)
    @Column(name = "REGEN_NEED_YN", nullable = false, length = 1)
    private Boolean needsRegeneration = Boolean.FALSE;


    @Column(name = "GEN_DT")
    private LocalDateTime generatedAt;

    public boolean isCurrent() {
        return Boolean.TRUE.equals(current);
    }

    public boolean isNeedsRegeneration() {
        return Boolean.TRUE.equals(needsRegeneration);
    }

    public boolean isDefaultSet() {
        return defaultQuestionSetId == null;
    }

    public boolean isPersonaSet() {
        return defaultQuestionSetId != null;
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
