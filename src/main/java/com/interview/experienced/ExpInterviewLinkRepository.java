package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.report.ReportBasis;

public interface ExpInterviewLinkRepository extends JpaRepository<ExpInterviewLink, Long> {

    Optional<ExpInterviewLink> findByInterviewId(Long interviewId);

    /** 채용 시스템의 면접ID(면접 일정의 기록용 칸 schedule_number)로 찾는다. */
    Optional<ExpInterviewLink> findBySourceInterviewId(String sourceInterviewId);

    /** 면접 방이 있는데 새 표(`experienced_interview_session`)에 방이 없는 경력 면접의 id. 일정이 새 표에 있는 것만. */
    @Query("select l.interviewId from ExpInterviewLink l where exists (select r.id from Room r where r.interviewId = l.interviewId)"
            + " and exists (select s.scheduleNumber from ExpInterviewSchedule s where s.scheduleNumber = l.sourceInterviewId)"
            + " and not exists (select n.id from ExpInterviewSession n, ExpInterviewSchedule s2 where s2.scheduleNumber = l.sourceInterviewId"
            + " and n.interviewId = s2.interviewId and n.deleted = false)"
            + " order by l.interviewId desc")
    List<Long> findRoomsWithoutSession(Pageable page);

    /** 면접 방이 끝났는데 새 표(`experienced_interview_report`)에 리포트 줄이 없는 경력 면접의 id. 일정이 새 표에 있는 것만. */
    @Query("select l.interviewId from ExpInterviewLink l where exists (select r.id from Room r where r.interviewId = l.interviewId and r.status = :ended)"
            + " and exists (select s.scheduleNumber from ExpInterviewSchedule s where s.scheduleNumber = l.sourceInterviewId)"
            + " and not exists (select p.interviewId from ExpInterviewReport p, ExpInterviewSchedule s2 where s2.scheduleNumber = l.sourceInterviewId"
            + " and p.interviewId = s2.interviewId)"
            + " order by l.interviewId desc")
    List<Long> findEndedWithoutReport(@Param("ended") com.interview.room.RoomStatus ended, Pageable page);

    /**
     * 그 근거(basis)의 리포트가 since ~ until 사이에 저장됐는데 메일 발송 기록이 하나도 없는 경력 면접의 id(최근 면접 먼저).
     * 메일 접수가 빠진 면접을 다시 접수할 때 쓴다(ExperiencedMailService.requestMissing. 2026-11-29 검토). 읽는 수는 page 로 제한한다.
     */
    @Query("select l.interviewId from ExpInterviewLink l where exists (select r.id from Report r where r.interviewId = l.interviewId"
            + " and r.basis = :basis and r.generatedAt >= :since and r.generatedAt <= :until)"
            + " and not exists (select d.id from MailDelivery d where d.interviewId = l.interviewId) order by l.interviewId desc")
    List<Long> findInterviewIdsMissingMail(@Param("basis") ReportBasis basis, @Param("since") LocalDateTime since,
            @Param("until") LocalDateTime until, Pageable page);
}
