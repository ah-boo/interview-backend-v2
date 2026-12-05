package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Lob;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접위원 한 명이 면접 한 건에 남긴 메모. 새 DB 구상의 표 `experienced_interviewer_memo`(`docs/db-v2/20261204/experienced-db.md` 3.23절. 2026-12-05).
 * 본인만 본다. AI 리포트에는 넣지 않는다. 내 메모 API(`/interviews/{id}/my-memo`)로 저장할 때 함께 적는다.
 */
@Entity
@Table(name = "experienced_interviewer_memo")
@IdClass(ExpInterviewerMemoKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewerMemo extends AuditedRow implements Persistable<ExpInterviewerMemoKey> {

    @Id
    @Column(name = "schedule_number", length = 30)
    private String scheduleNumber;

    @Id
    @Column(name = "employee_number", length = 30)
    private String employeeNumber;

    /** 메모. 다 지우면 NULL */
    @Lob
    @Column(name = "memo_text")
    private String memoText;

    /** 아직 DB 에 없는 줄인가. DB 에서 읽은 줄은 false. */
    @Transient
    private boolean fresh;

    @Override
    public ExpInterviewerMemoKey getId() {
        return new ExpInterviewerMemoKey(scheduleNumber, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
