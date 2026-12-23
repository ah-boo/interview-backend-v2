package com.interview.experienced.room.entity;

import java.time.LocalDateTime;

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
import com.interview.experienced.room.service.ExpRoomService;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 경력 면접 한 건(면접ID)의 방 하나. 새 DB 구상의 표 `ITV_EXP_INTV_SESS`(`docs/db-v2/20261204/experienced-db.md` 3.17절. 2026-12-05).
 * 방 id(`ERM…`)를 화면 · Agent 가 그대로 쓴다(API 명세 17장. {@link ExpRoomService}). 면접 하나에 방 하나다(코드가 지킨다).
 */
@Entity
@Table(name = "ITV_EXP_INTV_SESS", indexes = @Index(name = "IX_ITV_EXP_INTV_SESS_01", columnList = "INTV_ID"))
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewSession extends AuditedRow {

    public static final String CREATED = "CREATED";
    public static final String LIVE = "LIVE";
    public static final String ENDED = "ENDED";

    @Id
    @GeneratedValue(generator = "expInterviewSessionId")
    @GenericGenerator(name = "expInterviewSessionId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "ITV_EXP_SEQ"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "ERM") })
    @Column(name = "INTV_SESS_ID", length = 20)
    private String id;

    /** 어느 면접의 방인가 → ITV_EXP_INTV_SCHD.INTV_ID */
    @Column(name = "INTV_ID", nullable = false, length = 20)
    private String interviewId;

    /** CREATED(열었지만 시작 전) · LIVE(진행 중) · ENDED(끝남) */
    @Column(name = "SESS_STAT", nullable = false, length = 20)
    private String sessionStatus;

    /** 마이크를 맡은 면접위원의 사번. 지금은 Agent 만 알고 있어 비어 있다 */
    @Column(name = "MAIN_INTVR_ID", length = 75)
    private String mainInterviewerId;

    /** 받아 적기에 쓴 음성 인식 모델 이름(면접 뒤 다시 받아 적은 모델) */
    @Column(name = "STT_MODEL_NM", length = 100)
    private String speechRecognitionModelName;

    @Column(name = "STRT_DT")
    private LocalDateTime startedAt;

    /** 시작을 누른 면접위원의 사번(`ExpRoomService.start`) */
    @Column(name = "STRT_ID", length = 75)
    private String startedBy;

    @Column(name = "END_DT")
    private LocalDateTime endedAt;

    /** 끝내기를 누른 면접위원의 사번 */
    @Column(name = "END_ID", length = 75)
    private String endedBy;
}
