package com.interview.questionbank;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 질문 은행의 질문 하나. 새 DB 구상의 표 `question_bank`(`docs/db-v2/20261204/system-db.md` 3.3절. 2026-12-05).
 * 에이전트마다 따로 둔다. 지우지 않은 줄끼리 (에이전트, 질문 글)이 겹치지 않는다(서버가 지킨다. 409 BANK_QUESTION_EXISTS).
 * 질문 은행 화면 · API(명세 9.5)와 경력 면접 방 context 가 이 표를 쓴다. 앞 판의 `IV_QUESTION_BANK` 는 2026-12-06 에 걷어 냈다(`iv-retirement.md` 2절 4번).
 */
@Entity
@Table(name = "question_bank", indexes = @Index(name = "question_bank_agent_id_index", columnList = "agent_id"))
@Getter
@Setter
@NoArgsConstructor
public class QuestionBankEntry extends AuditedRow {

    @Id
    @GeneratedValue(generator = "questionBankId")
    @GenericGenerator(name = "questionBankId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "QBK") })
    @Column(name = "question_bank_id", length = 20)
    private String id;

    /** 어느 에이전트의 질문인가 → agent.agent_id */
    @Column(name = "agent_id", nullable = false, length = 20)
    private String agentId;

    /** 분야(예 SW · AI · HW). 코드 그룹 QUESTION_BANK_FIELD */
    @Column(name = "job_field", nullable = false, length = 30)
    private String jobField;

    /** 분류(예 CS기초). 관리자가 자유롭게 적는다 */
    @Column(name = "category", length = 50)
    private String category;

    /** 질문 글 */
    @Column(name = "question_text", nullable = false, length = 1000)
    private String questionText;
}
