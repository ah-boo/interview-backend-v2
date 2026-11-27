package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

import com.interview.recruitment.Track;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 유형(구분 아래의 지원자 유형. 예: 신입의 공채, 경력의 기업경력). 관리자가 더하지 않는 정해진 값이다.
 * 유형 하나에 면접 종류({@link InterviewKind}) 여러 개가 매달린다.
 */
@Entity
@Table(name = "IV_RECRUIT_TYPE", uniqueConstraints = @UniqueConstraint(name = "UK_IV_RECRUIT_TYPE", columnNames = { "TRACK",
        "TYPE_CODE" }))
@Getter
@Setter
@NoArgsConstructor
public class RecruitType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ivRecruitTypeSeq")
    @SequenceGenerator(name = "ivRecruitTypeSeq", sequenceName = "IV_RECRUIT_TYPE_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "TRACK", nullable = false, length = 20)
    private Track track;

    /** 유형 코드(OPEN, INTERN, CAREER ...). (TRACK, TYPE_CODE)는 겹치지 않는다. */
    @Column(name = "TYPE_CODE", nullable = false, length = 30)
    private String code;

    @Column(name = "NAME", nullable = false, length = 100)
    private String name;

    /** 구분 안의 순서. ORDER 는 Oracle 예약어라 컬럼 이름은 SORT_NO. */
    @Column(name = "SORT_NO", nullable = false)
    private int sortNo;

    @Column(name = "IS_ENABLED", nullable = false)
    private boolean enabled;
}
