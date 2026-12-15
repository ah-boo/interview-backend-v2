package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 꼬리 질문 추천 설정(에이전트 1 : 1). 새 DB 구상의 표 `follow_up_setting`(`agent-db.md` 3.4). 기본 키가 에이전트 ID 다.
 * 면접 AI 를 쓰지 않는 에이전트도 줄을 가진다. 서버가 기본값으로 채운 줄(수정아이디 SYSTEM)은 "저장한 적 없음"이다.
 */
@Entity
@Table(name = "follow_up_setting")
@Getter
@Setter
@NoArgsConstructor
public class FollowUpSetting extends AuditedRow {

    @Id
    @Column(name = "agent_id", length = 20)
    private String agentId;

    /** AI 에게 주는 지침. */
    @Lob
    @Column(name = "generation_guide", nullable = false)
    private String prompt;

    /** 한 번에 추천할 꼬리 질문 수(1~3). */
    @Column(name = "recommendation_count", nullable = false, columnDefinition = "number(1)")
    private int count;

    /** 금지 질문(면접 중 실시간 꼬리 질문에만 쓴다). */
    @Column(name = "banned_question", length = 1000)
    private String ban;
}
