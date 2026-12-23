package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.repository.NewGradPreInterviewReportRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.support.ApiTestSupport;

/**
 * 다시 시도할 줄 가져가기(조건부 UPDATE, 1줄이면 내가 가져간 것). 서버 둘이 같은 줄을 함께 가져가지 못한다: 두 번째는 0 이다.
 * 다시 시도할 때를 내일로 넣어 뒤에서 도는 작업기가 집지 않게 하고, 끝나면 줄을 지운다.
 */
class NewGradRetryClaimTest extends ApiTestSupport {

    @Autowired
    private NewGradPreInterviewReportRepository reportRepository;
    @Autowired
    private NewGradQuestionSetRepository setRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void questionSetWaitingForRetryIsClaimedOnlyOnce() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime due = now.plusDays(1);
        NewGradQuestionSet s = new NewGradQuestionSet();
        s.setRecruitmentId("CLAIM-TEST");
        s.setApplicantNumber("CLAIM-NONE");
        s.setAgentId("CLAIM-AGENT");
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(NewGradQuestionSet.RETRY);
        s.setLastAttemptedAt(now);
        s.setNextAttemptAt(due);
        s.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        final String id = withoutForeignKeys(() -> setRepository.save(s)).getId();
        try {
            assertThat(claimSet(id, now)).as("때가 안 됐다").isZero();
            assertThat(claimSet(id, due.plusSeconds(1))).as("첫 서버").isEqualTo(1);
            assertThat(claimSet(id, due.plusSeconds(1))).as("둘째 서버").isZero();
            NewGradQuestionSet claimed = setRepository.findById(id).get();
            assertThat(claimed.getGenerationResult()).isEqualTo(NewGradQuestionSet.RUNNING);
            assertThat(claimed.getAttemptCount()).isEqualTo(2);
            assertThat(claimed.getNextAttemptAt()).isNull();
        } finally {
            setRepository.deleteById(id);
        }
    }

    @Test
    void preInterviewReportWaitingForRetryIsClaimedOnlyOnce() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime due = now.plusDays(1);
        NewGradPreInterviewReport r = new NewGradPreInterviewReport();
        r.setRecruitmentId("CLAIM-TEST");
        r.setApplicantNumber("CLAIM-NONE");
        r.setGenerationStatus(NewGradPreInterviewReport.RETRY);
        r.setLastAttemptedAt(now);
        r.setNextAttemptAt(due);
        r.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        r.stamp(AuditedRow.SYSTEM, now);
        final String id = withoutForeignKeys(() -> reportRepository.save(r)).getId();
        try {
            assertThat(claimReport(id, now)).as("때가 안 됐다").isZero();
            assertThat(claimReport(id, due)).as("첫 서버").isEqualTo(1);
            assertThat(claimReport(id, due)).as("둘째 서버").isZero();
            NewGradPreInterviewReport claimed = reportRepository.findById(id).get();
            assertThat(claimed.getGenerationStatus()).isEqualTo(NewGradPreInterviewReport.RUNNING);
            assertThat(claimed.getAttemptCount()).isEqualTo(2);
        } finally {
            reportRepository.deleteById(id);
        }
    }

    private int claimSet(final String id, final LocalDateTime now) {
        return new TransactionTemplate(transactionManager).execute(status -> Integer.valueOf(setRepository.claimRetry(id, now))).intValue();
    }

    private int claimReport(final String id, final LocalDateTime now) {
        return new TransactionTemplate(transactionManager).execute(status -> Integer.valueOf(reportRepository.claimRetry(id, now))).intValue();
    }
}
