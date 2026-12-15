package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 기본사항. 새 DB 구상의 표 `experienced_applicant`(`docs/db-v2/20261204/experienced-db.md` 3.1절. 2026-12-05).
 * 지원자당 한 줄이고 키는 채용 시스템의 지원자ID다. 처음 받은 뒤에는 다시 받지 않는다(새 지원자만 받는다. 2절 2번).
 * 성별 · 국적(블라인드)과 경력유형(유형은 서버가 정한다)은 칸이 없다. 병역은 2026-12-15 블라인드에서 빼 저장만 한다(화면 · AI 에는 주지 않는다).
 * 받은 불러오기 칸(import_id)은 2026-12-15 에 없앴다(12/14 설계 7번 2절 2번. 어느 불러오기에서 받았는지는 불러오기 결과의 NEW 줄에 있다).
 */
@Entity
@Table(name = "experienced_applicant", indexes = { @Index(name = "exp_applicant_applicant_type_index", columnList = "applicant_type") })
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicant extends AuditedRow implements Persistable<String> {

    /** 지원자ID */
    @Id
    @Column(name = "applicant_number", length = 20)
    private String applicantNumber;

    /** 성명 */
    @Column(name = "name", nullable = false, length = 50)
    private String name;

    /** 발굴경로 */
    @Column(name = "sourcing_channel", length = 50)
    private String sourcingChannel;

    /** 지원부서코드 */
    @Column(name = "apply_department_code", length = 20)
    private String applyDepartmentCode;

    /** 지원부서명 */
    @Column(name = "apply_department_name", length = 100)
    private String applyDepartmentName;

    /** 채용담당자 사번. 이름은 저장하지 않는다(사내 사람 정보에서 찾는다) */
    @Column(name = "recruiter_code", length = 30)
    private String recruiterCode;

    /** 병역구분(2026-12-15 블라인드에서 뺐다. 저장만 하고 화면 · AI 에는 주지 않는다: {@link ExpRows#row(ExpApplicant)} 에 넣지 않는다) */
    @Column(name = "military_service_status", length = 20)
    private String militaryServiceStatus;

    /** 병역기간(채용 시스템의 글자 그대로. 예 "2010-03 ~ 2011-12"). 저장만 한다 */
    @Column(name = "military_period", length = 50)
    private String militaryPeriod;

    /** 데이터기준일 */
    @Column(name = "data_base_at")
    private LocalDateTime dataBaseAt;

    /** 유형 코드(ApplicantType 의 경력 넷). 불러올 때 서버가 학력 · 근무경력으로 정한다({@link ExpTypes}). 맞는 유형이 없으면 비어 있다 */
    @Column(name = "applicant_type", length = 30)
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
