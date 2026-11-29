package com.interview.interview;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 면접 단위 조회 권한: 면접관은 자신이 배정된 면접의 것만 읽는다(배정되지 않았으면 403 FORBIDDEN). ADMIN 은 전부 읽는다.
 * 목록(면접, 면접자)은 면접관에게 자신의 것만 준다.
 */
class InterviewReadAccessTest extends FixtureTestSupport {

    @Test
    void interviewScopedReadsNeedAssignment() throws Exception {
        String admin = login("E1001");
        String assigned = login("E1002");
        String outsider = login("E1005");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "조회권한직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "RA-1", "조회권한직무", null);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        long roomId = api(HttpMethod.POST, assigned, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json
                .get("id").asLong();
        long jobId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/briefing/generate", null).expect(202).json
                .get("jobId").asLong();

        String base = "/api/v1/interviews/" + interviewId;
        String[] urls = { base, base + "/briefing", base + "/questions", base + "/question-feedback", base + "/criteria",
                base + "/my-evaluation", base + "/report", base + "/report/versions", base + "/jobs",
                "/api/v1/ai-jobs/" + jobId, "/api/v1/rooms/" + roomId, "/api/v1/rooms/" + roomId + "/utterances",
                "/api/v1/rooms/" + roomId + "/follow-ups", "/api/v1/candidates/" + candidate.getId(),
                "/api/v1/candidates/" + candidate.getId() + "/progress" };
        for (String url : urls) {
            JsonNode denied = apiGet(outsider, url).expect(403).json;
            assertThat(denied.get("code").asText()).as(url).isEqualTo("FORBIDDEN");
            apiGet(assigned, url).expect(200);
            apiGet(admin, url).expect(200);
        }
        assertThat(apiGet(outsider, base).json.get("message").asText()).isEqualTo("배정된 면접이 아닙니다.");
        assertThat(apiGet(outsider, "/api/v1/candidates/" + candidate.getId()).json.get("message").asText())
                .isEqualTo("배정된 면접의 면접자가 아닙니다.");

        // AI 참고 평가는 기본 설정에서 ADMIN 만 본다(전과 같다).
        apiGet(outsider, base + "/ai-evaluation").expect(403);
        apiGet(admin, base + "/ai-evaluation").expect(200);

        // 없는 면접 · 방 · 면접자는 전처럼 404
        assertThat(apiGet(outsider, "/api/v1/interviews/999999999").expect(404).json.get("code").asText())
                .isEqualTo("INTERVIEW_NOT_FOUND");
        assertThat(apiGet(outsider, "/api/v1/rooms/999999999/utterances").expect(404).json.get("code").asText())
                .isEqualTo("ROOM_NOT_FOUND");
        assertThat(apiGet(outsider, "/api/v1/candidates/999999999").expect(404).json.get("code").asText())
                .isEqualTo("CANDIDATE_NOT_FOUND");

        // 배정되면 읽을 수 있다.
        api(HttpMethod.PUT, admin, base + "/interviewers",
                "{\"interviewerIds\":[" + userRepository.findByEmployeeNo("E1005").get().getId() + "]}").expect(200);
        apiGet(outsider, base + "/report").expect(200);
        apiGet(outsider, "/api/v1/rooms/" + roomId).expect(200);
        apiGet(assigned, base + "/report").expect(403);
    }

    @Test
    void listsAreNarrowedToAssignedForInterviewers() throws Exception {
        String admin = login("E1001");
        String first = login("E1002");
        String second = login("E1005");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "목록권한직무");
        Candidate a = newCandidate(recruitmentId, Track.EXPERIENCED, "RL-1", "목록권한직무", null);
        Candidate b = newCandidate(recruitmentId, Track.EXPERIENCED, "RL-2", "목록권한직무", null);
        long interviewA = newInterview(admin, a.getId(), "JOB", "E1002");
        long interviewB = newInterview(admin, b.getId(), "JOB", "E1005");

        // 면접자 목록: 면접관은 자신이 배정된 면접의 면접자만
        String candidates = "/api/v1/recruitments/" + recruitmentId + "/candidates";
        JsonNode all = apiGet(admin, candidates).expect(200).json;
        assertThat(all.get("total").asInt()).isEqualTo(2);
        JsonNode mineOfFirst = apiGet(first, candidates).expect(200).json;
        assertThat(mineOfFirst.get("total").asInt()).isEqualTo(1);
        assertThat(mineOfFirst.get("items").get(0).get("id").asLong()).isEqualTo(a.getId().longValue());
        JsonNode mineOfSecond = apiGet(second, candidates).expect(200).json;
        assertThat(mineOfSecond.get("total").asInt()).isEqualTo(1);
        assertThat(mineOfSecond.get("items").get(0).get("id").asLong()).isEqualTo(b.getId().longValue());

        // 면접 목록: 면접관은 mine 을 주지 않아도 자신이 배정된 면접만
        String interviews = "/api/v1/interviews?recruitmentId=" + recruitmentId;
        assertThat(apiGet(admin, interviews).expect(200).json.get("total").asInt()).isEqualTo(2);
        JsonNode listOfFirst = apiGet(first, interviews).expect(200).json;
        assertThat(listOfFirst.get("total").asInt()).isEqualTo(1);
        assertThat(listOfFirst.get("items").get(0).get("id").asLong()).isEqualTo(interviewA);
        JsonNode listOfSecond = apiGet(second, interviews + "&mine=false").expect(200).json;
        assertThat(listOfSecond.get("total").asInt()).isEqualTo(1);
        assertThat(listOfSecond.get("items").get(0).get("id").asLong()).isEqualTo(interviewB);
        // ADMIN 의 mine=true 는 전처럼 자신이 배정된 면접만
        assertThat(apiGet(admin, interviews + "&mine=true").expect(200).json.get("total").asInt()).isZero();
    }

    @Test
    void candidateIsReadableWhenAssignedToAnyRoundButOtherRoundStaysClosed() throws Exception {
        String admin = login("E1001");
        String secondRound = login("E1005");
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, "차수권한직무");
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "RR-1", "차수권한직무", null);
        long firstId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        long secondId = newInterview(admin, candidate.getId(), "PERSONALITY", "E1005");

        // 2차에만 배정된 면접관: 면접자와 진행 상황(모든 차수), 2차의 사전 리포트는 읽는다.
        JsonNode detail = apiGet(secondRound, "/api/v1/candidates/" + candidate.getId()).expect(200).json;
        assertThat(detail.get("interviews")).hasSize(2);
        assertThat(apiGet(secondRound, "/api/v1/candidates/" + candidate.getId() + "/progress").expect(200).json.get("items"))
                .hasSize(2);
        apiGet(secondRound, "/api/v1/interviews/" + secondId + "/briefing").expect(200);
        // 배정되지 않은 1차의 면접 · 보고서 · 질문은 직접 읽지 못한다.
        apiGet(secondRound, "/api/v1/interviews/" + firstId).expect(403);
        apiGet(secondRound, "/api/v1/interviews/" + firstId + "/report").expect(403);
        apiGet(secondRound, "/api/v1/interviews/" + firstId + "/questions").expect(403);
    }
}
