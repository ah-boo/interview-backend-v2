package com.interview.experienced.common.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.NoRepositoryBean;

import com.interview.experienced.applicant.entity.ExpApplicantSeqKey;
import com.interview.experienced.applicant.entity.ExpApplicantSeqRow;

/** 지원자당 여러 줄인 경력 지원자 표(학력 ~ 지원동기)의 repository 가 같이 쓰는 조회. */
@NoRepositoryBean
public interface ExpSeqRowRepository<T extends ExpApplicantSeqRow> extends JpaRepository<T, ExpApplicantSeqKey> {

    /** 지우지 않은 줄, 지원자ID · 순번 순. */
    List<T> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();

    /** 그 지원자들의 줄만(지우지 않은 것), 지원자ID · 순번 순. 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<T> findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(java.util.Collection<String> applicantNumbers);

    /** 그 지원자의 줄을 모두 실제로 지운다(수정된 지원자의 정보를 새로 넣기 전에. 2026-12-17). 키가 (지원자ID, 순번)이라 지움 표시로는 같은 순번을 다시 넣을 수 없다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from #{#entityName} r where r.applicantNumber = :applicantNumber")
    int deleteByApplicant(@Param("applicantNumber") String applicantNumber);
}
