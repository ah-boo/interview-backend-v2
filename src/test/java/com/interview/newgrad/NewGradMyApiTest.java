package com.interview.newgrad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.Callable;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.support.ApiTestSupport;

/**
 * 면접위원 > 신입(API 명세의 "면접위원" 장): 내가 들어가는 조, 조 하나, 지원자의 사전 리포트와 질문, 질문 다시 만들기와 처음 질문으로.
 * 올린 파일은 종류마다 하나라 이 테스트가 필요한 파일을 스스로 올린다.
 */
class NewGradMyApiTest extends ApiTestSupport {

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    private static final String ADMIN_BASE = "/api/v1/new-grad";
    private static final String BASE = "/api/v1/me/new-grad";

    @Test
    void myGroupsAndRegeneratedQuestionsAreOnlyMine() throws Exception {
        final String admin = login("E1001");
        String past = Times.today().minusDays(2).toString();
        String future = Times.today().plusDays(5).toString();
        uploadTo(admin, ADMIN_BASE + "/schedule-files", "일정_지원자.xlsx", sheet(
                new String[] { "번호", "이름", "접수번호", "부문", "직군", "전공계열", "평가위원조", "평가조", "면접일자", "시간" },
                new String[][] { { "1", "내조둘", "MG-0002", "부문값", "회로설계", "전기전자", "MC1", "2", future, "오전" },
                        { "2", "내조하나", "MG-0001", "부문값", "회로설계", "전기전자", "MC1", "1", future, "오전" },
                        { "3", "지난조", "MG-0003", "부문값", "회로설계", "전기전자", "MP1", "1", past, "오전" },
                        { "4", "남의조", "MG-0004", "부문값", "회로설계", "전기전자", "MX1", "1", future, "오전" },
                        { "5", "정보없음", "MG-0005", "부문값", "회로설계", "전기전자", "MC1", "3", future, "오전" } }),
                "kind", "APPLICANT").expect(200);
        uploadTo(admin, ADMIN_BASE + "/schedule-files", "일정_면접위원.xlsx", sheet(
                new String[] { "번호", "평가위원조", "평가위원번호", "평가위원아이디", "구분", "사번", "이름", "회사명", "부서명", "녹스아이디" },
                new String[][] { { "1", "MC1", "1", "MC1-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "2", "MC1", "2", "MC1-2", "", "E1003", "이하린", "가상회사", "HW설계팀", "" },
                        { "3", "MP1", "1", "MP1-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" },
                        { "4", "MX1", "1", "MX1-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" } }),
                "kind", "INTERVIEWER").expect(200);
        uploadTo(admin, ADMIN_BASE + "/applicant-files", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" },
                new String[][] { { "MG-0001", "내조하나", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "MG-0002", "내조둘", "OPEN", "가상사업부", "회로설계", "전기전자", "석사" },
                        { "MG-0003", "지난조", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "MG-0004", "남의조", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" } }),
                "table", "applicant").expect(200);

        String first = login("E1002");
        String second = login("E1003");

        // 내 조 목록: 내가 면접위원인 조만, 날짜 순
        JsonNode groups = apiGet(first, BASE + "/groups").expect(200).json.get("items");
        assertThat(groups.size()).isEqualTo(2);
        assertThat(groups.get(0).get("groupCode").asText()).isEqualTo("MP1");
        JsonNode mc1 = groups.get(1);
        assertThat(mc1.get("groupCode").asText()).isEqualTo("MC1");
        assertThat(mc1.get("seasonId").asText()).as("어느 시즌의 조인지").isEqualTo(rowSeasons.defaultSeason().getId());
        assertThat(mc1.get("seasonName").asText()).isEqualTo(rowSeasons.defaultSeason().getName());
        assertThat(mc1.get("interviewType").asText()).as("면접 종류를 주지 않고 올린 일정은 인성 면접").isEqualTo("PERSONALITY");
        assertThat(mc1.get("interviewTypeName").asText()).isEqualTo("인성 면접");
        assertThat(mc1.get("date").asText()).isEqualTo(future);
        assertThat(mc1.get("interviewers").size()).isEqualTo(2);
        assertThat(mc1.get("interviewers").get(0).get("name").asText()).isEqualTo("박준호");
        assertThat(mc1.get("applicants").get(0).get("applicantNo").asText()).as("순번대로").isEqualTo("MG-0001");
        assertThat(mc1.get("applicants").get(0).get("jobCategory").asText()).isEqualTo("회로설계");
        assertThat(apiGet(admin, BASE + "/groups").expect(200).json.get("items").size()).as("관리자는 면접위원이 아니다").isZero();

        // 조 하나: 내 조만. 조는 시즌 · 면접 종류 · 조 코드로 가린다(면접 종류를 주지 않고 올린 일정은 인성 면접)
        final String G = BASE + "/seasons/" + rowSeasons.defaultSeason().getId() + "/groups/PERSONALITY";
        JsonNode one = apiGet(first, G + "/MC1").expect(200).json;
        assertThat(one.get("locked").asBoolean()).isFalse();
        assertThat(one.get("applicants").size()).isEqualTo(3);
        assertThat(apiGet(first, G + "/MP1").expect(200).json.get("locked").asBoolean()).isTrue();
        assertThat(apiGet(first, G + "/MX1").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(apiGet(admin, G + "/MC1").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(apiGet(first, G + "/NOPE").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");

        // 지원자 하나: 만들기 전에는 질문이 없고 까닭이 온다
        final String url = G + "/MC1/applicants/MG-0001";
        JsonNode before = apiGet(first, url).expect(200).json;
        assertThat(before.get("applicant").get("order").asInt()).isEqualTo(1);
        assertThat(before.get("applicant").get("applicantType").asText()).isEqualTo("OPEN");
        assertThat(before.get("applicant").get("finalEducation").asText()).isEqualTo("학사");
        assertThat(before.get("brief").get("excluded").isArray()).isTrue();
        assertThat(before.get("interviews").size()).as("그 조의 면접 종류 하나").isEqualTo(1);
        JsonNode setBefore = find(before.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(setBefore.get("questions").size()).isZero();
        assertThat(setBefore.get("note").asText()).isNotEmpty();
        assertThat(setBefore.get("regen").isNull()).isTrue();
        assertThat(setBefore.get("agent").get("enabled").asBoolean()).isTrue();
        assertThat(apiGet(first, G + "/MC1/applicants/MG-0004").expect(404).json.get("code").asText())
                .isEqualTo("GROUP_APPLICANT_NOT_FOUND");
        apiGet(first, G + "/MX1/applicants/MG-0004").expect(404);
        // 지원자 정보가 올라오지 않은 지원자: 사전 리포트는 없고 질문을 다시 만들 수 없다
        JsonNode unknown = apiGet(first, G + "/MC1/applicants/MG-0005").expect(200).json;
        assertThat(unknown.get("brief").isNull()).isTrue();
        assertThat(api(HttpMethod.POST, first, G + "/MC1/applicants/MG-0005/questions/regenerate", "{\"interviewType\":\"PERSONALITY\"}")
                .expect(409).json.get("code").asText()).isEqualTo("REGEN_NO_AGENT");

        // 관리자가 질문을 만든다 → 조 면접에 같은 질문이 보인다
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicants/MG-0001/questions/regenerate", "{}").expect(200);
        await("질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "OK".equals(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").json.path("questionState").asText());
            }
        });
        JsonNode adminSet = find(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        String baseText = adminSet.get("questions").get(0).get("text").asText();
        JsonNode shown = find(apiGet(first, url).expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(shown.get("questions").size()).isEqualTo(adminSet.get("questions").size());
        assertThat(shown.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(shown.get("note").asText()).isEmpty();

        // 물었음 표시: 면접위원마다 따로. 꼬리 질문을 켜면 위 질문도, 질문을 끄면 꼬리 질문도
        final String askedUrl = G + "/MC1/asked";
        String q0 = shown.get("questions").get(0).get("id").asText();
        String q1 = shown.get("questions").get(1).get("id").asText();
        assertThat(shown.get("questions").get(0).get("followUps").size()).as("예상 꼬리 질문이 있어야 한다").isGreaterThan(0);
        assertThat(apiGet(first, askedUrl).expect(200).json.get("items").size()).isZero();
        JsonNode marks = api(HttpMethod.PUT, first, url + "/asked", "{\"interviewType\":\"PERSONALITY\",\"questionId\":\"" + q0
                + "\",\"followUp\":0,\"asked\":true}").expect(200).json.get("items");
        assertThat(marks.get("MG-0001").size()).isEqualTo(2);
        assertThat(marks.get("MG-0001").get(0).asText()).isEqualTo(q0);
        assertThat(marks.get("MG-0001").get(1).asText()).isEqualTo(q0 + "#0");
        api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + q1 + "\",\"followUp\":null,\"asked\":true}").expect(200);
        assertThat(apiGet(first, askedUrl).expect(200).json.get("items").get("MG-0001").size()).isEqualTo(3);
        assertThat(apiGet(second, askedUrl).expect(200).json.get("items").size()).as("다른 면접위원에게는 보이지 않는다").isZero();
        assertThat(apiGet(admin, askedUrl).expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        // 질문을 끄면 그 꼬리 질문의 표시도 꺼진다
        marks = api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + q0 + "\",\"asked\":false}").expect(200).json.get("items");
        assertThat(marks.get("MG-0001").size()).isEqualTo(1);
        assertThat(marks.get("MG-0001").get(0).asText()).isEqualTo(q1);
        // 없는 질문 · 없는 꼬리 순번 · 다른 면접 종류
        assertThat(api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"NGI0000000000000000\",\"asked\":true}").expect(409).json.get("code")
                .asText()).isEqualTo("QUESTION_CHANGED");
        assertThat(api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + q0 + "\",\"followUp\":99,\"asked\":true}").expect(409).json
                .get("code").asText()).isEqualTo("QUESTION_CHANGED");
        assertThat(api(HttpMethod.PUT, first, url + "/asked", "{\"interviewType\":\"JOB\",\"questionId\":\"" + q0 + "\",\"asked\":true}").expect(400)
                .json.get("code").asText()).isEqualTo("INTERVIEW_TYPE_INVALID");

        // 다시 만들기: 나만 바뀐다
        JsonNode persona = null;
        for (JsonNode p : apiGet(first, "/api/v1/personas").expect(200).json.get("items")) {
            if (p.get("enabled").asBoolean()) {
                persona = p;
            }
        }
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"NOPE\"}").expect(400).json.get("code").asText())
                .isEqualTo("INTERVIEW_TYPE_INVALID");
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\",\"personaId\":\"PSN0000000000000000\"}").expect(400).json
                .get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        JsonNode made = api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\",\"personaId\":"
                + persona.get("id") + ",\"reasons\":[\"TOO_GENERAL\",\"NOPE\"],\"note\":\"전공 과목 위주로\"}").expect(200).json;
        JsonNode mine = find(made.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(apiGet(first, askedUrl).expect(200).json.get("items").size()).as("다시 만들면 앞 질문에 한 표시를 지운다").isZero();
        // 내 질문에 표시한다 → 기본 질문의 id 로는 더 표시할 수 없다
        String mine0 = mine.get("questions").get(0).get("id").asText();
        api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + mine0 + "\",\"asked\":true}").expect(200);
        assertThat(api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + q0 + "\",\"asked\":true}").expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_CHANGED");
        // 다시 만든 횟수는 처음 질문으로 돌아가도 이어진다(지난 묶음이 남는다). 그래서 앞 값에 견준다
        int round = mine.get("regen").get("round").asInt();
        assertThat(round).isGreaterThanOrEqualTo(1);
        assertThat(mine.get("regen").get("personaId").asText()).isEqualTo(persona.get("id").asText());
        // 이유 · 메모는 새 표에 두지 않는다(받기만 한다)
        assertThat(mine.get("regen").get("reasons").isArray()).isTrue();
        assertThat(mine.get("regen").get("note").asText()).isEmpty();
        assertThat(mine.get("regen").get("at").asText()).isNotEmpty();
        assertThat(mine.get("questions").size()).isEqualTo(adminSet.get("target").asInt());
        assertThat(mine.get("questions").get(0).get("text").asText()).startsWith("[" + persona.get("name").asText() + "]");
        assertThat(mine.get("questions").get(0).get("followUps").size()).as("예상 꼬리 질문 수").isEqualTo(adminSet.get("maxFollowUps").asInt());
        assertThat(mine.get("questions").get(0).get("id").asText()).as("질문 ID 는 글자다").startsWith("NGI");
        // 같은 조의 다른 면접위원, 관리자 화면은 그대로
        assertThat(made.get("interviews").size()).as("그 조의 면접 종류만").isEqualTo(1);
        JsonNode others = find(apiGet(second, url).expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(others.get("regen").isNull()).isTrue();
        assertThat(others.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(find(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").expect(200).json.get("interviews"), "interviewType", "PERSONALITY").get("questions")
                .get(0).get("text").asText()).isEqualTo(baseText);
        JsonNode again = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\"}").expect(200).json
                .get("interviews"), "interviewType", "PERSONALITY");
        assertThat(again.get("regen").get("round").asInt()).isEqualTo(round + 1);
        assertThat(again.get("regen").get("personaId").isNull()).isTrue();

        // 고른 질문만 다시 만들기: 고른 질문만 바뀌고 나머지는 그대로다. 그대로 둔 질문의 물었음 표시는 남는다
        String keep = again.get("questions").get(1).get("id").asText();
        String keepText = again.get("questions").get(1).get("text").asText();
        String change = again.get("questions").get(0).get("id").asText();
        api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + keep + "\",\"followUp\":0,\"asked\":true}").expect(200);
        api(HttpMethod.PUT, first, url + "/asked", "{\"questionId\":\"" + change + "\",\"asked\":true}").expect(200);
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"NGI0000000000000000\"]}").expect(409).json.get("code")
                .asText()).isEqualTo("QUESTION_CHANGED");
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + change + "#f99\"]}").expect(409).json.get("code")
                .asText()).as("없는 꼬리 순번").isEqualTo("QUESTION_CHANGED");
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + change
                + "\"],\"personaId\":\"PSN0000000000000000\"}").expect(400).json.get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        JsonNode part = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\",\"questionIds\":[\"" + change
                + "\"]}").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(part.get("regen").get("round").asInt()).isEqualTo(round + 2);
        assertThat(part.get("questions").size()).isEqualTo(again.get("questions").size());
        assertThat(part.get("questions").get(0).get("regenerated").asBoolean()).isTrue();
        assertThat(part.get("questions").get(0).get("id").asText()).isNotEqualTo(change);
        // 앞에서 모두 다시 만들었으므로 그대로 둔 질문도 내가 다시 만든 질문이다(2026-12-10: 표시는 뒤에 다른 질문을 다시 만들어도 남는다)
        assertThat(part.get("questions").get(1).get("regenerated").asBoolean()).isTrue();
        assertThat(part.get("questions").get(1).get("persona").isNull()).as("페르소나 없이 만들었다").isTrue();
        assertThat(part.get("regen").get("mains").asInt()).isEqualTo(part.get("questions").size());
        assertThat(part.get("regen").get("follows").asInt()).isZero();
        assertThat(part.get("questions").get(1).get("text").asText()).isEqualTo(keepText);
        assertThat(part.get("questions").get(1).get("followUps").size()).isEqualTo(again.get("questions").get(1).get("followUps").size());
        String kept = part.get("questions").get(1).get("id").asText();
        JsonNode carried = apiGet(first, askedUrl).expect(200).json.get("items").get("MG-0001");
        assertThat(carried.size()).as("그대로 둔 질문과 그 꼬리 질문의 표시만 남는다").isEqualTo(2);
        assertThat(carried.get(0).asText()).isEqualTo(kept);
        assertThat(carried.get(1).asText()).isEqualTo(kept + "#0");

        // 예상 꼬리 질문만, 페르소나를 골라 다시 만든다(2026-12-10): 그 꼬리 질문만 바뀌고 그 페르소나가 붙는다
        int last = part.get("questions").get(1).get("followUps").size() - 1;
        String oldFollow = part.get("questions").get(1).get("followUps").get(last).asText();
        JsonNode follow = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + kept + "#f" + last
                + "\"],\"personaId\":" + persona.get("id") + "}").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        JsonNode fq = follow.get("questions").get(1);
        assertThat(fq.get("text").asText()).isEqualTo(keepText);
        assertThat(fq.get("persona").isNull()).as("질문은 그대로다").isTrue();
        assertThat(fq.get("followUps").size()).isEqualTo(last + 1);
        assertThat(fq.get("followUps").get(last).asText()).isNotEqualTo(oldFollow);
        assertThat(fq.get("followRegenerated").get(last).asBoolean()).isTrue();
        assertThat(fq.get("followPersonas").get(last).get("id").asText()).isEqualTo(persona.get("id").asText());
        assertThat(fq.get("followPersonas").get(last).get("name").asText()).isEqualTo(persona.get("name").asText());
        assertThat(follow.get("regen").get("follows").asInt()).isEqualTo(1);
        assertThat(follow.get("regen").get("mains").asInt()).isEqualTo(follow.get("questions").size());
        assertThat(follow.get("regen").get("round").asInt()).isEqualTo(round + 3);
        // 질문을 페르소나로 다시 만들면 그 질문과 함께 나온 꼬리 질문에 그 페르소나가 붙고, 따로 만든 꼬리 질문의 수에서는 빠진다
        JsonNode withPersona = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"questionIds\":[\"" + fq.get("id").asText()
                + "\"],\"personaId\":" + persona.get("id") + "}").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        JsonNode pq = withPersona.get("questions").get(1);
        assertThat(pq.get("text").asText()).startsWith("[" + persona.get("name").asText() + "]");
        assertThat(pq.get("persona").get("id").asText()).isEqualTo(persona.get("id").asText());
        assertThat(pq.get("followPersonas").get(0).get("id").asText()).isEqualTo(persona.get("id").asText());
        assertThat(withPersona.get("questions").get(0).get("persona").isNull()).as("다른 질문의 페르소나는 그대로다").isTrue();
        assertThat(withPersona.get("regen").get("follows").asInt()).isZero();

        // 처음 질문으로
        JsonNode back = find(api(HttpMethod.POST, first, url + "/questions/reset", "{\"interviewType\":\"PERSONALITY\"}").expect(200).json.get("interviews"),
                "interviewType", "PERSONALITY");
        assertThat(back.get("regen").isNull()).isTrue();
        assertThat(back.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(back.get("questions").get(0).get("regenerated").asBoolean()).isFalse();
        assertThat(back.get("questions").get(0).get("persona").isNull()).isTrue();
        assertThat(apiGet(first, askedUrl).expect(200).json.get("items").size()).as("처음 질문으로 돌아가면 표시가 없다").isZero();
        // 다시 만든 묶음은 지우지 않고 지난 줄로 남는다(2026-12-07): 다음에 다시 만들면 횟수가 이어진다
        JsonNode afterReset = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\"}").expect(200).json
                .get("interviews"), "interviewType", "PERSONALITY");
        assertThat(afterReset.get("regen").get("round").asInt()).isEqualTo(round + 5);
        assertThat(find(api(HttpMethod.POST, first, url + "/questions/reset", "{\"interviewType\":\"PERSONALITY\"}").expect(200).json.get("interviews"),
                "interviewType", "PERSONALITY").get("regen").isNull()).isTrue();

        // 관리자 화면에서 만들지 않은 지원자도 나만의 질문은 만들 수 있다(처음 질문은 여전히 만들기 전)
        JsonNode fresh = find(api(HttpMethod.POST, second, G + "/MC1/applicants/MG-0002/questions/regenerate",
                "{\"interviewType\":\"PERSONALITY\"}").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(fresh.get("regen").get("round").asInt()).isEqualTo(1);
        assertThat(fresh.get("questions").size()).isGreaterThan(0);
        assertThat(find(apiGet(first, G + "/MC1/applicants/MG-0002").expect(200).json.get("interviews"), "interviewType", "PERSONALITY")
                .get("questions").size()).isZero();

        // 면접일이 지난 조: 볼 수만 있다
        assertThat(api(HttpMethod.POST, first, G + "/MP1/applicants/MG-0003/questions/regenerate", "{\"interviewType\":\"PERSONALITY\"}")
                .expect(409).json.get("code").asText()).isEqualTo("GROUP_CLOSED");
        assertThat(api(HttpMethod.POST, first, G + "/MP1/applicants/MG-0003/questions/reset", "{\"interviewType\":\"PERSONALITY\"}").expect(409).json
                .get("code").asText()).isEqualTo("GROUP_CLOSED");
        apiGet(first, G + "/MP1/applicants/MG-0003").expect(200);
    }

    /** 시즌 · 면접 종류 · 조 코드로 가리는 경로: 진행 중인 시즌의 조만 보이고, 그 조의 면접 종류의 질문만 온다. */
    @Test
    void groupsAreToldApartBySeasonAndInterviewKind() throws Exception {
        final String admin = login("E1001");
        String future = Times.today().plusDays(6).toString();
        ObjectNode body = objectMapper.createObjectNode();
        body.put("name", "면접위원 화면 시험 시즌 " + System.nanoTime());
        body.put("year", 2027);
        body.put("half", "H1");
        body.put("applicantType", "OPEN");
        final String season = api(HttpMethod.POST, admin, ADMIN_BASE + "/seasons", body.toString()).expect(201).json.get("id").asText();
        try {
            String adminSeason = ADMIN_BASE + "/seasons/" + season;
            String[] applicantHeaders = { "번호", "이름", "접수번호", "부문", "직군", "전공계열", "평가위원조", "평가조", "면접일자", "시간" };
            String[] memberHeaders = { "번호", "평가위원조", "평가위원번호", "평가위원아이디", "구분", "사번", "이름", "회사명", "부서명", "녹스아이디" };
            // 같은 조 코드 SG1 이 직무 면접(이하린)과 인성 면접(박준호)에 따로 있다
            uploadTo(admin, adminSeason + "/schedule-files?interviewType=JOB", "직무_지원자.xlsx", sheet(applicantHeaders,
                    new String[][] { { "1", "시즌하나", "SG-0001", "부문값", "회로설계", "전기전자", "SG1", "1", future, "오전" } }), "kind", "APPLICANT")
                            .expect(200);
            uploadTo(admin, adminSeason + "/schedule-files?interviewType=JOB", "직무_면접위원.xlsx", sheet(memberHeaders,
                    new String[][] { { "1", "SG1", "1", "SG1-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" } }), "kind", "INTERVIEWER")
                            .expect(200);
            uploadTo(admin, adminSeason + "/schedule-files?interviewType=PERSONALITY", "인성_지원자.xlsx", sheet(applicantHeaders,
                    new String[][] { { "1", "시즌하나", "SG-0001", "부문값", "회로설계", "전기전자", "SG1", "1", future, "오후" } }), "kind", "APPLICANT")
                            .expect(200);
            uploadTo(admin, adminSeason + "/schedule-files?interviewType=PERSONALITY", "인성_면접위원.xlsx", sheet(memberHeaders,
                    new String[][] { { "1", "SG1", "1", "SG1-1", "", "E1002", "박준호", "가상회사", "SW개발1팀", "" } }), "kind", "INTERVIEWER")
                            .expect(200);

            String me = login("E1003");
            String mine = BASE + "/seasons/" + season + "/groups/JOB/SG1";
            // 준비 중인 시즌(지원자 파일을 올리기 전)의 조는 보이지 않는다
            assertThat(find(apiGet(me, BASE + "/groups").expect(200).json.get("items"), "seasonId", season)).isNull();
            assertThat(apiGet(me, mine).expect(404).json.get("code").asText()).isEqualTo("SEASON_NOT_OPEN");
            uploadTo(admin, adminSeason + "/applicant-files", "기본사항.xlsx", sheet(
                    new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" },
                    new String[][] { { "SG-0001", "시즌하나", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" } }), "table", "applicant").expect(200);

            // 목록: 그 시즌의 내 조(직무 SG1)만. 인성 SG1 은 내 조가 아니다
            int found = 0;
            for (JsonNode g : apiGet(me, BASE + "/groups").expect(200).json.get("items")) {
                if (season.equals(g.get("seasonId").asText())) {
                    found++;
                    assertThat(g.get("interviewType").asText()).isEqualTo("JOB");
                    assertThat(g.get("interviewTypeName").asText()).isEqualTo("직무 면접");
                    assertThat(g.get("groupCode").asText()).isEqualTo("SG1");
                    assertThat(g.get("seasonName").asText()).startsWith("면접위원 화면 시험 시즌");
                }
            }
            assertThat(found).isEqualTo(1);
            JsonNode one = apiGet(me, mine).expect(200).json;
            assertThat(one.get("locked").asBoolean()).isFalse();
            assertThat(one.get("interviewType").asText()).isEqualTo("JOB");
            assertThat(one.get("interviewers").get(0).get("employeeNo").asText()).isEqualTo("E1003");
            assertThat(apiGet(me, BASE + "/seasons/" + season + "/groups/PERSONALITY/SG1").expect(404).json.get("code").asText())
                    .isEqualTo("GROUP_NOT_FOUND");
            assertThat(apiGet(me, BASE + "/seasons/NGR0000000000000000/groups/JOB/SG1").expect(404).json.get("code").asText())
                    .isEqualTo("SEASON_NOT_OPEN");

            // 지원자: 그 조의 면접 종류(직무 면접)의 질문만
            String url = mine + "/applicants/SG-0001";
            JsonNode view = apiGet(me, url).expect(200).json;
            assertThat(view.get("interviews").size()).isEqualTo(1);
            assertThat(view.get("interviews").get(0).get("interviewType").asText()).isEqualTo("JOB");
            assertThat(apiGet(me, mine + "/applicants/NOPE").expect(404).json.get("code").asText()).isEqualTo("GROUP_APPLICANT_NOT_FOUND");

            // 다시 만들기: 그 조의 면접 종류만(면접 종류를 보내지 않으면 그 조의 것)
            assertThat(api(HttpMethod.POST, me, url + "/questions/regenerate", "{\"interviewType\":\"PERSONALITY\"}").expect(400).json.get("code")
                    .asText()).isEqualTo("INTERVIEW_TYPE_INVALID");
            JsonNode made = api(HttpMethod.POST, me, url + "/questions/regenerate", "{}").expect(200).json;
            assertThat(made.get("interviews").size()).isEqualTo(1);
            assertThat(made.get("interviews").get(0).get("regen").get("round").asInt()).isEqualTo(1);
            assertThat(made.get("interviews").get(0).get("questions").size()).isGreaterThan(0);
            // 같은 지원자의 인성 조(다른 면접위원)에는 닿지 않는다
            JsonNode other = apiGet(login("E1002"), BASE + "/seasons/" + season + "/groups/PERSONALITY/SG1/applicants/SG-0001").expect(200).json;
            assertThat(other.get("interviews").size()).isEqualTo(1);
            assertThat(other.get("interviews").get(0).get("interviewType").asText()).isEqualTo("PERSONALITY");
            assertThat(other.get("interviews").get(0).get("regen").isNull()).isTrue();
            // 처음 질문으로
            JsonNode back = api(HttpMethod.POST, me, url + "/questions/reset", "{\"interviewType\":\"JOB\"}").expect(200).json;
            assertThat(back.get("interviews").get(0).get("regen").isNull()).isTrue();

            // 마감한 시즌의 조는 보이지 않는다
            api(HttpMethod.POST, admin, adminSeason + "/close", null).expect(200);
            assertThat(find(apiGet(me, BASE + "/groups").expect(200).json.get("items"), "seasonId", season)).isNull();
            assertThat(apiGet(me, url).expect(404).json.get("code").asText()).isEqualTo("SEASON_NOT_OPEN");
            assertThat(api(HttpMethod.POST, me, url + "/questions/regenerate", "{}").expect(404).json.get("code").asText())
                    .isEqualTo("SEASON_NOT_OPEN");
        } finally {
            api(HttpMethod.DELETE, admin, ADMIN_BASE + "/seasons/" + season, null);
        }
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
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
