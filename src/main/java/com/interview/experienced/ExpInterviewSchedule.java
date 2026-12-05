package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 면접 일정. 새 DB 구상의 표 `experienced_interview_schedule`(`docs/db-v2/20261204/experienced-db.md` 3.11절. 2026-12-05).
 * 면접 한 번에 한 줄이고 키는 우리가 만드는 면접 키(`interview_id`, EIV + 날짜 + 순번)다(2026-12-05 결정. 면접 방 · 메모 · 평가 · 리포트 · 메일이 이 키로 잇는다).
 * 채용 면접 시스템의 면접ID(`schedule_number`)는 기록용이고 다시 불러올 때 같은 면접을 찾는 데만 쓴다. 불러올 때마다 갱신한다({@link ExpInterviewSchedules}).
 * 지원자의 유형 + 면접 종류 코드로 경력 에이전트를 찾아 `agent_id` 에 넣고, 맞춘 결과를 `match_status` 에 남긴다.
 * 맞췄을 때만 `agent_id` 가 있다. 지원자 한 명의 한 면접 종류에는 맞춘 일정이 하나뿐이다(서버가 지킨다. 둘째부터는 DUPLICATE).
 */
@Entity
@Table(name = "experienced_interview_schedule", uniqueConstraints = @UniqueConstraint(name = "exp_interview_schedule_source_unique", columnNames = "schedule_number"), indexes = {
        @Index(name = "exp_interview_schedule_applicant_number_index", columnList = "applicant_number"),
        @Index(name = "exp_interview_schedule_start_at_index", columnList = "start_at"),
        @Index(name = "exp_interview_schedule_agent_id_index", columnList = "agent_id") })
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewSchedule extends AuditedRow {

    public static final String MATCHED = "MATCHED";
    /** 같은 지원자의 같은 면접 종류에 맞춘 일정이 이미 있다 */
    public static final String DUPLICATE = "DUPLICATE";
    /** 그 유형에 없는 면접 종류 */
    public static final String UNKNOWN_KIND = "UNKNOWN_KIND";
    /** 지원자의 유형을 정하지 못했다 */
    public static final String NO_TYPE = "NO_TYPE";
    /** 기본사항에 없는 지원자 */
    public static final String NO_APPLICANT = "NO_APPLICANT";

    /** 면접 키. 우리가 만든다(EIV + 날짜 8자리 + 번호 8자리) */
    @Id
    @GeneratedValue(generator = "expInterviewId")
    @GenericGenerator(name = "expInterviewId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EIV") })
    @Column(name = "interview_id", length = 20)
    private String interviewId;

    /** 채용 면접 시스템의 면접ID. 뷰가 준 값. 기록용(겹치지 않는다) */
    @Column(name = "schedule_number", nullable = false, length = 30)
    private String scheduleNumber;

    /** 지원자ID */
    @Column(name = "applicant_number", nullable = false, length = 20)
    private String applicantNumber;

    /** 면접 종류 코드. 경력 에이전트의 면접 종류 코드와 견준다 */
    @Column(name = "interview_kind_code", nullable = false, length = 30)
    private String interviewKindCode;

    /** 시작 시각(면접일 포함) */
    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    /** 끝 시각. 시작보다 늦을 때만 넣는다 */
    @Column(name = "end_at")
    private LocalDateTime endAt;

    /** 장소 */
    @Column(name = "place_name", length = 100)
    private String placeName;

    /** 맞춘 에이전트 → agent.agent_id. 맞추지 못했으면 비어 있다 */
    @Column(name = "agent_id", length = 20)
    private String agentId;

    /** 맞춘 결과 MATCHED · DUPLICATE · UNKNOWN_KIND · NO_TYPE · NO_APPLICANT */
    @Column(name = "match_status", nullable = false, length = 20)
    private String matchStatus;
}
