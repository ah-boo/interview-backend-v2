package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpPreInterviewReportRepository extends JpaRepository<ExpPreInterviewReport, String> {

    List<ExpPreInterviewReport> findByDeletedFalse();

    List<ExpPreInterviewReport> findByApplicantNumberInAndDeletedFalse(Collection<String> applicantNumbers);

    /** 다시 시도할 때가 된 줄. */
    List<ExpPreInterviewReport> findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(String status, LocalDateTime now);

    /** 만드는 중인 채 오래된 줄(서버가 멈췄다). */
    List<ExpPreInterviewReport> findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);
}
