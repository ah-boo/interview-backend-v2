package com.interview.agentconfig;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 질문 준비(에이전트 1 : 1). 질문 준비 탭에서 질문 유형을 뺀 나머지: 공통 금지 질문과 질문 생성 설정.
 * 새 DB 구상의 표 `question_generation_setting`(`agent-db.md` 3.2). 기본 키가 에이전트 ID 다.
 * 화면이 둘을 따로 저장하고 "누가 언제"를 따로 보이므로 저장 칸이 둘씩 있다. 비우지 않는다: 관리자가 저장한 적이 없으면 사번 자리가 SYSTEM 이다(`agent-db.md` 2절 14번).
 */
@Entity
@Table(name = "question_generation_setting")
@Getter
@Setter
@NoArgsConstructor
public class QuestionGenerationSetting extends AuditedRow {

    @Id
    @Column(name = "agent_id", length = 20)
    private String agentId;

    /** 지원자 한 명에게 만드는 질문의 최대 수(1~10). */
    @Column(name = "max_question_count", nullable = false, columnDefinition = "number(2)")
    private int maxQuestions;

    /** 질문마다 붙이는 예상 꼬리 질문의 수(0~4). */
    @Column(name = "expected_follow_up_count", nullable = false, columnDefinition = "number(1)")
    private int maxFollowUps;

    /** 공통 금지 질문(이 에이전트의 모든 질문 유형에 쓴다). */
    @Column(name = "banned_question", length = 1000)
    private String ban;

    /** 질문 생성 설정을 마지막으로 저장한 사람(사번)과 때. */
    @Column(name = "question_setting_updated_by", nullable = false, length = 30)
    private String savedBy;

    @Column(name = "question_setting_updated_at", nullable = false)
    private LocalDateTime savedAt;

    /** 공통 금지 질문을 마지막으로 저장한 사람(사번)과 때. */
    @Column(name = "banned_question_updated_by", nullable = false, length = 30)
    private String banBy;

    @Column(name = "banned_question_updated_at", nullable = false)
    private LocalDateTime banAt;

    /** 질문 생성 설정을 관리자가 저장한 적이 없는가(화면은 "기본값"). */
    public boolean isSettingUntouched() {
        return SYSTEM.equals(savedBy);
    }

    /** 공통 금지 질문을 관리자가 저장한 적이 없는가. */
    public boolean isBanUntouched() {
        return SYSTEM.equals(banBy);
    }
}
