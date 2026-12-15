package com.interview.newgrad;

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
import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;
import com.interview.common.json.JsonNodeConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자 한 명 × 면접 종류(에이전트) 하나의 "면접 종류별 리포트"를 한 번 만든 것. 표 `new_grad_interview_kind_report`
 * (2026-12-14 사용자 결정: 면접별 요약과 면접 중 핵심 검증사항을 한 묶음에 둔다).
 * 사전 리포트의 공통 부분({@link NewGradPreInterviewReport}) 다음에 만든다: 그 면접 종류의 질문 유형마다 요약 한 칸과 확인할 점 하나를
 * 이 줄의 JSON 칸 둘(summary_items · check_points)에 넣는다(2026-12-15 사용자 결정. 그전에는 new_grad_check_point 표의 줄. 읽고 쓰기는 {@link NewGradCheckPoint}).
 * 요약 → 확인할 점이 둘 다 끝나야 만들어진 것이다. 질문 묶음은 이 줄의 확인할 점에서 질문을 만든다.
 * 다시 만들면 새 줄, 다시 시도하면 같은 줄을 고친다. 지금 쓰는 줄(`is_current` = Y)은 다 만든 줄(SUCCEEDED)만 될 수 있고
 * (시즌, 접수번호, 에이전트)마다 하나다(코드가 지킨다). 상태 값은 사전 리포트와 같다.
 */
@Entity
@Table(name = "new_grad_interview_kind_report", indexes = {
        @Index(name = "new_grad_interview_kind_report_recruitment_id_applicant_number_index", columnList = "recruitment_id, applicant_number"),
        @Index(name = "new_grad_interview_kind_report_agent_id_index", columnList = "agent_id"),
        @Index(name = "new_grad_interview_kind_report_pre_interview_report_id_index", columnList = "pre_interview_report_id"),
        @Index(name = "new_grad_interview_kind_report_generation_status_next_attempt_at_index", columnList = "generation_status, next_attempt_at") })
@Getter
@Setter
@NoArgsConstructor
public class NewGradKindReport extends AuditedRow {

    @Id
    @GeneratedValue(generator = "newGradKindReportId")
    @GenericGenerator(name = "newGradKindReportId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "new_grad_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGK") })
    @Column(name = "kind_report_id", length = 20)
    private String id;

    @Column(name = "recruitment_id", nullable = false, length = 20)
    private String recruitmentId;

    @Column(name = "applicant_number", nullable = false, length = 20)
    private String applicantNumber;

    /** 면접 종류 → agent.agent_id. */
    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;

    /** 만들 때 쓴 사전 리포트(공통 부분). 없었거나 실패했으면 NULL. */
    @Column(name = "pre_interview_report_id", length = 20)
    private String preInterviewReportId;

    /** 상태 RUNNING(만드는 중) · RETRY(다시 시도 기다림) · SUCCEEDED · FAILED. */
    @Column(name = "generation_status", nullable = false, length = 20)
    private String generationStatus = NewGradPreInterviewReport.RUNNING;

    @Column(name = "attempt_count", nullable = false, columnDefinition = "number(2)")
    private Integer attemptCount = Integer.valueOf(1);

    @Column(name = "last_attempted_at", nullable = false)
    private LocalDateTime lastAttemptedAt;

    /** 다음에 다시 시도할 때. RETRY 일 때만 있다. */
    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "ai_model_name", length = 100)
    private String aiModelName;

    /**
     * 경험기반 행동 · 역량 요약(질문 유형마다 한 칸, 질문을 고를 차례대로): [{ questionTypeId, questionTypeName, summary, sources[] }].
     * 다 만들기 전 · 실패는 NULL(2026-12-15).
     */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "summary_items")
    private JsonNode summaryItems;

    /** 면접 중 핵심 검증사항(만든 것만, 요약과 같은 차례): [{ questionTypeId, questionTypeName, title, content }]. 다 만들기 전 · 실패는 NULL(2026-12-15). */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "check_points")
    private JsonNode checkPoints;

    /** 그 면접 종류에서 볼 학력 · 경력 요약 { headline, text }(API 명세 10.2 의 kindSummary.career). AI 가 쓰지 않았거나 다 만들기 전 · 실패는 NULL(2026-12-15). */
    @Lob
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "career_summary")
    private JsonNode careerSummary;

    /** 만들 때 쓴 지시문 판(서버가 정한 글자, 예 kind-report-v1). 시작하기 전에 실패했으면 NULL. */
    @Column(name = "prompt_version", length = 30)
    private String promptVersion;

    /** 만든 까닭 FIRST · APPLICANT_INFO_CHANGED · MANUAL. */
    @Column(name = "creation_cause", nullable = false, length = 30)
    private String creationCause;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_current", nullable = false, length = 1)
    private Boolean current = Boolean.FALSE;

    @Convert(converter = YnConverter.class)
    @Column(name = "needs_regeneration", nullable = false, length = 1)
    private Boolean needsRegeneration = Boolean.FALSE;


    @Column(name = "generated_at")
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
