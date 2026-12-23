package com.interview.experienced.schedule.entity;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Index;
import javax.persistence.Table;
import javax.persistence.Transient;

import org.hibernate.annotations.DynamicUpdate;
import org.springframework.data.domain.Persistable;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 경력 면접 일정 × 면접위원. 새 DB 구상의 표 `ITV_EXP_INTV_SCHD_INTVR`(`docs/db-v2/20261204/experienced-db.md` 3.12절. 2026-12-05).
 * 이름 · 부서는 저장하지 않고 사내 사람 정보에서 찾는다(없으면 `-`). 다시 불러오면 빠진 사람은 줄을 실제로 지우고, 새 사람은 넣고, 남는 사람의 줄은 그대로 둔다.
 * 고칠 때 바뀐 칸만 보낸다(@DynamicUpdate): 불러오기가 녹스아이디를 고치는 사이에 면접 방에 들어온 사람의 참석을 덮지 않는다.
 */
@Entity
@DynamicUpdate
@Table(name = "ITV_EXP_INTV_SCHD_INTVR", indexes = @Index(name = "IX_ITV_EXP_INTV_SCHD_INTVR_01", columnList = "USR_ID"))
@IdClass(ExpInterviewScheduleInterviewerKey.class)
@Getter
@Setter
@NoArgsConstructor
public class ExpInterviewScheduleInterviewer extends AuditedRow implements Persistable<ExpInterviewScheduleInterviewerKey> {

    /** 어느 일정인가 → ITV_EXP_INTV_SCHD.INTV_ID */
    @Id
    @Column(name = "INTV_ID", length = 20)
    private String interviewId;

    /** 면접위원 사용자 ID(녹스아이디 → 사내 USERS.KNOX_ID. 2026-12-19 KNOX_ID 칸은 이 칸과 같은 값이라 지웠다) */
    @Id
    @Column(name = "USR_ID", length = 75)
    private String userId;

    /** 참석 여부(2026-12-17). 면접일에 면접 방에 들어오면 서버가 true 로 바꾼다. null = 아직 들어오지 않음(불참이 아니다). false 는 쓰지 않는다(DB 의 CHECK 가 막는다). */
    @Convert(converter = YnConverter.class)
    @Column(name = "ATND_YN", length = 1)
    private Boolean attended;

    /**
     * 마지막 참석 일시(2026-12-18). 참석한 면접위원의 화면이 면접일에 면접 방에서 마지막으로 "지금 있다"고 알린 때. 이때부터 정해 둔 시간 안이면 접속 중이다
     * ({@link com.interview.common.Presence}). 참석이 비어 있으면 이것도 비어 있다. 이 칸만 바꿀 때는 수정아이디 · 수정일을 바꾸지 않는다.
     */
    @Column(name = "LAST_ATND_DT")
    private java.time.LocalDateTime lastAttendedAt;

    @Transient
    private boolean fresh;

    @Override
    public ExpInterviewScheduleInterviewerKey getId() {
        return new ExpInterviewScheduleInterviewerKey(interviewId, userId);
    }

    @Override
    public boolean isNew() {
        return fresh;
    }
}
