package com.interview.agentconfig;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.common.DatedIdGenerator;
import com.interview.common.YnConverter;
import com.interview.recruitment.Track;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 에이전트(= 면접 종류 하나). 새 DB 구상의 표 `agent` 를 따른다(`docs/db-v2/20261204/agent-db.md` 3.1. 2026-12-05 옮김).
 * 구분 → 유형 → 면접 종류 여러 개. 질문 준비 · 꼬리 질문 추천 · 리포트 작성 설정을 한 줄씩 가진다(같은 `agent_id`).
 *
 * <p>- ID 는 글자다: AGT + 만든 날짜 8자리 + 공용 시퀀스 번호 8자리({@link DatedIdGenerator}).
 * <br>- 유형은 표가 아니라 코드다(코드 그룹 `APPLICANT_TYPE`). 유형이 구분을 정하므로 `track` 은 겹친 값이고 목록을 나누는 데 쓴다.
 * <br>- 같은 유형의 지우지 않은 면접 종류끼리 코드와 이름이 겹치지 않는다. 설계는 함수 유니크 인덱스로 막는데 JPA 와 H2 로는 적을 수 없어
 * 서버 검사({@link AgentConfigService})만 있다.
 */
@Entity
@Table(name = "agent", indexes = @Index(name = "agent_applicant_type_sort_order_index", columnList = "applicant_type, sort_order"))
@Getter
@Setter
@NoArgsConstructor
public class Agent extends AuditedRow {

    @Id
    @GeneratedValue(generator = "agentId")
    @GenericGenerator(name = "agentId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "common_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "AGT") })
    @Column(name = "agent_id", length = 20)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "track", nullable = false, length = 20)
    private Track track;

    /** 유형 코드(OPEN, INTERN, CAREER ...). */
    @Column(name = "applicant_type", nullable = false, length = 30)
    private String applicantType;

    /** 면접 종류 코드. 경력은 관리자가 적고(채용 시스템이 면접 일정에 주는 값), 신입은 시스템이 KIND_ + ID 의 날짜 · 번호 16자리로 붙인다. */
    @Column(name = "interview_kind_code", nullable = false, length = 30)
    private String code;

    @Column(name = "interview_kind_name", nullable = false, length = 100)
    private String name;

    /** 유형 안의 순서(1부터). 더하면 맨 뒤. */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** 면접 AI 사용 여부(녹음 · 실시간 꼬리 질문 · AI 리포트). */
    @Convert(converter = YnConverter.class)
    @Column(name = "is_ai_enabled", nullable = false, length = 1)
    private Boolean liveEnabled = Boolean.FALSE;

    /** 사용 여부. 켜져 있는 면접 종류마다 지원자의 질문을 만든다. 새로 더하면 N. */
    @Convert(converter = YnConverter.class)
    @Column(name = "is_enabled", nullable = false, length = 1)
    private Boolean enabled = Boolean.FALSE;

    /** 사용 여부를 켠 적이 있는가. 켜면 Y 가 되고 다시 N 이 되지 않는다. */
    @Convert(converter = YnConverter.class)
    @Column(name = "has_been_enabled", nullable = false, length = 1)
    private Boolean everUsed = Boolean.FALSE;

    public boolean isLiveEnabled() {
        return Boolean.TRUE.equals(liveEnabled);
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean isEverUsed() {
        return Boolean.TRUE.equals(everUsed);
    }
}
