package com.interview.briefing;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GenRequestRepository extends JpaRepository<GenRequest, String> {

    /** 그 결과 줄을 만드는 요청 가운데 아직 끝나지 않은 것(가장 최근 것부터). */
    List<GenRequest> findByTargetIdAndStatusInAndDeletedFalseOrderByCreatedAtDescIdDesc(String targetId, Collection<String> statuses);

    /**
     * 때가 된 기다리는 줄. 조각 줄이 지원자 줄보다 먼저다: 시작한 지원자의 남은 조각을 다 돌린 뒤에 다음 지원자를 시작한다(급이 더 높은 지원자 줄도
     * 기다린다. 2026-12-29 실제 시험: 예약 18명이 먼저 도는 동안 자동 생성이 시작한 지원자의 인성 질문이 "만드는 중"으로 남았다). 그 안에서는 급한 것부터.
     */
    @Query("select r from GenRequest r where r.deleted = false and r.status = 'PENDING' and r.startAt <= :now"
            + " order by case when r.requestType = 'APPLICANT' then 1 else 0 end, r.priority, r.startAt, r.createdAt, r.id")
    List<GenRequest> findDue(@Param("now") LocalDateTime now, Pageable page);

    /** 그 급한 정도에서, 방금 돌린 줄과 같은 지원자의 남은 조각 줄. */
    GenRequest findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackAndApplicantNumberAndRequestTypeNotAndDeletedFalseOrderByCreatedAtAscIdAsc(
            String status, LocalDateTime now, Integer priority, String track, String applicantNumber, String requestType);

    /** 그 급한 정도에서, 방금 돌린 쪽이 아닌 구분의 조각 줄. */
    GenRequest findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackNotAndRequestTypeNotAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
            String status, LocalDateTime now, Integer priority, String track, String requestType);

    /** 그 급한 정도에서, 방금 돌린 쪽이 아닌 구분의 지원자 줄. */
    GenRequest findFirstByStatusAndStartAtLessThanEqualAndPriorityAndTrackNotAndRequestTypeAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
            String status, LocalDateTime now, Integer priority, String track, String requestType);

    /** 그 구분 · 그 급한 정도의 때가 된 줄(그 종류)을 앞에 온 순서로. */
    List<GenRequest> findByStatusAndStartAtLessThanEqualAndPriorityAndTrackAndRequestTypeAndDeletedFalseOrderByStartAtAscCreatedAtAscIdAsc(
            String status, LocalDateTime now, Integer priority, String track, String requestType);

    /** 그 지원자의 그 종류 · 상태의 줄(지원자 줄이 이미 기다리는지 볼 때). */
    List<GenRequest> findByTrackAndApplicantNumberAndRequestTypeAndStatusAndDeletedFalse(String track, String applicantNumber, String requestType,
            String status);

    /** 그 시즌에서 그 길로 들어온 그 종류 · 상태의 줄(예약 보기 · 취소 · 차례로 만드는 중인지). */
    List<GenRequest> findByTrackAndRecruitmentIdAndRequestTypeAndCauseAndStatusInAndDeletedFalse(String track, String recruitmentId,
            String requestType, String cause, Collection<String> statuses);

    List<GenRequest> findByTrackAndRecruitmentIdAndRequestTypeAndStatusAndDeletedFalse(String track, String recruitmentId, String requestType,
            String status);

    /** 그 시즌에 그 길로 들어와 기다리는 줄이 있는가(저녁 자동 생성이 그 시즌을 다시 살필지). */
    boolean existsByTrackAndRecruitmentIdAndRequestTypeAndCauseAndStatusAndDeletedFalse(String track, String recruitmentId, String requestType,
            String cause, String status);

    /** 때가 된 그 종류의 기다리는 줄(급한 것부터). 고른 질문만 다시 만들기처럼 한 서버만 돌릴 수 있는 줄을 찾을 때. */
    List<GenRequest> findByStatusAndStartAtLessThanEqualAndRequestTypeAndDeletedFalseOrderByPriorityAscStartAtAscCreatedAtAscIdAsc(String status,
            LocalDateTime now, String requestType);

    /** 그때(from ~ to)에 돌리는 중이라고 적은 줄 수: 살아 있는 서버(이 서버 포함)가 지금 돌리는 줄이다. */
    long countByStatusAndLastAttemptedAtBetweenAndDeletedFalse(String status, LocalDateTime from, LocalDateTime to);

    /**
     * 기다리는 줄을 그만둔다(취소 · 다시 누름). 아직 기다리는 줄일 때만 바꾼다: 읽은 뒤 그 사이에 줄을 꺼내는 곳이 가져갔으면 0 이고 그 줄은 그대로 돈다.
     * 부르는 쪽의 트랜잭션 안에서 돌아서 읽어 둔 엔티티를 비우지 않는다.
     */
    @Modifying
    @Query("update GenRequest r set r.status = 'SKIPPED', r.failureReason = :reason, r.endedAt = :now, r.updatedBy = :who, r.updatedAt = :now"
            + " where r.id = :id and r.deleted = false and r.status = 'PENDING'")
    int skipPending(@Param("id") String id, @Param("reason") String reason, @Param("who") String who, @Param("now") LocalDateTime now);

    /** 그 길로 들어와 기다리는 지원자 줄을 모두 그만둔다(서버가 뜰 때 저녁 자동 생성이 꺼져 있으면). */
    @Modifying
    @Query("update GenRequest r set r.status = 'SKIPPED', r.failureReason = :reason, r.endedAt = :now, r.updatedBy = 'SYSTEM', r.updatedAt = :now"
            + " where r.deleted = false and r.status = 'PENDING' and r.requestType = 'APPLICANT' and r.cause = :cause")
    int skipPendingByCause(@Param("cause") String cause, @Param("reason") String reason, @Param("now") LocalDateTime now);

    /**
     * 자동 생성 시간대가 끝났다: 아직 시작하지 않은 자동 지원자 줄의 시작할 때를 다음 시간대의 시작으로 미룬다(사람이 누른 것 · 예약은 그대로다).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GenRequest r set r.startAt = :next, r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.deleted = false and r.status = 'PENDING'"
            + " and r.requestType = 'APPLICANT' and r.priority = :priority and r.startAt <= :now")
    int postpone(@Param("priority") Integer priority, @Param("next") LocalDateTime next, @Param("now") LocalDateTime now);

    List<GenRequest> findByTrackAndStatusInAndDeletedFalse(String track, Collection<String> statuses);

    List<GenRequest> findByStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    List<GenRequest> findByStatusAndStartAtLessThanAndDeletedFalse(String status, LocalDateTime before);

    /**
     * 기다리는 줄 하나를 가져간다(조건부 UPDATE). 1 이면 내가 가져간 것, 0 이면 다른 서버가 먼저 가져갔다.
     * 읽고 나서 저장하면 서버 둘이 같은 줄을 함께 돌린다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GenRequest r set r.status = 'RUNNING', r.lastAttemptedAt = :now, r.attemptCount = r.attemptCount + 1,"
            + " r.updatedBy = 'SYSTEM', r.updatedAt = :now where r.id = :id and r.deleted = false and r.status = 'PENDING'")
    int claim(@Param("id") String id, @Param("now") LocalDateTime now);

    /** 이 서버가 돌리고 있다는 표시: 다른 서버가 멈춘 줄로 보지 않게 시각만 새로 적는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GenRequest r set r.lastAttemptedAt = :now where r.id = :id and r.status = 'RUNNING'")
    int keepAlive(@Param("id") String id, @Param("now") LocalDateTime now);
}
