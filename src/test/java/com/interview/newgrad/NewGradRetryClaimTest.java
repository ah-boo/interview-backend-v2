package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequests;
import com.interview.common.Times;
import com.interview.newgrad.generation.entity.NewGradKindReport;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.repository.NewGradKindReportRepository;
import com.interview.newgrad.generation.repository.NewGradPreInterviewReportRepository;
import com.interview.newgrad.generation.repository.NewGradQuestionSetRepository;
import com.interview.newgrad.generation.service.NewGradGeneration;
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
    private NewGradKindReportRepository kindRepository;
    @Autowired
    private NewGradGeneration generation;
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

    /**
     * 서버가 멈춰 남은 사전 리포트가 마지막 시도였으면, 같은 호출의 결과를 기다리던 면접 종류별 줄도 함께 실패로 끝난다(2026-12-24).
     * 따로 다시 시도로 돌리면 그 줄만 혼자 성공해 "공통은 실패, 종류별은 성공"이 되고 질문이 막힌다.
     */
    @Test
    void stuckReportAtItsLastAttemptAlsoEndsTheWaitingKindRow() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime longAgo = now.minusDays(2);
        NewGradPreInterviewReport r = new NewGradPreInterviewReport();
        r.setRecruitmentId("STUCK-TEST");
        r.setApplicantNumber("STUCK-NONE");
        r.setGenerationStatus(NewGradPreInterviewReport.RUNNING);
        r.setAttemptCount(Integer.valueOf(3));
        r.setLastAttemptedAt(longAgo);
        r.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        r.stamp(AuditedRow.SYSTEM, longAgo);
        NewGradKindReport k = new NewGradKindReport();
        k.setRecruitmentId("STUCK-TEST");
        k.setApplicantNumber("STUCK-NONE");
        k.setAgentId("STUCK-AGENT");
        k.setGenerationStatus(NewGradPreInterviewReport.RUNNING);
        k.setLastAttemptedAt(longAgo);
        k.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        k.stamp(AuditedRow.SYSTEM, longAgo);
        final String reportId = withoutForeignKeys(() -> reportRepository.save(r)).getId();
        final String kindId = withoutForeignKeys(() -> kindRepository.save(k)).getId();
        try {
            generation.sweep(now);
            assertThat(reportRepository.findById(reportId).get().getGenerationStatus()).isEqualTo(NewGradPreInterviewReport.FAILED);
            NewGradKindReport ended = kindRepository.findById(kindId).get();
            assertThat(ended.getGenerationStatus()).as("다시 시도로 돌리지 않는다").isEqualTo(NewGradPreInterviewReport.FAILED);
            assertThat(ended.getNextAttemptAt()).isNull();
            assertThat(ended.getFailureReason()).contains("서버가 멈춰");
        } finally {
            kindRepository.deleteById(kindId);
            reportRepository.deleteById(reportId);
        }
    }

    /** 줄이 길어 오래 기다린 것은 멈춘 줄이 아니다(2026-12-25): 맡은 서버가 시각을 새로 적어 다른 서버도 멈춘 줄로 보지 않는다. */
    @Test
    @SuppressWarnings("unchecked")
    void rowWaitingInThisServersLineIsKeptAlive() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime longAgo = now.minusDays(2);
        NewGradPreInterviewReport r = new NewGradPreInterviewReport();
        r.setRecruitmentId("ALIVE-TEST");
        r.setApplicantNumber("ALIVE-NONE");
        r.setGenerationStatus(NewGradPreInterviewReport.RUNNING);
        r.setLastAttemptedAt(longAgo);
        r.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        r.stamp(AuditedRow.SYSTEM, longAgo);
        final String id = withoutForeignKeys(() -> reportRepository.save(r)).getId();
        Set<String> working = (Set<String>) ReflectionTestUtils.getField(generation, "working");
        working.add(id);
        try {
            generation.sweep(now);
            NewGradPreInterviewReport waiting = reportRepository.findById(id).get();
            assertThat(waiting.getGenerationStatus()).isEqualTo(NewGradPreInterviewReport.RUNNING);
            assertThat(waiting.getLastAttemptedAt()).as("다른 서버가 보는 시각").isAfter(now.minusMinutes(1));
        } finally {
            working.remove(id);
            reportRepository.deleteById(id);
        }
    }

    /** 리포트를 오래 기다린 질문 묶음은 줄에 설 때 시각을 새로 적는다(2026-12-27): 옛 시각 그대로면 다른 서버가 멈춘 줄로 친다. */
    @Test
    void setThatWaitedForItsReportIsStampedWhenQueued() throws Exception {
        final LocalDateTime now = Times.now();
        final LocalDateTime longAgo = now.minusDays(2);
        NewGradPreInterviewReport r = new NewGradPreInterviewReport();
        r.setRecruitmentId("QUEUE-TEST");
        r.setApplicantNumber("QUEUE-NONE");
        r.setGenerationStatus(NewGradPreInterviewReport.SUCCEEDED);
        r.setLastAttemptedAt(longAgo);
        r.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        r.stamp(AuditedRow.SYSTEM, longAgo);
        final String reportId = withoutForeignKeys(() -> reportRepository.save(r)).getId();
        final String setId = withoutForeignKeys(() -> setRepository.save(runningSet("QUEUE-TEST", "QUEUE-NONE", longAgo))).getId();
        // 요청 줄을 가짜로 바꿔 실제로 만들지는 않게 한다
        Object realRequests = ReflectionTestUtils.getField(generation, "requests");
        GenRequests requests = mock(GenRequests.class);
        ReflectionTestUtils.setField(generation, "requests", requests);
        try {
            ReflectionTestUtils.invokeMethod(generation, "kickWaitingSets", reportId);
            assertThat(setRepository.findById(setId).get().getLastAttemptedAt()).isAfter(now.minusMinutes(1));
            verify(requests).piece(GenRequest.NEW_GRAD, GenRequest.SET, setId, "QUEUE-TEST", "QUEUE-NONE", AuditedRow.SYSTEM);
        } finally {
            ReflectionTestUtils.setField(generation, "requests", realRequests);
            setRepository.deleteById(setId);
            reportRepository.deleteById(reportId);
        }
    }

    /** 기다리는 질문 스타일 묶음은 모두 줄에 세운다(2026-12-27): 하나만 세우면 나머지는 줄에 없어 멈춘 줄로 잘못 친다. */
    @Test
    void everyWaitingPersonaSetIsQueued() throws Exception {
        final LocalDateTime now = Times.now();
        final NewGradQuestionSet base = withoutForeignKeys(() -> setRepository.save(runningSet("PERSONA-TEST", "PERSONA-NONE", now)));
        Object realRequests = ReflectionTestUtils.getField(generation, "requests");
        GenRequests requests = mock(GenRequests.class);
        ReflectionTestUtils.setField(generation, "requests", requests);
        List<String> made = new ArrayList<String>();
        try {
            withoutForeignKeys(() -> ReflectionTestUtils.invokeMethod(generation, "startPersonaSets", base, Arrays.asList("P-ONE", "P-TWO"), now,
                    new HashMap<String, Object>()));
            for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndDefaultQuestionSetIdIsNotNullAndDeletedFalse("PERSONA-TEST")) {
                made.add(s.getId());
            }
            assertThat(made).hasSize(2);
            for (String id : made) {
                // 페르소나 묶음은 서버가 넣지만 줄에는 그 기본 묶음을 만든 사람의 것으로 선다
                verify(requests).piece(GenRequest.NEW_GRAD, GenRequest.SET, id, "PERSONA-TEST", "PERSONA-NONE", AuditedRow.SYSTEM);
            }
        } finally {
            ReflectionTestUtils.setField(generation, "requests", realRequests);
            setRepository.deleteAllById(made);
            setRepository.deleteById(base.getId());
        }
    }

    private static NewGradQuestionSet runningSet(String recruitmentId, String applicantNumber, LocalDateTime at) {
        NewGradQuestionSet s = new NewGradQuestionSet();
        s.setRecruitmentId(recruitmentId);
        s.setApplicantNumber(applicantNumber);
        s.setAgentId("QUEUE-AGENT");
        s.setTargetQuestionCount(Integer.valueOf(3));
        s.setGenerationResult(NewGradQuestionSet.RUNNING);
        s.setLastAttemptedAt(at);
        s.setCreationCause(NewGradQuestionSet.CAUSE_MANUAL);
        s.stamp(AuditedRow.SYSTEM, at);
        return s;
    }

    private int claimSet(final String id, final LocalDateTime now) {
        return new TransactionTemplate(transactionManager).execute(status -> Integer.valueOf(setRepository.claimRetry(id, now))).intValue();
    }

    private int claimReport(final String id, final LocalDateTime now) {
        return new TransactionTemplate(transactionManager).execute(status -> Integer.valueOf(reportRepository.claimRetry(id, now))).intValue();
    }
}
