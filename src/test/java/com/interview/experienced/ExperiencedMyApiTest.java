package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 면접위원 > 경력(API 명세의 "면접위원" 장): 내가 면접위원인 면접, 면접 하나, 질문 다시 만들기와 처음 질문으로.
 * 가져오는 곳은 견본(FakeExperiencedSource)이다. 5번(EX-2026-0005)은 다음 평일 면접, 4번은 오늘 면접이다.
 */
class ExperiencedMyApiTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/experienced";
    private static final String BASE = "/api/v1/me/experienced";
    private static final String TODAY = "EX-2026-0004";
    private static final String NEXT = "EX-2026-0005";

    @Test
    void myInterviewsShowOnlyMineAndRegeneratedQuestionsAreOnlyMine() throws Exception {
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

        // 다시 만들기: 나만 바뀐다
        JsonNode personas = apiGet(first, "/api/v1/personas").expect(200).json.get("items");
        JsonNode persona = null;
        for (JsonNode p : personas) {
            if (p.get("enabled").asBoolean()) {
                persona = p;
            }
        }
        assertThat(api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/regenerate", "{\"personaId\":\"PSN0000000000000000\"}")
                .expect(400).json.get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        JsonNode made = api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/regenerate",
                "{\"personaId\":" + persona.get("id") + ",\"reasons\":[\"GO_DEEPER\",\"NOPE\"],\"note\":\"프로젝트를 더 깊게\"}").expect(200).json;
        // 다시 만든 횟수는 처음 질문으로 돌아가도 이어진다(지난 묶음이 남는다). 그래서 앞 값에 견준다
        int round = made.get("regen").get("round").asInt();
        assertThat(round).isGreaterThanOrEqualTo(1);
        assertThat(made.get("regen").get("personaName").asText()).isEqualTo(persona.get("name").asText());
        // 이유 · 메모는 받기만 하고 두지 않는다(새 표에 칸이 없다. 신입과 같다)
        assertThat(made.get("regen").get("reasons").size()).isZero();
        assertThat(made.get("regen").get("note").asText()).isEmpty();
        assertThat(made.get("defaultRenewed").asBoolean()).isFalse();
        assertThat(made.get("myPersona").get("id").asText()).isEqualTo(persona.get("id").asText());
        assertThat(made.get("questions").size()).isGreaterThan(0);
        assertThat(made.get("questions").get(0).get("text").asText()).startsWith("[" + persona.get("name").asText() + "]");
        // 내가 다시 만든 질문은 새 표의 내 묶음이다(질문 번호는 글자)
        assertThat(made.get("questions").get(0).get("id").asText()).matches("EQI[0-9]{16}");
        JsonNode others = apiGet(second, BASE + "/interviews/" + interviewId).expect(200).json;
        assertThat(others.get("regen").isNull()).as("다른 면접위원에게는 처음 질문이 그대로").isTrue();
        assertThat(others.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(others.get("myMemo").asText()).isEmpty();
        // 관리자 화면의 처음 질문은 그대로. 면접 방의 질문 목록은 면접위원마다 따로다(ExpRoomQuestions):
        // 다시 만든 사람에게는 내 묶음이, 다른 면접위원에게는 기본 질문이 보인다
        JsonNode adminSet = find(apiGet(admin, ADMIN_BASE + "/applicants/" + NEXT).expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(adminSet.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(apiGet(first, "/api/v1/interviews/" + interviewId + "/questions").expect(200).text)
                .contains("[" + persona.get("name").asText() + "]");
        assertThat(apiGet(second, "/api/v1/interviews/" + interviewId + "/questions").expect(200).text)
                .doesNotContain("[" + persona.get("name").asText() + "]");
        JsonNode again = api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/regenerate", "{}").expect(200).json;
        assertThat(again.get("regen").get("round").asInt()).isEqualTo(round + 1);
        assertThat(again.get("regen").get("personaId").isNull()).isTrue();

        // 처음 질문으로
        JsonNode back = api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/reset", null).expect(200).json;
        assertThat(back.get("regen").isNull()).isTrue();
        assertThat(back.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        // 다시 만든 묶음은 지우지 않고 지난 줄로 남는다(2026-12-07): 다음에 다시 만들면 횟수가 이어진다
        JsonNode third = api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/regenerate", "{}").expect(200).json;
        assertThat(third.get("regen").get("round").asInt()).isEqualTo(round + 2);
        assertThat(api(HttpMethod.POST, first, BASE + "/interviews/" + interviewId + "/questions/reset", null).expect(200).json.get("regen").isNull())
                .isTrue();
        api(HttpMethod.POST, second, BASE + "/interviews/0/questions/reset", null).expect(404);
    }

    /** 고른 질문만 다시 만들기(2026-12-06. API 명세 11.3 · 12.2): 면접위원은 지금 보이는 질문에서, 관리자는 기본 질문에서 고른다. */
    @Test
    void onlyPickedQuestionsAreRegenerated() throws Exception {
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
        api(HttpMethod.POST, first, url + "/questions/reset", null).expect(200);

        // 면접위원: 기본 질문(id 는 면접의 질문 번호)에서 하나를 고른다 → 그 질문만 새로 만든 내 묶음
        JsonNode base = apiGet(first, url).expect(200).json.get("questions");
        assertThat(base.get(0).get("regenerated").asBoolean()).isFalse();
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"NOPE\"]}").expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_CHANGED");
        JsonNode mine = api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + base.get(1).get("id").asText() + "\"]}")
                .expect(200).json;
        int round = mine.get("regen").get("round").asInt();
        assertThat(round).isGreaterThanOrEqualTo(1);
        assertThat(mine.get("regen").get("personaId").isNull()).as("지금 쓰는 내 묶음이 없으면 페르소나 없이").isTrue();
        JsonNode qs = mine.get("questions");
        assertThat(qs.size()).isEqualTo(base.size());
        assertThat(qs.get(0).get("text").asText()).isEqualTo(base.get(0).get("text").asText());
        assertThat(qs.get(0).get("regenerated").asBoolean()).isFalse();
        assertThat(qs.get(1).get("regenerated").asBoolean()).isTrue();
        assertThat(qs.get(1).get("id").asText()).matches("EQI[0-9]{16}");
        assertThat(qs.get(1).get("persona").isNull()).as("페르소나 없이 만들었다").isTrue();
        assertThat(qs.get(0).get("persona").isNull()).isTrue();
        assertThat(mine.get("regen").get("mains").asInt()).isEqualTo(1);
        assertThat(mine.get("regen").get("follows").asInt()).isZero();
        // 내 묶음에서 다시 고른다, 이번에는 페르소나를 골라서(2026-12-10): 고른 질문에만 그 페르소나가 붙고, 앞에 다시 만든 질문의 표시는 남는다
        JsonNode persona = null;
        for (JsonNode p : apiGet(first, "/api/v1/personas").expect(200).json.get("items")) {
            if (p.get("enabled").asBoolean()) {
                persona = p;
            }
        }
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + qs.get(2).get("id").asText()
                + "\"],\"personaId\":\"PSN0000000000000000\"}").expect(400).json.get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        JsonNode again = api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + qs.get(2).get("id").asText()
                + "\"],\"personaId\":" + persona.get("id") + "}").expect(200).json;
        assertThat(again.get("regen").get("round").asInt()).isEqualTo(round + 1);
        assertThat(again.get("questions").get(1).get("text").asText()).isEqualTo(qs.get(1).get("text").asText());
        assertThat(again.get("questions").get(1).get("regenerated").asBoolean()).isTrue();
        assertThat(again.get("questions").get(1).get("persona").isNull()).isTrue();
        assertThat(again.get("questions").get(2).get("regenerated").asBoolean()).isTrue();
        assertThat(again.get("questions").get(2).get("text").asText()).startsWith("[" + persona.get("name").asText() + "]");
        assertThat(again.get("questions").get(2).get("persona").get("id").asText()).isEqualTo(persona.get("id").asText());
        assertThat(again.get("questions").get(0).get("regenerated").asBoolean()).isFalse();
        assertThat(again.get("regen").get("mains").asInt()).isEqualTo(2);
        // 예상 꼬리 질문만 고른다(이 면접 종류가 예상 꼬리 질문을 만들 때만): 그 꼬리 질문만 바뀌고 그 페르소나가 붙는다
        JsonNode q0 = again.get("questions").get(0);
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + q0.get("id").asText() + "#f99\"]}")
                .expect(409).json.get("code").asText()).isEqualTo("QUESTION_CHANGED");
        if (q0.get("followUps").size() > 0) {
            JsonNode follow = api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + q0.get("id").asText()
                    + "#f0\"],\"personaId\":" + persona.get("id") + "}").expect(200).json;
            JsonNode fq = follow.get("questions").get(0);
            assertThat(fq.get("text").asText()).isEqualTo(q0.get("text").asText());
            assertThat(fq.get("regenerated").asBoolean()).isFalse();
            assertThat(fq.get("followUps").get(0).asText()).isNotEqualTo(q0.get("followUps").get(0).asText());
            assertThat(fq.get("followRegenerated").get(0).asBoolean()).isTrue();
            assertThat(fq.get("followPersonas").get(0).get("id").asText()).isEqualTo(persona.get("id").asText());
            assertThat(follow.get("regen").get("follows").asInt()).isEqualTo(1);
            assertThat(follow.get("regen").get("mains").asInt()).isEqualTo(2);
        }
        api(HttpMethod.POST, first, url + "/questions/reset", null).expect(200);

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
    void questionsAreLockedOnceTheInterviewHasStarted() throws Exception {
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
        assertThat(api(HttpMethod.POST, member, url + "/questions/regenerate", "{}").expect(409).json.get("code").asText()).isEqualTo("REGEN_LOCKED");
        assertThat(api(HttpMethod.POST, member, url + "/questions/reset", null).expect(409).json.get("code").asText()).isEqualTo("REGEN_LOCKED");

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
