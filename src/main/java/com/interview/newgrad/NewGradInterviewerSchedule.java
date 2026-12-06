package com.interview.newgrad;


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
 * 면접위원 일정(면접위원 한 명이 면접 종류마다 어느 조에 들었는지). 새 DB 구상의 표 `new_grad_interviewer_schedule`
 * (`docs/db-v2/20261204/new-grad-schedule-db.md` 3.3절. 2026-12-05). 면접위원 파일과 화면의 조 고치기가 채운다.
 * 한 면접위원이 여러 조에 들 수 있다. 이름 · 부서는 저장하지 않고 사내 사람 정보에서 읽는다(파일의 구분 · 회사명 · 최종로그아웃 · 마감여부도 저장하지 않는다).
 */
@Entity
@Table(name = "new_grad_interviewer_schedule", indexes = @Index(name = "new_grad_interviewer_schedule_employee_number_index", columnList = "employee_number"))
@IdClass(NewGradInterviewerScheduleKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradInterviewerSchedule extends AuditedRow implements Persistable<NewGradInterviewerScheduleKey> {

    /** 채용 시즌 → new_grad_recruitment.recruitment_id */
    @Id
    @Column(name = "recruitment_id", length = 20)
    private String recruitmentId;

    /** 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다. */
    @Id
    @Column(name = "interview_kind_code", length = 30)
    private String interviewKindCode;

    /** 평가위원조 코드 */
    @Id
    @Column(name = "group_code", length = 30)
    private String groupCode;

    /** 사번 → 사내 USERS.EMP_NO(외래 키 없음) */
    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 녹스아이디 */
    @Column(name = "knox_id", length = 50)
    private String knoxId;

    /** 아직 DB 에 없는 줄인가(서버가 만든 줄). DB 에서 읽은 줄은 false. 키를 서버가 정하므로 저장할 때 먼저 읽어 보지 않게 한다. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradInterviewerScheduleKey getId() {
        return new NewGradInterviewerScheduleKey(recruitmentId, interviewKindCode, groupCode, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
