package com.interview.newgrad;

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
        assertThat(mc1.get("date").asText()).isEqualTo(future);
        assertThat(mc1.get("interviewers").size()).isEqualTo(2);
        assertThat(mc1.get("interviewers").get(0).get("name").asText()).isEqualTo("박준호");
        assertThat(mc1.get("applicants").get(0).get("applicantNo").asText()).as("순번대로").isEqualTo("MG-0001");
        assertThat(mc1.get("applicants").get(0).get("jobCategory").asText()).isEqualTo("회로설계");
        assertThat(apiGet(admin, BASE + "/groups").expect(200).json.get("items").size()).as("관리자는 면접위원이 아니다").isZero();

        // 조 하나: 내 조만
        JsonNode one = apiGet(first, BASE + "/groups/MC1").expect(200).json;
        assertThat(one.get("locked").asBoolean()).isFalse();
        assertThat(one.get("applicants").size()).isEqualTo(3);
        assertThat(apiGet(first, BASE + "/groups/MP1").expect(200).json.get("locked").asBoolean()).isTrue();
        assertThat(apiGet(first, BASE + "/groups/MX1").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(apiGet(admin, BASE + "/groups/MC1").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(apiGet(first, BASE + "/groups/NOPE").expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");

        // 지원자 하나: 만들기 전에는 질문이 없고 까닭이 온다
        final String url = BASE + "/groups/MC1/applicants/MG-0001";
        JsonNode before = apiGet(first, url).expect(200).json;
        assertThat(before.get("applicant").get("order").asInt()).isEqualTo(1);
        assertThat(before.get("applicant").get("applicantType").asText()).isEqualTo("OPEN");
        assertThat(before.get("applicant").get("finalEducation").asText()).isEqualTo("학사");
        assertThat(before.get("brief").get("excluded").isArray()).isTrue();
        assertThat(before.get("interviews").size()).as("공채의 면접 종류 둘").isEqualTo(2);
        JsonNode jobBefore = find(before.get("interviews"), "interviewType", "JOB");
        assertThat(jobBefore.get("questions").size()).isZero();
        assertThat(jobBefore.get("note").asText()).isNotEmpty();
        assertThat(jobBefore.get("regen").isNull()).isTrue();
        assertThat(jobBefore.get("agent").get("enabled").asBoolean()).isTrue();
        assertThat(apiGet(first, BASE + "/groups/MC1/applicants/MG-0004").expect(404).json.get("code").asText())
                .isEqualTo("GROUP_APPLICANT_NOT_FOUND");
        apiGet(first, BASE + "/groups/MX1/applicants/MG-0004").expect(404);
        // 지원자 정보가 올라오지 않은 지원자: 사전 리포트는 없고 질문을 다시 만들 수 없다
        JsonNode unknown = apiGet(first, BASE + "/groups/MC1/applicants/MG-0005").expect(200).json;
        assertThat(unknown.get("brief").isNull()).isTrue();
        assertThat(api(HttpMethod.POST, first, BASE + "/groups/MC1/applicants/MG-0005/questions/regenerate", "{\"interviewType\":\"JOB\"}")
                .expect(409).json.get("code").asText()).isEqualTo("REGEN_NO_AGENT");

        // 관리자가 질문을 만든다 → 조 면접에 같은 질문이 보인다
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicants/MG-0001/questions/regenerate", "{}").expect(200);
        await("질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "OK".equals(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").json.path("questionState").asText());
            }
        });
        JsonNode adminJob = find(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").expect(200).json.get("interviews"), "interviewType", "JOB");
        String baseText = adminJob.get("questions").get(0).get("text").asText();
        JsonNode job = find(apiGet(first, url).expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(job.get("questions").size()).isEqualTo(adminJob.get("questions").size());
        assertThat(job.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(job.get("note").asText()).isEmpty();

        // 다시 만들기: 나만 바뀐다
        JsonNode persona = null;
        for (JsonNode p : apiGet(first, "/api/v1/personas").expect(200).json.get("items")) {
            if (p.get("enabled").asBoolean()) {
                persona = p;
            }
        }
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"NOPE\"}").expect(400).json.get("code").asText())
                .isEqualTo("INTERVIEW_TYPE_INVALID");
        assertThat(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"JOB\",\"personaId\":\"PSN0000000000000000\"}").expect(400).json
                .get("code").asText()).isEqualTo("PERSONA_NOT_AVAILABLE");
        JsonNode made = api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"JOB\",\"personaId\":"
                + persona.get("id") + ",\"reasons\":[\"TOO_GENERAL\",\"NOPE\"],\"note\":\"전공 과목 위주로\"}").expect(200).json;
        JsonNode mine = find(made.get("interviews"), "interviewType", "JOB");
        assertThat(mine.get("regen").get("round").asInt()).isEqualTo(1);
        assertThat(mine.get("regen").get("personaId").asText()).isEqualTo(persona.get("id").asText());
        assertThat(mine.get("regen").get("reasons").size()).isEqualTo(1);
        assertThat(mine.get("regen").get("note").asText()).isEqualTo("전공 과목 위주로");
        assertThat(mine.get("questions").size()).isEqualTo(adminJob.get("target").asInt());
        assertThat(mine.get("questions").get(0).get("text").asText()).startsWith("[" + persona.get("name").asText() + "]");
        assertThat(mine.get("questions").get(0).get("followUps").size()).as("예상 꼬리 질문 수").isEqualTo(adminJob.get("maxFollowUps").asInt());
        assertThat(mine.get("questions").get(0).get("id").asText()).startsWith(adminJob.get("agent").get("id").asText() + "-");
        // 다른 면접 종류, 같은 조의 다른 면접위원, 관리자 화면은 그대로
        assertThat(find(made.get("interviews"), "interviewType", "PERSONALITY").get("regen").isNull()).isTrue();
        JsonNode others = find(apiGet(second, url).expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(others.get("regen").isNull()).isTrue();
        assertThat(others.get("questions").get(0).get("text").asText()).isEqualTo(baseText);
        assertThat(find(apiGet(admin, ADMIN_BASE + "/applicants/MG-0001").expect(200).json.get("interviews"), "interviewType", "JOB").get("questions")
                .get(0).get("text").asText()).isEqualTo(baseText);
        JsonNode again = find(api(HttpMethod.POST, first, url + "/questions/regenerate", "{\"interviewType\":\"JOB\"}").expect(200).json
                .get("interviews"), "interviewType", "JOB");
        assertThat(again.get("regen").get("round").asInt()).isEqualTo(2);
        assertThat(again.get("regen").get("personaId").isNull()).isTrue();

        // 처음 질문으로
        JsonNode back = find(api(HttpMethod.POST, first, url + "/questions/reset", "{\"interviewType\":\"JOB\"}").expect(200).json.get("interviews"),
                "interviewType", "JOB");
        assertThat(back.get("regen").isNull()).isTrue();
        assertThat(back.get("questions").get(0).get("text").asText()).isEqualTo(baseText);

        // 관리자 화면에서 만들지 않은 지원자도 나만의 질문은 만들 수 있다(처음 질문은 여전히 만들기 전)
        JsonNode fresh = find(api(HttpMethod.POST, second, BASE + "/groups/MC1/applicants/MG-0002/questions/regenerate",
                "{\"interviewType\":\"PERSONALITY\"}").expect(200).json.get("interviews"), "interviewType", "PERSONALITY");
        assertThat(fresh.get("regen").get("round").asInt()).isEqualTo(1);
        assertThat(fresh.get("questions").size()).isGreaterThan(0);
        assertThat(find(apiGet(first, BASE + "/groups/MC1/applicants/MG-0002").expect(200).json.get("interviews"), "interviewType", "PERSONALITY")
                .get("questions").size()).isZero();

        // 면접일이 지난 조: 볼 수만 있다
        assertThat(api(HttpMethod.POST, first, BASE + "/groups/MP1/applicants/MG-0003/questions/regenerate", "{\"interviewType\":\"JOB\"}")
                .expect(409).json.get("code").asText()).isEqualTo("GROUP_CLOSED");
        assertThat(api(HttpMethod.POST, first, BASE + "/groups/MP1/applicants/MG-0003/questions/reset", "{\"interviewType\":\"JOB\"}").expect(409).json
                .get("code").asText()).isEqualTo("GROUP_CLOSED");
        apiGet(first, BASE + "/groups/MP1/applicants/MG-0003").expect(200);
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
