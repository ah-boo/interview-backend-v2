package com.interview.memo;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 면접 방의 내 메모. 면접 한 건에 면접위원마다 하나이고 적은 사람만 본다. */
@Entity
@Table(name = "IV_MY_MEMO", uniqueConstraints = @UniqueConstraint(name = "UK_IV_MY_MEMO", columnNames = { "INTERVIEW_ID",
        "USER_ID" }))
@Getter
@Setter
@NoArgsConstructor
public class MyMemo {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivMyMemoSeq")
    @SequenceGenerator(name = "ivMyMemoSeq", sequenceName = "IV_MY_MEMO_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_ID", nullable = false)
    private Long interviewId;

    @Column(name = "USER_ID", nullable = false)
    private Long userId;

    /** 비운 메모는 null 로 저장한다(Oracle 에서 빈 문자열은 NULL 이다). */
    @Lob
    @Column(name = "MEMO")
    private String memo;

    @Column(name = "SAVED_AT", nullable = false)
    private LocalDateTime savedAt;
}
