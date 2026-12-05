package com.interview.newgrad;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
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
import com.interview.briefing.BriefingNightBatch;
import com.interview.common.Times;
import com.interview.agentconfig.AuditedRow;
import com.interview.job.AiJobService;
import com.interview.support.ApiTestSupport;

/**
 * 저녁 자동 생성(2026-11-29): 정해진 시간대에만, 한 번에 하나씩, 면접일이 가까운 지원자부터 질문 만들기를 접수한다.
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 테스트가 올리는 종류의 저장된 파일을 들어 두고 비운 뒤, 끝날 때 되돌린다.
 */
class NewGradNightBatchTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] TOUCHED = { NewGradKinds.APPLICANT, NewGradKinds.SCHEDULE_APPLICANT, NewGradKinds.SCHEDULE_INTERVIEWER };

    @Autowired
    private NewGradFileRepository fileRepository;
    @Autowired
    private BriefingNightBatch nightBatch;
    @Autowired
    private AiJobService jobService;
    @Autowired
    private NewGradGeneration generation;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private NewGradRegenPlanRunner planRunner;
    @Autowired
    private NewGradApplicantService applicantService;
    @Autowired
    private java.util.List<com.interview.briefing.NightBatchSource> sources;

    private final Map<String, NewGradFile> before = new HashMap<String, NewGradFile>();

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        // 다른 테스트가 남긴 "모두 다시 만들기"가 있으면 이 테스트의 지원자까지 접수해 수가 어긋난다
        applicantService.clearRegenPlan(rowSeasons.defaultSeason().getId());
        // 저녁 자동 생성은 마감하지 않은 모든 시즌을 본다: 다른 테스트가 남긴 시즌의 지원자가 먼저 골라지지 않게 지운다
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!rowSeasons.isDefault(season)) {
                season.remove(AuditedRow.SYSTEM, Times.now());
                seasonRepository.save(season);
            }
        }
        before.clear();
        for (String kind : TOUCHED) {
            NewGradFile f = fileRepository.findByKind(kind).orElse(null);
            if (f != null) {
                before.put(kind, copy(f));
                fileRepository.delete(f);
            }
        }
    }

    @AfterEach
    void putStoredFilesBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
        for (String kind : TOUCHED) {
            NewGradFile now = fileRepository.findByKind(kind).orElse(null);
            if (now != null) {
                fileRepository.delete(now);
            }
            if (before.containsKey(kind)) {
                fileRepository.save(before.get(kind));
            }
        }
    }

    @Test
    void nightBatchSubmitsOneAtATimeNearestInterviewDayFirst() throws Exception {
        final String admin = login("E1001");
        String soon = Times.today().plusDays(3).toString();
        String later = Times.today().plusDays(6).toString();
        // 파일의 순서는 먼 면접일이 먼저다: 순서가 아니라 면접일로 고르는지 본다
        uploadTo(admin, BASE + "/schedule-files", "일정.xlsx", sheet(new String[] { "접수번호", "이름", "평가위원조", "평가조", "면접일자" },
                new String[][] { { "NB-0002", "나중면접", "NB2", "1", later }, { "NB-0001", "먼저면접", "NB1", "1", soon } }), "kind", "APPLICANT")
                        .expect(200);
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "NB-0002", "나중면접", "OPEN", "야간검증직군" }, { "NB-0001", "먼저면접", "OPEN", "야간검증직군" } }), "table", "applicant")
                        .expect(200);
        assertThat(state(admin, "NB-0001")).isEqualTo("CHECK");

        LocalDateTime noon = LocalDateTime.of(Times.today(), LocalTime.of(12, 0));
        LocalDateTime night = LocalDateTime.of(Times.today(), LocalTime.of(22, 0));
        LocalDateTime dawn = LocalDateTime.of(Times.today(), LocalTime.of(5, 59));
        LocalDateTime morning = LocalDateTime.of(Times.today(), LocalTime.of(6, 0));

        // 시스템 상태에 보이는 모습: 낮에는 방금 끝난 시간대(어제 21:00 ~ 오늘 06:00)를, 밤에는 이번 시간대를 본다
        JsonNode day = nightBatch.status(LocalDateTime.of(Times.today(), LocalTime.of(12, 0)));
        assertThat(day.get("inWindow").asBoolean()).isFalse();
        assertThat(day.get("start").asText()).isEqualTo("21:00");
        assertThat(day.get("end").asText()).isEqualTo("06:00");
        assertThat(day.get("parallel").asInt()).isEqualTo(1);
        assertThat(day.get("pending").asInt()).as("먼저 · 나중 면접 지원자의 면접 종류 둘씩").isGreaterThanOrEqualTo(4);
        assertThat(day.get("window").get("from").asText()).contains(Times.today().minusDays(1) + "T21:00");
        assertThat(day.get("window").get("to").asText()).contains(Times.today() + "T06:00");
        assertThat(day.get("window").has("lastSucceededAt")).as("그 시간대에 마지막으로 만든 때(없으면 null)").isTrue();
        assertThat(day.get("nextStart").isNull()).as("꺼 두었으면 다음 시작이 없다").isTrue();
        int pendingBefore = day.get("pending").asInt();
        api(org.springframework.http.HttpMethod.GET, login("E1002"), "/api/v1/admin/night-batch", null).expect(403);
        assertThat(apiGet(admin, "/api/v1/admin/night-batch").expect(200).json.get("enabled").asBoolean()).as("테스트 설정에서는 꺼 둔다").isFalse();

        // 낮과 아침 6시부터는 접수하지 않는다
        awaitIdle();
        assertThat(nightBatch.runOnce(noon)).isZero();
        assertThat(nightBatch.runOnce(morning)).isZero();
        assertThat(generation.activeCount()).isZero();

        // 밤에는 한 번에 하나만 접수한다. 먼저 면접인 지원자의 것이 다 만들어질 때까지 나중 면접인 지원자는 그대로다
        int submitted = 0;
        for (int i = 0; i < 40 && !"OK".equals(state(admin, "NB-0001")); i++) {
            long active = generation.activeCount();
            int n = nightBatch.runOnce(i % 2 == 0 ? night : dawn);
            if (n > 0) {
                submitted += n;
                assertThat(n).as("parallel 이 1 이면 한 번에 하나").isEqualTo(1);
                assertThat(active).as("돌고 있는 것이 없을 때만 접수한다").isZero();
                assertThat(generation.activeCount()).as("한 번에 하나").isLessThanOrEqualTo(1);
            }
            awaitIdle();
        }
        assertThat(state(admin, "NB-0001")).isEqualTo("OK");
        assertThat(submitted).isGreaterThanOrEqualTo(2);
        assertThat(nightBatch.status(night).get("pending").asInt()).as("만든 만큼 남은 것이 준다").isLessThan(pendingBefore);
        for (JsonNode set : applicant(admin, "NB-0002").get("questions")) {
            assertThat(set.get("status").asText()).as("나중 면접인 지원자는 아직 만들기 전").isEqualTo("NONE");
        }

        // 동시에 2개로 정하면(키가 둘일 때) 한 번에 둘을 접수한다: 나중 면접인 지원자의 면접 종류 둘
        BriefingNightBatch two = new BriefingNightBatch(sources, jobService, true, "21:00", "06:00", 10, 2);
        assertThat(two.runOnce(night)).isEqualTo(2);

        // 지원자 · 질문 화면의 "지난번 · 다음" 줄: 켜 두었고 시간대 밖이면 다음 시작이 오늘 21:00, 시간대 안이면 없다
        assertThat(two.status(noon).get("nextStart").asText()).contains(Times.today() + "T21:00");
        assertThat(two.status(night).get("nextStart").isNull()).isTrue();
        awaitIdle();
        JsonNode allDay = new BriefingNightBatch(sources, jobService, true, "00:00", "00:00", 10, 1).status(Times.now());
        assertThat(allDay.get("window").get("lastSucceededAt").asText()).as("오늘 만든 것이 있으니 마지막으로 만든 때가 있다").startsWith(Times.today().toString());
        awaitIdle();
        assertThat(state(admin, "NB-0002")).isEqualTo("OK");
    }

    /** "확인 필요 모두 다시 만들기"를 시각을 정해 예약하면 그 시각부터 하나씩, 면접일이 가까운 것부터 접수한다. */
    @Test
    void regenerateCheckCanBeReservedForATimeAndCancelled() throws Exception {
        final String admin = login("E1001");
        String soon = Times.today().plusDays(3).toString();
        String later = Times.today().plusDays(6).toString();
        uploadTo(admin, BASE + "/schedule-files", "일정.xlsx", sheet(new String[] { "접수번호", "이름", "평가위원조", "평가조", "면접일자" },
                new String[][] { { "NP-0002", "나중면접", "NP2", "1", later }, { "NP-0001", "먼저면접", "NP1", "1", soon } }), "kind", "APPLICANT")
                        .expect(200);
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category" },
                new String[][] { { "NP-0002", "나중면접", "OPEN", "예약검증직군" }, { "NP-0001", "먼저면접", "OPEN", "예약검증직군" } }), "table", "applicant")
                        .expect(200);
        String plan = BASE + "/questions/regenerate-plan";
        awaitIdle();

        // 시각이 틀리면 받지 않는다. 예약이 없으면 모두 null 이다
        assertThat(api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"저녁\"}").expect(400).json.get("code").asText())
                .isEqualTo("VALIDATION");
        assertThat(apiGet(admin, plan).expect(200).json.get("startAt").isNull()).isTrue();

        // 예약: 지금은 아무것도 접수하지 않는다
        JsonNode reserved = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\"}").expect(200).json;
        assertThat(reserved.get("applicants").asInt()).isEqualTo(2);
        assertThat(reserved.get("sets").asInt()).isEqualTo(4);
        assertThat(reserved.get("startAt").asText()).contains("T23:59");
        JsonNode view = apiGet(admin, plan).expect(200).json;
        assertThat(view.get("startAt").asText()).isEqualTo(reserved.get("startAt").asText());
        assertThat(view.get("requestedBy").asText()).isEqualTo("김서연");
        assertThat(generation.activeCount()).isZero();
        assertThat(state(admin, "NP-0001", "NP-")).isEqualTo("CHECK");

        // 취소하고 다시 예약한다
        api(HttpMethod.DELETE, admin, plan, null).expect(204);
        assertThat(apiGet(admin, plan).expect(200).json.get("startAt").isNull()).isTrue();
        api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\"}").expect(200);
        LocalDateTime startAt = rowSeasons.defaultSeason().getRegenerationScheduledAt();

        // 시각 전에는 돌지 않는다. 시각부터 하나씩, 먼저 면접인 지원자부터 접수한다
        assertThat(planRunner.runOnce(startAt.minusMinutes(1))).isZero();
        for (int i = 0; i < 20 && !"OK".equals(state(admin, "NP-0001", "NP-")); i++) {
            assertThat(planRunner.runOnce(startAt.plusMinutes(1))).isLessThanOrEqualTo(1);
            awaitIdle();
        }
        assertThat(state(admin, "NP-0001", "NP-")).isEqualTo("OK");
        assertThat(state(admin, "NP-0002", "NP-")).isEqualTo("CHECK");

        // 끝까지 돌리면 모두 만들고 예약이 지워진다
        for (int i = 0; i < 20 && rowSeasons.defaultSeason().getRegenerationScheduledAt() != null; i++) {
            planRunner.runOnce(startAt.plusMinutes(1));
            awaitIdle();
        }
        assertThat(state(admin, "NP-0002", "NP-")).isEqualTo("OK");
        assertThat(apiGet(admin, plan).expect(200).json.get("startAt").isNull()).isTrue();

        // 지금 바로 만들면 예약은 지워진다(만들 것이 없으면 409 이고 예약은 그대로다)
        api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\"}").expect(409);
        api(HttpMethod.POST, login("E1002"), BASE + "/questions/regenerate-check", "{\"startAt\":\"23:59\"}").expect(403);
    }

    private void awaitIdle() throws Exception {
        await("질문 만들기가 끝남", () -> generation.activeCount() == 0);
    }

    private JsonNode applicant(String token, String no) throws Exception {
        return applicant(token, no, "NB-");
    }

    private String state(String token, String no, String q) throws Exception {
        return applicant(token, no, q).get("questionState").asText();
    }

    private JsonNode applicant(String token, String no, String q) throws Exception {
        for (JsonNode a : apiGet(token, BASE + "/applicants?q=" + q).expect(200).json.get("items")) {
            if (no.equals(a.get("applicantNo").asText())) {
                return a;
            }
        }
        throw new AssertionError("지원자가 없음: " + no);
    }

    private String state(String token, String no) throws Exception {
        return applicant(token, no).get("questionState").asText();
    }

    private static NewGradFile copy(NewGradFile f) {
        NewGradFile c = new NewGradFile();
        c.setKind(f.getKind());
        c.setFileName(f.getFileName());
        c.setRows(f.getRows() == null ? null : f.getRows().deepCopy());
        c.setRowCount(f.getRowCount());
        c.setUploadedAt(f.getUploadedAt());
        c.setUploadedBy(f.getUploadedBy());
        c.setEdits(f.getEdits());
        c.setEditedAt(f.getEditedAt());
        c.setEditedBy(f.getEditedBy());
        c.setKept(f.getKept());
        c.setBlindedFields(f.getBlindedFields() == null ? new ArrayList<String>() : new ArrayList<String>(f.getBlindedFields()));
        return c;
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
}
