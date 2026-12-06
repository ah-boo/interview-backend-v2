package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpAttachmentRepository extends JpaRepository<ExpAttachment, String> {

    /** 지우지 않은 첨부파일, 지원자ID · 순번 순. */
    List<ExpAttachment> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();

    List<ExpAttachment> findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(String applicantNumber);

    /** 그 지원자들의 첨부파일만(지우지 않은 것), 지원자ID · 순번 순. 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<ExpAttachment> findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(Collection<String> applicantNumbers);

    List<ExpAttachment> findByStatusInAndDeletedFalse(Collection<String> statuses);

    /**
     * 받기 전(WAITING)인 줄의 받기를 가져간다(조건부 UPDATE. 새 구상 2절 11번). 1 이면 내가 받는다. 0 이면 다른 서버가 받고 있거나 그 회차가 아니다.
     * 받기를 시작한 때를 적는다. 다른 서버가 시작한 지 staleBefore 보다 오래됐으면(멈췄다) 다시 가져갈 수 있다.
     * 상태는 그대로 WAITING 이다(추출 중 RUNNING 은 받은 원본이 있어야 한다). 영속성 컨텍스트는 비우지 않는다(불러오기 트랜잭션 안에서도 불린다).
     */
    @Modifying(flushAutomatically = true)
    @Query("update ExpAttachment a set a.lastAttemptedAt = :now where a.id = :id and a.round = :round and a.deleted = false"
            + " and a.status = 'WAITING' and (a.lastAttemptedAt is null or a.lastAttemptedAt < :staleBefore)")
    int claimDownload(@Param("id") String id, @Param("round") Integer round, @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore);
}
