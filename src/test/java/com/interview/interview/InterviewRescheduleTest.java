package com.interview.interview;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 경력 가져오기로 만든 면접은 일정을 `PATCH /interviews/{id}` 로 바꾸지 못한다(화면이 날짜를 가져온 줄에서 읽어, 바꾸면 화면과 어긋난다).
 * 설정(app.interview.reschedule-from-file)을 켜면 다시 바꿀 수 있고, 그렇게 만들지 않은 면접은 전처럼 바뀐다.
 */
class InterviewRescheduleTest extends ApiTestSupport {

    @Autowired
    private InterviewProperties props;

    @Test
    void importedInterviewKeepsItsScheduleUnlessTheSettingAllowsIt() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, "/api/v1/experienced/applicant-sync", null).expect(200);

        // 가져온 면접 하나와 그 면접위원
        String interviewer = null;
        JsonNode mine = null;
        for (JsonNode it : apiGet(admin, "/api/v1/experienced/schedule").expect(200).json.get("items")) {
            if (it.path("interviewId").isNumber() && it.path("interviewers").size() > 0) {
                interviewer = login(it.get("interviewers").get(0).get("employeeNo").asText());
                mine = it;
                break;
            }
        }
        assertThat(mine).as("가져온 면접").isNotNull();
        String url = "/api/v1/interviews/" + mine.get("interviewId").asLong();
        String before = apiGet(admin, url).expect(200).json.get("scheduledAt").asText();
        String other = "2031-03-04T10:00:00+09:00";

        // 면접위원도 관리자도 날짜를 바꾸지 못한다. 면접은 그대로다
        assertThat(api(HttpMethod.PATCH, interviewer, url, "{\"scheduledAt\":\"" + other + "\"}").expect(409).json.get("code").asText())
                .isEqualTo("INTERVIEW_SCHEDULE_FROM_FILE");
        assertThat(api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"" + other + "\"}").expect(409).json.get("code").asText())
                .isEqualTo("INTERVIEW_SCHEDULE_FROM_FILE");
        assertThat(apiGet(admin, url).expect(200).json.get("scheduledAt").asText()).isEqualTo(before);
        // 같은 일정을 다시 보내는 것과 일정이 아닌 것을 고치는 것은 된다
        api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"" + before + "\"}").expect(200);
        int minutes = apiGet(admin, url).expect(200).json.get("durationMinutes").asInt();
        api(HttpMethod.PATCH, admin, url, "{\"durationMinutes\":" + minutes + "}").expect(200);

        // 설정을 켜면 바뀐다(현업이 바꿔도 된다고 답했을 때). 확인 뒤 되돌린다
        props.setRescheduleFromFile(true);
        try {
            assertThat(api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"" + other + "\"}").expect(200).json.get("scheduledAt").asText())
                    .startsWith("2031-03-04");
            api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"" + before + "\"}").expect(200);
        } finally {
            props.setRescheduleFromFile(false);
        }
    }

    @Test
    void interviewNotMadeFromFilesCanStillBeRescheduled() throws Exception {
        String admin = login("E1001");
        JsonNode items = apiGet(admin, "/api/v1/interviews?size=200").expect(200).json.get("items");
        JsonNode seed = null;
        for (JsonNode it : items) { // 견본 면접은 서버가 뜰 때 가장 먼저 만들어져 번호가 가장 작다
            if (it.hasNonNull("scheduledAt") && (seed == null || it.get("id").asLong() < seed.get("id").asLong())) {
                seed = it;
            }
        }
        assertThat(seed).isNotNull();
        String url = "/api/v1/interviews/" + seed.get("id").asLong();
        String before = seed.get("scheduledAt").asText();
        try {
            assertThat(api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"2031-03-05T10:00:00+09:00\"}").expect(200).json.get("scheduledAt").asText())
                    .startsWith("2031-03-05");
        } finally {
            api(HttpMethod.PATCH, admin, url, "{\"scheduledAt\":\"" + before + "\"}").expect(200);
        }
    }
}
