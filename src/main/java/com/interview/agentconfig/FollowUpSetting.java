package com.interview.agentconfig;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 면접 종류 하나의 꼬리 질문 추천 설정(면접 종류 1 : 1). 줄이 없으면 저장한 적이 없는 것이고 기본값을 쓴다. */
@Entity
@Table(name = "IV_FOLLOW_UP_SETTING", uniqueConstraints = @UniqueConstraint(name = "UK_IV_FUSETTING_KIND", columnNames = "INTERVIEW_KIND_ID"))
@Getter
@Setter
@NoArgsConstructor
public class FollowUpSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivFollowUpSettingSeq")
    @SequenceGenerator(name = "ivFollowUpSettingSeq", sequenceName = "IV_FOLLOW_UP_SETTING_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_KIND_ID", nullable = false)
    private Long interviewKindId;

    /** AI 에게 주는 지침. */
    @Lob
    @Column(name = "PROMPT_TEXT")
    private String prompt;

    /** 한 번에 추천할 꼬리 질문 수. */
    @Column(name = "RECOMMEND_COUNT", nullable = false)
    private int count;

    /** 면접에 고른 페르소나의 말투를 꼬리 질문에도 따르는가. */
    @Column(name = "IS_PERSONA_TONE", nullable = false)
    private boolean usePersonaTone;

    /** 금지 질문(면접 중 실시간 꼬리 질문에만 적용). */
    @Lob
    @Column(name = "BAN_TEXT")
    private String ban;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;
}
