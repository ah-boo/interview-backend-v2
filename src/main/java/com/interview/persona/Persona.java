package com.interview.persona;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 페르소나(API 명세 2.12). 면접위원이 질문을 다시 만들 때 고르는, 이미 만든 질문을 어떻게 물을지 바꾸는 규칙이다.
 * 새 DB 구상의 표 `persona` 를 따른다(`docs/db-v2/20261204/persona-db.md`. 2026-12-05 옮김).
 *
 * <p>- ID 는 글자다: PSN + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리({@link DatedIdGenerator}).
 * <br>- 지우면 줄을 지우지 않고 삭제 유무를 Y 로 바꾼다. 지운 것은 어느 목록에도 나오지 않는다.
 * <br>- 이름은 지우지 않은 것끼리만 겹치지 않는다. 설계는 이것을 함수 유니크 인덱스로 막는데(`persona_persona_name_unique`),
 * JPA 와 H2 로는 그 인덱스를 적을 수 없어 엔티티에는 유니크 제약이 없다. 서버 검사({@link PersonaService})가 먼저 막는다.
 * <br>- `badge_tone` 은 배지 색 코드(NAVY 등. 코드 관리의 "배지 색" 그룹 {@link com.interview.code.CodeService#BADGE_COLOR} 의 코드 값)다.
 * <br>- 등록 · 수정 네 칸은 비우지 않는다. 서버가 넣은 처음 값의 등록아이디는 SYSTEM 이고, 처음 넣을 때 수정 칸은 등록 칸과 같다.
 */
@Entity
@Table(name = "persona")
@Getter
@Setter
@NoArgsConstructor
public class Persona {

    /** 서버가 넣은 줄의 등록아이디 · 수정아이디. */
    public static final String SYSTEM = "SYSTEM";

    @Id
    @GeneratedValue(generator = "personaId")
    @GenericGenerator(name = "personaId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "PSN") })
    @Column(name = "persona_id", length = 20)
    private String id;

    @Column(name = "persona_name", nullable = false, length = 100)
    private String name;

    /** 설명. 면접위원이 페르소나를 고를 때 보는 문장. */
    @Column(name = "description", nullable = false, length = 1000)
    private String description;

    /** 면접 스타일. AI 에게 그대로 주는 지시문("~를 묻고, ~하면 ~를 다시 묻는다"). */
    @Column(name = "interview_style", nullable = false, length = 1000)
    private String interviewStyle;

    /** 질문 길이: SHORT · MEDIUM · LONG. */
    @Column(name = "question_length", nullable = false, length = 10)
    private String questionLength;

    /** 꼬리 질문 가이드(경우별 여러 줄). */
    @Column(name = "follow_up_guide", length = 1000)
    private String followUpGuide;

    /** 이 페르소나만의 지침. */
    @Column(name = "guard_rule", length = 1000)
    private String guard;

    /** 이름 배지의 색 코드(NAVY 등). 코드 값과 같은 30자다. */
    @Column(name = "badge_tone", nullable = false, length = 30)
    private String tone;

    @Convert(converter = YnConverter.class)
    @Column(name = "is_enabled", nullable = false, length = 1)
    private Boolean enabled;

    /** 삭제 유무. Y 면 지운 페르소나다. 지운 사람 · 때는 수정아이디 · 수정일에 남는다. */
    @Convert(converter = YnConverter.class)
    @Column(name = "is_deleted", nullable = false, length = 1)
    private Boolean deleted = Boolean.FALSE;

    /** 등록아이디(사번). 서버가 넣은 처음 값은 SYSTEM. */
    @Column(name = "created_by", nullable = false, length = 30)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 수정아이디(사번). 마지막으로 고친(끄기 · 지우기 포함) 사람. 처음 넣을 때는 등록아이디와 같다. */
    @Column(name = "updated_by", nullable = false, length = 30)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isDeleted() {
        return Boolean.TRUE.equals(deleted);
    }
}
