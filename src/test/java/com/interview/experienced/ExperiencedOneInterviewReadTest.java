package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.entity.ExpApplicantEducation;
import com.interview.experienced.applicant.repository.ExpApplicantEducationRepository;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.schedule.service.ExpSchedule;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;
import com.interview.support.ApiTestSupport;
import com.interview.support.EntityLoads;

/**
 * 지원자 한 명 · 면접 하나를 볼 때는 그것만 읽는다(채용 전체의 면접자 · 면접, 일정 전체를 읽지 않는다. 2026-11-29 검토).
 * 가져오는 곳은 견본(FakeExperiencedSource)이다.
 */
class ExperiencedOneInterviewReadTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String APPLICANT = "EX-2026-0005";
    private static final String OTHER = "EX-2026-0004";

    @Autowired
    private ExpStore store;
    @Autowired
    private ExpQuestions questions;
    @Autowired
    private ExpSchedule schedule;
    @Autowired
    private ExperiencedScheduleService scheduleService;

    @Autowired
    private javax.persistence.EntityManagerFactory entityManagerFactory;
    @Autowired
    private ExpApplicantEducationRepository educationRepository;

    /**
     * 지원자 팝업과 면접위원의 면접 화면은 그 지원자의 지원자 정보만 DB 에서 읽는다(2026-12-07. 앞 판은 전체 지원자의 정보를 읽고 한 명을 골랐다).
     * 읽은 양을 Hibernate 통계로 센다.
     */
    @Test
    void popupAndMyInterviewReadOnlyThatApplicantsRows() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        assertThat(apiGet(admin, BASE + "/applicants").expect(200).json.get("total").asInt()).as("지원자가 여럿이다").isGreaterThan(3);
        JsonNode item = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?q=" + APPLICANT).expect(200).json.get("items")) {
            if ("TECH".equals(x.get("interviewType").asText())) {
                item = x;
            }
        }
        assertThat(item).isNotNull();
        final String interviewId = item.get("interviewId").asText();
        final String member = login(item.get("interviewers").get(0).get("employeeNo").asText());
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !"RUNNING".equals(apiGet(admin, BASE + "/applicants/" + APPLICANT).expect(200).json.get("questionState").asText());
            }
        });
        long educations = educationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(
                Collections.singletonList(APPLICANT)).size();

        final JsonNode[] popup = new JsonNode[1];
        EntityLoads loads = EntityLoads.during(entityManagerFactory, new Callable<Object>() {
            @Override
            public Object call() throws Exception {
                popup[0] = apiGet(admin, BASE + "/applicants/" + APPLICANT).expect(200).json;
                return null;
            }
        });
        assertThat(popup[0].get("applicant").get("applicantId").asText()).isEqualTo(APPLICANT);
        assertThat(loads.of(ExpApplicant.class)).as("지원자 표: 그 지원자 한 줄만 " + loads).isEqualTo(1L);
        assertThat(loads.of(ExpApplicantEducation.class)).as("학력 표: 그 지원자의 줄만 " + loads).isEqualTo(educations);

        final JsonNode[] mine = new JsonNode[1];
        loads = EntityLoads.during(entityManagerFactory, new Callable<Object>() {
            @Override
            public Object call() throws Exception {
                mine[0] = apiGet(member, "/api/v1/me/experienced/interviews/" + interviewId).expect(200).json;
                return null;
            }
        });
        assertThat(mine[0].get("questions")).as("면접 화면의 질문").isNotNull();
        assertThat(loads.of(ExpApplicant.class)).as("면접 화면: 그 지원자 한 줄만 " + loads).isEqualTo(1L);
        assertThat(loads.of(ExpApplicantEducation.class)).as("면접 화면의 학력 " + loads).isEqualTo(educations);

        // 없는 면접은 지원자를 읽지 않고 404 다
        assertThat(apiGet(member, "/api/v1/me/experienced/interviews/EIV2099010100000001").expect(404).json.get("code").asText())
                .isEqualTo("MY_INTERVIEW_NOT_FOUND");
    }

    @Test
    void oneInterviewReadsOnlyItsApplicantAndGivesTheSameRow() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        JsonNode item = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?q=" + APPLICANT).expect(200).json.get("items")) {
            if ("TECH".equals(x.get("interviewType").asText())) {
                item = x;
            }
        }
        assertThat(item).isNotNull();
        String interviewId = item.get("interviewId").asText();
        assertThat(interviewId).matches("EIV[0-9]{16}");
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !"RUNNING".equals(apiGet(admin, BASE + "/applicants/" + APPLICANT).expect(200).json.get("questionState").asText());
            }
        });

        final ExpStore.Snapshot data = store.snapshot();
        final ExperiencedScheduleService.One one = scheduleService.one(data, interviewId);
        ExpQuestions.Ctx all = questions.context(data);

        // 그 지원자만 읽었다(채용 전체를 읽지 않았다)
        assertThat(one).isNotNull();
        assertThat(one.ctx.all()).isFalse();
        assertThat(all.all()).as("전체는 다른 지원자도 읽는다").isTrue();

        // 일정의 줄과 질문 생성 결과는 전체를 읽었을 때와 같다
        assertThat(one.rows).hasSize(1);
        ExpSchedule.Row full = null;
        for (ExpSchedule.Row r : schedule.rows(data, all)) {
            if (interviewId.equals(ExpSchedule.keyOf(r))) {
                full = r;
            }
        }
        assertThat(full).isNotNull();
        assertThat(one.rows.get(0).view).isEqualTo(full.view);
        assertThat(one.rows.get(0).status).isEqualTo(full.status);
        assertThat(briefs(one.ctx.setsOf(data.applicant(APPLICANT)))).isNotEmpty().isEqualTo(briefs(all.setsOf(data.applicant(APPLICANT))));
        ExpQuestions.Ctx byApplicant = questions.context(data, Collections.singletonList(APPLICANT));
        assertThat(briefs(byApplicant.setsOf(data.applicant(APPLICANT)))).isEqualTo(briefs(all.setsOf(data.applicant(APPLICANT))));

        // 없는 면접 번호
        assertThat(scheduleService.one(data, "0")).isNull();
        assertThat(scheduleService.one(data, "abc")).isNull();
        assertThat(scheduleService.one(data, "0" + interviewId)).isNull();
        assertThat(scheduleService.one(data, "")).isNull();

        // 읽어 두지 않은 지원자를 "만들기 전"으로 보여 주지 않고, 일정 전체의 줄도 만들지 않는다
        assertThat(data.applicant(OTHER)).isNotNull();
        assertThatThrownBy(new ThrowingCallable() {
            @Override
            public void call() {
                one.ctx.setsOf(data.applicant(OTHER));
            }
        }).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(new ThrowingCallable() {
            @Override
            public void call() {
                schedule.rows(data, one.ctx);
            }
        }).isInstanceOf(IllegalStateException.class);
    }

    private static List<String> briefs(List<ExpQuestions.QSet> sets) {
        List<String> out = new ArrayList<String>();
        for (ExpQuestions.QSet set : sets) {
            out.add(set.brief().toString() + "#" + set.interviewKey);
        }
        return out;
    }
}
