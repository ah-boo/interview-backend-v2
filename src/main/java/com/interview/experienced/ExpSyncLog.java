package com.interview.experienced;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 경력 지원자 정보를 가져온 기록(가져올 때마다 한 줄). 화면에는 가장 최근 것만 보인다. */
@Entity
@Table(name = "IV_EX_SYNC")
@Getter
@Setter
@NoArgsConstructor
public class ExpSyncLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivExSyncSeq")
    @SequenceGenerator(name = "ivExSyncSeq", sequenceName = "IV_EX_SYNC_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "SYNCED_AT", nullable = false)
    private LocalDateTime syncedAt;

    @Column(name = "SYNCED_BY", length = 100)
    private String syncedBy;

    /** 가져온 뒤의 지원자 수. */
    @Column(name = "APPLICANT_COUNT", nullable = false)
    private int applicants;

    /** 이번에 새로 들어온 지원자 수. */
    @Column(name = "ADDED_COUNT", nullable = false)
    private int added;

    /** 가져온 뒤의 면접 일정 수. */
    @Column(name = "INTERVIEW_COUNT", nullable = false)
    private int interviews;

    /** 면접일이 지나 앞의 내용을 그대로 둔 지원자 수. */
    @Column(name = "KEPT_COUNT", nullable = false)
    private int kept;
}
