package com.interview.newgrad.applicant.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** 신입 지원자 표 9개가 함께 쓰는 읽기 · 지우기. 모두 채용 시즌 하나 안에서 한다. */
@NoRepositoryBean
public interface NewGradRowRepository<T, K> extends JpaRepository<T, K> {

    /** 그 시즌의 지우지 않은 줄. 순서는 읽은 쪽이 맞춘다. */
    List<T> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    /** 그 시즌의 그 지원자들의 지우지 않은 줄(목록의 한 쪽처럼 몇 명만 볼 때). 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<T> findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(String recruitmentId, Collection<String> applicantNumbers);

    long countByRecruitmentIdAndDeletedFalse(String recruitmentId);

    /** 가장 늦게 넣은 줄(화면의 "지원자 파일" 카드: 누가 언제 올렸나). */
    Optional<T> findFirstByRecruitmentIdAndDeletedFalseOrderByCreatedAtDesc(String recruitmentId);

    /** 기본사항(신입 지원자 표)에 없는 접수번호의 줄 수. 올리기는 지움 표시를 만들지 않으므로(줄을 실제로 지운다) 삭제 유무는 보지 않는다. */
    @Query("select count(e) from #{#entityName} e where e.recruitmentId = :recruitmentId"
            + " and e.applicantNumber not in (select a.applicantNumber from NewGradApplicant a where a.recruitmentId = :recruitmentId)")
    long countOrphans(@Param("recruitmentId") String recruitmentId);

    /** 그 시즌의 그 지원자들의 줄을 실제로 지운다(다시 올리기). 지운 뒤 영속성 컨텍스트를 비운다: 같은 키의 새 줄을 바로 넣기 때문이다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from #{#entityName} e where e.recruitmentId = :recruitmentId and e.applicantNumber in :applicantNumbers")
    int deleteOf(@Param("recruitmentId") String recruitmentId, @Param("applicantNumbers") Collection<String> applicantNumbers);

    /** 그 시즌의 줄을 모두 실제로 지운다. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from #{#entityName} e where e.recruitmentId = :recruitmentId")
    int deleteAllOf(@Param("recruitmentId") String recruitmentId);
}
