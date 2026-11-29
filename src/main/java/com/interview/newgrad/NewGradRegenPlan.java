package com.interview.newgrad;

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

/**
 * "확인이 필요한 지원자 모두 다시 만들기"를 시각을 정해 예약한 것(2026-11-29 사용자 지시). 많아야 한 줄이다(다시 예약하면 앞의 것을 지운다).
 * 정한 시각부터 {@link NewGradRegenPlanRunner} 가 면접일이 가까운 것부터 차례로 접수하고, 더 접수할 것이 없으면 이 줄을 지운다.
 */
@Entity
@Table(name = "IV_NG_REGEN_PLAN")
@Getter
@Setter
@NoArgsConstructor
public class NewGradRegenPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivNgRegenPlanSeq")
    @SequenceGenerator(name = "ivNgRegenPlanSeq", sequenceName = "IV_NG_REGEN_PLAN_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** 이때부터 만들기 시작한다. */
    @Column(name = "START_AT", nullable = false)
    private LocalDateTime startAt;

    /** 예약한 때. 이 뒤에 한 번이라도 만들기를 접수한 것은 이 예약에서 다시 접수하지 않는다(실패해도 한 번만 한다). */
    @Column(name = "REQUESTED_AT", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "REQUESTED_BY", length = 100)
    private String requestedBy;
}
