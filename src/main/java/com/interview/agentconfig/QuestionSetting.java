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

/**
 * 면접 종류 하나의 질문 생성 설정과 공통 금지 질문(면접 종류 1 : 1).
 * 줄이 없거나 숫자가 비어 있으면 아직 저장한 적이 없는 것이고, 그때는 처음 값(app.agent-config.*)을 쓴다.
 */
@Entity
@Table(name = "IV_QUESTION_SETTING", uniqueConstraints = @UniqueConstraint(name = "UK_IV_QSETTING_KIND", columnNames = "INTERVIEW_KIND_ID"))
@Getter
@Setter
@NoArgsConstructor
public class QuestionSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivQuestionSettingSeq")
    @SequenceGenerator(name = "ivQuestionSettingSeq", sequenceName = "IV_QUESTION_SETTING_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "INTERVIEW_KIND_ID", nullable = false)
    private Long interviewKindId;

    /** 지원자 한 명에게 만드는 질문의 최대 수. null 이면 처음 값. */
    @Column(name = "MAX_QUESTIONS")
    private Integer maxQuestions;

    /** 질문마다 붙이는 예상 꼬리 질문의 최대 수. null 이면 처음 값. */
    @Column(name = "MAX_FOLLOW_UPS")
    private Integer maxFollowUps;

    /** 기본 페르소나(persona.Persona 의 ID). null 이면 페르소나 없음. */
    @Column(name = "PERSONA_ID", length = 20)
    private String personaId;

    /** 질문 생성 설정을 마지막으로 저장한 때와 사람. */
    @Column(name = "SAVED_AT")
    private LocalDateTime savedAt;

    @Column(name = "SAVED_BY", length = 100)
    private String savedBy;

    /** 공통 금지 질문(이 면접 종류의 모든 질문 유형에 적용). */
    @Lob
    @Column(name = "BAN_TEXT")
    private String ban;

    @Column(name = "BAN_AT")
    private LocalDateTime banAt;

    @Column(name = "BAN_BY", length = 100)
    private String banBy;
}
