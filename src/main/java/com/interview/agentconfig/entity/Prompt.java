package com.interview.agentconfig.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 프롬프트. AI 작업에 보내는 시스템 · 사용자 프롬프트 한 벌이 한 줄(2026-12-23 사용자 결정). 표 `ITV_PROMPT_MST`. ID 는 PMT + 날짜 + 번호.
 * 표만 먼저 만들었다. 읽고 쓰는 곳은 아직 없고, 지금 프롬프트는 Agent 의 코드(`app/prompts`)에 있다.
 */
@Entity
@Table(name = "ITV_PROMPT_MST")
@Getter
@Setter
@NoArgsConstructor
public class Prompt extends AuditedRow {

    @Id
    @GeneratedValue(generator = "promptId")
    @GenericGenerator(name = "promptId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_CMN_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "PMT") })
    @Column(name = "PROMPT_ID", length = 20)
    private String id;

    @Column(name = "TASK_ID", nullable = false, length = 50)
    private String taskId;

    @Column(name = "APLCNT_TYPE", length = 50)
    private String applicantType;

    @Column(name = "DTL_TYPE", length = 50)
    private String detailType;

    @Column(name = "INTV_TYPE", length = 50)
    private String interviewType;

    @Lob
    @Column(name = "SYSTEM_PROMPT")
    private String systemPrompt;

    @Lob
    @Column(name = "USR_PROMPT")
    private String userPrompt;
}
