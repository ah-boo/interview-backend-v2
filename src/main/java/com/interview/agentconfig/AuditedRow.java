package com.interview.agentconfig;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.MappedSuperclass;

import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.Setter;

/**
 * 새 DB 구상(`docs/db-v2/20261204/`)의 표가 모두 갖는 끝 다섯 칸: 삭제 유무와 등록 · 수정 네 칸.
 * - 지우면 줄을 지우지 않고 삭제 유무를 Y 로 바꾼다. 지운 사람 · 때는 수정아이디 · 수정일에 남는다.
 * - 등록 · 수정 네 칸은 비우지 않는다. 처음 넣을 때 수정 칸은 등록 칸과 같다. 서버가 넣은 줄은 SYSTEM 이다.
 */
@MappedSuperclass
@Getter
@Setter
public abstract class AuditedRow {

    /** 서버가 넣은 줄(처음 값, 기본값으로 채운 설정)의 등록아이디 · 수정아이디. */
    public static final String SYSTEM = "SYSTEM";

    @Convert(converter = YnConverter.class)
    @Column(name = "is_deleted", nullable = false, length = 1)
    private Boolean deleted = Boolean.FALSE;

    /** 등록아이디(사번). */
    @Column(name = "created_by", nullable = false, length = 30)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 수정아이디(사번). 마지막으로 고친(지우기 포함) 사람. */
    @Column(name = "updated_by", nullable = false, length = 30)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public boolean isDeleted() {
        return Boolean.TRUE.equals(deleted);
    }

    /** 처음 넣을 때: 등록 칸과 수정 칸을 같은 값으로 채운다. */
    public void stamp(String who, LocalDateTime now) {
        this.createdBy = who;
        this.createdAt = now;
        this.updatedBy = who;
        this.updatedAt = now;
    }

    /** 고칠 때: 수정 칸만 바꾼다. */
    public void touch(String who, LocalDateTime now) {
        this.updatedBy = who;
        this.updatedAt = now;
    }

    /** 지울 때: 지움 표시하고 지운 사람 · 때를 수정 칸에 남긴다. */
    public void remove(String who, LocalDateTime now) {
        this.deleted = Boolean.TRUE;
        touch(who, now);
    }

    /** 서버가 기본값으로 채운 뒤 사람이 고친 적이 없는 줄인가. */
    public boolean isUntouched() {
        return SYSTEM.equals(updatedBy);
    }
}
