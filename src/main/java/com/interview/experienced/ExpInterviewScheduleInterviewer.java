package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 면접 일정 × 면접위원. 새 DB 구상의 표 `experienced_interview_schedule_interviewer`(`docs/db-v2/20261204/experienced-db.md` 3.12절. 2026-12-05).
 * 이름 · 부서는 저장하지 않고 사용자 표에서 찾는다(없으면 `-`). 불러올 때 그 일정의 줄을 지우고 다시 넣는다(줄을 실제로 지운다).
 */
@Entity
@Table(name = "experienced_interview_schedule_interviewer", indexes = @Index(name = "exp_interview_schedule_interviewer_employee_number_index", columnList = "employee_number"))
@IdClass(ExpInterviewScheduleInterviewerKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewScheduleInterviewer extends AuditedRow implements Persistable<ExpInterviewScheduleInterviewerKey> {

    /** 어느 일정인가 → experienced_interview_schedule.schedule_number */
    @Id
    @Column(name = "schedule_number", length = 30)
    private String scheduleNumber;

    /** 면접위원 사번 */
    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 녹스아이디 */
    @Column(name = "knox_id", length = 50)
    private String knoxId;

    @Transient
    private boolean fresh;

    @Override
    public ExpInterviewScheduleInterviewerKey getId() {
        return new ExpInterviewScheduleInterviewerKey(scheduleNumber, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
