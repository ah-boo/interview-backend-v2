package com.interview.newgrad;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradPreInterviewReportRepository extends JpaRepository<NewGradPreInterviewReport, String> {

    List<NewGradPreInterviewReport> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    List<NewGradPreInterviewReport> findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(String recruitmentId, Collection<String> applicantNumbers);

    /** 다시 시도할 때가 된 줄. */
    List<NewGradPreInterviewReport> findByGenerationStatusAndNextAttemptAtLessThanEqualAndDeletedFalse(String status, LocalDateTime now);

    /** 만드는 중인 채 오래된 줄(서버가 멈췄다). */
    List<NewGradPreInterviewReport> findByGenerationStatusAndLastAttemptedAtLessThanAndDeletedFalse(String status, LocalDateTime before);
}
