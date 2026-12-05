package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 연구경력. 새 DB 구상의 표 `experienced_applicant_research_career`(`docs/db-v2/20261204/experienced-db.md` 3.4절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 유형 판정에는 쓰지 않는다(근무경력이 아니다).
 */
@Entity
@Table(name = "experienced_applicant_research_career")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantResearchCareer extends ExpApplicantSeqRow {

    /** 연구기관 */
    @Column(name = "research_organization", length = 100)
    private String researchOrganization;

    /** 시작일 */
    @Column(name = "start_at")
    private LocalDateTime startAt;

    /** 종료일 */
    @Column(name = "end_at")
    private LocalDateTime endAt;

    /** 연구제목 */
    @Column(name = "research_title", length = 300)
    private String researchTitle;

    /** 연구내용 */
    @Lob
    @Column(name = "research_detail")
    private String researchDetail;
}
