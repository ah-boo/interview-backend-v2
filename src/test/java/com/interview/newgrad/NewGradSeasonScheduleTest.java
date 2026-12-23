package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasonService;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 시즌마다 · 면접 종류마다 따로 두는 신입 면접 일정(새 DB 구상의 표 셋. API 명세 10.4).
 * 인성과 직무의 조가 섞이지 않는 것, 일정 파일 네 칸, 받지 않는 파일, 면접일이 지난 조 남기기, 시즌의 마감일 다시 계산과 자동 마감을 본다.
 * 이 테스트가 만든 시즌은 끝날 때 지운다(지움 표시). 접수번호는 SX- 로 시작한다.
 */
class NewGradSeasonScheduleTest extends ApiTestSupport {

    private static final String SEASONS = "/api/v1/new-grad/seasons";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] APPLICANTS = { "접수번호", "이름", "평가위원조", "평가조", "면접일자", "시간" };
    private static final String[] MEMBERS = { "평가위원조", "평가위원번호", "녹스아이디", "이름" };

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private NewGradSeasonService seasonService;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    private Map<String, List<ObjectNode>> rowsBefore;
    private final List<String> made = new ArrayList<String>();

    @BeforeEach
    void setAsideDefaultSeasonRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putDefaultSeasonRowsBack() throws Exception {
        String admin = login("E1001");
        for (String id : made) {
            api(HttpMethod.DELETE, admin, SEASONS + "/" + id, null);
        }
        made.clear();
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void scheduleIsKeptPerSeasonAndPerInterviewKind() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 하나");
        String base = SEASONS + "/" + season;
        String day1 = Times.today().plusDays(5).toString();
        String day2 = Times.today().plusDays(8).toString();

        // 임원면접과 기술면접에 같은 조 코드(PA1)를 쓴다: 서로 다른 조다
        JsonNode up = upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PA1", "1", day1, "오전" }, { "SX-1002", "일정둘", "PA1", "2", day1, "오후" } }).expect(200).json;
        assertThat(up.get("interviewType").asText()).as("면접 종류를 주지 않으면 인성").isEqualTo("PERSONALITY");
        assertThat(up.get("keptGroups").asInt()).isZero();
        upload(admin, base, "APPLICANT", "JOB", APPLICANTS, new String[][] { { "SX-1001", "일정하나", "PA1", "1", day2, "오전" } }).expect(200);
        upload(admin, base, "INTERVIEWER", "JOB", MEMBERS, new String[][] { { "PA1", "1", "E1002", "박준호" } }).expect(200);

        JsonNode personality = apiGet(admin, base + "/schedule").expect(200).json;
        assertThat(personality.get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(personality.get("items").size()).isEqualTo(1);
        JsonNode pa1 = personality.get("items").get(0);
        assertThat(pa1.get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(pa1.get("date").asText()).isEqualTo(day1);
        assertThat(pa1.get("applicants").size()).isEqualTo(2);
        assertThat(pa1.get("interviewers").size()).as("기술면접의 면접위원은 인성 조에 보이지 않는다").isZero();
        assertThat(personality.get("kinds").get(0).get("groups").asInt()).isEqualTo(1);
        assertThat(personality.get("kinds").get(1).get("groups").asInt()).isEqualTo(1);
        assertThat(personality.get("grantedInterviewers").asInt()).as("두 면접 종류를 합친 면접위원 수").isEqualTo(1);

        JsonNode job = apiGet(admin, base + "/schedule?interviewType=JOB").expect(200).json;
        assertThat(job.get("items").size()).isEqualTo(1);
        assertThat(job.get("items").get(0).get("date").asText()).isEqualTo(day2);
        assertThat(job.get("items").get(0).get("applicants").size()).isEqualTo(1);
        assertThat(job.get("items").get(0).get("interviewers").get(0).get("employeeNo").asText()).isEqualTo("E1002");
        // 기술면접에 조가 없는 지원자: SX-1002
        assertThat(job.get("unassigned").size()).isEqualTo(1);
        assertThat(job.get("unassigned").get(0).get("applicantNo").asText()).isEqualTo("SX-1002");

        JsonNode all = apiGet(admin, base + "/schedule?interviewType=ALL").expect(200).json;
        assertThat(all.get("interviewType").asText()).isEqualTo("ALL");
        assertThat(all.get("items").size()).isEqualTo(2);
        assertThat(all.get("unassigned").get(0).get("missingKinds").get(0).get("interviewType").asText()).isEqualTo("JOB");

        // 지원자 목록의 상태 칸(2026-12-14): 면접 종류마다 그 일정 파일의 날짜. 다른 면접 종류의 날로 대신하지 않는다
        JsonNode rows = apiGet(admin, base + "/applicants").expect(200).json.get("items");
        for (JsonNode row : rows) {
            Map<String, String> dates = new HashMap<String, String>();
            for (JsonNode sc : row.get("schedules")) {
                dates.put(sc.get("interviewType").asText(), sc.get("date").isNull() ? null : sc.get("date").asText());
            }
            assertThat(row.get("briefState").asText()).isIn("NONE", "RUNNING", "READY", "FAILED");
            if ("SX-1001".equals(row.get("applicantNo").asText())) {
                assertThat(dates).containsEntry("PERSONALITY", day1).containsEntry("JOB", day2);
                assertThat(row.get("scheduleState").asText()).isEqualTo("ALL");
            } else {
                assertThat(dates).containsEntry("PERSONALITY", day1).containsEntry("JOB", null);
                assertThat(row.get("scheduleState").asText()).as("기술면접 일정이 없다").isEqualTo("PARTIAL");
            }
        }
        assertThat(rows.size()).isEqualTo(2);

        // 일정 파일 칸: 직무(지원자 · 면접위원), 인성(지원자 · 면접위원). 2026-12-18 사용자 결정으로 직무가 앞이다(앞에는 인성 → 직무였다)
        JsonNode cards = apiGet(admin, base + "/schedule-files").expect(200).json.get("items");
        assertThat(cards.size()).isEqualTo(4);
        assertThat(cards.get(0).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(cards.get(0).get("upload").get("uploadedAt").asText()).isNotEmpty();
        assertThat(cards.get(1).get("upload").get("uploadedAt").asText()).isNotEmpty();
        assertThat(cards.get(2).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(cards.get(2).get("upload").get("uploadedAt").asText()).isNotEmpty();
        assertThat(cards.get(3).get("upload").isNull()).as("임원면접의 면접위원 파일은 올리지 않았다").isTrue();

        // 조 고치기는 면접 종류를 경로에 적는다. 직무 조를 고쳐도 인성 조는 그대로다
        JsonNode saved = api(HttpMethod.PUT, admin, base + "/schedule/groups/JOB/PA1",
                "{\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SX-1002\",\"SX-1001\"]}").expect(200).json;
        assertThat(saved.get("interviewType").asText()).isEqualTo("JOB");
        assertThat(saved.get("applicants").get(0).get("applicantNo").asText()).isEqualTo("SX-1002");
        JsonNode same = apiGet(admin, base + "/schedule").expect(200).json.get("items").get(0);
        assertThat(same.get("applicants").get(0).get("applicantNo").asText()).isEqualTo("SX-1001");
        assertThat(same.get("interviewers").size()).isZero();
        assertThat(api(HttpMethod.PUT, admin, base + "/schedule/groups/ELSE/PA1", "{}").expect(400).json.get("code").asText())
                .isEqualTo("INTERVIEW_TYPE_INVALID");

        // 내려받기도 면접 종류마다
        JsonNode export = apiGet(admin, base + "/schedule/export?interviewType=ALL").expect(200).json;
        assertThat(export.get("files").size()).isEqualTo(4);

        // 기본 시즌(시즌 없는 경로)에는 이 일정이 없다
        assertThat(apiGet(admin, "/api/v1/new-grad/schedule?interviewType=ALL").expect(200).json.get("items").size()).isZero();
    }

    @Test
    void scheduleFilesThatBreakTheRulesAreRejected() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 둘");
        String base = SEASONS + "/" + season;
        String day = Times.today().plusDays(5).toString();
        String other = Times.today().plusDays(6).toString();

        assertThat(upload(admin, base, "APPLICANT", "ELSE", APPLICANTS, new String[][] { { "SX-1001", "일정하나", "PB1", "1", day, "오전" } }).expect(400).json
                .get("code").asText()).isEqualTo("INTERVIEW_TYPE_INVALID");
        JsonNode slot = upload(admin, base, "APPLICANT", null, APPLICANTS, new String[][] { { "SX-1001", "일정하나", "PB1", "1", day, "저녁" } }).expect(400).json;
        assertThat(slot.get("code").asText()).isEqualTo("TIME_SLOT_INVALID");
        assertThat(slot.get("message").asText()).contains("2행").contains("저녁");
        JsonNode mixed = upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PB1", "1", day, "오전" }, { "SX-1002", "일정둘", "PB1", "2", other, "오전" } }).expect(400).json;
        assertThat(mixed.get("code").asText()).isEqualTo("SCHEDULE_GROUP_DATE_MIXED");
        assertThat(mixed.get("message").asText()).contains("PB1");
        assertThat(apiGet(admin, base + "/schedule?interviewType=ALL").expect(200).json.get("items").size()).as("거절되면 아무것도 들어가지 않는다").isZero();
        assertThat(apiGet(admin, base + "/schedule?interviewType=ELSE").expect(400).json.get("code").asText()).isEqualTo("INTERVIEW_TYPE_INVALID");
    }

    @Test
    void closingDayFollowsTheLastInterviewDayAndPastGroupsAreKept() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 셋");
        String base = SEASONS + "/" + season;
        String past = Times.today().minusDays(2).toString();
        String day1 = Times.today().plusDays(5).toString();
        String day2 = Times.today().plusDays(8).toString();
        assertThat(apiGet(admin, base).expect(200).json.get("interviewEndDate").isNull()).as("일정이 없으면 면접 기간도 없다").isTrue();

        upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PC1", "1", past, "오전" }, { "SX-1002", "일정둘", "PC2", "1", day1, "오전" } }).expect(200);
        JsonNode dated = apiGet(admin, base).expect(200).json;
        assertThat(dated.get("interviewStartDate").asText()).as("면접 시작일 = 가장 이른 면접일(2026-12-15)").isEqualTo(past);
        assertThat(dated.get("interviewEndDate").asText()).as("면접 종료일 = 가장 늦은 면접일").isEqualTo(day1);
        assertThat(dated.get("status").asText()).as("오늘이 면접 기간 안이면 면접 진행").isEqualTo("OPEN");
        // 기술면접이 더 늦으면 마감일도 늦어진다(두 면접 종류를 합쳐서 본다)
        upload(admin, base, "APPLICANT", "JOB", APPLICANTS, new String[][] { { "SX-1002", "일정둘", "PC9", "1", day2, "오후" } }).expect(200);
        assertThat(apiGet(admin, base).expect(200).json.get("interviewEndDate").asText()).isEqualTo(day2);

        // 인성 일정을 다시 올린다: 면접일이 지난 조(PC1)는 새 파일에 없어도 남고, 그 조의 지원자를 다른 조로 옮긴 줄은 버린다
        JsonNode again = upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PC3", "1", day1, "오전" }, { "SX-1002", "일정둘", "PC3", "2", day1, "오전" } }).expect(200).json;
        assertThat(again.get("keptGroups").asInt()).isEqualTo(1);
        JsonNode items = apiGet(admin, base + "/schedule").expect(200).json.get("items");
        assertThat(values(find(items, "groupCode", "PC1").get("applicants"), "applicantNo")).containsExactly("SX-1001");
        assertThat(find(items, "groupCode", "PC1").get("locked").asBoolean()).isTrue();
        assertThat(values(find(items, "groupCode", "PC3").get("applicants"), "applicantNo")).containsExactly("SX-1002");

        // 진행 중이고 마감일이 남은 시즌은 자동 마감되지 않는다
        seasonService.autoClose();
        assertThat(apiGet(admin, base).expect(200).json.get("status").asText()).isEqualTo("OPEN");
    }

    /** 면접 시작일 전에는 면접 준비이고 자동 작업도 그대로 둔다. 시작일이 되면 자동 작업이 면접 진행으로 바꾼다(2026-12-15). */
    @Test
    void seasonStartsInterviewsAutomaticallyOnTheFirstInterviewDay() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 여섯");
        String base = SEASONS + "/" + season;
        assertThat(apiGet(admin, base).expect(200).json.get("status").asText()).as("지원자 파일을 올려도 일정이 없으면 면접 준비").isEqualTo("READY");
        String start = Times.today().plusDays(3).toString();
        upload(admin, base, "APPLICANT", null, APPLICANTS, new String[][] { { "SX-1001", "일정하나", "PF1", "1", start, "오전" } }).expect(200);
        JsonNode ready = apiGet(admin, base).expect(200).json;
        assertThat(ready.get("status").asText()).as("면접 시작일 전").isEqualTo("READY");
        assertThat(ready.get("statusName").asText()).isEqualTo("면접 준비");
        assertThat(ready.get("interviewStartDate").asText()).isEqualTo(start);
        seasonService.autoClose();
        assertThat(apiGet(admin, base).expect(200).json.get("status").asText()).as("시작일 전에는 자동 작업도 그대로 둔다").isEqualTo("READY");

        // 날이 지나 시작일이 되었다(시계를 옮길 수 없어 시작일을 오늘로 당긴다)
        NewGradRecruitment row = seasonRepository.findById(season).orElseThrow(IllegalStateException::new);
        row.setInterviewStartDate(Times.today());
        seasonRepository.save(row);
        assertThat(seasonService.autoClose()).isGreaterThanOrEqualTo(1);
        JsonNode open = apiGet(admin, base).expect(200).json;
        assertThat(open.get("status").asText()).isEqualTo("OPEN");
        assertThat(open.get("statusName").asText()).isEqualTo("면접 진행");
        assertThat(open.get("autoClosed").asBoolean()).isFalse();
        assertThat(seasonRepository.findById(season).orElseThrow(IllegalStateException::new).getUpdatedBy()).isEqualTo("SYSTEM");
        assertThat(open.get("updatedBy").isNull()).as("서버가 바꾸면 수정한 사람은 null(화면은 \"자동\")").isTrue();
    }

    /** 직접 마감하면 상태만 마감이 되고 면접 날짜는 그대로다. 마감한 시즌은 자동 작업이 건드리지 않는다(2026-12-15). */
    @Test
    void closingByHandKeepsTheInterviewDays() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 일곱");
        String base = SEASONS + "/" + season;
        String start = Times.today().plusDays(5).toString();
        String end = Times.today().plusDays(7).toString();
        upload(admin, base, "APPLICANT", null, APPLICANTS, new String[][] { { "SX-1001", "일정하나", "PG1", "1", start, "오전" },
                { "SX-1002", "일정둘", "PG2", "1", end, "오전" } }).expect(200);
        JsonNode closed = api(HttpMethod.POST, admin, base + "/close", null).expect(200).json;
        assertThat(closed.get("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.get("interviewStartDate").asText()).isEqualTo(start);
        assertThat(closed.get("interviewEndDate").asText()).isEqualTo(end);
        assertThat(closed.get("listUntil").asText()).as("지우는 날은 종료일 + 30일").isEqualTo(Times.today().plusDays(37).toString());
        // 날짜로는 면접 준비지만 마감한 시즌은 자동 작업이 상태를 바꾸지 않는다
        seasonService.autoClose();
        JsonNode after = apiGet(admin, base).expect(200).json;
        assertThat(after.get("status").asText()).isEqualTo("CLOSED");
        assertThat(after.get("autoClosed").asBoolean()).isFalse();
        seasonService.autoDelete();
        apiGet(admin, base).expect(200);
    }

    @Test
    void seasonIsClosedAutomaticallyTheDayAfterItsClosingDay() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 넷");
        String base = SEASONS + "/" + season;
        // 마지막 면접일(= 마감일)이 열흘 전: 마감일이 지났다
        upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PD1", "1", Times.today().minusDays(10).toString(), "오전" } }).expect(200);
        assertThat(apiGet(admin, base).expect(200).json.get("status").asText()).isEqualTo("OPEN");

        assertThat(seasonService.autoClose()).isGreaterThanOrEqualTo(1);
        JsonNode closed = apiGet(admin, base).expect(200).json;
        assertThat(closed.get("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.get("autoClosed").asBoolean()).isTrue();
        // 마감한 시즌은 보기만 된다
        apiGet(admin, base + "/schedule").expect(200);
        assertThat(upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PD1", "1", Times.today().plusDays(3).toString(), "오전" } }).expect(409).json.get("code").asText())
                        .isEqualTo("SEASON_CLOSED");
        assertThat(api(HttpMethod.PUT, admin, base + "/schedule/groups/PERSONALITY/PD1", "{}").expect(409).json.get("code").asText())
                .isEqualTo("SEASON_CLOSED");
        // 마감일 + 30일까지는 남는다
        assertThat(closed.get("listUntil").asText()).isEqualTo(Times.today().minusDays(10).plusDays(30).toString());
        seasonService.autoDelete();
        apiGet(admin, base).expect(200);
    }

    @Test
    void closedSeasonIsDeletedAutomaticallyThirtyDaysAfterItsClosingDay() throws Exception {
        String admin = login("E1001");
        String season = season(admin, "일정검증 시즌 다섯");
        String base = SEASONS + "/" + season;
        // 마지막 면접일(= 마감일)이 31일 전: 마감일 + 30일이 어제였다
        upload(admin, base, "APPLICANT", null, APPLICANTS,
                new String[][] { { "SX-1001", "일정하나", "PE1", "1", Times.today().minusDays(31).toString(), "오전" } }).expect(200);
        seasonService.autoClose();
        assertThat(apiGet(admin, base).expect(200).json.get("status").asText()).isEqualTo("CLOSED");
        assertThat(seasonService.autoDelete()).isGreaterThanOrEqualTo(1);
        // 시즌 줄만 지움 표시: 어느 경로로도 열리지 않고 목록에도 없다
        apiGet(admin, base).expect(404);
        apiGet(admin, base + "/schedule").expect(404);
        assertThat(find(apiGet(admin, SEASONS).expect(200).json.get("items"), "id", season)).isNull();
        NewGradRecruitment row = seasonRepository.findById(season).orElseThrow(IllegalStateException::new);
        assertThat(row.isDeleted()).isTrue();
        assertThat(row.getUpdatedBy()).isEqualTo("SYSTEM");
    }

    // ---- 도우미 ----

    /** 시즌을 만들고 기본사항(공채 둘)을 올린다: 진행 중이 된다. */
    private String season(String admin, String name) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("name", name);
        String id = api(HttpMethod.POST, admin, SEASONS, body.toString()).expect(201).json.get("id").asText();
        made.add(id);
        uploadTo(admin, SEASONS + "/" + id + "/applicant-files", "기본사항.xlsx",
                sheet(BASIC, new String[][] { { "SX-1001", "일정하나", "공채" }, { "SX-1002", "일정둘", "공채" } }), "table", "applicant").expect(200);
        return id;
    }

    /** interviewType 이 null 이면 인자를 보내지 않는다. */
    private Result upload(String token, String base, String kind, String interviewType, String[] headers, String[][] rows) throws Exception {
        return uploadTo(token, base + "/schedule-files" + (interviewType == null ? "" : "?interviewType=" + interviewType), "일정.xlsx",
                sheet(headers, rows), "kind", kind);
    }

    private static JsonNode find(JsonNode items, String key, String value) {
        for (JsonNode item : items) {
            if (value.equals(item.path(key).asText())) {
                return item;
            }
        }
        return null;
    }

    private static List<String> values(JsonNode items, String key) {
        List<String> out = new ArrayList<String>();
        for (JsonNode item : items) {
            out.add(item.get(key).asText());
        }
        return out;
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
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
