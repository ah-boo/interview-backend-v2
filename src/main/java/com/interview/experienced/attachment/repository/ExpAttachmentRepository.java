package com.interview.experienced.attachment.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.attachment.entity.ExpAttachment;

public interface ExpAttachmentRepository extends JpaRepository<ExpAttachment, String> {

    /** 지우지 않은 첨부파일, 지원자ID · 순번 순. */
    List<ExpAttachment> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();

    List<ExpAttachment> findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(String applicantNumber);

    /** 그 지원자들의 첨부파일만(지우지 않은 것), 지원자ID · 순번 순. 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<ExpAttachment> findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(Collection<String> applicantNumbers);

    List<ExpAttachment> findByStatusInAndDeletedFalse(Collection<String> statuses);

    /**
     * 받기 전(WAITING)이거나 추출 순서를 기다리는(RUNNING 이고 시작한 때가 빈) 줄을 가져간다(조건부 UPDATE. 새 구상 2절 11번). 1 이면 내가 한다. 0 이면 다른 서버가 하고 있거나 그 회차가 아니다.
     * 시작한 때를 적는다. 받기는 다른 서버가 시작한 지 staleBefore 보다 오래됐으면(멈췄다) 다시 가져갈 수 있다.
     * 상태는 그대로다(추출 중 RUNNING 은 받은 원본이 있어야 한다). 영속성 컨텍스트는 비우지 않는다(불러오기 트랜잭션 안에서도 불린다).
     */
    @Modifying(flushAutomatically = true)
    @Query("update ExpAttachment a set a.lastAttemptedAt = :now where a.id = :id and a.round = :round and a.deleted = false"
            + " and ((a.status in ('WAITING', 'RUNNING') and a.lastAttemptedAt is null)"
            + " or (a.status = 'WAITING' and a.lastAttemptedAt < :staleBefore))")
    int claim(@Param("id") String id, @Param("round") Integer round, @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore);

    /**
     * 뒤늦게 온 결과를 적기 직전에 줄을 잠그고 읽는다(SELECT … FOR UPDATE. 2026-12-17).
     * 불러오기가 이 줄을 지우는 중이면 그 저장이 끝날 때까지 기다렸다가 지워진 뒤의 줄을 읽는다(지운 줄을 결과가 되살리지 않게).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ExpAttachment r where r.id = :id")
    Optional<ExpAttachment> findLocked(@Param("id") String id);
}
