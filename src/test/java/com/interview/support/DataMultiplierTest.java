package com.interview.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 견주기 틀(계획 1단계): 데이터 불리기(DataMultiplier)가 사본끼리 이어진 온전한 줄을 만드는지, 견주기(ListParity)가 다른 곳을 짚는지 본다.
 * 뒤 단계는 화면마다 "불린 견본에서 옛 응답 = 새 응답"을 이 둘로 본다.
 */
class DataMultiplierTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/experienced";

    @Autowired
    private DataMultiplier multiplier;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        multiplier.removeCopies();
    }

    @Test
    void copiesAreWholeLinkedAndRemovable() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode items = apiGet(admin, ADMIN_BASE + "/applicants?size=200").expect(200).json.get("items");
                for (JsonNode item : items) {
                    if ("RUNNING".equals(item.path("questionState").asText())) {
                        return Boolean.FALSE;
                    }
                }
                return items.size() > 0;
            }
        });
        long applicants = count("EXPERIENCED_APPLICANT");
        long schedules = count("EXPERIENCED_INTERVIEW_SCHEDULE");
        long questions = count("EXPERIENCED_QUESTION");
        JsonNode before = apiGet(admin, ADMIN_BASE + "/applicants?size=200").expect(200).json;
        assertThat(applicants).isGreaterThan(0);
        assertThat(questions).isGreaterThan(0);

        // 사본 3개씩: 줄 수가 네 배가 된다
        multiplier.multiplyExperienced(3);
        assertThat(count("EXPERIENCED_APPLICANT")).isEqualTo(applicants * 4);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE")).isEqualTo(schedules * 4);
        assertThat(count("EXPERIENCED_QUESTION")).isEqualTo(questions * 4);
        // 사본끼리 이어져 있다: 부모가 없는 줄이 없다(복제하는 동안 꺼 둔 외래 키를 여기서 직접 본다)
        assertThat(orphans("EXPERIENCED_INTERVIEW_SCHEDULE_INTERVIEWER", "INTERVIEW_ID", "EXPERIENCED_INTERVIEW_SCHEDULE", "INTERVIEW_ID")).isZero();
        assertThat(orphans("EXPERIENCED_INTERVIEW_SCHEDULE", "APPLICANT_NUMBER", "EXPERIENCED_APPLICANT", "APPLICANT_NUMBER")).isZero();
        assertThat(orphans("EXPERIENCED_QUESTION", "QUESTION_SET_ID", "EXPERIENCED_QUESTION_SET", "QUESTION_SET_ID")).isZero();
        assertThat(orphans("EXPERIENCED_QUESTION_SET", "APPLICANT_NUMBER", "EXPERIENCED_APPLICANT", "APPLICANT_NUMBER")).isZero();
        // 복제하지 않는 표(에이전트)를 가리키는 칸은 그대로다
        assertThat(orphans("EXPERIENCED_QUESTION_SET", "AGENT_ID", "AGENT", "AGENT_ID")).isZero();
        // 화면도 불린 줄을 읽는다
        assertThat(apiGet(admin, ADMIN_BASE + "/applicants?size=1").expect(200).json.get("total").asLong()).isEqualTo(applicants * 4);

        // 면접일을 흩고 일부를 지우면 지난 면접 · 지운 줄이 섞인다
        multiplier.spreadExperiencedDates();
        multiplier.markSomeExperiencedDeleted(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT CAST(START_AT AS DATE)) FROM EXPERIENCED_INTERVIEW_SCHEDULE", Long.class))
                .isGreaterThan(jdbc.queryForObject("SELECT COUNT(DISTINCT CAST(START_AT AS DATE)) FROM EXPERIENCED_INTERVIEW_SCHEDULE"
                        + " WHERE APPLICANT_NUMBER NOT LIKE '%~%'", Long.class));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EXPERIENCED_APPLICANT WHERE IS_DELETED = 'Y' AND APPLICANT_NUMBER LIKE '%~3'", Long.class))
                .isEqualTo(applicants);

        // 사본을 지우면 처음과 같다(화면의 응답까지)
        multiplier.removeCopies();
        assertThat(count("EXPERIENCED_APPLICANT")).isEqualTo(applicants);
        assertThat(count("EXPERIENCED_INTERVIEW_SCHEDULE")).isEqualTo(schedules);
        assertThat(count("EXPERIENCED_QUESTION")).isEqualTo(questions);
        ListParity.assertSame("사본을 지운 뒤의 경력 지원자 목록", before, apiGet(admin, ADMIN_BASE + "/applicants?size=200").expect(200).json);
    }

    @Test
    void parityPointsAtTheFirstDifferences() throws Exception {
        ObjectMapper json = new ObjectMapper();
        JsonNode old = json.readTree("{\"items\":[{\"id\":\"A\",\"name\":\"가\"},{\"id\":\"B\",\"name\":\"나\"}],\"total\":2,\"note\":null}");
        // 객체의 칸 순서는 보지 않는다
        ListParity.assertSame("칸 순서만 다른 응답", old, json.readTree("{\"note\":null,\"total\":2,\"items\":[{\"name\":\"가\",\"id\":\"A\"},{\"id\":\"B\",\"name\":\"나\"}]}"));
        // 값 · 줄의 순서 · 줄 수 · 빠진 칸이 다르면 그 자리를 알려 준다
        List<String> found = ListParity.differences(old,
                json.readTree("{\"items\":[{\"id\":\"B\",\"name\":\"나\"},{\"id\":\"A\",\"name\":\"가\"},{\"id\":\"C\"}],\"total\":3}"));
        assertThat(found).contains("$.items: 줄 수 2 → 3", "$.items[0].id: \"A\" → \"B\"", "$.total: 2 → 3", "$.note: null → (없음)");
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class).longValue();
    }

    private long orphans(String child, String childColumn, String parent, String parentColumn) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + child + " C WHERE C." + childColumn + " IS NOT NULL AND NOT EXISTS (SELECT 1 FROM "
                + parent + " P WHERE P." + parentColumn + " = C." + childColumn + ")", Long.class).longValue();
    }
}
