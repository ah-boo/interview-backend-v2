package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/** 지원자당 여러 줄인 경력 지원자 표(학력 ~ 지원동기)의 repository 가 같이 쓰는 조회. */
@NoRepositoryBean
public interface ExpSeqRowRepository<T extends ExpApplicantSeqRow> extends JpaRepository<T, ExpApplicantSeqKey> {

    /** 지우지 않은 줄, 지원자ID · 순번 순. */
    List<T> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();
}
