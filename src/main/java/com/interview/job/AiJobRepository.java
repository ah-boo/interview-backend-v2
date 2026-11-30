package com.interview.job;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiJobRepository extends JpaRepository<AiJob, Long> {

    List<AiJob> findByInterviewIdOrderByIdDesc(Long interviewId);

    List<AiJob> findByInterviewIdInAndType(Collection<Long> interviewIds, JobType type);

    Optional<AiJob> findFirstByInterviewIdAndTypeOrderByIdDesc(Long interviewId, JobType type);

    List<AiJob> findByStatusInAndWorkerId(Collection<JobStatus> statuses, String workerId);

    // ---- 오래 남은 작업의 정리(AiJobRecovery.sweepStale. 2026-11-29 검토). 읽는 수는 page 로 제한한다 ----

    /** 그 종류에서 before 보다 먼저 시작해 아직 도는 중(RUNNING)인 작업. 어느 서버의 것이든 본다. */
    @Query("select j from AiJob j where j.type = :type and j.status = com.interview.job.JobStatus.RUNNING"
            + " and (j.startedAt <= :before or (j.startedAt is null and j.createdAt <= :before)) order by j.id")
    List<AiJob> findStaleRunning(@Param("type") JobType type, @Param("before") LocalDateTime before, Pageable page);

    /** before 보다 먼저 접수돼 아직 기다리는(PENDING) 작업이 있는 서버 이름들. */
    @Query("select distinct j.workerId from AiJob j where j.status = com.interview.job.JobStatus.PENDING and j.createdAt <= :before")
    List<String> findWorkersWithPendingBefore(@Param("before") LocalDateTime before);

    /** 그 서버가 since 뒤에 시작한 작업 수. 0 이면 그 서버는 그동안 아무 작업도 시작하지 않았다(멈춘 것으로 본다). */
    @Query("select count(j) from AiJob j where j.workerId = :workerId and j.startedAt > :since")
    long countStartedSince(@Param("workerId") String workerId, @Param("since") LocalDateTime since);

    /** 그 서버가 접수만 하고 before 보다 오래 기다리게 둔(PENDING) 그 종류의 작업. */
    @Query("select j from AiJob j where j.type = :type and j.workerId = :workerId and j.status = com.interview.job.JobStatus.PENDING"
            + " and j.createdAt <= :before order by j.id")
    List<AiJob> findStalePending(@Param("type") JobType type, @Param("workerId") String workerId, @Param("before") LocalDateTime before,
            Pageable page);

    /** 아직 끝나지 않은(PENDING · RUNNING) 작업만 FAILED 로 바꾼다. 서버 두 대가 같이 불러도 한 대만 1을 받는다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update AiJob j set j.status = com.interview.job.JobStatus.FAILED, j.finishedAt = :now, j.errorCode = :errorCode,"
            + " j.errorMessage = :errorMessage where j.id = :id"
            + " and (j.status = com.interview.job.JobStatus.PENDING or j.status = com.interview.job.JobStatus.RUNNING)")
    int failUnfinished(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("errorCode") String errorCode,
            @Param("errorMessage") String errorMessage);

    /** 그 종류에서 가장 최근에 끝난 작업 50건(끝난 시각이 늦은 것 먼저). 시스템 상태의 "기다리는 시간"에 쓴다. */
    List<AiJob> findTop50ByTypeAndStatusAndFinishedAtIsNotNullOrderByFinishedAtDescIdDesc(JobType type, JobStatus status);

    long countByTypeAndStatus(JobType type, JobStatus status);

    /** 그 종류에서 그 상태들인 작업 수. 한 번에 센다(상태마다 따로 세면 그 사이에 상태가 바뀐 작업을 두 번 센다). */
    long countByTypeAndStatusIn(JobType type, Collection<JobStatus> statuses);

    /** 그 종류에서 from 이상 to 미만에 접수된 작업의 상태별 건수: [status, 건수]. */
    @Query("select j.status, count(j) from AiJob j where j.type = :type and j.createdAt >= :from and j.createdAt < :to group by j.status")
    List<Object[]> countByStatusCreatedBetween(@Param("type") JobType type, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 그 종류에서 from 이상 to 미만에 접수되어 성공한 작업 가운데 가장 늦게 끝난 시각(없으면 null). */
    @Query("select max(j.finishedAt) from AiJob j where j.type = :type and j.status = com.interview.job.JobStatus.SUCCEEDED"
            + " and j.createdAt >= :from and j.createdAt < :to")
    LocalDateTime lastSucceededCreatedBetween(@Param("type") JobType type, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 그 종류에서 가장 최근에 끝난 작업 하나(성공이든 실패든). */
    Optional<AiJob> findFirstByTypeAndFinishedAtIsNotNullOrderByFinishedAtDescIdDesc(JobType type);

    /** 채용 전체의 작업 집계: [type, status, 건수]. */
    @Query("select j.type, j.status, count(j) from AiJob j where j.interviewId in (select i.id from Interview i where i.recruitmentId = :rid) group by j.type, j.status")
    List<Object[]> countByTypeAndStatusOfRecruitment(@Param("rid") Long recruitmentId);

    /** 면접마다 주어진 유형 가운데 가장 최근 작업 하나. */
    @Query("select j from AiJob j where j.id in (select max(x.id) from AiJob x "
            + "where x.interviewId in :interviewIds and x.type in :types group by x.interviewId)")
    List<AiJob> findLatestPerInterview(@Param("interviewIds") Collection<Long> interviewIds,
            @Param("types") Collection<JobType> types);
}
