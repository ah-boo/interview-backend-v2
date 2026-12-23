package com.interview.experienced.applicant.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.interview.experienced.applicant.entity.ExpApplicant;

public interface ExpApplicantRepository extends JpaRepository<ExpApplicant, String> {

    /** 지우지 않은 지원자, 지원자ID 순. */
    List<ExpApplicant> findByDeletedFalseOrderByApplicantNumberAsc();

    /** 그 지원자들만(지우지 않은 것), 지원자ID 순. 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<ExpApplicant> findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAsc(java.util.Collection<String> applicantNumbers);

    /** 우리 쪽에 있는 지원자ID 전부(지움 표시한 줄 포함). 불러올 때 새 지원자인지 견준다. */
    @Query("select a.applicantNumber from ExpApplicant a")
    List<String> findAllNumbers();

    /** 우리 쪽에 있는 지원자 전부의 지원자ID(지움 표시한 줄 포함). 불러올 때 새 지원자인지 가른다. */
    @Query("select a.applicantNumber from ExpApplicant a")
    List<String> findAllIds();
}
