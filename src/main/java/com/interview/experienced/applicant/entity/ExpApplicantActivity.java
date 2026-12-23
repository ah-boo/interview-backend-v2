package com.interview.experienced.applicant.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 면담지원활동. 새 DB 구상의 표 `ITV_EXP_APLCNT_ACT`(`docs/db-v2/20261204/experienced-db.md` 3.6절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 
 */
@Entity
@Table(name = "ITV_EXP_APLCNT_ACT")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantActivity extends ExpApplicantSeqRow {

    /** 활동구분(면담 · 지원활동 등) */
    @Column(name = "ACT_TYPE", length = 30)
    private String activityType;

    /** 활동명 */
    @Column(name = "ACT_NM", length = 200)
    private String activityName;

    /** 활동기간 시작 */
    @Column(name = "STRT_DT")
    private LocalDateTime startAt;

    /** 활동기간 종료 */
    @Column(name = "END_DT")
    private LocalDateTime endAt;

    /** 활동내용 */
    @Lob
    @Column(name = "ACT_DTL")
    private String activityDetail;
}
