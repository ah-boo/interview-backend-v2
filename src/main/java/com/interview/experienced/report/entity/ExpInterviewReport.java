package com.interview.experienced.report.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.json.JsonNodeConverter;
import com.interview.experienced.report.service.ExpReportWork;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 경력 면접 한 건의 AI 리포트. 새 DB 구상의 표 `ITV_EXP_INTV_RPT`(`docs/db-v2/20261204/experienced-db.md` 3.24절. 2026-12-05).
 * 면접 방이 끝나면 넣는다(만들지 않는 면접은 SKIPPED 와 까닭). 면접마다 한 줄이고 다시 만들어져도 같은 줄을 고친다.
 * 리포트는 {@link ExpReportWork} 가 이 줄의 상태를 보며 만든다(다시 시도 포함).
 * 관리자 > 경력 > 면접 평가와 면접위원 화면이 이 표를 읽는다.
 */
@Entity
@Table(name = "ITV_EXP_INTV_RPT", indexes = @Index(name = "IX_ITV_EXP_INTV_RPT_01", columnList = "RPT_STAT, NEXT_ATMPT_DT"))
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewReport extends AuditedRow implements Persistable<String> {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String RETRY = "RETRY";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    /** 어느 면접의 리포트인가 → ITV_EXP_INTV_SCHD.INTV_ID */
    @Id
    @Column(name = "INTV_ID", length = 20)
    private String interviewId;

    @Column(name = "RPT_STAT", nullable = false, length = 20)
    private String reportStatus;

    /** 리포트 전체(JSON 하나). 만들기 전이면 NULL */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "CONT")
    private JsonNode content;

    @Column(name = "AI_MODEL_NM", length = 100)
    private String aiModelName;

    /** 만들 때 쓴 지시문 판(서버 글자 {@link ExpReportWork#PROMPT_REPORT}. 12/14 설계 공통 규칙 B4, 2026-12-15) */
    @Column(name = "PROMPT_VER", length = 30)
    private String promptVersion;

    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(0);

    /** 마지막으로 시도를 시작한 때. 시작하기 전(PENDING)이면 비어 있다. 하는 중인 채로 오래 멈춘 작업을 찾는 데 쓴다(experienced-db.md 2절 11번) */
    @Column(name = "LAST_ATMPT_DT")
    private LocalDateTime lastAttemptedAt;

    /** 다음에 다시 시도할 때. RETRY 일 때만 */
    @Column(name = "NEXT_ATMPT_DT")
    private LocalDateTime nextAttemptAt;

    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    /** 만들지 않은 까닭 NO_AGENT · AGENT_OFF · LIVE_OFF. SKIPPED 일 때만 */
    @Column(name = "SKIP_RSN", length = 30)
    private String skipReason;

    @Column(name = "GEN_DT")
    private LocalDateTime generatedAt;

    @Transient
    private boolean fresh;

    @Override
    public String getId() {
        return interviewId;
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
