package com.interview.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.FollowUpSetting;
import com.interview.agentconfig.FollowUpSettingRepository;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * Agent 가 방을 열 때 읽는 방 정보(context)의 followUp: 그 면접에 맞는 면접 종류(에이전트)의 꼬리 질문 설정.
 * 면접의 구분 + 지원자의 유형 + 면접의 종류로 면접 종류를 찾고, 맞는 것이 없으면 null 이다.
 */
class RoomContextFollowUpTest extends FixtureTestSupport {

    private static final String AGENTS = "/api/v1/agents";

    @Autowired
    private FollowUpSettingRepository followUpSettingRepository;

    private String admin;
    /** 이 테스트가 꼬리 질문 설정을 고친 줄의 고치기 전 값. 끝나면 되돌린다(에이전트마다 줄이 하나씩 반드시 있어 지우지 않는다). */
    private final List<FollowUpSetting> before = new ArrayList<FollowUpSetting>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() {
        for (FollowUpSetting old : before) {
            FollowUpSetting setting = followUpSettingRepository.findById(old.getAgentId()).get();
            setting.setPrompt(old.getPrompt());
            setting.setCount(old.getCount());
            setting.setUsePersonaTone(old.getUsePersonaTone());
            setting.setBan(old.getBan());
            setting.touch(old.getUpdatedBy(), old.getUpdatedAt());
            followUpSettingRepository.saveAndFlush(setting);
        }
        before.clear();
    }

    @Test
    void contextCarriesTheFollowUpSettingOfTheMatchingAgent() throws Exception {
        // 경력 · 기업경력+석사 · 인성 면접의 꼬리 질문 설정을 저장한다.
        String kind = seededId("EXPERIENCED", "CAREER_MASTER", "PERSONALITY");
        FollowUpSetting saved = followUpSettingRepository.findById(kind).get();
        FollowUpSetting old = new FollowUpSetting();
        old.setAgentId(kind);
        old.setPrompt(saved.getPrompt());
        old.setCount(saved.getCount());
        old.setUsePersonaTone(saved.getUsePersonaTone());
        old.setBan(saved.getBan());
        old.touch(saved.getUpdatedBy(), saved.getUpdatedAt());
        before.add(old);
        api(HttpMethod.PUT, admin, AGENTS + "/" + kind + "/follow-up",
                "{\"prompt\":\"방정보검증 지침\",\"count\":3,\"usePersonaTone\":false,\"ban\":\"방정보검증 금지 질문\"}").expect(200);

        // 그 유형 · 그 종류의 면접: 저장한 설정이 실린다.
        Created matching = newRoom(Track.EXPERIENCED, "CTX-FU-1", ApplicantType.CAREER_MASTER, "PERSONALITY");
        Result context = internal(HttpMethod.GET, "/internal/v1/rooms/" + matching.roomId + "/context", null).expect(200);
        JsonNode followUp = context.json.get("followUp");
        assertThat(followUp.get("prompt").asText()).isEqualTo("방정보검증 지침");
        assertThat(followUp.get("count").asInt()).isEqualTo(3);
        assertThat(followUp.get("ban").asText()).isEqualTo("방정보검증 금지 질문");
        // prompt, count, ban 만 넘긴다.
        assertThat(followUp.size()).isEqualTo(3);

        // 기존 값은 그대로이고, 지원자의 이름 · 번호는 들어가지 않는다.
        assertThat(context.json.get("roomId").asLong()).isEqualTo(matching.roomId);
        assertThat(context.json.get("track").asText()).isEqualTo("EXPERIENCED");
        assertThat(context.json.get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(context.text).doesNotContain(matching.candidate.getName()).doesNotContain(matching.candidate.getApplicantNo());

        // 같은 유형의 다른 종류(직무 면접)는 그 면접 종류의 설정(여기서는 저장한 적 없는 기본값)이 실린다.
        Created otherKind = newRoom(Track.EXPERIENCED, "CTX-FU-2", ApplicantType.CAREER_MASTER, "JOB");
        JsonNode defaults = internal(HttpMethod.GET, "/internal/v1/rooms/" + otherKind.roomId + "/context", null).expect(200).json
                .get("followUp");
        JsonNode expected = apiGet(admin, AGENTS + "/" + seededId("EXPERIENCED", "CAREER_MASTER", "JOB") + "/follow-up").expect(200).json;
        assertThat(defaults.get("prompt").asText()).isEqualTo(expected.get("prompt").asText()).isNotEqualTo("방정보검증 지침");
        assertThat(defaults.get("count").asInt()).isEqualTo(expected.get("count").asInt());
        assertThat(defaults.get("ban").asText()).isEqualTo(expected.get("ban").asText());
    }

    @Test
    void followUpIsNullWhenNoAgentMatches() throws Exception {
        // 지원자의 유형을 모른다.
        Created unknownType = newRoom(Track.EXPERIENCED, "CTX-FU-3", null, "JOB");
        assertNullFollowUp(unknownType.roomId);

        // 유형이 그 구분의 것이 아니다(신입 채용의 지원자에 경력 유형).
        Created otherTrack = newRoom(Track.NEW_GRAD, "CTX-FU-4", ApplicantType.CAREER, "JOB");
        assertNullFollowUp(otherTrack.roomId);

        // 신입 · 공채 · 직무 면접은 맞는 면접 종류가 있다(면접 AI 사용 여부는 여기서 보지 않는다).
        Created newGrad = newRoom(Track.NEW_GRAD, "CTX-FU-5", ApplicantType.OPEN, "JOB");
        JsonNode followUp = internal(HttpMethod.GET, "/internal/v1/rooms/" + newGrad.roomId + "/context", null).expect(200).json
                .get("followUp");
        assertThat(followUp.isNull()).isFalse();
        assertThat(followUp.get("prompt").asText()).isNotEmpty();
        assertThat(followUp.get("count").asInt()).isBetween(1, 3);
    }

    private void assertNullFollowUp(long roomId) throws Exception {
        JsonNode context = internal(HttpMethod.GET, "/internal/v1/rooms/" + roomId + "/context", null).expect(200).json;
        // 필드는 있고 값이 null 이다.
        assertThat(context.has("followUp")).isTrue();
        assertThat(context.get("followUp").isNull()).isTrue();
    }

    /** 새 채용 · 지원자 · 면접 · 방. */
    private Created newRoom(Track track, String applicantNo, ApplicantType applicantType, String interviewType) throws Exception {
        // 직무 이름은 방 정보에 실리므로 지원자 번호를 넣지 않는다.
        String jobTitle = "방정보검증직무 " + applicantNo.substring(applicantNo.lastIndexOf('-') + 1);
        long recruitmentId = newRecruitment(admin, track, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, track, applicantNo, jobTitle, applicantType);
        long interviewId = newInterview(admin, candidate.getId(), interviewType, "E1002");
        long roomId = api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id")
                .asLong();
        return new Created(candidate, roomId);
    }

    private static class Created {
        final Candidate candidate;
        final long roomId;

        Created(Candidate candidate, long roomId) {
            this.candidate = candidate;
            this.roomId = roomId;
        }
    }

    /** 처음 넣은 열네 개 가운데 하나의 ID. */
    private String seededId(String track, String applicantType, String interviewType) throws Exception {
        for (JsonNode a : apiGet(admin, AGENTS).expect(200).json.get("items")) {
            if (track.equals(a.get("track").asText()) && applicantType.equals(a.get("applicantType").asText())
                    && interviewType.equals(a.get("interviewType").asText())) {
                return a.get("id").asText();
            }
        }
        throw new AssertionError("처음 넣은 면접 종류가 없습니다: " + track + " " + applicantType + " " + interviewType);
    }
}
