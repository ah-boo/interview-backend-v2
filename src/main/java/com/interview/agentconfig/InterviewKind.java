package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 면접 종류(= 에이전트 하나). 유형({@link RecruitType}) 아래에 매달리고, 질문 유형 · 질문 생성 설정 · 꼬리 질문 설정 · 리포트 설정을 가진다.
 * 같은 유형 안에서 코드와 이름은 겹치지 않는다. 번호(ID)는 시퀀스라 지운 면접 종류의 것을 다시 쓰지 않는다.
 */
@Entity
@Table(name = "IV_INTERVIEW_KIND", uniqueConstraints = {
        @UniqueConstraint(name = "UK_IV_IKIND_CODE", columnNames = { "RECRUIT_TYPE_ID", "KIND_CODE" }),
        @UniqueConstraint(name = "UK_IV_IKIND_NAME", columnNames = { "RECRUIT_TYPE_ID", "NAME" }) })
@Getter
@Setter
@NoArgsConstructor
public class InterviewKind {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivInterviewKindSeq")
    @SequenceGenerator(name = "ivInterviewKindSeq", sequenceName = "IV_INTERVIEW_KIND_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "RECRUIT_TYPE_ID", nullable = false)
    private Long recruitTypeId;

    /**
     * 면접 종류 코드. 경력은 관리자가 적고(채용 시스템이 면접 일정에 주는 값), 신입은 시스템이 KIND{id} 로 붙인다.
     * 신입은 번호를 받은 뒤에 코드를 채우므로 컬럼에 NOT NULL 을 걸지 않는다.
     */
    @Column(name = "KIND_CODE", length = 30)
    private String code;

    @Column(name = "NAME", nullable = false, length = 100)
    private String name;

    /** 면접 AI 사용 여부(녹음 · 실시간 꼬리 질문 · AI 리포트). */
    @Column(name = "IS_LIVE_ENABLED", nullable = false)
    private boolean liveEnabled;

    /** 사용 여부. 켜져 있는 면접 종류마다 지원자의 질문을 만든다. */
    @Column(name = "IS_ENABLED", nullable = false)
    private boolean enabled;

    /** 사용 여부를 켠 적이 있는가. */
    @Column(name = "IS_EVER_USED", nullable = false)
    private boolean everUsed;

    /** 유형 안의 순서(더한 순서). */
    @Column(name = "SORT_NO", nullable = false)
    private int sortNo;
}
