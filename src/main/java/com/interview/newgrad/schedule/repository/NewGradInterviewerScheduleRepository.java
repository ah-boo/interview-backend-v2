package com.interview.newgrad.schedule.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.entity.NewGradInterviewerScheduleKey;

/** 면접위원 일정. 지우기는 줄을 실제로 지운다(다시 올리기 · 조 고치기). 지운 뒤 영속성 컨텍스트를 비운다: 같은 키의 새 줄을 바로 넣기 때문이다. */
public interface NewGradInterviewerScheduleRepository extends JpaRepository<NewGradInterviewerSchedule, NewGradInterviewerScheduleKey> {

    List<NewGradInterviewerSchedule> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    List<NewGradInterviewerSchedule> findByRecruitmentIdInAndDeletedFalse(Collection<String> recruitmentIds);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradInterviewerSchedule e where e.recruitmentId = :recruitmentId and e.interviewKindCode = :kind and e.groupCode in :groupCodes")
    int deleteGroups(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCodes") Collection<String> groupCodes);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradInterviewerSchedule e where e.recruitmentId = :recruitmentId")
    int deleteAllOf(@Param("recruitmentId") String recruitmentId);

    /** 참석으로 바꾼다. 이미 참석이거나 그 조의 면접위원이 아니면 0(아무것도 바꾸지 않는다). */
    @Modifying(flushAutomatically = true)
    @Query("update NewGradInterviewerSchedule m set m.attended = :yes, m.updatedBy = :userId, m.updatedAt = :now where m.recruitmentId = :recruitmentId"
            + " and m.interviewKindCode = :kind and m.groupCode = :groupCode and m.userId = :userId and m.attended is null and m.deleted = false")
    int attend(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCode") String groupCode,
            @Param("userId") String userId, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);

    /** 그 조의 면접위원(녹스아이디 순). 접속 중 표시가 시즌 전체를 읽지 않고 그 조만 읽는다(2026-12-18). */
    List<NewGradInterviewerSchedule> findByRecruitmentIdAndInterviewKindCodeAndGroupCodeAndDeletedFalseOrderByUserIdAsc(String recruitmentId,
            String interviewKindCode, String groupCode);

    /**
     * 마지막 참석 일시만 지금으로 바꾼다(접속 중 표시. 2026-12-18). 참석(ATND_YN = Y)한 그 면접위원의 줄 하나만 바꾸고, 줄을 만들지 않는다.
     * 참석이 아니거나 그 조의 면접위원이 아니면 0. 수정아이디 · 수정일은 그대로 둔다(자료를 고친 것이 아니다).
     * 시즌을 잠그지 않는다: 면접 날짜가 바뀌면 참석을 비우므로 그 뒤에는 이 문장이 바꿀 줄이 없다.
     */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update NewGradInterviewerSchedule m set m.lastAttendedAt = :now where m.recruitmentId = :recruitmentId"
            + " and m.interviewKindCode = :kind and m.groupCode = :groupCode and m.userId = :employeeNumber and m.attended = :yes and m.deleted = false")
    int seen(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCode") String groupCode,
            @Param("employeeNumber") String employeeNumber, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);
}
