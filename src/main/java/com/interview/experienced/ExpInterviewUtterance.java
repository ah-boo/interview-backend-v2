package com.interview.experienced;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접 방에서 받아 적은 말 한 토막. 새 DB 구상의 표 `experienced_interview_utterance`(`docs/db-v2/20261204/experienced-db.md` 3.18절. 2026-12-05).
 * 보관 기간을 두지 않고 남긴다. Agent 가 보내는 받아 적은 말(LIVE)과 다시 받아 적은 말(POST)을 `ExpRoomCallbacks` 가 바로 쓴다.
 * 방 안의 순번은 겹치지 않는다. 다시 받아 적은 말(POST)은 받을 때마다 앞의 줄을 실제로 지우고 새로 넣는다(순번이 다시 매겨진다).
 */
@Entity
@Table(name = "experienced_interview_utterance", uniqueConstraints = @UniqueConstraint(name = "exp_interview_utterance_order_unique", columnNames = {
        "interview_session_id", "transcript_source", "sequence_number" }), indexes = @Index(name = "exp_interview_utterance_question_id_index", columnList = "question_id"))
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewUtterance extends AuditedRow {

    @Id
    @GeneratedValue(generator = "expInterviewUtteranceId")
    @GenericGenerator(name = "expInterviewUtteranceId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EUT") })
    @Column(name = "utterance_id", length = 20)
    private String id;

    @Column(name = "interview_session_id", nullable = false, length = 20)
    private String interviewSessionId;

    /** 면접 중에 실시간으로 받아 적은 것 */
    public static final String LIVE = "LIVE";
    /** 면접 뒤 전체 음성을 다시 받아 적은 것 */
    public static final String POST = "POST";

    /** 어느 받아 적기의 결과인가 LIVE · POST(2026-12-05 결정. 둘 다 남긴다. 지금은 LIVE 만 넣는다) */
    @Column(name = "transcript_source", nullable = false, length = 10)
    private String transcriptSource = LIVE;

    /** 방 · 출처 안의 순번(1부터) */
    @Column(name = "sequence_number", nullable = false, precision = 10)
    private Integer sequenceNumber;

    /** INTERVIEWER · CANDIDATE · UNKNOWN */
    @Column(name = "speaker", nullable = false, length = 20)
    private String speaker;

    /** MANUAL · QUESTION_MATCH · RULE · LLM · CHANNEL. 모르면 NULL */
    @Column(name = "speaker_method", length = 20)
    private String speakerMethod;

    /** 받아 적은 그대로의 글(1000자까지. 넘는 부분은 자른다). 빈 글은 Oracle 에서 NULL 이라 비울 수 있게 둔다 */
    @Column(name = "raw_text", length = 1000)
    private String rawText;

    @Column(name = "refined_text", length = 1000)
    private String refinedText;

    @Column(name = "start_offset_milliseconds", columnDefinition = "number(10)")
    private Long startOffsetMilliseconds;

    @Column(name = "end_offset_milliseconds", columnDefinition = "number(10)")
    private Long endOffsetMilliseconds;

    /** 어느 질문에 대한 말인가 → experienced_question.question_id. 모르면 NULL */
    @Column(name = "question_id", length = 20)
    private String questionId;
}
