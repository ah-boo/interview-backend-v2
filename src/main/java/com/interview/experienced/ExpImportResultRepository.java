package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpImportResultRepository extends JpaRepository<ExpImportResult, ExpImportResultKey> {

    List<ExpImportResult> findByImportIdOrderByApplicantNumberAsc(String importId);
}
