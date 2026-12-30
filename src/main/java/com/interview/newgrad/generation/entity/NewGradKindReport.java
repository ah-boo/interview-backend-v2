package com.interview.newgrad.generation.entity;

import java.time.LocalDateTime;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;
import com.interview.common.json.JsonNodeConverter;
import com.interview.newgrad.generation.dto.NewGradCheckPoint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자 한 명 × 면접 종류(에이전트) 하나의 "면접 종류별 리포트"를 한 번 만든 것. 표 `ITV_NEW_TYPE_RPT`
 * (2026-12-14 사용자 결정: 면접별 요약과 면접 중 핵심 검증사항을 한 묶음에 둔다).
 * 사전 리포트의 공통 부분({@link NewGradPreInterviewReport}) 다음에 만든다: 핵심 이력과 검증해야 할 내용을
 * 이 줄의 JSON 칸 둘(CARR_SUMM · CHK_PNT. 2026-12-24 앞의 줄은 SUMM_ITM · CHK_PNT)에 넣는다(2026-12-15 사용자 결정. 그전에는 new_grad_check_point 표의 줄. 읽고 쓰기는 {@link NewGradCheckPoint}).
 * 질문은 이 줄에서 만들지 않는다(2026-12-24. Agent 가 지원자 정보를 읽어 따로 만든다).
 * 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. 지금 쓰는 줄(`CUR_YN` = Y)은 다 만든 줄(SUCCEEDED)만 될 수 있고
 * (시즌, 접수번호, 에이전트)마다 하나다(코드가 지킨다). 상태 값은 사전 리포트와 같다.
 */
@Entity
@Table(name = "ITV_NEW_TYPE_RPT", indexes = {
        @Index(name = "IX_ITV_NEW_TYPE_RPT_01", columnList = "RECRT_ID, APLCNT_NO"),
        @Index(name = "IX_ITV_NEW_TYPE_RPT_02", columnList = "AGENT_ID"),
        @Index(name = "IX_ITV_NEW_TYPE_RPT_03", columnList = "PRE_RPT_ID"),
        @Index(name = "IX_ITV_NEW_TYPE_RPT_04", columnList = "GEN_STAT, NEXT_ATMPT_DT") })
@Getter
@Setter
@NoArgsConstructor
public class NewGradKindReport extends AuditedRow {

    @Id
    @GeneratedValue(generator = "newGradKindReportId")
    @GenericGenerator(name = "newGradKindReportId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_NEW_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGK") })
    @Column(name = "TYPE_RPT_ID", length = 20)
    private String id;

    @Column(name = "RECRT_ID", nullable = false, length = 20)
    private String recruitmentId;

    @Column(name = "APLCNT_NO", nullable = false, length = 20)
    private String applicantNumber;

    /** 면접 종류 → ITV_AGENT_MST.AGENT_ID. */
    @Column(name = "AGENT_ID", nullable = false, length = 20)
    private String agentId;

    /** 만들 때 쓴 사전 리포트(공통 부분). 없었거나 실패했으면 NULL. */
    @Column(name = "PRE_RPT_ID", length = 20)
    private String preInterviewReportId;

    /** 상태 RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED · FAILED. */
    @Column(name = "GEN_STAT", nullable = false, length = 20)
    private String generationStatus = NewGradPreInterviewReport.RUNNING;

    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(1);

    @Column(name = "LAST_ATMPT_DT", nullable = false)
    private LocalDateTime lastAttemptedAt;

    /** 다음에 다시 시도할 때. RETRY 일 때만 있다. */
    @Column(name = "NEXT_ATMPT_DT")
    private LocalDateTime nextAttemptAt;

    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    @Column(name = "AI_MODEL_NM", length = 100)
    private String aiModelName;

    /**
     * 경험기반 행동 · 역량 요약(질문 유형마다 한 칸, 질문을 고를 차례대로): [{ questionTypeId, questionTypeName, summary, sources[] }].
     * 다 만들기 전 · 실패는 NULL(2026-12-15). 2026-12-24: 새 Agent 가 만든 줄은 늘 NULL 이다(요약 칸이 없다).
     */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "SUMM_ITM")
    private JsonNode summaryItems;

    /**
     * 검증해야 할 내용(우선순위가 높은 것부터): [{ questionTypeId, questionTypeName, issue, reason, priority, evidence[{ source, quote }] }](2026-12-24).
     * 그전에 만든 줄은 [{ questionTypeId, questionTypeName, title, content }] 다. 다 만들기 전 · 실패는 NULL.
     */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "CHK_PNT")
    private JsonNode checkPoints;

    /**
     * 핵심 이력: [{ title, summary, evidence[{ source, quote }] }](2026-12-24. API 명세 10.2 의 kindSummary.keyCareers).
     * 그전에 만든 줄은 학력 · 경력 요약 { headline, text } 다. 다 만들기 전 · 실패는 NULL.
     */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "CARR_SUMM")
    private JsonNode careerSummary;

    /** 만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v1). 시작하기 전에 실패했으면 NULL. */
    @Column(name = "PROMPT_VER", length = 30)
    private String promptVersion;

    /** 만든 까닭 FIRST · APPLICANT_INFO_CHANGED · MANUAL. */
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

    /** 만드는 중이거나 다시 시도를 기다리는가. */
    public boolean isInFlight() {
        return NewGradPreInterviewReport.RUNNING.equals(generationStatus) || NewGradPreInterviewReport.RETRY.equals(generationStatus);
    }
}
