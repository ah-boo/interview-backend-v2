package com.interview.newgrad;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.briefing.BriefingNightBatch;
import com.interview.briefing.GenRequest;
import com.interview.briefing.GenRequestDispatcher;
import com.interview.briefing.GenRequests;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.service.NewGradGeneration;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 저녁 자동 생성(2026-11-29): 정해진 시간대에만, 한 번에 한 명씩, 면접일이 가까운 지원자부터 질문 만들기를 접수한다.
 * 2026-12-29: 만들 지원자를 요청 줄(ITV_GEN_REQ)에 세우고, 줄을 꺼내는 곳이 한 명씩 시작한다.
 * 기본 시즌의 지원자 · 일정 줄은 다른 테스트와 같이 쓴다. 테스트 앞에서 저장된 줄을 들어 두고 비운 뒤, 끝날 때 되돌린다(NewGradTestRows).
 */
class NewGradNightBatchTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";

    @Autowired
    private BriefingNightBatch nightBatch;
    @Autowired
    private NewGradGeneration generation;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private GenRequestDispatcher dispatcher;
    @Autowired
    private GenRequests requests;
    @Autowired
    private java.util.List<com.interview.briefing.NightBatchSource> sources;

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        // 다른 테스트가 남긴 기다리는 지원자 줄("모두 다시 만들기" 등)이 있으면 이 테스트의 지원자까지 접수해 수가 어긋난다
        requests.cancelApplicants(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), null, null, null);
        // 저녁 자동 생성은 마감하지 않은 모든 시즌을 본다: 다른 테스트가 남긴 시즌의 지원자가 먼저 골라지지 않게 지운다
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!rowSeasons.isDefault(season)) {
                season.remove(AuditedRow.SYSTEM, Times.now());
                seasonRepository.save(season);
            }
        }
    }

    @AfterEach
    void putStoredFilesBack() {
        requests.cancelApplicants(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), null, null, null);
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    @Test
    void nightBatchQueuesApplicantsAndStartsNearestInterviewDayFirst() throws Exception {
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

        // 낮과 아침 6시부터는 줄을 세우지 않는다
        awaitIdle();
        assertThat(nightBatch.runOnce(noon)).isZero();
        assertThat(nightBatch.runOnce(morning)).isZero();
        assertThat(generation.activeCount()).isZero();

        // 밤에는 만들 지원자마다 한 줄씩 세운다. 시작할 때는 그 시간대의 시작(21:00)이다. 기다리는 줄이 있는 시즌은 다시 살피지 않는다.
        // 먼 날의 밤으로 세운다: 실제 시계로는 때가 오지 않아, 여기서 그때로 가서 한 줄씩 돌려 본다
        LocalDateTime farNight = LocalDateTime.of(2099, 1, 1, 22, 0);
        assertThat(nightBatch.runOnce(farNight)).as("지원자 둘").isEqualTo(2);
        assertThat(nightBatch.runOnce(farNight.plusHours(7))).as("새벽 5시: 기다리는 줄이 있다").isZero();
        List<GenRequest> queued = requests.pendingApplicants(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), GenRequest.CAUSE_NIGHT, null);
        assertThat(queued).hasSize(2);
        assertThat(queued.get(0).getStartAt()).isEqualTo(LocalDateTime.of(2099, 1, 1, 21, 0));
        assertThat(queued.get(0).getPriority()).as("서버가 스스로 만드는 것").isEqualTo(Integer.valueOf(GenRequest.PRIO_AUTO));
        assertThat(generation.activeCount()).as("때가 되기 전에는 아무것도 시작하지 않는다").isZero();

        // 한 번에 한 명만 시작한다. 먼저 면접인 지원자의 것이 다 만들어질 때까지 나중 면접인 지원자는 그대로다
        for (int i = 0; i < 20 && !"OK".equals(state(admin, "NB-0001")); i++) {
            dispatcher.runNext(farNight);
            assertThat(requests.pendingApplicants(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), GenRequest.CAUSE_NIGHT, null))
                    .as("면접일이 가까운 지원자의 줄만 차례를 받았다").hasSize(1);
            awaitIdle();
        }
        assertThat(state(admin, "NB-0001")).isEqualTo("OK");
        assertThat(nightBatch.status(night).get("pending").asInt()).as("만든 만큼 남은 것이 준다").isLessThan(pendingBefore);
        for (JsonNode set : applicant(admin, "NB-0002").get("questions")) {
            assertThat(set.get("status").asText()).as("나중 면접인 지원자는 아직 만들기 전").isEqualTo("NONE");
        }

        // 다음 차례에 나중 면접인 지원자를 시작한다. 줄이 다 돌면 더 돌릴 것이 없다
        for (int i = 0; i < 20 && !"OK".equals(state(admin, "NB-0002")); i++) {
            dispatcher.runNext(farNight);
            awaitIdle();
        }
        assertThat(state(admin, "NB-0002")).isEqualTo("OK");
        assertThat(requests.anyPendingApplicant(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), GenRequest.CAUSE_NIGHT)).isFalse();

        BriefingNightBatch two = new BriefingNightBatch(sources, true, "21:00", "06:00", 10, 2, requests);
        // 지원자 · 질문 화면의 "지난번 · 다음" 줄: 켜 두었고 시간대 밖이면 다음 시작이 오늘 21:00, 시간대 안이면 없다
        assertThat(two.status(noon).get("nextStart").asText()).contains(Times.today() + "T21:00");
        assertThat(two.status(night).get("nextStart").isNull()).isTrue();
        awaitIdle();
        JsonNode allDay = new BriefingNightBatch(sources, true, "00:00", "00:00", 10, 1, requests).status(Times.now());
        assertThat(allDay.get("window").get("lastSucceededAt").asText()).as("오늘 만든 것이 있으니 마지막으로 만든 때가 있다").startsWith(Times.today().toString());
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
        LocalDateTime startAt = planStart();

        // 시각 전에는 돌지 않는다. 시각부터 하나씩, 먼저 면접인 지원자부터 접수한다
        assertThat(dispatcher.runNext(startAt.minusMinutes(1))).isFalse();
        for (int i = 0; i < 20 && !"OK".equals(state(admin, "NP-0001", "NP-")); i++) {
            dispatcher.runNext(startAt.plusMinutes(1));
            awaitIdle();
        }
        assertThat(state(admin, "NP-0001", "NP-")).isEqualTo("OK");
        assertThat(state(admin, "NP-0002", "NP-")).isEqualTo("CHECK");

        // 끝까지 돌리면 모두 만들고 예약이 사라진다(기다리는 줄이 없다)
        for (int i = 0; i < 20 && planStart() != null; i++) {
            dispatcher.runNext(startAt.plusMinutes(1));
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

    /** 기본 시즌의 예약(기다리는 지원자 줄) 가운데 가장 이른 시작 시각. 예약이 없으면 null. */
    private LocalDateTime planStart() {
        LocalDateTime first = null;
        for (GenRequest row : requests.pendingApplicants(GenRequest.NEW_GRAD, rowSeasons.defaultSeason().getId(), GenRequest.CAUSE_RESERVED, null)) {
            if (first == null || row.getStartAt().isBefore(first)) {
                first = row.getStartAt();
            }
        }
        return first;
    }
}
