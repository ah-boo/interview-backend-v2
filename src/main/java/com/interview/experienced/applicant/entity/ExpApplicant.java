package com.interview.experienced.applicant.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.common.service.ExpTypes;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 기본사항. 새 DB 구상의 표 `ITV_EXP_APLCNT_MST`(`docs/db-v2/20261204/experienced-db.md` 3.1절. 2026-12-05).
 * 지원자당 한 줄이고 키는 채용 시스템의 지원자ID다. 다시 불러올 때 받은 내용이 우리 DB 의 것과 하나라도 다르면(ExpCompare) 딸린 것을 지우고 정보를 새 내용으로 바꾼다(2절 2번. 2026-12-17).
 * 성별 · 국적(블라인드)과 경력유형(유형은 서버가 정한다)은 칸이 없다. 병역은 2026-12-15 블라인드에서 빼 저장하고 공백 기간을 셀 때만 쓴다(화면 · AI 에는 주지 않는다).
 * 받은 불러오기 칸(IMP_ID)은 2026-12-15 에 없앴다(12/14 설계 7번 2절 2번. 어느 불러오기에서 받았는지는 불러오기 결과의 NEW 줄에 있다).
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_MST")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicant extends AuditedRow implements Persistable<String> {

    /** 지원자ID */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 성명 */
    @Column(name = "NM", nullable = false, length = 50)
    private String name;

    /** 이름 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "NM_ENC", length = 300)
    private String nameEncrypted;

    /** 이름 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "NM_HASH", length = 300)
    private String nameHash;

    /** 발굴경로 */
    @Column(name = "SRCNG_CHNL", length = 50)
    private String sourcingChannel;

    /** 지원부서코드 */
    @Column(name = "APLY_DEPT_CD", length = 30)
    private String applyDepartmentCode;

    /** 지원부서명 */
    @Column(name = "APLY_DEPT_NM", length = 100)
    private String applyDepartmentName;

    /** 지원한 사업부 코드 → 사내 DEPARTMENT.DEPT_CODE. 경력 JD(ExpJobDescription)를 찾는 코드 넷 가운데 하나(2026-12-18) */
    @Column(name = "DEPT_CD", length = 120)
    private String departmentCode;

    /** 대직무(커리어스) 코드. JD 를 찾을 때 쓴다 */
    @Column(name = "LRG_JOB_CD", length = 30)
    private String largeJobCode;

    /** 중직무(공채 등록용) 코드. JD 를 찾을 때 쓴다 */
    @Column(name = "MID_JOB_CD", length = 30)
    private String middleJobCode;

    /** 소직무(공채 등록용) 코드. JD 를 찾을 때 쓴다 */
    @Column(name = "SML_JOB_CD", length = 30)
    private String smallJobCode;

    /** 채용담당자 사번. 이름은 저장하지 않는다(사내 사람 정보에서 찾는다) */
    @Column(name = "RECRTR_ID", length = 75)
    private String recruiterId;

    /** 채용 시스템의 기준일(수정일이 있으면 수정일, 없으면 등록일). 채용 시스템이 읽는 범위를 거르는 값이고, 수정됐는지는 내용을 직접 비교해 가른다(ExpCompare. 2026-12-17) */
    @Column(name = "SRC_UPD_DT")
    private LocalDateTime sourceUpdatedAt;

    /** 병역구분(2026-12-15 블라인드에서 뺐다. 공백 기간을 셀 때만 쓰고 화면 · AI 에는 주지 않는다: {@link ExpRows#row(ExpApplicant)} 에 넣지 않는다) */
    @Column(name = "MIL_SVC_STAT", length = 20)
    private String militaryServiceStatus;

    /** 병역기간(채용 시스템의 글자 그대로. 예 "2010-03 ~ 2011-12"). 공백 기간을 셀 때만 쓴다 */
    @Column(name = "MIL_PERIOD", length = 50)
    private String militaryPeriod;

    /** 데이터기준일 */
    @Column(name = "DATA_BASE_DT")
    private LocalDateTime dataBaseAt;

    /** 유형 코드(ApplicantType 의 경력 넷). 불러올 때 서버가 학력 · 근무경력으로 정한다({@link ExpTypes}). 맞는 유형이 없으면 비어 있다 */
    @Column(name = "APLCNT_TYPE", length = 30)
    private String applicantType;

    /** 아직 DB 에 없는 줄인가(불러오기가 만든 줄). DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public String getId() {
        return applicantNumber;
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
