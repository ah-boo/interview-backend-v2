package com.interview.tools;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;

/**
 * 재는 도구: 데이터를 불려 가며 목록 화면이 얼마나 걸리고 얼마나 많은 메모리를 쓰는지 잰다(테스트가 아니다. 평소 빌드에서는 건너뛴다).
 *
 * 실행(환경변수로 켠다. 값은 불릴 배수들):
 * <pre>LIST_SCALE=1,40,400 ./gradlew test --tests "com.interview.tools.ListScaleProbe"</pre>
 * 견본(경력 지원자 24명, 신입 30명)을 그 배수만큼 복제해(support.DataMultiplier) 화면마다 세 번 불러 가운데 값을 적는다.
 * 결과는 build/list-scale.md 에 표로 남는다. 메모리는 그 요청을 처리한 스레드가 새로 잡은 양(JVM 이 세어 준다)이다.
 * H2(메모리 DB)에서 잰 값이라 Oracle 의 시간과는 다르다. "데이터가 늘 때 어떻게 늘어나는가"를 보는 데 쓴다.
 */
@TestPropertySource(properties = { "app.new-grad.seed.enabled=true", "app.experienced.seed.enabled=true",
        "app.experienced.fake.demo-interviewers=true" })
class ListScaleProbe extends ApiTestSupport {

    @Autowired
    private DataMultiplier multiplier;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void measure() throws Exception {
        String scales = System.getenv("LIST_SCALE");
        assumeTrue(scales != null && !scales.trim().isEmpty(), "LIST_SCALE 환경변수가 있을 때만 잰다");

        final String admin = login("E1001");
        final String interviewer = login("E1002");
        await("견본의 질문 만들기", () -> {
            JsonNode items = apiGet(admin, "/api/v1/experienced/applicants?size=100").expect(200).json.get("items");
            if (items.size() == 0) {
                return Boolean.FALSE;
            }
            for (JsonNode item : items) {
                if ("RUNNING".equals(item.path("questionState").asText())) {
                    return Boolean.FALSE;
                }
            }
            return Boolean.TRUE;
        });
        String seasonId = jdbc.queryForObject("SELECT MIN(RECRUITMENT_ID) FROM NEW_GRAD_RECRUITMENT WHERE IS_DELETED = 'N'", String.class);
        endTodaysInterviews(admin);

        Map<String, String[]> screens = new LinkedHashMap<String, String[]>();
        screens.put("로그인(면접위원)", new String[] { null, "LOGIN" });
        screens.put("사용자 목록", new String[] { admin, "/api/v1/admin/users" });
        screens.put("경력 지원자 목록(20줄)", new String[] { admin, "/api/v1/experienced/applicants?page=1&size=20" });
        // 화면은 처음에 오늘 날짜로 부른다. "전체"를 고르면 날짜 없이 부른다(응답에 일정 전부가 온다)
        screens.put("경력 면접 일정(오늘)", new String[] { admin, "/api/v1/experienced/schedule?date=" + com.interview.common.Times.today() });
        screens.put("경력 면접 일정(전체)", new String[] { admin, "/api/v1/experienced/schedule" });
        // 2026-12-07: 화면은 쪽(100건)으로 부른다
        screens.put("경력 면접 일정(전체, 100건 쪽)", new String[] { admin, "/api/v1/experienced/schedule?page=0&size=100" });
        screens.put("경력 AI 리포트 목록(20줄)", new String[] { admin, "/api/v1/experienced/reports?page=1&size=20" });
        screens.put("내 경력 면접", new String[] { interviewer, "/api/v1/me/experienced/interviews" });
        screens.put("신입 지원자 목록(20줄)", new String[] { admin, "/api/v1/new-grad/seasons/" + seasonId + "/applicants?page=1&size=20" });
        screens.put("신입 면접 일정", new String[] { admin, "/api/v1/new-grad/seasons/" + seasonId + "/schedule" });
        screens.put("내 신입 조", new String[] { interviewer, "/api/v1/me/new-grad/groups" });
        // 2026-12-07: 목록 밖의 화면도 잰다(상세 · 화면이 처음 열릴 때 부르는 것 · 관리 화면)
        String expApplicant = "EX-2026-0005";
        String ngApplicant = jdbc.queryForObject("SELECT MIN(APPLICANT_NUMBER) FROM NEW_GRAD_APPLICANT WHERE RECRUITMENT_ID = ? AND IS_DELETED = 'N'",
                String.class, seasonId);
        String agentId = jdbc.queryForObject("SELECT MIN(AGENT_ID) FROM AGENT WHERE IS_DELETED = 'N'", String.class);
        JsonNode mine = apiGet(interviewer, "/api/v1/me/experienced/interviews").expect(200).json.get("items");
        String myInterview = mine.size() == 0 ? null : mine.get(0).get("interviewId").asText();
        JsonNode reports = apiGet(admin, "/api/v1/experienced/reports?page=1&size=1").expect(200).json.get("items");
        String reportId = reports.size() == 0 ? null : reports.get(0).get("interviewId").asText();
        JsonNode groups = apiGet(interviewer, "/api/v1/me/new-grad/groups").expect(200).json.get("items");
        String group = groups.size() == 0 ? null
                : "/api/v1/me/new-grad/seasons/" + groups.get(0).get("seasonId").asText() + "/groups/" + groups.get(0).get("interviewType").asText() + "/"
                        + groups.get(0).get("groupCode").asText();
        String ng = "/api/v1/new-grad/seasons/" + seasonId;
        screens.put("경력 지원자 팝업", new String[] { admin, "/api/v1/experienced/applicants/" + expApplicant });
        screens.put("경력 불러오기 상태", new String[] { admin, "/api/v1/experienced/applicant-sync" });
        if (reportId != null) {
            screens.put("경력 AI 리포트 상세", new String[] { admin, "/api/v1/experienced/reports/" + reportId });
        }
        if (myInterview != null) {
            screens.put("내 경력 면접 하나(면접 전)", new String[] { interviewer, "/api/v1/me/experienced/interviews/" + myInterview });
        }
        screens.put("신입 시즌 목록", new String[] { admin, "/api/v1/new-grad/seasons" });
        screens.put("신입 시즌 하나", new String[] { admin, ng });
        screens.put("신입 지원자 파일 카드", new String[] { admin, ng + "/applicant-files" });
        screens.put("신입 지원자 팝업", new String[] { admin, ng + "/applicants/" + ngApplicant });
        screens.put("신입 다시 만들기 예약", new String[] { admin, ng + "/questions/regenerate-plan" });
        screens.put("신입 질문 내려받기(건수)", new String[] { admin, ng + "/questions/export?countOnly=Y" });
        screens.put("신입 일정 파일 카드", new String[] { admin, ng + "/schedule-files" });
        screens.put("신입 일정 면접위원", new String[] { admin, ng + "/schedule/members" });
        screens.put("신입 일정 지원자", new String[] { admin, ng + "/schedule/applicants" });
        if (group != null) {
            screens.put("내 신입 조 하나", new String[] { interviewer, group });
            JsonNode members = apiGet(interviewer, group).expect(200).json.get("applicants");
            if (members.size() > 0) {
                screens.put("내 신입 조의 지원자", new String[] { interviewer, group + "/applicants/" + members.get(0).get("applicantNo").asText() });
                screens.put("내 신입 조 물었음", new String[] { interviewer, group + "/asked" });
            }
        }
        screens.put("코드 전체", new String[] { admin, "/api/v1/codes" });
        screens.put("에이전트 목록", new String[] { admin, "/api/v1/agents" });
        screens.put("에이전트 대상 조건 견본", new String[] { admin, "/api/v1/agents/" + agentId + "/applicant-sources" });
        screens.put("페르소나", new String[] { admin, "/api/v1/personas" });
        screens.put("질문 은행", new String[] { admin, "/api/v1/question-bank" });
        screens.put("부서 권한", new String[] { admin, "/api/v1/admin/departments" });
        screens.put("시스템 상태", new String[] { admin, "/api/v1/system/status" });
        screens.put("저녁 자동 생성", new String[] { admin, "/api/v1/admin/night-batch" });

        List<String> lines = new ArrayList<String>();
        lines.add("# 목록 화면 재기 (H2 메모리 DB, 세 번 가운데 값)");
        lines.add("");
        lines.add("| 배수 | 경력 지원자 | 경력 일정 | 신입 지원자 | 화면 | 시간(ms) | 새로 잡은 메모리(MB) | 응답 크기(KB) | 전체 줄 수 |");
        lines.add("| --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        for (String text : scales.split(",")) {
            int scale = Integer.parseInt(text.trim());
            multiplier.removeCopies();
            if (scale > 1) {
                multiplier.multiplyExperienced(scale - 1);
                multiplier.multiplyNewGrad(scale - 1);
            }
            long expApplicants = count("EXPERIENCED_APPLICANT");
            long expSchedules = count("EXPERIENCED_INTERVIEW_SCHEDULE");
            long ngApplicants = count("NEW_GRAD_APPLICANT");
            for (Map.Entry<String, String[]> screen : screens.entrySet()) {
                long[] best = null;
                String failed = null;
                List<long[]> runs = new ArrayList<long[]>();
                for (int i = 0; i < 3 && failed == null; i++) {
                    try {
                        runs.add(once(screen.getValue()[0], screen.getValue()[1]));
                    } catch (Throwable t) {
                        failed = t.getClass().getSimpleName();
                    }
                }
                if (failed == null) {
                    runs.sort((a, b) -> Long.compare(a[0], b[0]));
                    best = runs.get(1);
                }
                lines.add("| ×" + scale + " | " + expApplicants + " | " + expSchedules + " | " + ngApplicants + " | " + screen.getKey() + " | "
                        + (best == null ? "실패(" + failed + ")" : String.valueOf(best[0])) + " | " + (best == null ? "-" : String.valueOf(best[1] / (1024 * 1024)))
                        + " | " + (best == null ? "-" : String.valueOf(best[2] / 1024)) + " | " + (best == null || best[3] < 0 ? "-" : String.valueOf(best[3])) + " |");
                System.out.println(lines.get(lines.size() - 1));
            }
        }
        multiplier.removeCopies();
        File out = new File("build/list-scale.md");
        Files.write(out.toPath(), String.join("\n", lines).concat("\n").getBytes(StandardCharsets.UTF_8));
        System.out.println("결과: " + out.getAbsolutePath());
    }

    /** 한 번 부른다: { 걸린 ms, 이 스레드가 새로 잡은 바이트, 응답 글자 수, 전체 줄 수(모르면 -1) }. */
    private long[] once(String token, String url) throws Exception {
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().getId();
        long allocated = threads.getThreadAllocatedBytes(id);
        long started = System.nanoTime();
        Result r = "LOGIN".equals(url) ? api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"E1002\"}") : apiGet(token, url);
        long ms = (System.nanoTime() - started) / 1000000L;
        r.expect(200);
        long used = threads.getThreadAllocatedBytes(id) - allocated;
        // 전체 줄 수: 페이지가 있는 응답은 total, 없으면 items 의 수
        long total = r.json == null ? -1 : r.json.has("total") ? r.json.get("total").asLong() : r.json.has("items") ? r.json.get("items").size() : -1;
        return new long[] { ms, used, r.text.length(), total };
    }

    /** 오늘 면접을 모두 시작했다가 끝낸다(끝난 면접이 있어야 AI 리포트 목록에 줄이 생긴다). 못 끝낸 면접은 그냥 둔다. */
    private void endTodaysInterviews(String admin) throws Exception {
        JsonNode items = apiGet(admin, "/api/v1/experienced/schedule").expect(200).json.get("items");
        String today = com.interview.common.Times.today().toString();
        for (JsonNode item : items) {
            if (!today.equals(item.path("date").asText()) || item.path("interviewers").size() == 0) {
                continue;
            }
            String token = login(item.get("interviewers").get(0).get("employeeNo").asText());
            Result room = api(HttpMethod.POST, token, "/api/v1/interviews/" + item.get("interviewId").asText() + "/room", null);
            if (room.status != 200) {
                continue;
            }
            String roomId = room.json.get("id").asText();
            if (api(HttpMethod.POST, token, "/api/v1/rooms/" + roomId + "/start", null).status == 200) {
                api(HttpMethod.POST, token, "/api/v1/rooms/" + roomId + "/end", null);
            }
        }
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class).longValue();
    }

    @SuppressWarnings("unused")
    private static final List<String> NOTE = Arrays.asList("메모리 값은 요청 하나가 새로 잡은 양이다. 동시에 여러 요청이 오면 그만큼 겹친다.");
}
