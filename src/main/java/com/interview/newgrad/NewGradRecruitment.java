package com.interview.newgrad;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import com.interview.agentconfig.AuditedRow;
import com.interview.common.DatedIdGenerator;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 채용 시즌(신입 채용 한 번. 예 "2026년 하반기 신입 채용"). 새 DB 구상의 표 `new_grad_recruitment`
 * (`docs/db-v2/20261204/new-grad-db.md` 3.1절. 2026-12-05). 신입의 지원자 · 일정 · 질문이 이 시즌에 속한다.
 *
 * <p>- ID 는 글자다: NGR + 만든 날짜 8자리 + 신입용 시퀀스 번호 8자리({@link DatedIdGenerator}).
 * <br>- 상태: READY(준비 중) → OPEN(진행 중. 기본사항을 처음 올릴 때) → CLOSED(마감). 다시 열기는 없다.
 * <br>- 마감일 `closed_at` 은 마감한 때가 아니라 "마지막 면접일 + 3일"이다(면접 일정을 새 표로 옮길 때부터 채운다).
 * <br>- 지우면 줄을 지우지 않고 `is_deleted` 를 Y 로 바꾼다. 지우지 않은 시즌끼리 이름이 겹치지 않는다
 * (설계는 함수 유니크 인덱스로 막는데 JPA 와 H2 로는 적을 수 없어 서버 검사만 있다. {@link NewGradSeasonService}).
 */
@Entity
@Table(name = "new_grad_recruitment", indexes = @Index(name = "new_grad_recruitment_status_closed_at_index", columnList = "status, closed_at"))
@Getter
@Setter
@NoArgsConstructor
public class NewGradRecruitment extends AuditedRow {

    public static final String READY = "READY";
    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    @Id
    @GeneratedValue(generator = "newGradRecruitmentId")
    @GenericGenerator(name = "newGradRecruitmentId", strategy = DatedIdGenerator.STRATEGY, parameters = {
            @Parameter(name = "sequence_name", value = "new_grad_sequence"),
            @Parameter(name = "increment_size", value = "1"),
            @Parameter(name = DatedIdGenerator.PREFIX, value = "NGR") })
    @Column(name = "recruitment_id", length = 20)
    private String id;

    /** 채용 시즌 이름. 지우지 않은 시즌끼리 겹치지 않는다. */
    @Column(name = "recruitment_name", nullable = false, length = 60)
    private String name;

    /** 연도(2000 ~ 2100). */
    @Column(name = "recruitment_year", nullable = false, columnDefinition = "number(4)")
    private Integer year;

    /** 반기 H1(상반기) · H2(하반기). */
    @Column(name = "recruitment_half", nullable = false, length = 2)
    private String half;

    /**
     * 신입 유형(코드 그룹 APPLICANT_TYPE 의 신입 코드: OPEN · INTERN · SCHOLARSHIP). 만들 때 꼭 고르고 바꾸지 않는다
     * (2026-12-14 사용자 결정 "채용 시즌 등록 팝업에 유형을 등록할 수 있게" · "중복선택이 불가하게". 설계 `docs/20261214/new-grad-applicant.md` 4.1).
     * 표의 CHECK 는 두지 않고 코드로 검사한다. 그 시즌 지원자 모두의 유형이다(지원자 표의 유형 칸은 없앴다. 2026-12-14).
     */
    @Column(name = "applicant_type", nullable = false, length = 30)
    private String applicantType;

    /** 상태 READY · OPEN · CLOSED. */
    @Column(name = "status", nullable = false, length = 20)
    private String status = READY;

    /** 마감일: 이 시즌의 마지막 면접일 + 3일. 면접 일정이 없으면 비어 있다. */
    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    /** 예약한 "확인 필요 모두 다시 만들기"를 시작할 때. 예약이 없으면 세 칸이 모두 비어 있다(질문 만들기를 새 표로 옮길 때부터 쓴다). */
    @Column(name = "regeneration_scheduled_at")
    private LocalDateTime regenerationScheduledAt;

    @Column(name = "regeneration_requested_at")
    private LocalDateTime regenerationRequestedAt;

    @Column(name = "regeneration_requested_by", length = 30)
    private String regenerationRequestedBy;

    public boolean isClosed() {
        return CLOSED.equals(status);
    }
}
