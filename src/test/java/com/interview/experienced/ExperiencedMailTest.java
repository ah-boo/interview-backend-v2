package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.mail.MailProperties;
import com.interview.mail.MailService;
import com.interview.support.ApiTestSupport;

/**
 * 경력 면접의 리포트 메일: 면접 뒤 다시 받아 적은 전사(사후 STT 보정본)로 만든 리포트가 저장되면 면접위원에게 보낸다.
 * 메일 설정은 기본이 off 라, 이 테스트 안에서만 켰다가 끝나면 되돌린다(테스트끼리 설정을 같이 쓴다).
 * 다른 테스트(ExperiencedApiTest · ExperiencedMyApiTest)가 쓰는 지원자(EX-2026-0004)의 면접을 건드리지 않으려고, 오늘 면접이 있는 다른 지원자의 면접을 쓴다.
 */
class ExperiencedMailTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String TODAY = "EX-2026-0004";

    @Autowired
    private MailProperties props;
    @Autowired
    private MailService mailService;

    @AfterEach
    void mailOff() {
        props.setMode(MailProperties.OFF);
        props.setMaxAttempts(3);
        props.setRetryDelaySeconds(300);
    }

    @Test
    void mailGoesOutOnlyAfterTheReportMadeFromTheRefinedTranscript() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        JsonNode mine = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?date=" + Times.today()).expect(200).json.get("items")) {
            if (mine == null && !TODAY.equals(x.get("applicant").get("applicantId").asText()) && "SCHEDULED".equals(x.get("status").asText())
                    && x.get("interviewId").isNumber() && x.get("interviewers").size() > 0) {
                mine = x;
            }
        }
        // 오늘의 면접이 모두 시작됐거나 시간이 지난 때에는 이 흐름을 볼 수 없다
        Assumptions.assumeTrue(mine != null, "아직 시작 전인 오늘의 면접이 있을 때만 본다");
        final long interviewId = mine.get("interviewId").asLong();
        final String reportUrl = BASE + "/reports/" + interviewId;
        final String memberNo = mine.get("interviewers").get(0).get("employeeNo").asText();
        final String interviewer = login(memberNo);
        int total = mine.get("interviewers").size();

        // 메일을 보내는 설정(보내지 않고 기록만 하는 구현)
        props.setMode("log");

        long roomId = api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asLong();
        api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
        api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/end", null).expect(200);
        await("면접 직후의 초안 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "SUCCEEDED".equals(apiGet(admin, reportUrl).expect(200).json.get("report").get("status").asText());
            }
        });

        // 초안 리포트로는 보내지 않는다: 면접위원마다 "대기", 면접은 아직 진행 중
        assertThat(mailService.runOnce()).isZero();
        JsonNode draft = apiGet(admin, reportUrl).expect(200).json;
        assertThat(draft.get("state").asText()).isEqualTo("RUNNING");
        assertThat(draft.get("mail").get("sent").asInt()).isZero();
        assertThat(draft.get("mails").get(0).get("status").asText()).isEqualTo("PENDING");

        // 다시 받아 적은 전사가 오면 리포트를 다시 만들고, 그 리포트가 저장되면 메일을 접수한다
        String refined = "{\"sttModel\":\"whisper-large-v3\",\"items\":[{\"seq\":1,\"speaker\":\"CANDIDATE\",\"speakerMethod\":\"LLM\","
                + "\"rawText\":\"보정된 답변입니다\",\"refinedText\":\"보정된 답변입니다\",\"startMs\":1000,\"endMs\":1900,\"matchedQuestionId\":null}]}";
        internal(HttpMethod.PUT, "/internal/v1/rooms/" + roomId + "/refined-transcript", refined).expect(200);
        await("다시 받아 적은 전사로 만든 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "REFINED".equals(apiGet(admin, "/api/v1/interviews/" + interviewId + "/report").json.path("basis").asText());
            }
        });
        await("메일 접수", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return mailService.runOnce() > 0 || apiGet(admin, reportUrl).expect(200).json.get("mail").get("sent").asInt() > 0;
            }
        });
        mailService.runOnce();

        JsonNode done = apiGet(admin, reportUrl).expect(200).json;
        assertThat(done.get("mail").get("total").asInt()).isEqualTo(total);
        assertThat(done.get("mail").get("sent").asInt()).isEqualTo(total);
        assertThat(done.get("state").asText()).isEqualTo("DONE");
        assertThat(done.get("mails").get(0).get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(done.get("mails").get(0).get("attempts").asInt()).isEqualTo(1);
        assertThat(done.get("mails").get(0).get("doneAt").isNull()).isFalse();
        // 면접위원의 면접 후 화면: 내게 온 메일
        JsonNode my = apiGet(interviewer, "/api/v1/me/experienced/interviews/" + interviewId).expect(200).json;
        assertThat(my.get("myMail").get("status").asText()).isEqualTo("SUCCEEDED");
        // 목록의 숫자
        JsonNode reports = apiGet(admin, BASE + "/reports?size=50").expect(200).json;
        assertThat(reports.get("counts").get("mailDone").asInt()).isGreaterThanOrEqualTo(1);

        // 한 번만 보낸다: 다시 접수해도 늘지 않는다
        assertThat(mailService.runOnce()).isZero();
    }
}
