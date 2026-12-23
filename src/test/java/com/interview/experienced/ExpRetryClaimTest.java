package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.support.ApiTestSupport;

/**
 * 다시 시도할 줄 가져가기(`docs/db-v2/20261204/experienced-db.md` 2절: 조건부 UPDATE, 1줄이면 내가 가져간 것).
 * 서버 둘이 같은 줄을 함께 가져가지 못한다: 두 번째는 0 이다. 때가 안 된 줄 · 지운 줄도 0 이다.
 * 다시 시도할 때를 내일로 넣어 뒤에서 도는 작업기가 집지 않게 하고, 끝나면 줄을 지운다.
 */
class ExpRetryClaimTest extends ApiTestSupport {

    @Autowired
    private ExpPreInterviewReportRepository reportRepository;
    @Autowired
    private ExpQuestionSetRepository setRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void questionSetWaitingForRetryIsClaimedOnlyOnce() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime due = now.plusDays(1);
        ExpQuestionSet s = new ExpQuestionSet();
        s.setApplicantNumber("CLAIM-NONE");
        s.setAgentId("CLAIM-AGENT");
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(ExpQuestionSet.RETRY);
        s.setLastAttemptedAt(now);
        s.setNextAttemptAt(due);
        s.setCreationCause(ExpQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, now);
        final String id = withoutForeignKeys(() -> setRepository.save(s)).getId();
        try {
            assertThat(claimSet(id, now)).as("때가 안 됐다").isZero();
            assertThat(claimSet(id, due.plusSeconds(1))).as("첫 서버").isEqualTo(1);
            assertThat(claimSet(id, due.plusSeconds(1))).as("둘째 서버").isZero();
            ExpQuestionSet claimed = setRepository.findById(id).get();
            assertThat(claimed.getGenerationResult()).isEqualTo(ExpQuestionSet.RUNNING);
            assertThat(claimed.getAttemptCount()).isEqualTo(2);
            assertThat(claimed.getNextAttemptAt()).isNull();
            assertThat(claimed.getLastAttemptedAt()).isEqualTo(due.plusSeconds(1));
        } finally {
            setRepository.deleteById(id);
        }
    }

    @Test
    void preInterviewReportWaitingForRetryIsClaimedOnlyOnce() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime due = now.plusDays(1);
        ExpPreInterviewReport r = new ExpPreInterviewReport();
        r.setApplicantNumber("CLAIM-NONE");
        r.setGenerationStatus(ExpPreInterviewReport.RETRY);
        r.setLastAttemptedAt(now);
        r.setNextAttemptAt(due);
        r.setCreationCause(ExpQuestionSet.CAUSE_MANUAL);
        r.stamp(AuditedRow.SYSTEM, now);
        final String id = withoutForeignKeys(() -> reportRepository.save(r)).getId();
        try {
            assertThat(claimReport(id, now)).as("때가 안 됐다").isZero();
            assertThat(claimReport(id, due)).as("첫 서버").isEqualTo(1);
            assertThat(claimReport(id, due)).as("둘째 서버").isZero();
            ExpPreInterviewReport claimed = reportRepository.findById(id).get();
            assertThat(claimed.getGenerationStatus()).isEqualTo(ExpPreInterviewReport.RUNNING);
            assertThat(claimed.getAttemptCount()).isEqualTo(2);
            assertThat(claimed.getNextAttemptAt()).isNull();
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
