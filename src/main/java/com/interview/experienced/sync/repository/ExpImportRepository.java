package com.interview.experienced.sync.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.sync.entity.ExpImport;

public interface ExpImportRepository extends JpaRepository<ExpImport, String> {

    List<ExpImport> findByStatus(String status);

    boolean existsByStatus(String status);

    /** 그 상태로 끝난 가장 최근의 불러오기. */
    Optional<ExpImport> findFirstByStatusAndDeletedFalseOrderByCreatedAtDescIdDesc(String status);

    /** 가장 최근의 불러오기(상태와 상관없이). */
    Optional<ExpImport> findFirstByDeletedFalseOrderByCreatedAtDescIdDesc();

    /** 그 종류(APPLICANT · SCHEDULE)의, 그 상태로 끝난 가장 최근의 불러오기. */
    Optional<ExpImport> findFirstByKindAndStatusAndDeletedFalseOrderByCreatedAtDescIdDesc(String kind, String status);

    /** 그 종류의 가장 최근의 불러오기(상태와 상관없이). */
    Optional<ExpImport> findFirstByKindAndDeletedFalseOrderByCreatedAtDescIdDesc(String kind);
}
