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
import com.interview.interview.Interview;
import com.interview.support.ApiTestSupport;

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

    @Test
    void oneInterviewReadsOnlyItsApplicantAndGivesTheSameRow() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        JsonNode item = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?q=" + APPLICANT).expect(200).json.get("items")) {
            if ("JOB".equals(x.get("interviewType").asText())) {
                item = x;
            }
        }
        assertThat(item).isNotNull();
        long interviewId = item.get("interviewId").asLong();
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !"RUNNING".equals(apiGet(admin, BASE + "/applicants/" + APPLICANT).expect(200).json.get("questionState").asText());
            }
        });

        final ExpStore.Snapshot data = store.snapshot();
        final ExperiencedScheduleService.One one = scheduleService.one(data, String.valueOf(interviewId));
        ExpQuestions.Ctx all = questions.context(data);

        // 그 지원자와 그 지원자의 면접만 들어 있다
        assertThat(one).isNotNull();
        assertThat(one.ctx.all()).isFalse();
        assertThat(one.ctx.candidateById.keySet()).containsExactly(APPLICANT);
        Long candidateId = one.ctx.candidateById.get(APPLICANT).getId();
        assertThat(one.ctx.interviewsByCandidate.keySet()).containsExactly(candidateId);
        assertThat(one.ctx.interviewById).containsKey(Long.valueOf(interviewId));
        for (Interview i : one.ctx.interviewById.values()) {
            assertThat(i.getCandidateId()).isEqualTo(candidateId);
        }
        assertThat(one.ctx.briefings.keySet()).isSubsetOf(one.ctx.interviewById.keySet());
        assertThat(all.candidateById.size()).as("전체는 다른 지원자도 읽는다").isGreaterThan(1);

        // 일정의 줄과 질문 생성 결과는 전체를 읽었을 때와 같다
        assertThat(one.rows).hasSize(1);
        ExpSchedule.Row full = null;
        for (ExpSchedule.Row r : schedule.rows(data, all)) {
            if (r.interview != null && r.interview.getId().longValue() == interviewId) {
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
            out.add(set.brief().toString() + "#" + (set.interview == null ? null : set.interview.getId()));
        }
        return out;
    }
}
