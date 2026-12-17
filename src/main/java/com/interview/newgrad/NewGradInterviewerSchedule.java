package com.interview.newgrad;


import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 면접위원 일정(면접위원 한 명이 면접 종류마다 어느 조에 들었는지). 새 DB 구상의 표 `ITV_NEW_INTVR_SCHD`
 * (`docs/db-v2/20261204/new-grad-schedule-db.md` 3.3절. 2026-12-05). 면접위원 파일과 화면의 조 고치기가 채운다.
 * 한 면접위원이 여러 조에 들 수 있다. 이름 · 부서는 저장하지 않고 사내 사람 정보에서 읽는다(파일의 구분 · 회사명 · 최종로그아웃 · 마감여부도 저장하지 않는다).
 */
@Entity
@Table(name = "ITV_NEW_INTVR_SCHD", indexes = @Index(name = "IX_ITV_NEW_INTVR_SCHD_01", columnList = "EMP_NO"))
@IdClass(NewGradInterviewerScheduleKey.class)
@Getter
@Setter
@NoArgsConstructor
public class NewGradInterviewerSchedule extends AuditedRow implements Persistable<NewGradInterviewerScheduleKey> {

    /** 채용 시즌 → ITV_NEW_RECRT_MST.RECRT_ID */
    @Id
    @Column(name = "RECRT_ID", length = 20)
    private String recruitmentId;

    /** 면접 종류 코드 PERSONALITY(인성 면접) · JOB(직무 면접). 파일 안의 열이 아니라 파일을 넣은 칸이 정한다. */
    @Id
    @Column(name = "INTV_TYPE_CD", length = 30)
    private String interviewKindCode;

    /** 평가위원조 코드 */
    @Id
    @Column(name = "GRP_CD", length = 30)
    private String groupCode;

    /** 사번 → 사내 USERS.EMP_NO(외래 키 없음) */
    @Id
    @Column(name = "EMP_NO", length = 30)
    private String employeeNumber;

    /** 녹스아이디 */
    @Column(name = "KNOX_ID", length = 50)
    private String knoxId;

    /** 참석 여부(2026-12-17). 면접일에 조 면접 화면에 들어오면 서버가 true 로 바꾼다. null = 아직 들어오지 않음(불참이 아니다). false 는 쓰지 않는다(DB 의 CHECK 가 막는다). */
    @Convert(converter = YnConverter.class)
    @Column(name = "ATND_YN", length = 1)
    private Boolean attended;

    /** 아직 DB 에 없는 줄인가(서버가 만든 줄). DB 에서 읽은 줄은 false. 키를 서버가 정하므로 저장할 때 먼저 읽어 보지 않게 한다. */
    @Transient
    private boolean fresh;

    @Override
    public NewGradInterviewerScheduleKey getId() {
        return new NewGradInterviewerScheduleKey(recruitmentId, interviewKindCode, groupCode, employeeNumber);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
