package com.interview.memo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/** 면접 방의 내 메모(API 명세의 "사용자와 권한 · 내 메모" 절): 면접위원마다 따로 저장하고 나만 본다. */
class MyMemoApiTest extends FixtureTestSupport {

    @Test
    void memoIsSavedPerInterviewerAndOnlyMineIsVisible() throws Exception {
        String admin = login("E1001");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "메모검증직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "MM-1", "메모검증직무", null);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002", "E1003");
        String url = "/api/v1/interviews/" + interviewId + "/my-memo";
        String first = login("E1002");
        String second = login("E1003");

        // 저장한 적이 없으면 빈 메모
        JsonNode empty = apiGet(first, url).expect(200).json;
        assertThat(empty.get("memo").asText()).isEqualTo("");
        assertThat(empty.get("savedAt").isNull()).isTrue();

        JsonNode saved = api(HttpMethod.PUT, first, url, "{\"memo\":\"  답변이 구체적이다.\\n수치를 다시 확인\"}").expect(200).json;
        assertThat(saved.get("memo").asText()).isEqualTo("  답변이 구체적이다.\n수치를 다시 확인");
        assertThat(saved.get("savedAt").asText()).isNotEmpty();
        assertThat(apiGet(first, url).expect(200).json.get("memo").asText()).isEqualTo("  답변이 구체적이다.\n수치를 다시 확인");

        // 다른 면접위원에게는 보이지 않고, 그 사람의 메모는 따로 저장된다
        assertThat(apiGet(second, url).expect(200).json.get("memo").asText()).isEqualTo("");
        api(HttpMethod.PUT, second, url, "{\"memo\":\"둘째 면접위원의 메모\"}").expect(200);
        assertThat(apiGet(first, url).expect(200).json.get("memo").asText()).isEqualTo("  답변이 구체적이다.\n수치를 다시 확인");
        assertThat(apiGet(second, url).expect(200).json.get("memo").asText()).isEqualTo("둘째 면접위원의 메모");

        // 다시 저장하면 덮어쓴다. 비워도 저장한 때는 남는다
        api(HttpMethod.PUT, first, url, "{\"memo\":\"고친 메모\"}").expect(200);
        assertThat(apiGet(first, url).expect(200).json.get("memo").asText()).isEqualTo("고친 메모");
        JsonNode cleared = api(HttpMethod.PUT, first, url, "{}").expect(200).json;
        assertThat(cleared.get("memo").asText()).isEqualTo("");
        assertThat(cleared.get("savedAt").asText()).isNotEmpty();
        assertThat(apiGet(second, url).expect(200).json.get("memo").asText()).isEqualTo("둘째 면접위원의 메모");
    }

    @Test
    void memoOfInterviewNotMineIsNotFound() throws Exception {
        String admin = login("E1001");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "메모권한직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "MM-2", "메모권한직무", null);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        String url = "/api/v1/interviews/" + interviewId + "/my-memo";
        api(HttpMethod.PUT, login("E1002"), url, "{\"memo\":\"내 메모\"}").expect(200);

        // 배정되지 않은 면접위원
        String outsider = login("E1005");
        JsonNode notMine = apiGet(outsider, url).expect(404).json;
        assertThat(notMine.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        assertThat(notMine.get("message").asText()).isEqualTo("내가 면접위원인 면접이 아닙니다.");
        assertThat(api(HttpMethod.PUT, outsider, url, "{\"memo\":\"남의 면접\"}").expect(404).json.get("code").asText())
                .isEqualTo("MY_INTERVIEW_NOT_FOUND");
        // 관리자도 배정되지 않았으면 같다(남의 메모를 볼 길이 없다)
        assertThat(apiGet(admin, url).expect(404).json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        assertThat(api(HttpMethod.PUT, admin, url, "{\"memo\":\"관리자\"}").expect(404).json.get("code").asText())
                .isEqualTo("MY_INTERVIEW_NOT_FOUND");
        // 없는 면접
        assertThat(apiGet(admin, "/api/v1/interviews/999999999/my-memo").expect(404).json.get("code").asText())
                .isEqualTo("MY_INTERVIEW_NOT_FOUND");
        apiGet(null, url).expect(401);

        // 관리자가 그 면접의 면접위원이면 자기 메모를 쓴다
        long mine = newInterview(admin, candidate.getId(), "PERSONALITY", "E1001");
        String mineUrl = "/api/v1/interviews/" + mine + "/my-memo";
        api(HttpMethod.PUT, admin, mineUrl, "{\"memo\":\"관리자가 맡은 면접\"}").expect(200);
        assertThat(apiGet(admin, mineUrl).expect(200).json.get("memo").asText()).isEqualTo("관리자가 맡은 면접");
    }

    @Test
    void memoLongerThanLimitIsCut() throws Exception {
        String admin = login("E1001");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "메모길이직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "MM-3", "메모길이직무", null);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        String url = "/api/v1/interviews/" + interviewId + "/my-memo";
        String interviewer = login("E1002");

        StringBuilder exact = new StringBuilder();
        for (int i = 0; i < 4000; i++) {
            exact.append('가');
        }
        JsonNode cut = api(HttpMethod.PUT, interviewer, url, "{\"memo\":\"" + exact + "나다\"}").expect(200).json;
        assertThat(cut.get("memo").asText()).hasSize(4000).isEqualTo(exact.toString());
        assertThat(apiGet(interviewer, url).expect(200).json.get("memo").asText()).hasSize(4000);
    }
}
