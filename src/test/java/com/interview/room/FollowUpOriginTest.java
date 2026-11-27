package com.interview.room;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 꼬리 질문의 출처(origin): Agent 가 저장을 부탁할 때 보내면 그대로 저장하고, 보내지 않으면 ANSWER.
 * 출처를 적기 전에 저장된 줄(null)은 응답에서 ANSWER 로 준다.
 */
class FollowUpOriginTest extends FixtureTestSupport {

    @Autowired
    private FollowUpRepository followUpRepository;

    @Test
    void originIsSavedAndDefaultsToAnswer() throws Exception {
        String admin = login("E1001");
        String jobTitle = "출처검증직무";
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "ORIGIN-1", jobTitle, ApplicantType.CAREER);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        long roomId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id")
                .asLong();
        String internalUrl = "/internal/v1/rooms/" + roomId + "/follow-ups";

        // Agent 가 보내는 모양: { clientId, text, rationale, origin }. origin 이 없는 항목은 ANSWER.
        assertThat(internal(HttpMethod.POST, internalUrl, "{\"basedOnSeq\":3,\"items\":["
                + "{\"clientId\":\"f-3-1\",\"text\":\"미리 만든 질문\",\"rationale\":\"예상 꼬리 질문\",\"origin\":\"PREPARED\"},"
                + "{\"clientId\":\"f-3-2\",\"text\":\"답변에서 만든 질문\",\"rationale\":\"구체화\",\"origin\":\"ANSWER\"},"
                + "{\"clientId\":\"f-3-3\",\"text\":\"출처를 보내지 않은 질문\",\"rationale\":\"구체화\"},"
                + "{\"clientId\":\"f-3-4\",\"text\":\"출처가 null 인 질문\",\"origin\":null}]}").expect(200).json.get("saved").asInt())
                        .isEqualTo(4);

        JsonNode items = apiGet(admin, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items");
        assertThat(items).hasSize(4);
        assertThat(items.get(0).get("origin").asText()).isEqualTo("PREPARED");
        assertThat(items.get(1).get("origin").asText()).isEqualTo("ANSWER");
        assertThat(items.get(2).get("origin").asText()).isEqualTo("ANSWER");
        assertThat(items.get(3).get("origin").asText()).isEqualTo("ANSWER");
        // 기존 값은 그대로 온다.
        assertThat(items.get(0).get("clientId").asText()).isEqualTo("f-3-1");
        assertThat(items.get(0).get("basedOnSeq").asInt()).isEqualTo(3);
        assertThat(items.get(0).get("used").asBoolean()).isFalse();

        // DB 에도 보낸 값(없으면 ANSWER)이 들어 있다.
        assertThat(followUpRepository.findById(items.get(0).get("id").asLong()).get().getOrigin()).isEqualTo(FollowUpOrigin.PREPARED);
        assertThat(followUpRepository.findById(items.get(2).get("id").asLong()).get().getOrigin()).isEqualTo(FollowUpOrigin.ANSWER);

        // 모르는 값은 400 이고 저장하지 않는다.
        internal(HttpMethod.POST, internalUrl, "{\"items\":[{\"text\":\"모르는 출처\",\"origin\":\"SOMETHING\"}]}").expect(400);
        assertThat(apiGet(admin, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items")).hasSize(4);
    }

    @Test
    void rowSavedBeforeOriginExistedIsServedAsAnswer() throws Exception {
        String admin = login("E1001");
        String jobTitle = "예전출처검증직무";
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, "ORIGIN-2", jobTitle, ApplicantType.CAREER);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        long roomId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id")
                .asLong();

        // 출처 칸이 생기기 전에 저장된 줄: origin 이 null.
        FollowUp old = new FollowUp();
        old.setRoomId(roomId);
        old.setText("예전에 저장된 꼬리 질문");
        old.setCreatedAt(Times.now());
        followUpRepository.save(old);
        assertThat(followUpRepository.findById(old.getId()).get().getOrigin()).isNull();

        JsonNode items = apiGet(admin, "/api/v1/rooms/" + roomId + "/follow-ups").expect(200).json.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("origin").asText()).isEqualTo("ANSWER");
    }
}
