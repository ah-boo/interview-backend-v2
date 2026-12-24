package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.AgentClient;
import com.interview.agent.FakeAgentClient;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.entity.ExpMailDelivery;
import com.interview.experienced.report.entity.ExpMailDeliveryKey;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.report.repository.ExpMailDeliveryRepository;
import com.interview.experienced.report.service.ExpMailWork;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.mail.MailMessage;
import com.interview.mail.MailProperties;
import com.interview.mail.MailSender;
import com.interview.support.ApiTestSupport;
import com.interview.user.service.FakePersonDirectory;

/**
 * 면접 뒤 AI 리포트(ExpReportWork)와 리포트 메일(ExpMailWork)의 다시 시도 · 실패 · 멈춘 줄(2차 테스트 N4).
 * 리포트 줄 · 메일 줄은 없는 면접 키(EIV2099…)로 넣고 끝나면 지운다(다른 테스트의 집계에 섞이지 않게).
 */
class ExpWorkRetryTest extends ApiTestSupport {

    private static final String NO_INTERVIEW = "EIV2099120100000001";
    private static final String NO_INTERVIEW_LAST = "EIV2099120100000002";
    private static final String STALE = "EIV2099120100000003";
    private static final String STALE_LAST = "EIV2099120100000004";
    private static final String MAIL = "EIV2099120100000005";

    @Autowired
    private ExpReportWork reportWork;
    @Autowired
    private ExpInterviewReportRepository reportRepository;
    @Autowired
    private ExpMailDeliveryRepository mailRepository;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository interviewerRepository;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private com.interview.experienced.room.repository.ExpInterviewSessionRepository sessionRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private AgentClient agentClient;
    @Autowired
    private MailProperties mailProperties;

    private String realKey;

    @AfterEach
    void removeRows() {
        for (ExpMailDelivery d : mailRepository.findAll()) { // 메일 줄을 먼저 지운다(테스트 DB 에는 리포트를 가리키는 외래 키가 있다)
            if (MAIL.equals(d.getInterviewId()) || d.getInterviewId().equals(realKey)) {
                mailRepository.delete(d);
            }
        }
        for (String key : new String[] { NO_INTERVIEW, NO_INTERVIEW_LAST, STALE, STALE_LAST, MAIL, realKey }) {
            if (key != null && reportRepository.existsById(key)) {
                reportRepository.deleteById(key);
            }
        }
    }

    @Test
    void reportRetriesThenFailsAndStaleRowsAreRecovered() throws Exception {
        int max = reportWork.maxAttempts();
        // 면접을 찾지 못해 실패: 남은 횟수가 있으면 RETRY(다음 시도 때와 까닭), 마지막 시도면 FAILED
        report(NO_INTERVIEW, ExpInterviewReport.PENDING, 0, null);
        report(NO_INTERVIEW_LAST, ExpInterviewReport.PENDING, max - 1, null);
        reportWork.runOne(NO_INTERVIEW);
        reportWork.runOne(NO_INTERVIEW_LAST);
        awaitStatus(NO_INTERVIEW, ExpInterviewReport.RETRY);
        ExpInterviewReport retry = reportRepository.findById(NO_INTERVIEW).get();
        assertThat(retry.getAttemptCount()).isEqualTo(1);
        assertThat(retry.getNextAttemptAt()).isAfter(Times.now());
        assertThat(retry.getFailureReason()).contains("찾을 수 없습니다");
        awaitStatus(NO_INTERVIEW_LAST, ExpInterviewReport.FAILED);
        assertThat(reportRepository.findById(NO_INTERVIEW_LAST).get().getNextAttemptAt()).isNull();
        // 기다림이 남은 RETRY 는 다시 가져가지 않는다
        reportWork.runOne(NO_INTERVIEW);
        assertThat(reportRepository.findById(NO_INTERVIEW).get().getAttemptCount()).isEqualTo(1);

        // RUNNING 인 채 오래된 줄(서버가 멈췄다): 남은 횟수가 있으면 RETRY, 없으면 FAILED. 최근의 RUNNING 은 그대로
        LocalDateTime old = Times.now().minusHours(3);
        report(STALE, ExpInterviewReport.RUNNING, 1, old);
        report(STALE_LAST, ExpInterviewReport.RUNNING, max, old);
        reportWork.recoverStale();
        assertThat(reportRepository.findById(STALE).get().getReportStatus()).isEqualTo(ExpInterviewReport.RETRY);
        assertThat(reportRepository.findById(STALE).get().getFailureReason()).contains("멈췄습니다");
        assertThat(reportRepository.findById(STALE_LAST).get().getReportStatus()).isEqualTo(ExpInterviewReport.FAILED);

        // 이 서버가 지금 만들고 있는 시도는 오래돼도 그대로 둔다(2026-12-22. Agent 를 30분 넘게 기다릴 수 있다). 끝난 뒤에 남았으면 멈춘 것으로 본다
        report(STALE, ExpInterviewReport.RUNNING, 1, old);
        String token = ExpReportWork.token(STALE, reportRepository.findById(STALE).get().getLastAttemptedAt());
        reportWork.working.add(token);
        try {
            reportWork.recoverStale();
            assertThat(reportRepository.findById(STALE).get().getReportStatus()).isEqualTo(ExpInterviewReport.RUNNING);
        } finally {
            reportWork.working.remove(token);
        }
        reportWork.recoverStale();
        assertThat(reportRepository.findById(STALE).get().getReportStatus()).isEqualTo(ExpInterviewReport.RETRY);
    }

    @Test
    void laterAttemptsStillFinalizeTheRoomUntilRefined() throws Exception {
        // 첫 시도가 Agent finalize 를 부르기 전에 실패했다고 둔다(시도 1번, 다시 받아 적은 말 없음): 둘째 시도도 finalize 를 부른다(N9)
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);
        String today = Times.today().toString();
        JsonNode row = null;
        for (JsonNode x : apiGet(admin, "/api/v1/experienced/schedule").expect(200).json.get("items")) {
            if (x.get("date").asText().compareTo(today) > 0 && "SCHEDULED".equals(x.get("status").asText()) && !x.get("kindMissing").asBoolean()
                    && (row == null || x.get("date").asText().compareTo(row.get("date").asText()) < 0)) {
                row = x;
            }
        }
        assertThat(row).isNotNull();
        realKey = row.get("interviewId").asText();
        String interviewer = login(row.get("interviewers").get(0).get("employeeNo").asText());
        final String roomId = api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + realKey + "/room", null).expect(200).json.get("id").asText();
        final FakeAgentClient fake = (FakeAgentClient) agentClient;
        final int before = Collections.frequency(fake.getFinalizedRooms(), roomId);
        report(realKey, ExpInterviewReport.RETRY, 1, Times.now().minusMinutes(10));
        reportWork.runOne(realKey);
        await("둘째 시도의 finalize", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return Collections.frequency(fake.getFinalizedRooms(), roomId) > before;
            }
        });
        awaitStatus(realKey, ExpInterviewReport.SUCCEEDED);

        // 다시 받아 적은 말이 오지 않는다는 알림(2026-12-24): 받아 적은 말로 만든 리포트로 메일을 보내게 줄을 넣는다.
        // 다시 시도한다는 알림에는 넣지 않는다. 메일 설정은 이 확인 동안만 켠다
        String events = "/internal/v1/rooms/" + roomId + "/events";
        String mode = mailProperties.getMode();
        mailProperties.setMode("log");
        try {
            internal(HttpMethod.POST, events, "{\"type\":\"POST_STT_FAILED\",\"message\":\"m\",\"data\":{\"willRetry\":true}}").expect(200);
            assertThat(mailRepository.existsByInterviewId(realKey)).isFalse();
            internal(HttpMethod.POST, events, "{\"type\":\"POST_STT_FAILED\",\"message\":\"m\",\"data\":{\"willRetry\":false}}").expect(200);
            assertThat(mailRepository.existsByInterviewId(realKey)).isTrue();
        } finally {
            mailProperties.setMode(mode);
        }
    }

    @Test
    void mailRetriesThenFailsAndStuckRowsAreRecovered() throws Exception {
        MailProperties on = new MailProperties();
        on.setMode("log");
        on.setMaxAttempts(3);
        on.setRetryDelaySeconds(0);
        MailSender never = new MailSender() {
            @Override
            public String mode() {
                return "log";
            }

            @Override
            public void send(MailMessage message) {
                throw new IllegalStateException("주소가 없으면 부르지 않는다");
            }
        };
        ExpMailWork work = new ExpMailWork(mailRepository, reportRepository, interviewerRepository, scheduleRepository, applicantRepository,
                sessionRepository,
                new FakePersonDirectory(), on, Collections.<MailSender>singletonList(never), transactionManager);
        // 리포트가 아직 없으면 메일 줄을 가져가지 않는다(시도 횟수도 쓰지 않는다. 2026-12-24): 리포트가 만들어진 뒤에 나간다
        delivery("T9001", ExpInterviewReport.PENDING, 0, null);
        report(MAIL, ExpInterviewReport.RUNNING, 1, Times.now());
        work.runOnce();
        assertThat(mail("T9001").getAttemptCount()).isZero();
        assertThat(mail("T9001").getDeliveryStatus()).isEqualTo(ExpInterviewReport.PENDING);
        assertThat(work.requestIfNone(MAIL)).as("메일 줄이 이미 있으면 다시 넣지 않는다").isZero();
        report(MAIL, ExpInterviewReport.SUCCEEDED, 1, Times.now());
        // 사내 사람 정보에 없는 사번이라 주소가 없어 실패: max-attempts 번까지 RETRY, 그다음 FAILED
        work.runOnce();
        assertThat(mail("T9001").getDeliveryStatus()).isEqualTo(ExpInterviewReport.RETRY);
        assertThat(mail("T9001").getAttemptCount()).isEqualTo(1);
        assertThat(mail("T9001").getFailureReason()).contains("메일 주소가 없습니다");
        Thread.sleep(5);
        work.runOnce();
        Thread.sleep(5);
        work.runOnce();
        assertThat(mail("T9001").getAttemptCount()).isEqualTo(3);
        assertThat(mail("T9001").getDeliveryStatus()).isEqualTo(ExpInterviewReport.FAILED);
        assertThat(mail("T9001").getNextAttemptAt()).isNull();

        // 보내는 중(RUNNING)인 채 오래된 줄: 멈춘 것으로 보고 실패로 친다(남은 횟수가 있으면 RETRY). 앞에 남긴 주소는 그대로 둔다.
        // 다시 시도까지 기다리게 둔다(0초면 같은 실행에서 바로 다시 가져가 까닭이 바뀐다)
        on.setRetryDelaySeconds(300);
        delivery("T9002", ExpInterviewReport.RUNNING, 1, Times.now().minusHours(3));
        ExpMailDelivery stuck = mail("T9002");
        stuck.setRecipientEmail("t9002@example.com");
        mailRepository.save(stuck);
        work.runOnce();
        assertThat(mail("T9002").getDeliveryStatus()).isEqualTo(ExpInterviewReport.RETRY);
        assertThat(mail("T9002").getFailureReason()).contains("멈췄습니다");
        assertThat(mail("T9002").getRecipientEmail()).isEqualTo("t9002@example.com");
    }

    private void report(String key, String status, int attempts, LocalDateTime lastAttemptedAt) throws Exception {
        ExpInterviewReport r = reportRepository.findById(key).orElse(null);
        if (r == null) {
            r = new ExpInterviewReport();
            r.setInterviewId(key);
            r.setFresh(true);
        }
        r.setReportStatus(status);
        r.setAttemptCount(Integer.valueOf(attempts));
        r.setLastAttemptedAt(lastAttemptedAt);
        // 다시 시도를 기다리는 줄은 다음 시도 때가 있어야 한다(설계의 CHECK). 이미 지난 때로 넣어 바로 가져가게 한다
        r.setNextAttemptAt(ExpInterviewReport.RETRY.equals(status) ? Times.now().minusMinutes(1) : null);
        r.stamp(AuditedRow.SYSTEM, Times.now());
        final ExpInterviewReport row = r;
        // 면접 일정이 없는 면접 키로도 넣는다(면접을 찾지 못하는 경우를 본다)
        withoutForeignKeys(() -> reportRepository.save(row));
    }

    private void delivery(String employeeNo, String status, int attempts, LocalDateTime lastAttemptedAt) throws Exception {
        ExpMailDelivery d = new ExpMailDelivery();
        d.setInterviewId(MAIL);
        d.setUserId(employeeNo);
        d.setFresh(true);
        d.setDeliveryStatus(status);
        d.setAttemptCount(Integer.valueOf(attempts));
        d.setLastAttemptedAt(lastAttemptedAt);
        d.stamp(AuditedRow.SYSTEM, Times.now());
        // AI 리포트 줄 없이 메일 줄만 넣는다
        withoutForeignKeys(() -> mailRepository.save(d));
    }

    private ExpMailDelivery mail(String employeeNo) {
        return mailRepository.findById(new ExpMailDeliveryKey(MAIL, employeeNo)).get();
    }

    private void awaitStatus(final String key, final String status) throws Exception {
        await(key + " 이 " + status, new Callable<Boolean>() {
            @Override
            public Boolean call() {
                return status.equals(reportRepository.findById(key).map(ExpInterviewReport::getReportStatus).orElse(null));
            }
        });
    }
}
