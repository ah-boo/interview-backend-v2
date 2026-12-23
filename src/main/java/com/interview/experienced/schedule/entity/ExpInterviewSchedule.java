package com.interview.experienced.schedule.entity;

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
import com.interview.experienced.schedule.service.ExpInterviewSchedules;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 면접 일정. 새 DB 구상의 표 `ITV_EXP_INTV_SCHD`(`docs/db-v2/20261204/experienced-db.md` 3.11절. 2026-12-05).
 * 면접 한 번에 한 줄이고 키는 우리가 만드는 면접 키(`INTV_ID`, EIV + 날짜 + 순번)다(2026-12-05 결정. 면접 방 · 메모 · 평가 · 리포트 · 메일이 이 키로 잇는다).
 * 채용 면접 시스템의 면접ID(`SCHD_NO`)는 기록용이고 다시 불러올 때 같은 면접을 찾는 데만 쓴다. 불러올 때마다 갱신한다({@link ExpInterviewSchedules}).
 * 지원자의 유형 + 면접 종류 코드로 경력 에이전트를 찾아 `AGENT_ID` 에 넣고, 맞춘 결과를 `MATCH_STAT` 에 남긴다.
 * 맞췄을 때만 `AGENT_ID` 가 있다. 지원자 한 명의 한 면접 종류에는 맞춘 일정이 하나뿐이다(서버가 지킨다. 둘째부터는 DUPLICATE).
 */
@Entity
@Table(name = "ITV_EXP_INTV_SCHD", indexes = {
        @Index(name = "IX_ITV_EXP_INTV_SCHD_01", columnList = "SCHD_NO"),
        @Index(name = "IX_ITV_EXP_INTV_SCHD_02", columnList = "APLCNT_NO, MATCH_STAT, STRT_DT"),
        @Index(name = "IX_ITV_EXP_INTV_SCHD_03", columnList = "STRT_DT"),
        @Index(name = "IX_ITV_EXP_INTV_SCHD_04", columnList = "AGENT_ID") })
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
            @Parameter(name = "sequence_name", value = "ITV_EXP_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EIV") })
    @Column(name = "INTV_ID", length = 20)
    private String interviewId;

    /** 채용 면접 시스템의 면접ID. 뷰가 준 값. 기록용(겹치지 않는다) */
    @Column(name = "SCHD_NO", nullable = false, length = 30)
    private String scheduleNumber;

    /** 지원자ID */
    @Column(name = "APLCNT_NO", nullable = false, length = 20)
    private String applicantNumber;

    /** 면접 종류 코드. 경력 에이전트의 면접 종류 코드와 견준다 */
    @Column(name = "INTV_TYPE_CD", nullable = false, length = 30)
    private String interviewKindCode;

    /** 시작 시각(면접일 포함) */
    @Column(name = "STRT_DT", nullable = false)
    private LocalDateTime startAt;

    /** 끝 시각. 시작보다 늦을 때만 넣는다 */
    @Column(name = "END_DT")
    private LocalDateTime endAt;

    /** 장소 */
    @Column(name = "PLACE_NM", length = 100)
    private String placeName;

    /** 맞춘 에이전트 → ITV_AGENT_MST.AGENT_ID. 맞추지 못했으면 비어 있다 */
    @Column(name = "AGENT_ID", length = 20)
    private String agentId;

    /** 맞춘 결과 MATCHED · DUPLICATE · UNKNOWN_KIND · NO_TYPE · NO_APPLICANT */
    @Column(name = "MATCH_STAT", nullable = false, length = 20)
    private String matchStatus;
}
