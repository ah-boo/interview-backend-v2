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

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자 한 명의 사전 리포트를 한 번 만든 것. 새 DB 구상의 표 `ITV_NEW_PRE_RPT`
 * (`docs/db-v2/20261204/new-grad-generation-db.md` 3.1절. 2026-12-05). 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다.
 * 지금 쓰는 줄(`CUR_YN` = Y)은 다 만든 줄(SUCCEEDED)만 될 수 있고 (시즌, 접수번호)마다 하나다(코드가 지킨다).
 * 지원자와는 외래 키 없이 (시즌, 접수번호) 글자로 잇는다.
 */
@Entity
@Table(name = "ITV_NEW_PRE_RPT", indexes = {
        @Index(name = "IX_ITV_NEW_PRE_RPT_01", columnList = "RECRT_ID, APLCNT_NO"),
        @Index(name = "IX_ITV_NEW_PRE_RPT_02", columnList = "GEN_STAT, NEXT_ATMPT_DT") })
@Getter
@Setter
@NoArgsConstructor
public class NewGradPreInterviewReport extends AuditedRow {

    public static final String RUNNING = "RUNNING";
    public static final String RETRY = "RETRY";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue(generator = "newGradPreInterviewReportId")
    @GenericGenerator(name = "newGradPreInterviewReportId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_NEW_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGP") })
    @Column(name = "PRE_RPT_ID", length = 20)
    private String id;

    @Column(name = "RECRT_ID", nullable = false, length = 20)
    private String recruitmentId;

    @Column(name = "APLCNT_NO", nullable = false, length = 20)
    private String applicantNumber;

    /** 상태 RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED · FAILED. */
    @Column(name = "GEN_STAT", nullable = false, length = 20)
    private String generationStatus = RUNNING;

    /** 이 한 번 만들기에 시도한 횟수. 시작할 때 1. */
    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(1);

    @Column(name = "LAST_ATMPT_DT", nullable = false)
    private LocalDateTime lastAttemptedAt;

    /** 다음에 다시 시도할 때. RETRY 일 때만 있다. */
    @Column(name = "NEXT_ATMPT_DT")
    private LocalDateTime nextAttemptAt;

    /**
     * 사전 리포트 전체(JSON: headline, keyPoints, strengths, checkPoints, timeline, excluded). 다 만들기 전 · 실패는 NULL.
     * 2026-12-24 ~ 26 에 새 Agent 로 만든 줄은 늘 NULL 이다(면접 종류마다의 내용은 면접 종류별 줄 ITV_NEW_TYPE_RPT 에 있다).
     * 2026-12-27 부터 만든 줄은 학력 · 경력 요약(JSON: headline, career[{ label, text }]. API 명세 18.7)이다. 요약을 못 만들었으면 NULL.
     */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "CONT")
    private JsonNode content;

    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    @Column(name = "AI_MODEL_NM", length = 100)
    private String aiModelName;

    /** 만들 때 쓴 지시문 판(서버가 정한 글자, common-report-v1. 2026-12-15). 시작하기 전에 실패했으면 NULL. */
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
        return RUNNING.equals(generationStatus) || RETRY.equals(generationStatus);
    }
}
