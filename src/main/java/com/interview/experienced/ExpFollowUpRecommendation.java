package com.interview.experienced;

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
 * 면접 방에서 AI 가 추천한 꼬리 질문 하나. 새 DB 구상의 표 `experienced_follow_up_recommendation`(`docs/db-v2/20261204/experienced-db.md` 3.19절. 2026-12-05).
 * Agent 가 보낸 꼬리 질문 추천을 `ExpRoomCallbacks` 가 바로 쓴다(같은 추천을 다시 보내도 한 번만 넣는다).
 */
@Entity
@Table(name = "experienced_follow_up_recommendation", indexes = {
        @Index(name = "exp_follow_up_recommendation_agent_key_index", columnList = "interview_session_id, agent_recommendation_key"),
        @Index(name = "exp_follow_up_recommendation_utterance_id_index", columnList = "utterance_id"),
        @Index(name = "exp_follow_up_recommendation_question_id_index", columnList = "question_id"),
        @Index(name = "exp_follow_up_recommendation_prepared_question_id_index", columnList = "prepared_question_id") })
@Getter
@Setter
@NoArgsConstructor
public class ExpFollowUpRecommendation extends AuditedRow {

    public static final String PREPARED = "PREPARED";
    public static final String ANSWER = "ANSWER";

    @Id
    @GeneratedValue(generator = "expFollowUpRecommendationId")
    @GenericGenerator(name = "expFollowUpRecommendationId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "experienced_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EFR") })
    @Column(name = "recommendation_id", length = 20)
    private String id;

    @Column(name = "interview_session_id", nullable = false, length = 20)
    private String interviewSessionId;

    /** 보고 만든 말 → experienced_interview_utterance.utterance_id */
    @Column(name = "utterance_id", length = 20)
    private String utteranceId;

    /** 이어 묻는 질문 → experienced_question.question_id. 모르면 NULL */
    @Column(name = "question_id", length = 20)
    private String questionId;

    /** PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦) */
    @Column(name = "origin_kind", nullable = false, length = 20)
    private String originKind;

    /** 추천한 예상 꼬리 질문 → experienced_question.question_id. PREPARED 일 때만 */
    @Column(name = "prepared_question_id", length = 20)
    private String preparedQuestionId;

    @Column(name = "recommendation_text", nullable = false, length = 1000)
    private String recommendationText;

    @Column(name = "rationale", length = 500)
    private String rationale;

    /** Agent 가 실시간 이벤트에 붙인 추천 번호 */
    @Column(name = "agent_recommendation_key", length = 50)
    private String agentRecommendationKey;

    /** 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 보내지 않으면 비어 있다. 12/14 설계 공통 규칙 B4, 2026-12-15) */
    @Column(name = "ai_model_name", length = 100)
    private String aiModelName;

    /** 추천을 만든 지시문 판(서버 글자 {@link ExpRoomCallbacks#PROMPT_FOLLOW_UP}. 2026-12-15) */
    @Column(name = "prompt_version", length = 30)
    private String promptVersion;
}
