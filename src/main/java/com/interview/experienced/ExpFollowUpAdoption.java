package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접위원 한 명이 추천 하나를 채택한 것. 새 DB 구상의 표 `experienced_follow_up_adoption`(`docs/db-v2/20261204/experienced-db.md` 3.20절. 2026-12-05).
 * 면접위원마다 따로다. 면접 방에서 채택을 누를 때 누른 사람의 사번으로 남긴다(`ExpRoomService.useFollowUp`).
 */
@Entity
@Table(name = "experienced_follow_up_adoption")
@IdClass(ExpFollowUpAdoptionKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpFollowUpAdoption extends AuditedRow implements Persistable<ExpFollowUpAdoptionKey> {

    public static final String CLICK = "CLICK";
    public static final String SPOKEN = "SPOKEN";

    @Id
    @Column(name = "recommendation_id", length = 20)
    private String recommendationId;

    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** CLICK(눌러서) · SPOKEN(말로 물어 저절로) */
    @Column(name = "adoption_method", nullable = false, length = 20)
    private String adoptionMethod;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpFollowUpAdoptionKey getId() {
        return new ExpFollowUpAdoptionKey(recommendationId, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
