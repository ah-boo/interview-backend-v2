package com.interview.newgrad.schedule.entity;


import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 지원자 일정(지원자 한 명이 면접 종류마다 어느 조의 몇 번째인지). 새 DB 구상의 표 `ITV_NEW_APLCNT_SCHD`
 * (`docs/db-v2/20261204/new-grad-schedule-db.md` 3.2절. 2026-12-05). 지원자 일정 파일과 화면의 조 고치기가 채운다.
 * 신입 지원자 표에 없는 접수번호도 받는다. 파일의 부문 · 직군 · 전공계열은 저장하지 않는다(신입 지원자 표에 있다).
 */
@Entity
@Table(name = "ITV_NEW_APLCNT_SCHD", indexes = @Index(name = "IX_ITV_NEW_APLCNT_SCHD_01", columnList = "RECRT_ID, INTV_TYPE_CD, GRP_CD, INTV_SEQ"))
@IdClass(NewGradApplicantScheduleKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradApplicantSchedule extends AuditedRow implements Persistable<NewGradApplicantScheduleKey> {

    /** 채용 시즌 → ITV_NEW_RECRT_MST.RECRT_ID */
    @Id
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 면접 종류 코드 PERSONALITY(임원면접) · JOB(기술면접). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다. */
    @Id
    @Column(name = "INTV_TYPE_CD", length = 30)
    private String interviewKindCode;

    /** 접수번호. 지원자는 면접 종류마다 한 조에만 든다. */
    @Id
    @Column(name = "APLCNT_NO", length = 20)
    private String applicantNumber;

    /** 평가위원조 코드 */
    @Column(name = "GRP_CD", nullable = false, length = 30)
    private String groupCode;

    /** 조 안의 순번(1부터). 파일의 "평가조". 조 안에서 겹치지 않는다. */
    @Column(name = "INTV_SEQ", nullable = false, columnDefinition = "number(5)")
    private Integer interviewOrder;

    /** 시각: 파일의 글자 "오전" · "오후" 그대로. 화면에는 내지 않고 엑셀로 돌려줄 때 쓴다. */
    @Column(name = "TIME_SLOT", length = 10)
    private String timeSlot;

    /** 파일에 적힌 이름. 신입 지원자 표에 그 접수번호가 없을 때만 쓴다. 조 고치기로 넣은 지원자는 비어 있다. */
    @Column(name = "FILE_APLCNT_NM", length = 50)
    private String fileApplicantName;

    /** 파일에 적힌 이름 암호문. 사내에서 암호화를 붙일 때 채운다(지금은 늘 비어 있다. docs/db-naming-rule.md 2.6절) */
    @Column(name = "FILE_APLCNT_NM_ENC", length = 300)
    private String fileApplicantNameEncrypted;

    /** 파일에 적힌 이름 해시. 같은 값을 찾을 때 쓴다(지금은 늘 비어 있다) */
    @Column(name = "FILE_APLCNT_NM_HASH", length = 300)
    private String fileApplicantNameHash;

    /** 아직 DB 에 없는 줄인가(서버가 만든 줄). DB 에서 읽은 줄은 false. 키를 서버가 정하므로 저장할 때 먼저 읽어 보지 않게 한다. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradApplicantScheduleKey getId() {
        return new NewGradApplicantScheduleKey(recruitmentId, interviewKindCode, applicantNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
