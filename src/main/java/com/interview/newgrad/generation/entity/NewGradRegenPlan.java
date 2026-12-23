package com.interview.newgrad.generation.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 예약한 "확인 필요 모두 다시 만들기"(채용 시즌 × 면접 종류마다 하나. 2026-12-18 사용자 결정 "직무 · 인성별로"). 표 `ITV_NEW_REGEN_SCHD`.
 * 앞에는 채용 시즌 줄의 예약 칸 넷에 시즌마다 하나만 두었다. 직무 예약과 인성 예약은 서로 건드리지 않는다.
 * 줄이 있으면 예약이 있는 것이다: 다 접수했거나 취소 · 시즌 마감 · 시즌 지우기 때 줄을 실제로 지운다(같은 키로 바로 다시 예약하기 때문이다).
 */
@Entity
@Table(name = "ITV_NEW_REGEN_SCHD")
@IdClass(NewGradRegenPlanKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradRegenPlan extends AuditedRow implements Persistable<NewGradRegenPlanKey> {

    /** 채용 시즌 → ITV_NEW_RECRT_MST.RECRT_ID */
    @Id
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 그 예약이 다시 만드는 면접 종류 코드(예 JOB · PERSONALITY). */
    @Id
    @Column(name = "INTV_TYPE_CD", length = 30)
    private String interviewKindCode;

    /** 시작할 때. 시작 시각을 주지 않으면 누른 때, 주면 그 시각(지났으면 내일). */
    @Column(name = "REGEN_SCHD_DT", nullable = false)
    private LocalDateTime scheduledAt;

    /** 예약을 한 때. 이 뒤에 만든 질문 묶음은 이 예약이 다시 접수하지 않는다. */
    @Column(name = "REGEN_REQ_DT", nullable = false)
    private LocalDateTime requestedAt;

    /** 예약을 한 관리자의 녹스아이디. 예약이 접수하는 질문 묶음의 만든 사람이 된다. */
    @Column(name = "REGEN_REQ_ID", nullable = false, length = 75)
    private String requestedBy;

    /** 아직 DB 에 없는 줄인가(서버가 만든 줄). 키를 서버가 정하므로 저장할 때 먼저 읽어 보지 않게 한다. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradRegenPlanKey getId() {
        return new NewGradRegenPlanKey(recruitmentId, interviewKindCode);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
