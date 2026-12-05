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
 * 경력 면담지원활동. 새 DB 구상의 표 `experienced_applicant_activity`(`docs/db-v2/20261204/experienced-db.md` 3.6절. 2026-12-05).
 * 키는 (지원자ID, 순번)이다. 
 */
@Entity
@Table(name = "experienced_applicant_activity")
@Getter
@Setter
@NoArgsConstructor
public class ExpApplicantActivity extends ExpApplicantSeqRow {

    /** 활동구분(면담 · 지원활동 등) */
    @Column(name = "activity_type", length = 30)
    private String activityType;

    /** 활동명 */
    @Column(name = "activity_name", length = 200)
    private String activityName;

    /** 활동기간 시작 */
    @Column(name = "start_at")
    private LocalDateTime startAt;

    /** 활동기간 종료 */
    @Column(name = "end_at")
    private LocalDateTime endAt;

    /** 활동내용 */
    @Lob
    @Column(name = "activity_detail")
    private String activityDetail;
}
