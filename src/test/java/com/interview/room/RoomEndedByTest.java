package com.interview.room;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/** 방 응답의 endedBy: 면접을 끝낸 사용자의 이름. 끝나기 전에는 null 이다. */
class RoomEndedByTest extends FixtureTestSupport {

    @Test
    void endedByIsTheNameOfTheUserWhoEndedTheRoom() throws Exception {
        String admin = login("E1001");
        String jobTitle = "종료자검증직무";
        long recruitmentId = newRecruitment(admin, Track.NEW_GRAD, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.NEW_GRAD, "ENDED-BY-1", jobTitle, ApplicantType.OPEN);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        scheduleToday(admin, interviewId);

        String interviewer = login("E1002");
        String interviewerName = apiGet(interviewer, "/api/v1/me").expect(200).json.get("name").asText();
        String adminName = apiGet(admin, "/api/v1/me").expect(200).json.get("name").asText();
        assertThat(interviewerName).isNotEmpty().isNotEqualTo(adminName);

        // 만든 직후와 진행 중에는 endedBy 가 null 로 온다(필드는 있다).
        JsonNode created = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json;
        long roomId = created.get("id").asLong();
        assertThat(created.has("endedBy")).isTrue();
        assertThat(created.get("endedBy").isNull()).isTrue();
        JsonNode live = api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(200).json;
        assertThat(live.get("endedBy").isNull()).isTrue();

        // 시작한 사람(관리자)이 아니라 끝낸 사람(면접위원)의 이름이 온다.
        JsonNode ended = api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/end", null).expect(200).json;
        assertThat(ended.get("status").asText()).isEqualTo("ENDED");
        assertThat(ended.get("endedBy").asText()).isEqualTo(interviewerName);

        // 다시 읽어도, 다른 사람이 읽어도 같다. 방을 다시 열어도(이미 있으면 그 방) 같다.
        assertThat(apiGet(admin, "/api/v1/rooms/" + roomId).expect(200).json.get("endedBy").asText()).isEqualTo(interviewerName);
        assertThat(api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("endedBy")
                .asText()).isEqualTo(interviewerName);

        // 이미 끝난 방을 다시 끝내려 해도(409) 끝낸 사람은 바뀌지 않는다.
        api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/end", null).expect(409);
        assertThat(apiGet(admin, "/api/v1/rooms/" + roomId).expect(200).json.get("endedBy").asText()).isEqualTo(interviewerName);
    }
}
