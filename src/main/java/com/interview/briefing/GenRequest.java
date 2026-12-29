package com.interview.briefing;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 사전 리포트 · 질문 만들기의 요청 한 줄. 표 `ITV_GEN_REQ`(2026-12-29 사용자 결정: 요청이 어느 길로 오든 표 하나에 적고 한 곳에서 차례를 정한다).
 * 신입 · 경력이 같이 쓴다. 앞에는 서버 메모리의 줄 하나에 온 순서대로 섰다(경력이 먼저 쌓이면 신입이 끝까지 기다렸다).
 *
 * 줄의 종류({@link #requestType}): 지원자 줄(APPLICANT)은 "이 지원자의 것을 이때부터 만든다"는 한 줄이다. 차례가 오면 그때 만들 것을 다시 보고
 * 조각 줄로 펼친다(만들 것이 없어졌으면 건너뛴다). 조각 줄(REPORT · KIND · SET · SELECTED)은 결과 표의 줄 하나({@link #targetId})를 만드는 일이다.
 * 차례는 {@link GenRequestDispatcher} 가 정하고, 끝난 줄은 지우지 않고 기록으로 남긴다.
 * 1단계(2026-12-29): 결과 표의 상태 칸도 앞과 같이 적는다. 이 줄의 상태는 그것을 옮겨 적은 것이다(다시 시도할 때를 고르는 기준은 아직 결과 표다).
 */
@Entity
@Table(name = "ITV_GEN_REQ", indexes = {
        @Index(name = "IX_ITV_GEN_REQ_01", columnList = "REQ_STAT, STRT_DT"),
        @Index(name = "IX_ITV_GEN_REQ_02", columnList = "TRGT_ID"),
        @Index(name = "IX_ITV_GEN_REQ_03", columnList = "TRACK, APLCNT_NO") })
@Getter
@Setter
@NoArgsConstructor
public class GenRequest extends AuditedRow {

    public static final String NEW_GRAD = "NEW_GRAD";
    public static final String EXPERIENCED = "EXPERIENCED";

    /** 줄의 종류: 지원자 한 명 · 사전 리포트(공통 부분) · 면접 종류별 리포트 · 질문 묶음 · 고른 질문만 다시 만들기. */
    public static final String APPLICANT = "APPLICANT";
    public static final String REPORT = "REPORT";
    public static final String KIND = "KIND";
    public static final String SET = "SET";
    public static final String SELECTED = "SELECTED";

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String RETRY = "RETRY";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    /** 급한 정도: 사람이 한 명을 누른 것 → 여러 명을 한꺼번에 누르거나 예약한 것 → 서버가 스스로 만드는 것. 작을수록 먼저다. */
    public static final int PRIO_ONE = 1;
    public static final int PRIO_BULK = 2;
    public static final int PRIO_AUTO = 3;

    /**
     * 들어온 길. 조각 줄: 사람이 한 명을 눌렀다 · 여러 명을 한꺼번에 눌렀다 · 서버가 스스로 만든다 · 기술면접이 끝나 HR면접 것을 만든다.
     * 지원자 줄: 저녁 자동 생성(신입) · "모두 다시 만들기"(지금 · 예약) · "사전 리포트가 없는 지원자 모두 만들기" · 경력 가져오기 뒤 · 경력 첨부파일이 끝난 뒤.
     */
    public static final String CAUSE_MANUAL = "MANUAL";
    public static final String CAUSE_BULK = "BULK";
    public static final String CAUSE_AUTO = "AUTO";
    public static final String CAUSE_PREVIOUS_INTERVIEW = "PREVIOUS_INTERVIEW";
    public static final String CAUSE_NIGHT = "NIGHT";
    public static final String CAUSE_RESERVED = "RESERVED";
    public static final String CAUSE_FILL = "FILL";
    public static final String CAUSE_IMPORT = "IMPORT";
    public static final String CAUSE_ATTACHMENT = "ATTACHMENT";

    @Id
    @GeneratedValue(generator = "genRequestId")
    @GenericGenerator(name = "genRequestId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_CMN_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "GRQ") })
    @Column(name = "GEN_REQ_ID", length = 20)
    private String id;

    /** 구분 NEW_GRAD(신입) · EXPERIENCED(경력). */
    @Column(name = "TRACK", nullable = false, length = 20)
    private String track;

    /** 채용 시즌(신입만) → ITV_NEW_RECRT_MST.RECRT_ID. */
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 지원자(신입 접수번호, 경력 지원자 번호). 넣을 때 결과 줄을 읽지 못했으면 NULL. */
    @Column(name = "APLCNT_NO", nullable = false, length = 20)
    private String applicantNumber;

    @Column(name = "REQ_TYPE", nullable = false, length = 20)
    private String requestType;

    /** 지원자 줄에서, 이 면접 종류만 만들 때 그 면접 종류 코드. 모든 면접 종류면 NULL. */
    @Column(name = "INTV_TYPE_CD", length = 30)
    private String interviewKindCode;

    /** 조각 줄이 만드는 결과 표의 줄(사전 리포트 · 면접 종류별 리포트 · 질문 묶음의 ID). */
    @Column(name = "TRGT_ID", length = 20)
    private String targetId;

    @Column(name = "PRIO", nullable = false, columnDefinition = "number(2)")
    private Integer priority = Integer.valueOf(PRIO_ONE);

    @Column(name = "REQ_CAUSE", nullable = false, length = 30)
    private String cause = CAUSE_MANUAL;

    /** 이 줄을 낳은 줄: 지원자 줄을 펼쳐 생긴 조각 줄, 조각 줄을 돌리다 생긴 조각 줄은 맨 처음 줄의 ID 를 물려받는다. 스스로 맨 처음이면 NULL. */
    @Column(name = "REQ_GRP_ID", length = 20)
    private String groupId;

    /** 이때부터 만들 수 있다. 다시 시도를 기다릴 때는 다음에 시도할 때. */
    @Column(name = "STRT_DT", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "REQ_STAT", nullable = false, length = 20)
    private String status = PENDING;

    @Column(name = "ATMPT_CNT", nullable = false, columnDefinition = "number(3)")
    private Integer attemptCount = Integer.valueOf(0);

    /** 마지막으로 꺼내 간 때. 돌리는 동안은 맡은 서버가 새로 적는다(오래 그대로면 서버가 멈춘 것이다). */
    @Column(name = "LAST_ATMPT_DT")
    private LocalDateTime lastAttemptedAt;

    @Column(name = "FAIL_RSN", length = 1000)
    private String failureReason;

    @Column(name = "END_DT")
    private LocalDateTime endedAt;

    /** 아직 끝나지 않은 줄인가(기다림 · 돌리는 중 · 다시 시도 기다림). */
    public boolean isLive() {
        return PENDING.equals(status) || RUNNING.equals(status) || RETRY.equals(status);
    }
}
