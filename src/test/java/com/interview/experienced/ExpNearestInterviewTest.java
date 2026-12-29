package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.briefing.GenRequest;
import com.interview.common.Times;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.support.ApiTestSupport;

/**
 * 경력의 자동 지원자 줄은 다가올 면접이 가장 가까운 지원자부터 시작한다(2026-12-29. 신입과 같다).
 * 지난 일정 · 맞추지 못한 일정은 보지 않고, 볼 일정이 하나도 없으면 들어온 순서(null)다.
 */
class ExpNearestInterviewTest extends ApiTestSupport {

    @Autowired
    private ExpAutoGeneration autoGeneration;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;

    private final List<ExpInterviewSchedule> made = new ArrayList<ExpInterviewSchedule>();

    @Test
    void theApplicantWithTheNearestInterviewStartsFirst() throws Exception {
        LocalDateTime now = Times.now();
        GenRequest far = request("NEAR-A");
        GenRequest near = request("NEAR-B");
        GenRequest past = request("NEAR-C");
        GenRequest none = request("NEAR-D");
        try {
            assertThat(autoGeneration.nearest(Arrays.asList(far, near, past, none))).as("일정이 없으면 들어온 순서").isNull();

            schedule("NEAR-A", now.plusDays(10), ExpInterviewSchedule.MATCHED);
            schedule("NEAR-B", now.plusDays(2), ExpInterviewSchedule.MATCHED);
            schedule("NEAR-B", now.plusDays(20), ExpInterviewSchedule.MATCHED);
            schedule("NEAR-C", now.minusDays(3), ExpInterviewSchedule.MATCHED);
            assertThat(autoGeneration.nearest(Arrays.asList(far, near, past, none))).isSameAs(near);
            assertThat(autoGeneration.nearest(Arrays.asList(far, past, none))).isSameAs(far);
            assertThat(autoGeneration.nearest(Arrays.asList(past, none))).as("지난 면접은 보지 않는다").isNull();
        } finally {
            scheduleRepository.deleteAll(made);
        }
    }

    private static GenRequest request(String applicant) {
        GenRequest row = new GenRequest();
        row.setTrack(GenRequest.EXPERIENCED);
        row.setApplicantNumber(applicant);
        row.setRequestType(GenRequest.APPLICANT);
        return row;
    }

    private void schedule(String applicant, LocalDateTime startAt, String matchStatus) throws Exception {
        final ExpInterviewSchedule s = new ExpInterviewSchedule();
        s.setScheduleNumber("NEAR-" + System.nanoTime());
        s.setApplicantNumber(applicant);
        s.setInterviewKindCode("TECH");
        s.setStartAt(startAt);
        s.setAgentId("NEAR-AGENT");
        s.setMatchStatus(matchStatus);
        s.stamp(AuditedRow.SYSTEM, Times.now());
        made.add(withoutForeignKeys(() -> scheduleRepository.save(s)));
    }
}
