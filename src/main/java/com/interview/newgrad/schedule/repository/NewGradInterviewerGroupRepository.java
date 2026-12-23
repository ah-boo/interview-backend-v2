package com.interview.newgrad.schedule.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroupKey;

/** 평가위원조. 지우기는 줄을 실제로 지운다(다시 올리기 · 조 고치기). 지운 뒤 영속성 컨텍스트를 비운다: 같은 키의 새 줄을 바로 넣기 때문이다. */
public interface NewGradInterviewerGroupRepository extends JpaRepository<NewGradInterviewerGroup, NewGradInterviewerGroupKey> {

    List<NewGradInterviewerGroup> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    List<NewGradInterviewerGroup> findByRecruitmentIdInAndDeletedFalse(Collection<String> recruitmentIds);

    /** 지금 DB 에 있는 조의 면접 시각. 조가 없거나 날짜가 없으면 없다. */
    @Query("select e.interviewAt from NewGradInterviewerGroup e where e.recruitmentId = :recruitmentId and e.interviewKindCode = :kind"
            + " and e.groupCode = :groupCode and e.deleted = false")
    Optional<LocalDateTime> interviewAtOf(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCode") String groupCode);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradInterviewerGroup e where e.recruitmentId = :recruitmentId and e.interviewKindCode = :kind and e.groupCode in :groupCodes")
    int deleteGroups(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCodes") Collection<String> groupCodes);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradInterviewerGroup e where e.recruitmentId = :recruitmentId")
    int deleteAllOf(@Param("recruitmentId") String recruitmentId);
}
