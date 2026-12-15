package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 면접위원 > 경력(API 명세의 "면접위원" 장): 내가 면접위원인 면접, 면접 하나, 페르소나 칩(2026-12-15. 다시 만들기 · 처음 질문으로는 없앴다).
 * 가져오는 곳은 견본(FakeExperiencedSource)이다. 5번(EX-2026-0005)은 다음 평일 면접, 4번은 오늘 면접이다.
 */
class ExperiencedMyApiTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/experienced";
    private static final String BASE = "/api/v1/me/experienced";
    private static final String TODAY = "EX-2026-0004";
    private static final String NEXT = "EX-2026-0005";

    @Test
    void myInterviewsShowOnlyMineAndPersonaChipsOnlyRestyle() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        JsonNode row = find(apiGet(admin, ADMIN_BASE + "/schedule?q=" + NEXT).expect(200).json.get("items"), "interviewType", "JOB");
        final String interviewId = row.get("interviewId").asText();
        String firstNo = row.get("interviewers").get(0).get("employeeNo").asText();
        String secondNo = row.get("interviewers").get(1).get("employeeNo").asText();
        final String first = login(firstNo);
        String second = login(secondNo);
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return apiGet(first, BASE + "/interviews/" + interviewId).expect(200).json.get("questions").size() > 0;
            }
        });

        // 목록: 내가 면접위원인 면접만, 시각 순. 끝나지 않은 면접의 report 는 null
        JsonNode list = apiGet(first, BASE + "/interviews").expect(200).json.get("items");
        assertThat(list.size()).isGreaterThan(0);
        String before = "";
        for (JsonNode item : list) {
            assertThat(item.get("interviewers").toString()).contains(firstNo);
            assertThat(item.get("scheduledAt").asText().compareTo(before)).isGreaterThanOrEqualTo(0);
            before = item.get("scheduledAt").asText();
            if (!"DONE".equals(item.get("status").asText())) {
                assertThat(item.get("report").isNull()).isTrue();
            }
        }
        assertThat(find(list, "interviewId", interviewId)).isNotNull();
        // 관리자는 면접위원이 아니라 볼 것이 없다
        assertThat(apiGet(admin, BASE + "/interviews").expect(200).json.get("items").size()).isZero();
        assertThat(apiGet(admin, BASE + "/interviews/" + interviewId).expect(404).json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        assertThat(apiGet(first, BASE + "/interviews/0").expect(404).json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        // 남의 면접: 내가 들어 있지 않은 면접을 하나 찾아 불러 본다
        for (JsonNode x : apiGet(admin, ADMIN_BASE + "/schedule").expect(200).json.get("items")) {
            if (!x.get("interviewId").asText().isEmpty() && !x.get("interviewers").toString().contains("\"" + firstNo + "\"")) {
                apiGet(first, BASE + "/interviews/" + x.get("interviewId").asText()).expect(404);
                break;
            }
        }

        // 면접 하나
        JsonNode one = apiGet(first, BASE + "/interviews/" + interviewId).expect(200).json;
        assertThat(one.get("interviewId").asText()).isEqualTo(interviewId);
        assertThat(one.get("status").asText()).isEqualTo("SCHEDULED");
        assertThat(one.get("agent").get("track").asText()).isEqualTo("EXPERIENCED");
        assertThat(one.get("brief").get("history").size()).isGreaterThan(0);
        // 면접 종류별 요약(2026-12-15. API 명세 12.2): 그 면접의 면접 종류의 것
        assertThat(one.get("kindSummary").isObject()).isTrue();
        assertThat(one.get("kindSummary").has("status")).isTrue();
        assertThat(one.get("brief").has("finalEducation")).isTrue();
        assertThat(one.get("regen").isNull()).isTrue();
        assertThat(one.get("regenLocked").asBoolean()).isFalse();
        // 날짜 규칙으로 지금 시작할 수 있는가: 면접일에만 시작하는 규칙이 켜져 있으면(기본) 면접일이 오늘일 때만(API 명세 12장)
        assertThat(one.get("startableToday").asBoolean())
                .isEqualTo(com.interview.common.Times.today().toString().equals(one.get("date").asText()));
        assertThat(one.get("durationMinutes").asInt()).isGreaterThan(0);
        assertThat(one.get("followUp").get("max").asInt()).isEqualTo(2);
        assertThat(one.get("followUp").has("pick")).isTrue();
        assertThat(one.get("myMemo").asText()).isEmpty();
        assertThat(one.get("report").isNull()).isTrue();
        assertThat(one.get("myMail").isNull()).isTrue();
        assertThat(one.get("questionNote").asText()).isEmpty();
        String baseText = one.get("questions").get(0).get("text").asText();
        assertThat(one.get("questions").get(0).get("baseText").asText()).isEqualTo(baseText);
        assertThat(one.get("questions").get(0).get("rewritten").asBoolean()).isFalse();
        // 같은 번호로 면접 방의 메모가 동작한다
        api(HttpMethod.PUT, first, "/api/v1/interviews/" + interviewId + "/my-memo", "{\"memo\":\"확인할 것\"}").expect(200);
        assertThat(apiGet(first, BASE + "/interviews/" + interviewId).expect(200).json.get("myMemo").asText()).isEqualTo("확인할 것");

        // 다시 만들기 · 처음 질문으로는 없앴다(2026-12-15)
        api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/regenerate", "{}").expect(404);
        api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/reset", null).expect(404);
        assertThat(one.get("defaultRenewed").asBoolean()).isFalse();
        assertThat(one.get("personaId").isNull()).isTrue();

        // 페르소나 칩: 기본 질문이 끝나면 페르소나마다 말투만 바꾼 질문이 만들어진다(API 명세 11.3 "페르소나 묶음")
        await("페르소나 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode chips = apiGet(first, BASE + "/interviews/" + interviewId).expect(200).json.get("personas");
                if (chips.size() == 0) {
                    return false;
                }
                for (JsonNode c : chips) {
                    if (!"READY".equals(c.get("state").asText())) {
                        return false;
                    }
                }
                return true;
            }
        });
        JsonNode chip = apiGet(first, BASE + "/interviews/" + interviewId).expect(200).json.get("personas").get(0);
        String pid = chip.get("id").asText();
        JsonNode styled = apiGet(first, BASE + "/interviews/" + interviewId + "?personaId=" + pid).expect(200).json;
        assertThat(styled.get("personaId").asText()).isEqualTo(pid);
        assertThat(styled.get("regen").isNull()).isTrue();
        assertThat(styled.get("questions").size()).isEqualTo(one.get("questions").size());
        JsonNode sq = styled.get("questions").get(0);
        assertThat(sq.get("text").asText()).startsWith("[" + chip.get("name").asText() + "]");
        assertThat(sq.get("defaultQuestionId").asText()).isEqualTo(one.get("questions").get(0).get("id").asText());
        assertThat(sq.get("baseText").asText()).isEqualTo(sq.get("text").asText());
        assertThat(apiGet(first, BASE + "/interviews/" + interviewId + "?personaId=PSN0000000000000000").expect(404).json.get("code").asText())
                .isEqualTo("PERSONA_NOT_FOUND");
        // 다른 면접위원 · 관리자 화면에는 그대로 기본 질문
        JsonNode others = apiGet(second, BASE + "/interviews/" + interviewId).expect(200).json;
        assertThat(others.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(others.get("myMemo").asText()).isEmpty();
        JsonNode adminSet = find(apiGet(admin, ADMIN_BASE + "/applicants/" + NEXT).expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(adminSet.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        // 면접 방: 모든 면접위원이 기본 질문 묶음. 페르소나를 주면 id 는 그대로, 글만 바뀐다(API 명세 17.1)
        JsonNode roomBase = apiGet(first, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items");
        JsonNode roomStyled = apiGet(first, "/api/v1/interviews/" + interviewId + "/questions?personaId=" + pid).expect(200).json.get("items");
        assertThat(roomStyled.size()).isEqualTo(roomBase.size());
        assertThat(roomStyled.get(0).get("id").asText()).isEqualTo(roomBase.get(0).get("id").asText());
        assertThat(roomBase.get(0).get("id").asText()).isEqualTo(one.get("questions").get(0).get("id").asText());
        assertThat(roomStyled.get(0).get("text").asText()).isEqualTo(sq.get("text").asText());
        assertThat(apiGet(second, "/api/v1/interviews/" + interviewId + "/questions").expect(200).json.get("items").get(0).get("text").asText())
                .isEqualTo(baseText);
        // 모르는 페르소나면 면접 방은 기본 글 그대로(면접 중에 막히지 않게)
        assertThat(apiGet(first, "/api/v1/interviews/" + interviewId + "/questions?personaId=PSN0000000000000000").expect(200).json.get("items")
                .get(0).get("text").asText()).isEqualTo(baseText);
    }

    /** 고른 질문만 다시 만들기(2026-12-06. API 명세 11.3): 관리자가 기본 질문에서 고르면 면접위원 화면의 질문도 바뀐다. */
    @Test
    void adminPickedRegenerationReachesInterviewers() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        JsonNode row = find(apiGet(admin, ADMIN_BASE + "/schedule?q=" + NEXT).expect(200).json.get("items"), "interviewType", "JOB");
        final String interviewId = row.get("interviewId").asText();
        final String first = login(row.get("interviewers").get(0).get("employeeNo").asText());
        final String url = BASE + "/interviews/" + interviewId;
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return apiGet(first, url).expect(200).json.get("questions").size() > 1;
            }
        });

        // 관리자: 기본 질문에서 고른다. 면접의 질문으로도 옮겨 적는다.
        // 2026-12-09: 요청 안에서 기다리지 않는다. 접수한 모습(앞의 질문 그대로)을 돌려주고 다른 스레드에서 만든다
        final JsonNode adminSet = find(apiGet(admin, ADMIN_BASE + "/applicants/" + NEXT).expect(200).json.get("interviews"), "interviewType", "JOB");
        String pick = adminSet.get("questions").get(0).get("id").asText();
        assertThat(api(HttpMethod.POST, admin, ADMIN_BASE + "/applicants/" + NEXT + "/questions/regenerate", "{\"questionIds\":[\"" + pick + "\"]}")
                .expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        JsonNode accepted = find(api(HttpMethod.POST, admin, ADMIN_BASE + "/applicants/" + NEXT + "/questions/regenerate",
                "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + pick + "\"]}").expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(accepted.get("questions").size()).as("만드는 동안에도 앞의 질문").isEqualTo(adminSet.get("questions").size());
        await("관리자의 고른 질문 다시 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode s = find(apiGet(admin, ADMIN_BASE + "/applicants/" + NEXT).expect(200).json.get("interviews"), "interviewType", "JOB");
                return !s.get("partialRunning").asBoolean() && s.get("round").asInt() == adminSet.get("round").asInt() + 1;
            }
        });
        JsonNode picked = find(apiGet(admin, ADMIN_BASE + "/applicants/" + NEXT).expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(picked.get("round").asInt()).isEqualTo(adminSet.get("round").asInt() + 1);
        assertThat(picked.get("questions").size()).isEqualTo(adminSet.get("questions").size());
        assertThat(picked.get("questions").get(0).get("regenerated").asBoolean()).isTrue();
        assertThat(picked.get("questions").get(1).get("regenerated").asBoolean()).isFalse();
        assertThat(picked.get("questions").get(1).get("text").asText()).isEqualTo(adminSet.get("questions").get(1).get("text").asText());
        JsonNode published = apiGet(first, url).expect(200).json.get("questions");
        assertThat(published.get(0).get("text").asText()).isEqualTo(picked.get("questions").get(0).get("text").asText());
    }

    @Test
    void startedInterviewIsLockedAndShowsReportState() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        JsonNode row = find(apiGet(admin, ADMIN_BASE + "/schedule?q=" + TODAY).expect(200).json.get("items"), "interviewType", "PERSONALITY");
        String interviewId = row.get("interviewId").asText();
        String member = login(row.get("interviewers").get(0).get("employeeNo").asText());
        String url = BASE + "/interviews/" + interviewId;
        if ("SCHEDULED".equals(row.get("status").asText())) {
            assertThat(apiGet(member, url).expect(200).json.get("regenLocked").asBoolean()).isFalse();
            String roomId = api(HttpMethod.POST, member, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asText();
            api(HttpMethod.POST, member, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
        }
        JsonNode live = apiGet(member, url).expect(200).json;
        assertThat(live.get("status").asText()).isIn("IN_PROGRESS", "DONE");
        assertThat(live.get("regenLocked").asBoolean()).isTrue();

        // 끝내면 목록과 상세에 리포트 작업의 상태가 붙고, 메일은 보내지 않는다
        if (!"DONE".equals(live.get("status").asText())) {
            String roomId = api(HttpMethod.POST, member, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asText();
            api(HttpMethod.POST, member, "/api/v1/rooms/" + roomId + "/end", null).expect(200);
        }
        JsonNode done = apiGet(member, url).expect(200).json;
        assertThat(done.get("status").asText()).isEqualTo("DONE");
        assertThat(done.get("report").get("status").asText()).isIn("PENDING", "RUNNING", "SUCCEEDED", "FAILED", "SKIPPED");
        assertThat(done.get("myMail").get("status").asText()).isEqualTo("SKIPPED");
        assertThat(done.get("myMail").get("skipReason").asText()).isEqualTo("MAIL_OFF");
        JsonNode inList = find(apiGet(member, BASE + "/interviews").expect(200).json.get("items"), "interviewId", interviewId);
        assertThat(inList.get("report").get("status").asText()).isNotEmpty();
    }

    private static JsonNode find(JsonNode items, String field, String value) {
        for (JsonNode item : items) {
            if (item.has(field) && value.equals(item.get(field).asText())) {
                return item;
            }
        }
        return null;
    }
}
