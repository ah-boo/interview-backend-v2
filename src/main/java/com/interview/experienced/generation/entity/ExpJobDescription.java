package com.interview.experienced.generation.entity;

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
 * 경력 JD(직무기술서). 새 DB 구상의 표 `ITV_EXP_JD_MST`(`docs/db-v2/20261204/experienced-db.sql`. 2026-12-18 사용자 결정).
 * JD 하나가 한 줄. 넣는 길(화면 · 파일 · 채용 시스템)은 아직 없다. 표만 먼저 만들었다.
 * - 기본 키는 우리 ID(EJD…), JD 고유코드({@link #jobNo})는 일반 칸이다. 유니크 제약이 없으므로 넣는 쪽이 같은 코드가 있는지 먼저 확인한다.
 * - 사업부({@link #departmentCode})는 사내 DEPARTMENT.DEPT_CODE 와 맞춘다(외래 키 없음).
 * - 담당업무 · 필요역량 · 우대역량은 VARCHAR2(4000 BYTE)다(한글 약 1333자. 우리 규칙 1000자의 예외). 넣는 쪽이 UTF-8 바이트 길이를 재서
 *   넘으면 자르지 않고 멈춘다.
 */
@Entity
@Table(name = "ITV_EXP_JD_MST", indexes = @Index(name = "IX_ITV_EXP_JD_MST_01", columnList = "JOB_NO"))
@Getter
@Setter
@NoArgsConstructor
public class ExpJobDescription extends AuditedRow {

    /** 담당업무 · 필요역량 · 우대역량 칸의 한도(바이트). */
    public static final int TEXT_BYTES = 4000;

    @Id
    @GeneratedValue(generator = "expJobDescriptionId")
    @GenericGenerator(name = "expJobDescriptionId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_EXP_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EJD") })
    @Column(name = "JD_ID", length = 20)
    private String id;

    /** JD 고유코드 */
    @Column(name = "JOB_NO", nullable = false, length = 30)
    private String jobNo;

    /** 사업부 코드 → 사내 DEPARTMENT.DEPT_CODE */
    @Column(name = "DEPT_CD", length = 120)
    private String departmentCode;

    /** 사업부 이름 */
    @Column(name = "DEPT_NM", length = 300)
    private String departmentName;

    /** 대직무(커리어스) 코드 */
    @Column(name = "LRG_JOB_CD", length = 30)
    private String largeJobCode;

    @Column(name = "LRG_JOB_NM", length = 100)
    private String largeJobName;

    /** 중직무(공채 등록용) 코드 */
    @Column(name = "MID_JOB_CD", length = 30)
    private String middleJobCode;

    @Column(name = "MID_JOB_NM", length = 100)
    private String middleJobName;

    /** 소직무(공채 등록용) 코드 */
    @Column(name = "SML_JOB_CD", length = 30)
    private String smallJobCode;

    @Column(name = "SML_JOB_NM", length = 100)
    private String smallJobName;

    /** 담당업무 */
    @Column(name = "RESP_TXT", columnDefinition = "varchar2(4000 byte)")
    private String responsibilities;

    /** 필요역량 */
    @Column(name = "NEED_CMPTNC_TXT", columnDefinition = "varchar2(4000 byte)")
    private String neededCompetency;

    /** 우대역량 */
    @Column(name = "PREF_CMPTNC_TXT", columnDefinition = "varchar2(4000 byte)")
    private String preferredCompetency;
}
