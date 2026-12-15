package com.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.FakeAgentClient;
import com.interview.common.json.Json;
import com.interview.support.ApiTestSupport;

/**
 * 블라인드 항목(생년월일, 국적, 병역, 성별, 가족사항, 주소 ...)이 어디에도 남지 않는지 검증한다:
 * 신입 지원자 파일을 올린 응답, 프론트 응답(지원자 목록 · 한 명), Agent 로 나가는 사전 리포트 · 질문 만들기 요청.
 * 신입 지원자 파일은 열 표(newgrad-columns.yml)에 blind 로 적힌 열은 값을 읽지 않고, 열 표에 없는 열은 버린다.
 * 다른 테스트의 지원자 줄과 섞이지 않게 이 테스트만의 채용 시즌을 만들어 쓰고, 끝나면 지운다.
 */
class BlindFieldTest extends ApiTestSupport {

    /** 엑셀에 넣는 블라인드 값. 다른 글자와 겹치지 않는 표식이라 어디서든 찾을 수 있다. */
    private static final String BIRTH = "1999-12-31";
    private static final String NATIONALITY = "국적표식NT";
    private static final String MILITARY = "병역표식ML";
    private static final String GENDER = "성별표식QX";
    private static final String FAMILY = "가족표식ZW 부모와 동생";
    private static final String ADDRESS = "주소표식VK 가상시";
    private static final String UNKNOWN_COLUMN = "매핑에없는값JH";
    private static final String NAME = "이름표식NM";
    private static final String APPLICANT_NO = "BLIND-0001";
    /** Agent 로 가는 요청을 찾는 표식(주요활동사항 → 프로필의 mainActivities). */
    private static final String MARKER = "블라인드검증 주요활동 본문입니다";

    @Autowired
    private FakeAgentClient fakeAgent;

    @Test
    void blindedValuesNeverLeaveTheUploadStep() throws Exception {
        final String admin = login("E1001");
        String seasonName = "블라인드검증" + (System.nanoTime() % 100000L);
        final String seasonId = api(HttpMethod.POST, admin, "/api/v1/new-grad/seasons",
                "{\"name\":\"" + seasonName + "\",\"year\":2026,\"half\":\"H2\",\"applicantType\":\"OPEN\"}").expect(201).json.get("id").asText();
        final String base = "/api/v1/new-grad/seasons/" + seasonId;
        try {
            // 열 순서를 일부러 섞고, 블라인드 열(열 표의 blind)과 열 표에 없는 열(성별 · 가족사항 · 주소 · 비고)을 넣는다.
            String[] headers = { "성별", "지원직군", "가족사항", "이름", "생년월일", "접수번호", "주소", "비고(매핑없음)", "국적", "병역사항", "유형",
                    "주요활동사항" };
            String[] values = { GENDER, "블라인드검증직군", FAMILY, NAME, BIRTH, APPLICANT_NO, ADDRESS, UNKNOWN_COLUMN, NATIONALITY, MILITARY,
                    "공채", MARKER };
            Result uploaded = uploadTo(admin, base + "/applicant-files", "blind.xlsx", workbook(headers, values), "table", "applicant")
                    .expect(200);
            assertThat(uploaded.json.get("rows").asInt()).isEqualTo(1);
            assertNoBlindValue(uploaded.text);

            // 프론트 응답: 목록과 한 명
            assertNoBlindValue(apiGet(admin, base + "/applicants?q=" + APPLICANT_NO).expect(200).text);
            String detail = apiGet(admin, base + "/applicants/" + APPLICANT_NO).expect(200).text;
            assertNoBlindValue(detail);
            assertThat(detail).contains(APPLICANT_NO);

            // Agent 로 나가는 사전 리포트 · 질문 만들기 요청: 블라인드 값도, 이름 · 접수번호도 없다.
            fakeAgent.clearRecorded();
            api(HttpMethod.POST, admin, base + "/applicants/" + APPLICANT_NO + "/questions/regenerate", "{}").expect(200);
            await("질문 만들기", () -> "OK".equals(apiGet(admin, base + "/applicants/" + APPLICANT_NO).json.path("questionState").asText()));
            String sentToAgent = findRequestContaining(MARKER);
            assertNoBlindValue(sentToAgent);
            assertThat(sentToAgent).doesNotContain(NAME).doesNotContain(APPLICANT_NO);
            // 지원자의 유형은 코드와 이름으로 함께 간다(API 명세 4.1. 이름은 ApplicantType 의 이름)
            assertThat(sentToAgent).contains("\"applicantType\":\"OPEN\"").contains("\"applicantTypeName\":\"공채\"");

            // 만든 뒤의 응답(사전 리포트 · 질문)에도 없다
            assertNoBlindValue(apiGet(admin, base + "/applicants/" + APPLICANT_NO).expect(200).text);
        } finally {
            api(HttpMethod.DELETE, admin, "/api/v1/new-grad/seasons/" + seasonId, null).expect(200);
        }
    }

    private String findRequestContaining(String marker) {
        List<Object> recorded = fakeAgent.getRecorded();
        for (Object request : recorded) {
            String json = Json.write(request);
            if (json.contains(marker)) {
                return json;
            }
        }
        throw new AssertionError("Fake Agent 가 받은 요청 가운데 해당 지원자의 것이 없습니다. 받은 요청 수: " + recorded.size());
    }

    private static void assertNoBlindValue(String text) {
        assertThat(text).doesNotContain(BIRTH).doesNotContain(NATIONALITY).doesNotContain(MILITARY).doesNotContain(GENDER)
                .doesNotContain(FAMILY).doesNotContain("가족표식").doesNotContain(ADDRESS).doesNotContain(UNKNOWN_COLUMN);
    }

    private static byte[] workbook(String[] headers, String[] values) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("시트1");
            Row header = sheet.createRow(0);
            Row row = sheet.createRow(1);
            for (int c = 0; c < headers.length; c++) {
                header.createCell(c).setCellValue(headers[c]);
                row.createCell(c).setCellValue(values[c]);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }
}
