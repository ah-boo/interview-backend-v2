package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;

/**
 * 면접 키 찾기(API 명세 12.2. 2026-12-18 사용자 결정): 면접 종류 코드와 지원자 번호로 내 면접의 키를 찾는다.
 * 글로벌인재채용이 두 값으로 바로가기 주소(/interviews/exp/{면접 종류 코드}/{지원자 번호})를 만든다.
 */
class ExpInterviewKeyTest extends ApiTestSupport {

    private static final String ADMIN_BASE = "/api/v1/experienced";
    private static final String BASE = "/api/v1/me/experienced";
    private static final String NEXT = "EX-2026-0005"; // 견본에서 다음 평일에 면접이 있는 지원자

    @Test
    void theKeyIsFoundByInterviewTypeAndApplicantOnlyForItsInterviewers() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        JsonNode row = find(apiGet(admin, ADMIN_BASE + "/schedule?q=" + NEXT).expect(200).json.get("items"), "interviewType", "JOB");
        String interviewId = row.get("interviewId").asText();
        String mine = login(row.get("interviewers").get(0).get("employeeNo").asText());
        String key = BASE + "/interview-key?interviewType=JOB&applicantId=" + NEXT;

        // 그 면접의 면접위원: 면접 키가 온다. 그 키로 면접 하나가 열린다
        assertThat(apiGet(mine, key).expect(200).json.get("interviewId").asText()).isEqualTo(interviewId);
        assertThat(apiGet(mine, BASE + "/interviews/" + interviewId).expect(200).json.get("applicant").get("applicantId").asText()).isEqualTo(NEXT);
        // 같은 지원자의 다른 종류 면접은 다른 키다
        JsonNode other = find(apiGet(admin, ADMIN_BASE + "/schedule?q=" + NEXT).expect(200).json.get("items"), "interviewType", "PERSONALITY");
        assertThat(other.get("interviewId").asText()).isNotEqualTo(interviewId);

        // 면접위원이 아닌 사람(관리자 포함)은 찾지 못한다
        assertThat(apiGet(admin, key).expect(404).json.get("code").asText()).isEqualTo("MY_INTERVIEW_NOT_FOUND");
        // 가져오지 않은 면접: 없는 지원자, 없는 면접 종류
        assertThat(apiGet(mine, BASE + "/interview-key?interviewType=JOB&applicantId=EX-0000-0000").expect(404).json.get("code").asText())
                .isEqualTo("EXP_INTERVIEW_NOT_READY");
        assertThat(apiGet(mine, BASE + "/interview-key?interviewType=NONE&applicantId=" + NEXT).expect(404).json.get("code").asText())
                .isEqualTo("EXP_INTERVIEW_NOT_READY");
        // 값이 빠지면 400
        assertThat(apiGet(mine, BASE + "/interview-key?interviewType=JOB").expect(400).json.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(apiGet(mine, BASE + "/interview-key?applicantId=" + NEXT).expect(400).json.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        // 로그인하지 않으면 401
        apiGet(null, key).expect(401);
    }

    private static JsonNode find(JsonNode items, String field, String value) {
        for (JsonNode item : items) {
            if (value.equals(item.path(field).asText())) {
                return item;
            }
        }
        throw new AssertionError(field + "=" + value + " 인 줄이 없다");
    }
}
