package com.interview.newgrad;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 지원자 × 면접 종류의 질문 만들기 기록(면접 하나에 한 줄). 질문과 사전 리포트 자체는 기존 면접(IV_INTERVIEW)의 것에 저장된다.
 * 만들기를 접수할 때의 에이전트 설정(질문 수, 예상 꼬리 질문 수)을 적어 둔다. 그 뒤에 설정을 바꿔도 이미 만든 질문의 기준은 바뀌지 않는다.
 */
@Entity
@Table(name = "IV_NG_QSET", uniqueConstraints = @UniqueConstraint(name = "UK_IV_NG_QSET_INTERVIEW", columnNames = "INTERVIEW_ID"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradLegacyQuestionSet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivNgQsetSeq")
    @SequenceGenerator(name = "ivNgQsetSeq", sequenceName = "IV_NG_QSET_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_ID", nullable = false)
    private Long interviewId;

    /** 화면에서 "다시 만들기"로 만든 횟수. 처음 만든 것은 0. */
    @Column(name = "ROUND_NO", nullable = false)
    private int round;

    /** 접수할 때의 최대 질문 수. */
    @Column(name = "TARGET_COUNT", nullable = false)
    private int target;

    /** 접수할 때의 질문마다 예상 꼬리 질문 수. */
    @Column(name = "MAX_FOLLOW_UPS", nullable = false)
    private int maxFollowUps;

    @Column(name = "REQUESTED_AT", nullable = false)
    private LocalDateTime requestedAt;

    /** 다시 만들기를 누른 사람. 처음 만든 것은 빈 값. */
    @Column(name = "REQUESTED_BY", length = 100)
    private String requestedBy;
}
