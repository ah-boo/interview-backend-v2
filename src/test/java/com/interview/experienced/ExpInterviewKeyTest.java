package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.support.ApiTestSupport;

/**
 * 면접 키 찾기(API 명세 12.2. 2026-12-18 사용자 결정): 면접 종류 코드와 지원자 번호로 내 면접의 키를 찾는다.
 * 글로벌인재채용이 두 값으로 바로가기 주소(/interviews/exp/{면접 종류 코드}/{지원자 번호})를 만든다.
 */
class ExpInterviewKeyTest extends ApiTestSupport {

    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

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

    /** 같은 지원자 · 같은 면접 종류로 겹쳐 들어온 일정(DUPLICATE)이 있어도 짝이 맞은 면접은 열린다. 짝이 맞은 것이 둘이면 409, 지운 일정은 세지 않는다. */
    @Test
    void aDuplicateScheduleDoesNotBlockTheMatchedOne() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        JsonNode items = apiGet(admin, ADMIN_BASE + "/schedule?q=" + NEXT).expect(200).json.get("items");
        JsonNode job = find(items, "interviewType", "JOB");
        final String interviewId = job.get("interviewId").asText();
        final String otherId = find(items, "interviewType", "PERSONALITY").get("interviewId").asText();
        String mine = login(job.get("interviewers").get(0).get("employeeNo").asText());
        // 앞뒤 빈칸은 떼고 찾는다
        final String agentId = scheduleRepository.findById(otherId).get().getAgentId();
        String key = BASE + "/interview-key?interviewType= JOB &applicantId= " + NEXT + " ";
        try {
            // 다른 종류의 일정을 같은 종류의 겹친 줄로 바꾼다: 짝이 맞은 면접이 그대로 열린다
            change(otherId, "JOB", ExpInterviewSchedule.DUPLICATE, false, agentId);
            assertThat(apiGet(mine, key).expect(200).json.get("interviewId").asText()).isEqualTo(interviewId);
            // 짝이 맞은 것이 둘이면 하나로 정할 수 없다
            change(otherId, "JOB", ExpInterviewSchedule.MATCHED, false, agentId);
            assertThat(apiGet(mine, key).expect(409).json.get("code").asText()).isEqualTo("EXP_INTERVIEW_AMBIGUOUS");
            // 지운 일정은 세지 않는다
            change(otherId, "JOB", ExpInterviewSchedule.MATCHED, true, agentId);
            assertThat(apiGet(mine, key).expect(200).json.get("interviewId").asText()).isEqualTo(interviewId);
        } finally {
            change(otherId, "PERSONALITY", ExpInterviewSchedule.MATCHED, false, agentId);
        }
    }

    private void change(final String id, final String kindCode, final String status, final boolean deleted, final String agentId) {
        new TransactionTemplate(transactionManager).execute(tx -> {
            ExpInterviewSchedule s = scheduleRepository.findById(id).get();
            s.setInterviewKindCode(kindCode);
            s.setMatchStatus(status);
            s.setAgentId(ExpInterviewSchedule.MATCHED.equals(status) ? agentId : null); // 짝이 맞은 일정만 에이전트가 있다(설계 제약)
            s.setDeleted(deleted);
            return scheduleRepository.save(s);
        });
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
