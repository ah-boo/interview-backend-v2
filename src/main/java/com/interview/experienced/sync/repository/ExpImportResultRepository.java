package com.interview.experienced.sync.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.sync.entity.ExpImportResult;
import com.interview.experienced.sync.entity.ExpImportResultKey;

public interface ExpImportResultRepository extends JpaRepository<ExpImportResult, ExpImportResultKey> {

    /** 그 불러오기에서 그 결과(새로 받음 · 건너뜀)인 지원자, 지원자ID 순(지우지 않은 것. 2026-12-07). */
    List<ExpImportResult> findByImportIdAndResultCodeAndDeletedFalseOrderByApplicantNumberAsc(String importId, String resultCode);
}
