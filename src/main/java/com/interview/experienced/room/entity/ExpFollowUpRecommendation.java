package com.interview.experienced.room.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.DatedIdGenerator;
import com.interview.experienced.room.service.ExpRoomCallbacks;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 면접 방에서 AI 가 추천한 꼬리 질문 하나. 새 DB 구상의 표 `ITV_EXP_FLW_RCMD`(`docs/db-v2/20261204/experienced-db.md` 3.19절. 2026-12-05).
 * Agent 가 보낸 꼬리 질문 추천을 `ExpRoomCallbacks` 가 바로 쓴다(같은 추천을 다시 보내도 한 번만 넣는다).
 */
@Entity
@Table(name = "ITV_EXP_FLW_RCMD", indexes = {
        @Index(name = "IX_ITV_EXP_FLW_RCMD_01", columnList = "INTV_SESS_ID, AGENT_RCMD_KEY"),
        @Index(name = "IX_ITV_EXP_FLW_RCMD_02", columnList = "UTTR_ID"),
        @Index(name = "IX_ITV_EXP_FLW_RCMD_03", columnList = "QST_ID"),
        @Index(name = "IX_ITV_EXP_FLW_RCMD_04", columnList = "PREP_QST_ID") })
@Getter
@Setter
@NoArgsConstructor
public class ExpFollowUpRecommendation extends AuditedRow {

    public static final String PREPARED = "PREPARED";
    public static final String ANSWER = "ANSWER";

    @Id
    @GeneratedValue(generator = "expFollowUpRecommendationId")
    @GenericGenerator(name = "expFollowUpRecommendationId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_EXP_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "EFR") })
    @Column(name = "RCMD_ID", length = 20)
    private String id;

    @Column(name = "INTV_SESS_ID", nullable = false, length = 20)
    private String interviewSessionId;

    /** 보고 만든 말 → ITV_EXP_INTV_UTTR.UTTR_ID */
    @Column(name = "UTTR_ID", length = 20)
    private String utteranceId;

    /** 이어 묻는 질문 → ITV_EXP_QST_DTL.QST_ID. 모르면 NULL */
    @Column(name = "QST_ID", length = 20)
    private String questionId;

    /** PREPARED(예상 꼬리 질문을 추천) · ANSWER(답변에서 새로 만듦) */
    @Column(name = "ORGN_TYPE", nullable = false, length = 20)
    private String originKind;

    /** 추천한 예상 꼬리 질문 → ITV_EXP_QST_DTL.QST_ID. PREPARED 일 때만 */
    @Column(name = "PREP_QST_ID", length = 20)
    private String preparedQuestionId;

    @Column(name = "RCMD_TXT", nullable = false, length = 1000)
    private String recommendationText;

    @Column(name = "RATNL", length = 500)
    private String rationale;

    /** Agent 가 실시간 이벤트에 붙인 추천 번호 */
    @Column(name = "AGENT_RCMD_KEY", length = 50)
    private String agentRecommendationKey;

    /** 추천을 만든 AI 모델 이름(Agent 가 저장 요청에 보낸 model. 보내지 않으면 비어 있다. 12/14 설계 공통 규칙 B4, 2026-12-15) */
    @Column(name = "AI_MODEL_NM", length = 100)
    private String aiModelName;

    /** 추천을 만든 지시문 판(서버 글자 {@link ExpRoomCallbacks#PROMPT_FOLLOW_UP}. 2026-12-15). 미리 만든 추천(PREPARED)은 비운다 */
    @Column(name = "PROMPT_VER", length = 30)
    private String promptVersion;
}
