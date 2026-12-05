package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 불러오기 기록. 새 DB 구상의 표 `experienced_applicant_import`(`docs/db-v2/20261204/experienced-db.md` 3.9절. 2026-12-05).
 * 불러오기 한 번에 한 줄. 화면의 "마지막으로 불러온 때"도 여기서 읽는다.
 * - 수는 끝날 때 채운다. 실패하면 그때까지 바꾼 것을 모두 되돌리고 수는 비워 둔다.
 * - 등록아이디가 버튼을 누른 관리자의 사번이면 버튼, SYSTEM 이면 작업이 불러온 것이다.
 * - 불러오는 중(RUNNING)인 줄은 하나뿐이다. 설계는 함수 유니크 인덱스로 막는데 JPA 와 H2 로는 적을 수 없어 서버 검사만 있다({@link ExpImports}).
 */
@Entity
@Table(name = "experienced_applicant_import", indexes = @Index(name = "exp_applicant_import_created_at_index", columnList = "created_at"))
@Getter
@Setter
@NoArgsConstructor
public class ExpImport extends AuditedRow {

    public static final String RUNNING = "RUNNING";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue(generator = "expImportId")
    @GenericGenerator(name = "expImportId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EXI") })
    @Column(name = "import_id", length = 20)
    private String id;

    /** 결과 RUNNING(불러오는 중) · SUCCEEDED(성공) · FAILED(실패) */
    @Column(name = "import_status", nullable = false, length = 20)
    private String status = RUNNING;

    /** 실패한 까닭 */
    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    /** 받은 지원자 수 */
    @Column(name = "received_applicant_count", precision = 10)
    private Integer receivedApplicantCount;

    /** 새로 받은 지원자 수 */
    @Column(name = "new_applicant_count", precision = 10)
    private Integer newApplicantCount;

    /** 우리 쪽에 이미 있어 건너뛴 지원자 수 */
    @Column(name = "existing_applicant_count", precision = 10)
    private Integer existingApplicantCount;

    /** 유형을 정할 수 없는 지원자 수 */
    @Column(name = "untyped_applicant_count", precision = 10)
    private Integer untypedApplicantCount;

    /** 새로 받은 지원자의 첨부파일 수 */
    @Column(name = "new_attachment_count", precision = 10)
    private Integer newAttachmentCount;

    /** 받은 면접 일정 수 */
    @Column(name = "received_schedule_count", precision = 10)
    private Integer receivedScheduleCount;

    /** 면접 일정에서 알린 건수(맞춤 결과가 MATCHED 가 아닌 것). 면접 일정 표를 옮길 때 채운다 */
    @Column(name = "schedule_alert_count", precision = 10)
    private Integer scheduleAlertCount;

    /** 끝난 때. 불러오는 중이면 비어 있다 */
    @Column(name = "finished_at")
    private LocalDateTime finishedAt;
}
