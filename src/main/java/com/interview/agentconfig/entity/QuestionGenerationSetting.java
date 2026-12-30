package com.interview.agentconfig.entity;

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
 * 새 DB 구상의 표 `ITV_QST_GEN_SET`(`agent-db.md` 3.2). 기본 키가 에이전트 ID 다.
 * 화면이 둘을 따로 저장하고 "누가 언제"를 따로 보이므로 저장 칸이 둘씩 있다. 비우지 않는다: 관리자가 저장한 적이 없으면 사번 자리가 SYSTEM 이다(`agent-db.md` 2절 14번).
 */
@Entity
@Table(name = "ITV_QST_GEN_SET")
@Getter
@Setter
@NoArgsConstructor
public class QuestionGenerationSetting extends AuditedRow {

    @Id
    @Column(name = "AGENT_ID", length = 20)
    private String agentId;

    /** 질문의 최대 수(신입 1~10 · 경력 1~20. 2026-12-29). 신입은 사용 중인 질문 유형마다 만드는 수(2026-12-28), 경력은 면접 종류 하나의 전체 수. */
    @Column(name = "MAX_QST_CNT", nullable = false, columnDefinition = "number(2)")
    private int maxQuestions;

    /** 질문마다 붙이는 예상 꼬리 질문의 수(0~4). */
    @Column(name = "EXPT_FLW_CNT", nullable = false, columnDefinition = "number(1)")
    private int maxFollowUps;

    /** 공통 금지 질문(이 에이전트의 모든 질문 유형에 쓴다). */
    @Column(name = "BAN_QST", length = 1000)
    private String ban;

    /**
     * 관리자가 저장한 적이 없는가(화면은 "기본값"). 2026-12-14 생성 설정 · 공통 금지 질문을 한 탭에서 저장하므로 따로 남기던 칸 넷을 없애고
     * 끝 다섯 칸(수정아이디 · 수정일)으로 본다(12/14 DB 설계 ITV_AGENT_MST.md 2절 3).
     */
    public boolean isUntouched() {
        return SYSTEM.equals(getUpdatedBy());
    }
}
