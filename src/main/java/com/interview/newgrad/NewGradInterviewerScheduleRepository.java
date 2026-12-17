package com.interview.newgrad;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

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
    @Query("update NewGradInterviewerSchedule m set m.attended = :yes, m.updatedBy = :employeeNumber, m.updatedAt = :now where m.recruitmentId = :recruitmentId"
            + " and m.interviewKindCode = :kind and m.groupCode = :groupCode and m.employeeNumber = :employeeNumber and m.attended is null and m.deleted = false")
    int attend(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCode") String groupCode,
            @Param("employeeNumber") String employeeNumber, @Param("yes") Boolean yes, @Param("now") LocalDateTime now);
}
