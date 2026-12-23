package com.interview.newgrad.applicant.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Index;
import javax.persistence.Table;

import com.interview.newgrad.applicant.service.NewGradRowMapper;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 신입 지원자. 새 DB 구상의 표 `ITV_NEW_APLCNT_MST`(`docs/db-v2/20261204/new-grad-db.md` 3.2절. 2026-12-05).
 * 키는 (채용 시즌, 접수번호)이고 다시 올리면 줄을 지우고 새로 넣는다. 기본사항을 올릴 때만 줄을 만들고 고친다. 여러 파일에 함께 나오는 공통 항목과 유형(채용차수로 정한다. 2026-12-21)을 둔다.
 * 칸은 설계의 생성 스크립트(`new-grad-db.sql`)에서 옮겼다. 엑셀의 열 ↔ 칸은 `newgrad-columns.yml` 에 있다.
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_MST", indexes = @Index(name = "IX_ITV_NEW_APLCNT_MST_01", columnList = "RECRT_ID, REG_DT"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicant extends NewGradApplicantRow {

    /**
     * 유형(신입: OPEN · INTERN · SCHOLARSHIP). 파일의 "유형" 열이 아니라 기본사항의 채용차수로 서버가 정한다
     * (2026-12-21 사용자 결정. 짝은 열 표 newgrad-columns.yml 의 round-types, 짝이 없거나 비면 공채). 줄을 넣을 때 {@link NewGradRowMapper} 가 채운다.
     * 표의 CHECK 는 두지 않는다(2026-12-15. 신입 유형은 에이전트 관리의 유형 코드와 같은 값이다).
     */
    @Column(name = "APLCNT_TYPE", length = 30)
    private String applicantType;

    /** 이름 */
    @Column(name = "NM", nullable = false, length = 50)
    private String name;

    /** 이름 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "NM_ENC", length = 300)
    private String nameEncrypted;

    /** 이름 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "NM_HASH", length = 300)
    private String nameHash;

    /** 지원회사명 */
    @Column(name = "CMPNY_NM", length = 100)
    private String companyName;

    /** 채용년도 */
    @Column(name = "RECRT_YYYY", precision = 4, columnDefinition = "number(4)")
    private Integer recruitmentYear;

    /** 채용구분 */
    @Column(name = "RECRT_CTGR", length = 50)
    private String recruitmentCategory;

    /** 채용차수 */
    @Column(name = "RECRT_RND", length = 20)
    private String recruitmentRound;

    /** 지원부문 */
    @Column(name = "APLY_DIV", length = 50)
    private String applyDivision;

    /** 그룹직군 */
    @Column(name = "JOB_GRP", length = 50)
    private String jobGroup;

    /** 지원직군 */
    @Column(name = "JOB_CTGR", length = 50)
    private String jobCategory;
}
