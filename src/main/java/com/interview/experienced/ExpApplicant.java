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
 * 성별 · 국적 · 병역(블라인드)과 경력유형(유형은 서버가 정한다)은 칸이 없다.
 */
@Entity
@Table(name = "experienced_applicant", indexes = { @Index(name = "exp_applicant_applicant_type_index", columnList = "applicant_type"),
        @Index(name = "exp_applicant_import_id_index", columnList = "import_id") })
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

    /** 데이터기준일 */
    @Column(name = "data_base_at")
    private LocalDateTime dataBaseAt;

    /** 유형 코드(코드 그룹 APPLICANT_TYPE 의 경력 넷). 불러올 때 서버가 학력 · 근무경력으로 정한다({@link ExpTypes}). 맞는 유형이 없으면 비어 있다 */
    @Column(name = "applicant_type", length = 30)
    private String applicantType;

    /** 이 지원자를 받은 불러오기 → experienced_applicant_import.import_id */
    @Column(name = "import_id", nullable = false, length = 20)
    private String importId;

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
