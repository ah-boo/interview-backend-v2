package com.interview.briefing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.JobProperties;
import com.interview.support.ApiTestSupport;

/**
 * 요청 줄의 차례(2026-12-29): 급한 것 → 방금 돌린 지원자의 남은 줄 → 방금 돌린 쪽이 아닌 구분(신입 · 경력 번갈아) → 들어온 순서.
 * 경력이 길게 쌓여 있어도 신입이 끝까지 기다리지 않는다(앞에는 온 순서대로만 돌았다).
 *
 * 시작할 때를 먼 뒷날로 넣어 뒤에서 도는 진짜 작업기가 집지 않게 하고, 급한 정도를 0 으로 넣어 다른 테스트의 줄과 섞이지 않게 한다.
 * 끝나면 줄을 지운다.
 */
class GenRequestDispatcherTest extends ApiTestSupport {

    // 테스트 DB 는 다른 테스트와 같이 쓴다: 남아 있는 줄이 끼어들지 않게 아주 옛날을 "지금"으로 삼는다(시작 일시가 지난 줄만 고른다)
    private static final LocalDateTime START = LocalDateTime.of(2000, 1, 1, 21, 0);
    private static final LocalDateTime NOW = START.plusHours(1);

    @Autowired
    private GenRequestRepository repository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private GenRequests requests;

    private final List<String> made = new ArrayList<String>();

    @Test
    void picksUrgentFirstThenSameApplicantThenTheOtherTrack() {
        // 맡을 곳(실행기)이 없는 작업기: 고르는 차례만 본다
        GenRequestDispatcher dispatcher = new GenRequestDispatcher(repository, Collections.<GenRequestHandler>emptyList(),
                new ThreadPoolTaskExecutor(), new JobProperties(), transactionManager, requests, 10);
        try {
            String exp1 = row(GenRequest.EXPERIENCED, "T-E1", GenRequest.REPORT, 2, 1);
            String exp1Set = row(GenRequest.EXPERIENCED, "T-E1", GenRequest.SET, 2, 2);
            String exp2 = row(GenRequest.EXPERIENCED, "T-E2", GenRequest.REPORT, 2, 3);
            String new1 = row(GenRequest.NEW_GRAD, "T-N1", GenRequest.REPORT, 2, 4);

            assertThat(dispatcher.pick(START.minusSeconds(1))).as("때가 안 됐다").isNull();
            assertThat(dispatcher.pick(NOW).getId()).as("처음에는 들어온 순서").isEqualTo(exp1);

            ran(dispatcher, exp1, GenRequest.EXPERIENCED, "T-E1");
            assertThat(dispatcher.pick(NOW).getId()).as("방금 돌린 지원자의 남은 줄").isEqualTo(exp1Set);

            ran(dispatcher, exp1Set, GenRequest.EXPERIENCED, "T-E1");
            assertThat(dispatcher.pick(NOW).getId()).as("경력이 먼저 들어와 있어도 신입 차례").isEqualTo(new1);

            ran(dispatcher, new1, GenRequest.NEW_GRAD, "T-N1");
            assertThat(dispatcher.pick(NOW).getId()).as("다시 경력").isEqualTo(exp2);

            // 지원자 줄은 먼저 들어왔고 더 급해도 조각 줄이 다 돈 뒤에 시작한다(시작한 지원자를 끝내고 다음 지원자로)
            String applicantRow = row(GenRequest.NEW_GRAD, "T-N9", GenRequest.APPLICANT, 1, 0);
            assertThat(dispatcher.pick(NOW).getId()).as("조각 줄이 먼저").isEqualTo(exp2);

            String urgent = row(GenRequest.EXPERIENCED, "T-E3", GenRequest.REPORT, 1, 5);
            ReflectionTestUtils.setField(dispatcher, "lastTrack", GenRequest.EXPERIENCED);
            assertThat(dispatcher.pick(NOW).getId()).as("더 급한 줄은 구분과 상관없이 먼저").isEqualTo(urgent);

            GenRequest claimed = dispatcher.claimNext(NOW);
            assertThat(claimed.getId()).isEqualTo(urgent);
            assertThat(claimed.getStatus()).isEqualTo(GenRequest.RUNNING);
            assertThat(claimed.getAttemptCount()).isEqualTo(1);
            assertThat(dispatcher.claimNext(NOW).getId()).as("가져간 줄은 다시 가져가지 않는다").isEqualTo(exp2);

            // 방금 끝난 조각이 실패였으면 다음 지원자 줄은 잠깐 쉬었다가 시작한다(여기서는 10분)
            ReflectionTestUtils.setField(dispatcher, "lastFailureAt", NOW.minusMinutes(1));
            GenRequest paused = dispatcher.pick(NOW);
            assertThat(paused == null ? null : paused.getId()).as("쉬는 중").isNotEqualTo(applicantRow);
            assertThat(dispatcher.pick(NOW.plusMinutes(9)).getId()).as("쉬고 나면 지원자 줄").isEqualTo(applicantRow);
        } finally {
            repository.deleteAllById(made);
        }
    }

    /** 그 줄을 돌린 것으로 친다: 줄을 끝내고 "방금 돌린 줄"을 적는다. */
    private void ran(GenRequestDispatcher dispatcher, String id, String track, String applicant) {
        GenRequest row = repository.findById(id).get();
        row.setStatus(GenRequest.SUCCEEDED);
        repository.save(row);
        ReflectionTestUtils.setField(dispatcher, "lastTrack", track);
        ReflectionTestUtils.setField(dispatcher, "lastApplicant", applicant);
    }

    private String row(String track, String applicant, String type, int priority, int order) {
        GenRequest row = new GenRequest();
        row.setTrack(track);
        row.setApplicantNumber(applicant);
        row.setRequestType(type);
        row.setTargetId(GenRequest.APPLICANT.equals(type) ? null : "T-" + order);
        row.setPriority(Integer.valueOf(priority));
        row.setStartAt(START);
        row.stamp(AuditedRow.SYSTEM, START.plusSeconds(order));
        String id = repository.save(row).getId();
        made.add(id);
        return id;
    }
}
