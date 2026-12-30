package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewerKey;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.experienced.schedule.service.ExpInterviewSchedules;
import com.interview.support.ApiTestSupport;

/**
 * 경력 면접 일정의 갱신 규칙(`docs/db-v2/20261204/experienced-db.md` 2절 6번 · 3.11 · 3.12절. 2026-12-05):
 * 면접ID로 견주어 고치고 · 넣고 · 지움 표시하고, 면접일이 지났거나 방을 시작한 일정은 바꾸지 않고, 유형 + 면접 종류로 에이전트를 맞춘다.
 * 가져오는 곳은 견본(FakeExperiencedSource)이고, 이 테스트가 더한 일정은 끝에 지운다(테스트끼리 DB 를 같이 쓴다).
 */
class ExpInterviewSchedulesTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String NEXT = "EX-2026-0005";
    private static final String NO_SCHEDULE = "EX-2026-0015";
    private static final String WHO = "E1001";

    @Autowired
    private ExpInterviewSchedules schedules;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository interviewerRepository;
    @Autowired
    private ExpInterviewSessionRepository sessionRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void schedulesAreRefreshedByIdAndMatchedToAgents() throws Exception {
        String admin = login(WHO);
        JsonNode synced = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        // 견본의 일정은 모두 맞는다. 받은 일정 수와 일정 알림 수가 불러오기 기록에 남는다
        assertThat(synced.get("lastSync").get("interviews").asInt()).isEqualTo(46);
        assertThat(synced.get("lastSync").get("scheduleAlerts").asInt()).isZero();
        final List<ObjectNode> base = schedules.rows();
        assertThat(base).hasSize(46);
        ObjectNode nextJob = null;
        for (ObjectNode r : base) {
            assertThat(r.get("match_status").asText()).isEqualTo("MATCHED");
            assertThat(r.get("agent_id").asText()).isNotEmpty();
            assertThat(r.get("interviewers").size()).isEqualTo(3);
            // 면접위원의 이름 · 부서는 사용자 표에서 찾는다
            assertThat(r.get("interviewers").get(0).get("name").asText()).isNotEqualTo("-");
            if (NEXT.equals(r.get("applicant_id").asText()) && "TECH".equals(r.get("interview_type").asText())) {
                nextJob = r;
            }
        }
        assertThat(nextJob).isNotNull();
        final String nextJobId = nextJob.get("interview_id").asText();
        // 일정 화면의 줄에도 맞춘 결과가 나온다
        JsonNode item = apiGet(admin, BASE + "/schedule?q=" + NEXT).expect(200).json.get("items").get(0);
        assertThat(item.get("matchStatus").asText()).isEqualTo("MATCHED");

        String far = Times.today().plusDays(300).toString();
        String yesterday = Times.today().minusDays(1).toString();
        try {
            // 1. 새 줄 넷: 겹친 일정 · 그 유형에 없는 면접 종류 · 기본사항에 없는 지원자 · 어제의 일정
            final List<ObjectNode> first = new ArrayList<ObjectNode>(base);
            first.add(row("T3-DUP", NEXT, "TECH", far, "10:00", "11:00", "T동 1호"));
            first.add(row("T3-KIND", NEXT, "NOPE", far, "13:00", "14:00", "T동 1호"));
            first.add(row("T3-NONE", "EX-NONE-0001", "TECH", far, "10:00", "11:00", "T동 1호"));
            // 끝 시각이 시작보다 빠르면 끝 시각을 넣지 않는다. 같은 사람은 한 번만 넣는다(대소문자만 다른 ID 도 같은 사람이다. 2026-12-19)
            first.add(row("T3-PAST", NO_SCHEDULE, "TECH", yesterday, "10:00", "09:00", "T동 2호", "E1004", "e1004", "e1005"));
            // 필수 칸이 빈 줄 · 면접ID가 겹친 줄은 받지 않는다
            first.add(row("T3-BAD", NEXT, "TECH", "", "10:00", "11:00", ""));
            first.add(row("T3-DUP", NEXT, "TECH", far, "15:00", "16:00", ""));
            ExpInterviewSchedules.Result r1 = refresh(first, new HashSet<String>());
            assertThat(r1.received).isEqualTo(50);
            assertThat(r1.skipped).isEqualTo(2);
            assertThat(r1.alerts).isEqualTo(3);
            assertThat(status("T3-DUP")).isEqualTo("DUPLICATE");
            assertThat(status("T3-KIND")).isEqualTo("UNKNOWN_KIND");
            assertThat(status("T3-NONE")).isEqualTo("NO_APPLICANT");
            assertThat(scheduleRepository.findByScheduleNumber("T3-DUP").get().getAgentId()).isNull();
            ExpInterviewSchedule past = scheduleRepository.findByScheduleNumber("T3-PAST").get();
            assertThat(past.getMatchStatus()).isEqualTo("MATCHED");
            assertThat(past.getAgentId()).isNotEmpty();
            assertThat(past.getEndAt()).isNull();
            assertThat(past.getCreatedBy()).isEqualTo(WHO);
            assertThat(status(nextJobId)).as("먼저 있는(빠른) 일정이 맞춘 일정으로 남는다").isEqualTo("MATCHED");
            ObjectNode pastRow = find("T3-PAST");
            assertThat(pastRow.get("end_time").asText()).isEmpty();
            assertThat(pastRow.get("interviewers").size()).isEqualTo(2);
            // 받은 글자(e1005)가 아니라 사내 USERS 의 녹스아이디(E1005)로 저장하고, 이름은 USERS 에서 찾는다(2026-12-19)
            assertThat(member(pastRow, "e1005")).isNull();
            assertThat(member(pastRow, "E1005").get("name").asText()).isNotEqualTo("-");
            assertThat(member(pastRow, "E1004").get("name").asText()).isNotEqualTo("-");

            // 2. 다시 받는다: 바뀐 줄은 고치고, 오지 않은 줄은 지움 표시하고, 면접일이 지났거나 방을 시작한 일정은 그대로 둔다
            final List<ObjectNode> second = new ArrayList<ObjectNode>();
            String startedId = null;
            for (ObjectNode r : base) {
                ObjectNode copy = r.deepCopy();
                String id = r.get("interview_id").asText();
                if (id.equals(nextJobId)) {
                    copy.put("room_name", "T동 9호");
                    copy.put("start_time", "07:00");
                    copy.set("interviewers", members("E1004"));
                } else if (startedId == null && r.get("interview_date").asText().compareTo(Times.today().toString()) > 0) {
                    startedId = id;
                    copy.put("room_name", "T동 8호");
                }
                second.add(copy);
            }
            assertThat(startedId).isNotNull();
            // 면접일이 지난 일정: 날짜가 그대로면 다른 칸이 달라져 와도 바꾸지 않는다(날짜가 바뀌어 오는 경우는 아래 anUnconductedPastInterviewFollowsItsNewDateUnderTheSameId)
            second.add(row("T3-PAST", NO_SCHEDULE, "TECH", yesterday, "10:00", "11:00", "T동 7호", "E1004"));
            // 방을 시작한 면접은 면접 키(EIV…)로 넘긴다
            String startedKey = scheduleRepository.findByScheduleNumber(startedId).get().getInterviewId();
            ExpInterviewSchedules.Result r2 = refresh(second, new HashSet<String>(Arrays.asList(startedKey)));
            assertThat(r2.alerts).isZero();
            ExpInterviewSchedule changed = scheduleRepository.findByScheduleNumber(nextJobId).get();
            assertThat(changed.getPlaceName()).isEqualTo("T동 9호");
            assertThat(changed.getStartAt().toLocalTime().toString()).isEqualTo("07:00");
            assertThat(find(nextJobId).get("interviewers").size()).isEqualTo(1);
            assertThat(scheduleRepository.findByScheduleNumber(startedId).get().getPlaceName()).as("방을 시작한 일정").isNotEqualTo("T동 8호");
            ExpInterviewSchedule kept = scheduleRepository.findByScheduleNumber("T3-PAST").get();
            assertThat(kept.getPlaceName()).as("면접일이 지난 일정").isEqualTo("T동 2호");
            assertThat(kept.getStartAt().toLocalDate().toString()).isEqualTo(yesterday);
            assertThat(find("T3-PAST").get("interviewers").size()).isEqualTo(2);
            for (String id : new String[] { "T3-DUP", "T3-KIND", "T3-NONE" }) {
                assertThat(scheduleRepository.findByScheduleNumber(id).get().isDeleted()).as(id).isTrue();
                assertThat(find(id)).as(id).isNull();
            }

            // 3. 지움 표시한 면접ID가 다시 오면 되살린다. 면접일이 지난 일정은 오지 않아도 지우지 않는다
            final List<ObjectNode> third = new ArrayList<ObjectNode>(base);
            third.add(row("T3-KIND", NEXT, "NOPE", far, "13:00", "14:00", "T동 1호"));
            ExpInterviewSchedules.Result r3 = refresh(third, new HashSet<String>());
            assertThat(r3.alerts).isEqualTo(1);
            assertThat(scheduleRepository.findByScheduleNumber("T3-KIND").get().isDeleted()).isFalse();
            assertThat(scheduleRepository.findByScheduleNumber("T3-PAST").get().isDeleted()).isFalse();
            assertThat(scheduleRepository.findByScheduleNumber(nextJobId).get().getPlaceName()).isEqualTo(nextJob.get("room_name").asText());
            assertThat(find(nextJobId).get("interviewers").size()).isEqualTo(3);
        } finally {
            removeAddedRows(base);
        }
        assertThat(schedules.rows()).hasSize(46);
    }

    /**
     * 다시 등록된 면접(2026-12-18 사용자 결정): 같은 지원자 · 같은 면접 종류 코드로 다른 면접ID 의 일정이 왔을 때,
     * 면접일이 지났지만 진행하지 않은 일정은 새 일정으로 바꾸고(옛 일정은 지움 표시), 진행한 면접이 있으면 새 일정은 저장하지 않는다.
     */
    @Test
    void aReRegisteredInterviewReplacesAnUnconductedPastOneAndIsIgnoredAfterAConductedOne() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String yesterday = Times.today().minusDays(1).toString();
        String far = Times.today().plusDays(300).toString();
        String farther = Times.today().plusDays(301).toString();
        ObjectNode oldRow = row("T3-RE-OLD", NO_SCHEDULE, "TECH", yesterday, "10:00", "11:00", "T동 1호", "E1004");
        ObjectNode newRow = row("T3-RE-NEW", NO_SCHEDULE, "TECH", far, "10:00", "11:00", "T동 2호", "E1004");
        try {
            // 1. 어제의 일정: 면접 방을 시작하지 않고 지났다
            refresh(with(base, oldRow), new HashSet<String>());
            assertThat(status("T3-RE-OLD")).isEqualTo("MATCHED");
            // 2. 채용 쪽이 그 일정을 지우고 새 면접ID 로 다시 등록했다: 옛 일정은 지움 표시하고 새 일정이 맞춘 일정이 된다
            ExpInterviewSchedules.Result r2 = refresh(with(base, newRow), new HashSet<String>());
            assertThat(scheduleRepository.findByScheduleNumber("T3-RE-OLD").get().isDeleted()).isTrue();
            assertThat(status("T3-RE-NEW")).isEqualTo("MATCHED");
            assertThat(r2.alerts).isZero();
            assertThat(find("T3-RE-OLD")).isNull();
            // 3. 옛 일정이 채용 쪽에 남아 함께 와도 되살리지 않는다(받지 않은 줄로 센다)
            ExpInterviewSchedules.Result r3 = refresh(with(base, oldRow, newRow), new HashSet<String>());
            assertThat(scheduleRepository.findByScheduleNumber("T3-RE-OLD").get().isDeleted()).isTrue();
            assertThat(status("T3-RE-NEW")).isEqualTo("MATCHED");
            assertThat(r3.skipped).isEqualTo(1);
            assertThat(r3.alerts).isZero();
            // 4. 새 면접을 진행했다(면접 방을 시작했다): 같은 면접 종류로 또 온 일정은 저장하지 않는다
            String key = scheduleRepository.findByScheduleNumber("T3-RE-NEW").get().getInterviewId();
            ExpInterviewSchedules.Result r4 = refresh(with(base, newRow, row("T3-RE-AGAIN", NO_SCHEDULE, "TECH", farther, "10:00", "11:00", "T동 3호", "E1004")),
                    new HashSet<String>(Arrays.asList(key)));
            assertThat(scheduleRepository.findByScheduleNumber("T3-RE-AGAIN").isPresent()).isFalse();
            assertThat(status("T3-RE-NEW")).isEqualTo("MATCHED");
            assertThat(r4.skipped).isEqualTo(1);
            assertThat(r4.alerts).isZero();
            // 다른 면접 종류의 일정은 그대로 받는다
            refresh(with(base, newRow, row("T3-RE-HR", NO_SCHEDULE, "HR", farther, "13:00", "14:00", "T동 3호", "E1004")),
                    new HashSet<String>(Arrays.asList(key)));
            assertThat(status("T3-RE-HR")).isEqualTo("MATCHED");
        } finally {
            removeAddedRows(base);
        }
    }

    /**
     * 다시 등록된 면접의 "지났다"는 날짜가 아니라 면접 시각으로 본다(2026-12-18): 오늘 불참한 면접이 내일로 다시 잡히면
     * 오늘 저녁 받기에서 바로 바뀐다(날짜로 보면 내일 저녁 받기까지 새 면접이 겹친 일정으로 남아 열리지 않는다).
     * 옛 일정의 면접위원 줄도 함께 지운다.
     */
    @Test
    void aReRegisteredInterviewReplacesTodaysOneOnceItsTimeHasPassed() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String today = Times.today().toString();
        String tomorrow = Times.today().plusDays(1).toString();
        ObjectNode oldRow = row("T3-TD-OLD", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004");
        ObjectNode newRow = row("T3-TD-NEW", NO_SCHEDULE, "TECH", tomorrow, "10:00", "11:00", "T동 2호", "E1004");
        try {
            // 면접이 끝나기 전에 받았다: 둘 다 지나지 않은 겹침이라 빠른 일정이 맞춘 일정이다
            LocalDateTime before = Times.today().atTime(10, 30);
            refresh(with(base, oldRow, newRow), new HashSet<String>(), before);
            assertThat(status("T3-TD-OLD")).isEqualTo("MATCHED");
            assertThat(status("T3-TD-NEW")).isEqualTo("DUPLICATE");
            String oldKey = scheduleRepository.findByScheduleNumber("T3-TD-OLD").get().getInterviewId();
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(oldKey)).hasSize(2);
            // 면접 시각이 지난 뒤(같은 날 저녁)에 받았다: 진행하지 않았으므로 내일 일정으로 바뀐다
            LocalDateTime evening = Times.today().atTime(19, 30);
            ExpInterviewSchedules.Result r = refresh(with(base, oldRow, newRow), new HashSet<String>(), evening);
            assertThat(scheduleRepository.findByScheduleNumber("T3-TD-OLD").get().isDeleted()).isTrue();
            assertThat(status("T3-TD-NEW")).isEqualTo("MATCHED");
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(oldKey)).isEmpty();
            assertThat(r.skipped).isEqualTo(1);
            // 받은 수는 저장한 줄만 센다(받지 않은 옛 줄은 뺀다)
            assertThat(r.received).isEqualTo(base.size() + 1);
        } finally {
            removeAddedRows(base);
        }
    }

    /**
     * 면접위원이 참석한(면접 방에 들어온) 면접은 "면접 시작"을 누르지 않았어도 진행한 면접으로 본다(2026-12-18):
     * 면접 시각이 지난 뒤 같은 면접 종류의 뒤 일정이 와도 바꾸지 않고, 그 새 일정은 저장하지 않는다. 참석 기록도 남는다.
     */
    @Test
    void anAttendedInterviewCountsAsConductedEvenIfTheRoomWasNeverStarted() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String today = Times.today().toString();
        String tomorrow = Times.today().plusDays(1).toString();
        ObjectNode oldRow = row("T3-AT-OLD", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004");
        ObjectNode newRow = row("T3-AT-NEW", NO_SCHEDULE, "TECH", tomorrow, "10:00", "11:00", "T동 2호", "E1004");
        try {
            refresh(with(base, oldRow), new HashSet<String>(), Times.today().atTime(9, 0));
            final String key = scheduleRepository.findByScheduleNumber("T3-AT-OLD").get().getInterviewId();
            new TransactionTemplate(transactionManager).execute(new TransactionCallback<Object>() {
                @Override
                public Object doInTransaction(org.springframework.transaction.TransactionStatus status) {
                    ExpInterviewScheduleInterviewer m = member(key, "E1003");
                    m.setAttended(Boolean.TRUE);
                    interviewerRepository.saveAndFlush(m);
                    return null;
                }
            });
            ExpInterviewSchedules.Result r = refresh(with(base, oldRow, newRow), new HashSet<String>(), Times.today().atTime(19, 30));
            assertThat(scheduleRepository.findByScheduleNumber("T3-AT-OLD").get().isDeleted()).isFalse();
            assertThat(status("T3-AT-OLD")).isEqualTo("MATCHED");
            assertThat(scheduleRepository.findByScheduleNumber("T3-AT-NEW").isPresent()).isFalse();
            assertThat(attended(key, "E1003")).isTrue();
            assertThat(r.skipped).isEqualTo(1);
        } finally {
            removeAddedRows(base);
        }
    }

    /** 진행하지 않고 지난 일정이 같은 면접ID 로 날짜만 바뀌어 오면 그 날짜로 고친다(2026-12-18). 진행한 면접은 고치지 않는다. */
    @Test
    void anUnconductedPastInterviewFollowsItsNewDateUnderTheSameId() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String yesterday = Times.today().minusDays(1).toString();
        String far = Times.today().plusDays(300).toString();
        String farther = Times.today().plusDays(301).toString();
        try {
            refresh(with(base, row("T3-MV", NO_SCHEDULE, "TECH", yesterday, "10:00", "11:00", "T동 1호", "E1004")), new HashSet<String>());
            String key = scheduleRepository.findByScheduleNumber("T3-MV").get().getInterviewId();
            // 진행하지 않았다: 새 날짜로 고친다(면접 키는 그대로)
            refresh(with(base, row("T3-MV", NO_SCHEDULE, "TECH", far, "14:00", "15:00", "T동 2호", "E1004")), new HashSet<String>());
            ExpInterviewSchedule moved = scheduleRepository.findByScheduleNumber("T3-MV").get();
            assertThat(moved.getStartAt().toLocalDate().toString()).isEqualTo(far);
            assertThat(moved.getInterviewId()).isEqualTo(key);
            assertThat(moved.getMatchStatus()).isEqualTo("MATCHED");
            // 진행했다: 날짜가 바뀌어 와도 고치지 않는다
            refresh(with(base, row("T3-MV", NO_SCHEDULE, "TECH", farther, "14:00", "15:00", "T동 2호", "E1004")),
                    new HashSet<String>(Arrays.asList(key)));
            assertThat(scheduleRepository.findByScheduleNumber("T3-MV").get().getStartAt().toLocalDate().toString()).isEqualTo(far);
        } finally {
            removeAddedRows(base);
        }
    }

    /**
     * 숨기기 · 잠금은 맞춰진(MATCHED) 일정만으로 정한다(설계 experienced-db.md 2절 4번. 2026-12-07).
     * 없는 면접 종류의 오래된 일정만 있는 지원자는 숨기지 않고, 맞춰진 오래된 일정이 생기면 숨긴다.
     */
    @Test
    void onlyMatchedSchedulesHideAnApplicant() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String old = Times.today().minusDays(40).toString();
        try {
            // 1. 40일 전의 일정이지만 그 유형에 없는 면접 종류다: 마지막 면접일로 세지 않는다
            List<ObjectNode> first = new ArrayList<ObjectNode>(base);
            first.add(row("T3-OLDKIND", NO_SCHEDULE, "NOPE", old, "10:00", "11:00", "T동 3호", "E1004"));
            refresh(first, new HashSet<String>());
            assertThat(status("T3-OLDKIND")).isEqualTo("UNKNOWN_KIND");
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("hiddenCount").asInt()).isZero();
            JsonNode detail = apiGet(admin, BASE + "/applicants/" + NO_SCHEDULE).expect(200).json;
            for (JsonNode f : detail.get("attachments")) {
                assertThat(f.get("locked").asBoolean()).as("맞춰진 일정이 없으면 면접일이 지나지 않은 것이다").isFalse();
            }
            assertThat(apiGet(admin, BASE + "/applicants?q=" + NO_SCHEDULE).expect(200).json.get("total").asInt()).isEqualTo(1);
            // 일정 화면에는 그 줄이 알림과 함께 그대로 나온다(조건이 NULL 이 되어 줄이 빠지지 않는다)
            JsonNode shown = apiGet(admin, BASE + "/schedule?q=" + NO_SCHEDULE).expect(200).json.get("items");
            assertThat(shown.size()).isEqualTo(1);
            assertThat(shown.get(0).get("matchStatus").asText()).isEqualTo("UNKNOWN_KIND");

            // 2. 맞춰진 40일 전 일정이 생기면 숨긴다
            List<ObjectNode> second = new ArrayList<ObjectNode>(first);
            second.add(row("T3-OLDJOB", NO_SCHEDULE, "TECH", old, "13:00", "14:00", "T동 3호", "E1004"));
            refresh(second, new HashSet<String>());
            assertThat(status("T3-OLDJOB")).isEqualTo("MATCHED");
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("hiddenCount").asInt()).isEqualTo(1);
            apiGet(admin, BASE + "/applicants/" + NO_SCHEDULE).expect(404);
            assertThat(apiGet(admin, BASE + "/applicants?q=" + NO_SCHEDULE).expect(200).json.get("total").asInt()).isZero();
            assertThat(apiGet(admin, BASE + "/schedule?q=" + NO_SCHEDULE).expect(200).json.get("items").size()).isZero();
        } finally {
            removeAddedRows(base);
        }
        assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("hiddenCount").asInt()).isZero();
    }

    /**
     * 에이전트는 신입박사(석사) · 기업체 둘이다(2026-12-29): 유형이 없는 지원자의 일정은 신입박사(석사)(PHD) 에이전트로,
     * 기업경력+박사 지원자의 일정은 기업체(CAREER) 에이전트로 맞춘다. 유형이 없는 지원자도 마지막 면접일 30일 뒤에는
     * 지원자 목록 · 면접 일정 어디에서도 빠진다(자바의 숨기기와 조회 SQL 이 같은 규칙인지 본다).
     * 지원자 줄이 없는 일정은 유형으로 에이전트를 찾지 않는다(빈 유형과 가른다).
     */
    @Test
    void untypedApplicantsUseThePhdAgentAndAreHiddenLikeOthers() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String phdTech = null;
        String careerTech = null;
        for (JsonNode a : apiGet(admin, "/api/v1/agents").expect(200).json.get("items")) {
            if ("EXPERIENCED".equals(a.get("track").asText()) && "TECH".equals(a.get("interviewType").asText())) {
                if ("PHD".equals(a.get("applicantType").asText())) {
                    phdTech = a.get("id").asText();
                } else if ("CAREER".equals(a.get("applicantType").asText())) {
                    careerTech = a.get("id").asText();
                }
            }
        }
        assertThat(phdTech).isNotNull();
        assertThat(careerTech).isNotNull();
        // 기업경력+박사 지원자의 기술면접 일정에는 기업체 에이전트가 저장돼 있다
        String careerPhd = apiGet(admin, BASE + "/applicants?applicantType=CAREER_PHD").expect(200).json.get("items").get(0)
                .get("applicantId").asText();
        boolean seen = false;
        for (ObjectNode r : base) {
            if (careerPhd.equals(r.get("applicant_id").asText()) && "TECH".equals(r.get("interview_type").asText())) {
                assertThat(r.get("agent_id").asText()).isEqualTo(careerTech);
                seen = true;
            }
        }
        assertThat(seen).as("견본의 기업경력+박사 지원자는 기술면접 일정이 있다").isTrue();

        int untypedBefore = apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("untypedCount").asInt();
        String type = jdbc.queryForObject("SELECT APLCNT_TYPE FROM ITV_EXP_APLCNT_MST WHERE APLCNT_NO = ?", String.class, NO_SCHEDULE);
        String far = Times.today().plusDays(300).toString();
        String old = Times.today().minusDays(40).toString();
        try {
            jdbc.update("UPDATE ITV_EXP_APLCNT_MST SET APLCNT_TYPE = NULL WHERE APLCNT_NO = ?", NO_SCHEDULE);
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("untypedCount").asInt()).isEqualTo(untypedBefore + 1);
            // 1. 유형이 없는 지원자의 일정과 지원자 줄이 없는 일정
            List<ObjectNode> first = new ArrayList<ObjectNode>(base);
            first.add(row("T3-UNTYPED", NO_SCHEDULE, "TECH", far, "10:00", "11:00", "T동 4호", "E1004"));
            first.add(row("T3-NOBODY", "EX-NONE-0002", "TECH", far, "13:00", "14:00", "T동 4호", "E1004"));
            refresh(first, new HashSet<String>());
            assertThat(status("T3-UNTYPED")).isEqualTo("MATCHED");
            assertThat(scheduleRepository.findByScheduleNumber("T3-UNTYPED").get().getAgentId()).isEqualTo(phdTech);
            JsonNode shown = apiGet(admin, BASE + "/schedule?q=" + NO_SCHEDULE).expect(200).json.get("items");
            assertThat(shown.size()).isEqualTo(1);
            assertThat(shown.get(0).get("kindMissing").asBoolean()).isFalse();
            assertThat(status("T3-NOBODY")).isEqualTo("NO_APPLICANT");
            JsonNode nobody = apiGet(admin, BASE + "/schedule?q=EX-NONE-0002").expect(200).json.get("items");
            assertThat(nobody.size()).isEqualTo(1);
            assertThat(nobody.get(0).get("kindMissing").asBoolean()).as("지원자 줄이 없으면 에이전트를 찾지 않는다").isTrue();

            // 2. 맞춰진 일정이 40일 전 것뿐이면 유형이 없어도 숨긴다
            List<ObjectNode> second = new ArrayList<ObjectNode>(base);
            second.add(row("T3-UNTYPEDOLD", NO_SCHEDULE, "TECH", old, "10:00", "11:00", "T동 4호", "E1004"));
            refresh(second, new HashSet<String>());
            assertThat(status("T3-UNTYPEDOLD")).isEqualTo("MATCHED");
            JsonNode sync = apiGet(admin, BASE + "/applicant-sync").expect(200).json;
            assertThat(sync.get("hiddenCount").asInt()).isEqualTo(1);
            assertThat(sync.get("untypedCount").asInt()).as("숨긴 지원자는 세지 않는다").isEqualTo(untypedBefore);
            apiGet(admin, BASE + "/applicants/" + NO_SCHEDULE).expect(404);
            assertThat(apiGet(admin, BASE + "/applicants?q=" + NO_SCHEDULE).expect(200).json.get("total").asInt()).isZero();
            assertThat(apiGet(admin, BASE + "/schedule?q=" + NO_SCHEDULE).expect(200).json.get("items").size()).isZero();
        } finally {
            jdbc.update("UPDATE ITV_EXP_APLCNT_MST SET APLCNT_TYPE = ? WHERE APLCNT_NO = ?", type, NO_SCHEDULE);
            removeAddedRows(base);
        }
        assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("hiddenCount").asInt()).isZero();
    }

    /**
     * 일정 화면의 면접 종류는 일정에 맞춰 저장한 것(agent_id)이다(2026-12-07): 면접 방 · 질문이 쓰는 것과 같아야 한다.
     * 맞춘 뒤에 지원자의 유형이나 면접 종류의 코드가 바뀌어도 저장한 것을 보인다.
     */
    @Test
    void scheduleShowsTheKindSavedOnTheSchedule() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        JsonNode job = null;
        JsonNode other = null;
        for (JsonNode item : apiGet(admin, BASE + "/schedule?q=" + NEXT).expect(200).json.get("items")) {
            if ("TECH".equals(item.get("interviewType").asText())) {
                job = item;
            } else {
                other = item;
            }
        }
        assertThat(job).isNotNull();
        assertThat(other).as("견본의 그 지원자는 면접 종류가 다른 일정이 둘 이상이다").isNotNull();
        final String jobKey = job.get("interviewId").asText();
        final String saved = scheduleRepository.findById(jobKey).get().getAgentId();
        String otherAgent = scheduleRepository.findById(other.get("interviewId").asText()).get().getAgentId();
        assertThat(otherAgent).isNotEqualTo(saved);
        try {
            setAgent(jobKey, otherAgent);
            JsonNode shown = null;
            for (JsonNode item : apiGet(admin, BASE + "/schedule?q=" + NEXT).expect(200).json.get("items")) {
                if (jobKey.equals(item.get("interviewId").asText())) {
                    shown = item;
                }
            }
            assertThat(shown.get("interviewType").asText()).as("받은 면접 종류 코드는 그대로").isEqualTo("TECH");
            assertThat(shown.get("interviewTypeName").asText()).as("저장한 면접 종류의 이름").isEqualTo(other.get("interviewTypeName").asText());
        } finally {
            setAgent(jobKey, saved);
        }
        for (JsonNode item : apiGet(admin, BASE + "/schedule?q=" + NEXT).expect(200).json.get("items")) {
            if (jobKey.equals(item.get("interviewId").asText())) {
                assertThat(item.get("interviewTypeName").asText()).isEqualTo(job.get("interviewTypeName").asText());
            }
        }
    }

    /**
     * 참석 여부(2026-12-17): 면접일에 면접 방을 연 면접위원만 Y 가 된다. 일정을 다시 받아도 남는 사람의 것은 그대로이고,
     * 면접 날짜가 바뀌면 비운다. N 은 DB 가 받지 않는다.
     */
    @Test
    void openingTheRoomOnTheDayMarksAttendance() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String today = Times.today().toString();
        String later = Times.today().plusDays(300).toString();
        try {
            refresh(with(base, row("T3-ATND", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004"),
                    row("T3-LATER", NO_SCHEDULE, "HR", later, "10:00", "11:00", "T동 1호", "E1003")), new HashSet<String>());
            final String key = scheduleRepository.findByScheduleNumber("T3-ATND").get().getInterviewId();
            String laterKey = scheduleRepository.findByScheduleNumber("T3-LATER").get().getInterviewId();
            String first = login("E1003");
            assertThat(attended(key, "E1003")).as("들어오기 전").isNull();
            api(HttpMethod.POST, first, "/api/v1/interviews/" + key + "/room", null).expect(200);
            api(HttpMethod.POST, first, "/api/v1/interviews/" + key + "/room", null).expect(200);
            assertThat(attended(key, "E1003")).isTrue();
            assertThat(attended(key, "E1004")).as("들어오지 않은 사람").isNull();
            api(HttpMethod.POST, first, "/api/v1/interviews/" + laterKey + "/room", null).expect(200);
            assertThat(attended(laterKey, "E1003")).as("면접일이 아님").isNull();

            // 같은 날 장소와 면접위원이 바뀐 일정을 다시 받는다
            refresh(with(base, row("T3-ATND", NO_SCHEDULE, "TECH", today, "15:00", "16:00", "T동 2호", "E1003", "E1002"),
                    row("T3-LATER", NO_SCHEDULE, "HR", later, "10:00", "11:00", "T동 1호", "E1003")), new HashSet<String>());
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(key)).extracting("userId")
                    .containsExactly("E1002", "E1003");
            assertThat(attended(key, "E1003")).isTrue();
            assertThat(attended(key, "E1002")).isNull();

            // 끝난 방에 다시 들어온 사람은 참석이 아니다
            endRoom(key);
            api(HttpMethod.POST, login("E1002"), "/api/v1/interviews/" + key + "/room", null).expect(200);
            assertThat(attended(key, "E1002")).as("끝난 방").isNull();

            // 면접 날짜가 바뀐다
            refresh(with(base, row("T3-ATND", NO_SCHEDULE, "TECH", later, "15:00", "16:00", "T동 2호", "E1003")), new HashSet<String>());
            assertThat(attended(key, "E1003")).as("날짜가 바뀜").isNull();

            final ExpInterviewScheduleInterviewer no = interviewerRepository.findById(new ExpInterviewScheduleInterviewerKey(key, "E1003")).get();
            no.setAttended(Boolean.FALSE);
            assertThatThrownBy(() -> interviewerRepository.saveAndFlush(no)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            removeRooms();
            removeAddedRows(base);
        }
    }

    /**
     * 접속 중(2026-12-18. API 명세 12.1): 면접 방이 "지금 있다"고 알리면 참석한 내 줄의 마지막 참석 일시만 바뀌고, 그 면접의 면접위원이 누가 참석했고
     * 누가 접속 중인지 돌려준다. 참석은 앞과 같이 방 열기가 남긴다. 일정을 다시 받아도 남는 사람의 값은 그대로이고, 면접 날짜가 바뀌면 참석과 함께 비운다.
     */
    @Test
    void presenceRecordsLastSeenAndTellsWhoIsOnline() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String today = Times.today().toString();
        String later = Times.today().plusDays(300).toString();
        try {
            refresh(with(base, row("T3-PRES", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004")), new HashSet<String>());
            final String key = scheduleRepository.findByScheduleNumber("T3-PRES").get().getInterviewId();
            String first = login("E1003");
            String second = login("E1004");
            String url = "/api/v1/me/experienced/interviews/" + key + "/presence";

            // 볼 수 있는 사람은 면접 방과 같다: 그 면접의 면접위원만(관리자도 안 된다)
            api(HttpMethod.POST, login("E1002"), url, null).expect(403);
            api(HttpMethod.POST, admin, url, null).expect(403);
            assertThat(api(HttpMethod.POST, first, "/api/v1/me/experienced/interviews/EIV0000000000000000/presence", null).expect(404).json.get("code")
                    .asText()).isEqualTo("INTERVIEW_NOT_FOUND");

            // 방을 열기 전(참석이 아니다): 읽기만 한다
            JsonNode before = api(HttpMethod.POST, first, url, null).expect(200).json;
            assertThat(before.get("onlineSeconds").asInt()).isEqualTo(60);
            assertThat(before.get("interviewers").size()).isEqualTo(2);
            assertThat(before.get("interviewers").get(0).get("employeeNo").asText()).isEqualTo("E1003");
            assertThat(before.get("interviewers").get(0).get("me").asBoolean()).isTrue();
            assertThat(before.get("interviewers").get(0).get("attended").asBoolean()).isFalse();
            assertThat(before.get("interviewers").get(0).get("online").asBoolean()).isFalse();
            assertThat(attended(key, "E1003")).as("알리는 것만으로는 참석이 아니다(방 열기가 남긴다)").isNull();
            assertThat(member(key, "E1003").getLastAttendedAt()).isNull();

            // 방을 열고 알린다: 참석이고 접속 중이다. 들어오지 않은 사람은 그대로다
            api(HttpMethod.POST, first, "/api/v1/interviews/" + key + "/room", null).expect(200);
            LocalDateTime updatedAt = member(key, "E1003").getUpdatedAt();
            JsonNode one = api(HttpMethod.POST, first, url, null).expect(200).json.get("interviewers");
            java.util.List<String> fields = new java.util.ArrayList<String>();
            one.get(0).fieldNames().forEachRemaining(fields::add);
            assertThat(fields).as("ID · 이름 말고 다른 사람 정보는 주지 않는다").containsExactly("employeeNo", "name", "attended", "online", "me");
            assertThat(one.get(0).get("attended").asBoolean()).isTrue();
            assertThat(one.get(0).get("online").asBoolean()).isTrue();
            assertThat(one.get(1).get("employeeNo").asText()).isEqualTo("E1004");
            assertThat(one.get(1).get("attended").asBoolean()).isFalse();
            assertThat(one.get(1).get("online").asBoolean()).isFalse();
            assertThat(member(key, "E1003").getLastAttendedAt()).isNotNull();
            assertThat(member(key, "E1003").getUpdatedAt()).as("마지막 참석 일시만 바꾼다(수정일은 그대로)").isEqualTo(updatedAt);
            assertThat(member(key, "E1004").getLastAttendedAt()).as("알리지 않은 사람의 줄은 그대로").isNull();

            // 관리자 면접 일정 응답에 참석이 나온다
            JsonNode item = null;
            for (JsonNode i : apiGet(admin, BASE + "/schedule?date=" + today + "&size=200").expect(200).json.get("items")) {
                if (key.equals(i.get("interviewId").asText())) {
                    item = i;
                }
            }
            assertThat(item).isNotNull();
            for (JsonNode m : item.get("interviewers")) {
                assertThat(m.get("attended").asBoolean()).isEqualTo("E1003".equals(m.get("employeeNo").asText()));
            }

            // 알린 지 정해 둔 시간(60초)이 지나면 접속 중이 아니다(참석은 남는다)
            ExpInterviewScheduleInterviewer away = member(key, "E1003");
            away.setLastAttendedAt(Times.now().minusSeconds(61));
            interviewerRepository.saveAndFlush(away);
            api(HttpMethod.POST, second, "/api/v1/interviews/" + key + "/room", null).expect(200);
            JsonNode seenBySecond = api(HttpMethod.POST, second, url, null).expect(200).json.get("interviewers");
            assertThat(seenBySecond.get(0).get("attended").asBoolean()).isTrue();
            assertThat(seenBySecond.get(0).get("online").asBoolean()).as("60초 넘게 알리지 않았다").isFalse();
            assertThat(seenBySecond.get(1).get("online").asBoolean()).isTrue();
            assertThat(seenBySecond.get(1).get("me").asBoolean()).isTrue();
            assertThat(api(HttpMethod.POST, first, url, null).expect(200).json.get("interviewers").get(0).get("online").asBoolean()).isTrue();

            // 같은 날 장소가 바뀐 일정을 다시 받아도 남는 사람의 값은 그대로다
            refresh(with(base, row("T3-PRES", NO_SCHEDULE, "TECH", today, "15:00", "16:00", "T동 2호", "E1003", "E1004")), new HashSet<String>());
            assertThat(attended(key, "E1003")).isTrue();
            assertThat(member(key, "E1003").getLastAttendedAt()).isNotNull();

            // 면접 날짜가 바뀌면 참석과 함께 비우고, 면접일이 아니면 알려도 기록하지 않는다
            refresh(with(base, row("T3-PRES", NO_SCHEDULE, "TECH", later, "15:00", "16:00", "T동 2호", "E1003", "E1004")), new HashSet<String>());
            assertThat(attended(key, "E1003")).as("날짜가 바뀜").isNull();
            assertThat(member(key, "E1003").getLastAttendedAt()).as("날짜가 바뀜").isNull();
            assertThat(member(key, "E1004").getLastAttendedAt()).as("날짜가 바뀜").isNull();
            JsonNode otherDay = api(HttpMethod.POST, first, url, null).expect(200).json.get("interviewers");
            assertThat(otherDay.get(0).get("attended").asBoolean()).isFalse();
            assertThat(otherDay.get(0).get("online").asBoolean()).isFalse();
            assertThat(member(key, "E1003").getLastAttendedAt()).as("면접일이 아님").isNull();
        } finally {
            removeRooms();
            removeAddedRows(base);
        }
    }

    /**
     * 불러오기와 방 열기가 겹칠 때(PR 검토에서 나온 것. 2026-12-17). 불러오기의 트랜잭션을 열어 둔 채 방을 연다.
     * 바뀌지 않은 일정의 방은 기다리지 않고 열리고 참석도 지워지지 않는다. 날짜를 바꾸는 일정이면 끝날 때까지 기다렸다가 바뀐 날짜를 보고 기록하지 않는다.
     */
    @Test
    void importOverlappingARoomOpeningKeepsAttendanceRight() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        final String today = Times.today().toString();
        final String later = Times.today().plusDays(300).toString();
        final ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            refresh(with(base, row("T3-KEEP", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004"),
                    row("T3-MOVE", NO_SCHEDULE, "HR", today, "13:00", "14:00", "T동 1호", "E1003")), new HashSet<String>());
            final String keep = scheduleRepository.findByScheduleNumber("T3-KEEP").get().getInterviewId();
            final String move = scheduleRepository.findByScheduleNumber("T3-MOVE").get().getInterviewId();
            final String first = login("E1003");
            LocalDateTime registered = member(keep, "E1004").getCreatedAt();

            // 그대로인 일정: 불러오기가 끝나기 전에 방이 열린다
            new TransactionTemplate(transactionManager).execute(status -> {
                schedules.refresh(with(base, row("T3-KEEP", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004"),
                        row("T3-MOVE", NO_SCHEDULE, "HR", today, "13:00", "14:00", "T동 1호", "E1003")), new HashSet<String>(), WHO, Times.now());
                interviewerRepository.flush();
                try {
                    pool.submit(() -> api(HttpMethod.POST, first, "/api/v1/interviews/" + keep + "/room", null).expect(200)).get(10, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                return null;
            });
            assertThat(attended(keep, "E1003")).as("불러오는 중에 들어온 사람").isTrue();
            assertThat(member(keep, "E1004").getCreatedAt()).as("그대로인 면접위원의 줄은 다시 넣지 않는다").isEqualTo(registered);

            // 뷰의 사번(employee_no)만 바뀐 사람: 우리는 녹스아이디로 가리키므로(2026-12-18) 같은 사람이고, 같은 사이에 들어와도 참석을 덮지 않는다
            final ObjectNode knox = row("T3-KEEP", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004");
            ((ObjectNode) knox.get("interviewers").get(1)).put("employee_no", "S-NEW");
            final String second = login("E1004");
            new TransactionTemplate(transactionManager).execute(status -> {
                interviewerRepository.findAll(); // 들어오기 전의 줄을 읽어 둔 불러오기
                try {
                    pool.submit(() -> api(HttpMethod.POST, second, "/api/v1/interviews/" + keep + "/room", null).expect(200)).get(10, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                schedules.refresh(with(base, knox, row("T3-MOVE", NO_SCHEDULE, "HR", today, "13:00", "14:00", "T동 1호", "E1003")),
                        new HashSet<String>(), WHO, Times.now());
                return null;
            });
            assertThat(member(keep, "E1004").getUserId()).isEqualTo("E1004");
            assertThat(attended(keep, "E1004")).as("사번 칸만 바뀌는 사이에 들어온 사람").isTrue();

            // 날짜를 내년으로 옮기는 중에 들어온 사람: 기다렸다가 바뀐 날짜를 본다
            final List<Future<Result>> waiting = new ArrayList<Future<Result>>();
            new TransactionTemplate(transactionManager).execute(status -> {
                schedules.refresh(with(base, knox, row("T3-MOVE", NO_SCHEDULE, "HR", later, "13:00", "14:00", "T동 1호", "E1003")),
                        new HashSet<String>(), WHO, Times.now());
                interviewerRepository.flush();
                waiting.add(pool.submit(() -> api(HttpMethod.POST, first, "/api/v1/interviews/" + move + "/room", null)));
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                assertThat(waiting.get(0).isDone()).as("일정 줄이 잠겨 기다린다").isFalse();
                return null;
            });
            waiting.get(0).get(10, TimeUnit.SECONDS).expect(200);
            assertThat(attended(move, "E1003")).as("바뀐 날짜에는 참석을 남기지 않는다").isNull();
        } finally {
            pool.shutdownNow();
            removeRooms();
            removeAddedRows(base);
        }
    }

    /** 다시 불러올 때 면접위원이 빠지고 들어오면 명단과 권한이 함께 바뀐다(달라진 줄만 고치게 바꾼 뒤에도. 2026-12-17). */
    @Test
    void changedInterviewersAreReplacedOneByOne() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String today = Times.today().toString();
        try {
            refresh(with(base, row("T3-WHO", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1003", "E1004")), new HashSet<String>());
            String key = scheduleRepository.findByScheduleNumber("T3-WHO").get().getInterviewId();
            String third = login("E1003");
            api(HttpMethod.POST, third, "/api/v1/interviews/" + key + "/room", null).expect(200);

            // 사번이 겹친 줄은 한 번만, 빠진 사람은 지우고 새 사람은 넣는다
            refresh(with(base, row("T3-WHO", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1002", "E1002", "E1004")), new HashSet<String>());
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(key)).extracting("userId")
                    .containsExactly("E1002", "E1004");
            api(HttpMethod.POST, third, "/api/v1/interviews/" + key + "/room", null).expect(403);
            api(HttpMethod.POST, login("E1002"), "/api/v1/interviews/" + key + "/room", null).expect(200);
            assertThat(attended(key, "E1002")).isTrue();

            // 빠졌던 사람이 다시 들어오면 새 줄이라 참석이 비어 있다
            refresh(with(base, row("T3-WHO", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1002", "E1003")), new HashSet<String>());
            assertThat(attended(key, "E1002")).isTrue();
            assertThat(attended(key, "E1003")).isNull();

            // 날짜가 바뀌어 비우면 수정 칸은 불러온 사람
            refresh(with(base, row("T3-WHO", NO_SCHEDULE, "TECH", Times.today().plusDays(300).toString(), "10:00", "11:00", "T동 1호", "E1002")),
                    new HashSet<String>());
            assertThat(attended(key, "E1002")).isNull();
            assertThat(member(key, "E1002").getUpdatedBy()).isEqualTo(WHO);

            // 오지 않은 일정: 면접위원 줄이 모두 없어진다. 다시 오면 명단이 돌아온다
            refresh(base, new HashSet<String>());
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(key)).isEmpty();
            refresh(with(base, row("T3-WHO", NO_SCHEDULE, "TECH", today, "10:00", "11:00", "T동 1호", "E1004")), new HashSet<String>());
            assertThat(interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(key)).extracting("userId")
                    .containsExactly("E1004");
        } finally {
            removeRooms();
            removeAddedRows(base);
        }
    }

    /** 면접위원은 녹스아이디로 가리킨다(2026-12-18): 녹스아이디가 빈 면접위원 · 칸(75자)보다 긴 녹스아이디는 빼거나 자르지 않고 멈춘다. */
    @Test
    void interviewersWithoutAKnoxIdOrWithATooLongOneStopTheImport() throws Exception {
        String admin = login(WHO);
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final List<ObjectNode> base = schedules.rows();
        String day = Times.today().plusDays(200).toString();
        final ObjectNode blank = row("T3-NOKNOX", NO_SCHEDULE, "TECH", day, "10:00", "11:00", "T동 1호", "E1003", "E1004");
        ((ObjectNode) blank.get("interviewers").get(1)).put("knox_id", "");
        assertThatThrownBy(() -> refresh(with(base, blank), new HashSet<String>())).isInstanceOf(ApiException.class)
                .hasMessageContaining("Knox ID 가 빈 면접위원").extracting(e -> ((ApiException) e).getCode()).isEqualTo("EXP_VALUE_MISSING");
        StringBuilder longId = new StringBuilder();
        while (longId.length() < 76) {
            longId.append('k');
        }
        final ObjectNode tooLong = row("T3-LONGKNOX", NO_SCHEDULE, "TECH", day, "10:00", "11:00", "T동 1호", "E1003");
        ((ObjectNode) tooLong.get("interviewers").get(0)).put("knox_id", longId.toString());
        assertThatThrownBy(() -> refresh(with(base, tooLong), new HashSet<String>())).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("EXP_VALUE_TOO_LONG");
        // 사내 USERS(재직 · 휴직)에 없는 Knox ID 도 넣지 않고 멈춘다(2026-12-19 사용자 규칙). 없는 사람 · 퇴직자 모두, 어느 지원자의 면접인지 알린다
        final ObjectNode nobody = row("T3-NOBODY", NO_SCHEDULE, "TECH", day, "10:00", "11:00", "T동 1호", "E1003", "T3-WHO-IS", "T9104");
        assertThatThrownBy(() -> refresh(with(base, nobody), new HashSet<String>())).isInstanceOf(ApiException.class)
                .hasMessageContaining("2건").hasMessageContaining("지원자 " + NO_SCHEDULE + "(TECH) T3-WHO-IS").hasMessageContaining("T9104")
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("EXP_INTERVIEWER_NOT_FOUND");
        // 멈춘 불러오기는 아무것도 바꾸지 않는다
        for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
            assertThat(e.getScheduleNumber()).isNotIn("T3-NOKNOX", "T3-LONGKNOX", "T3-NOBODY");
        }
    }

    private ExpInterviewScheduleInterviewer member(String interviewKey, String employeeNo) {
        return interviewerRepository.findById(new ExpInterviewScheduleInterviewerKey(interviewKey, employeeNo)).get();
    }

    private static List<ObjectNode> with(List<ObjectNode> base, ObjectNode... more) {
        List<ObjectNode> out = new ArrayList<ObjectNode>(base);
        out.addAll(Arrays.asList(more));
        return out;
    }

    /** DB 에 적힌 참석 여부. 비어 있으면 null. */
    private Boolean attended(String interviewKey, String employeeNo) {
        return interviewerRepository.findById(new ExpInterviewScheduleInterviewerKey(interviewKey, employeeNo)).get().getAttended();
    }

    private void endRoom(String interviewKey) {
        ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(interviewKey).get();
        room.setSessionStatus(ExpInterviewSession.ENDED);
        room.setStartedAt(Times.now());
        room.setStartedBy("E1003");
        room.setEndedAt(Times.now());
        room.setEndedBy("E1003");
        sessionRepository.save(room);
    }

    /** 이 테스트가 더한 일정(T3-…)의 방을 지운다. */
    private void removeRooms() {
        for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
            if (e.getScheduleNumber().startsWith("T3-")) {
                sessionRepository.findFirstByInterviewIdAndDeletedFalse(e.getInterviewId()).ifPresent(room -> sessionRepository.delete(room));
            }
        }
    }

    private void setAgent(final String interviewKey, final String agentId) {
        new TransactionTemplate(transactionManager).execute(new TransactionCallback<Object>() {
            @Override
            public Object doInTransaction(org.springframework.transaction.TransactionStatus status) {
                ExpInterviewSchedule e = scheduleRepository.findById(interviewKey).get();
                e.setAgentId(agentId);
                return scheduleRepository.save(e);
            }
        });
    }

    /** 이 테스트가 더한 줄(T3-…)을 지우고 견본의 일정으로 되돌린다. */
    private void removeAddedRows(List<ObjectNode> base) {
        new TransactionTemplate(transactionManager).execute(new TransactionCallback<Object>() {
            @Override
            public Object doInTransaction(org.springframework.transaction.TransactionStatus status) {
                java.util.Set<String> keys = new HashSet<String>();
                for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
                    if (e.getScheduleNumber().startsWith("T3-")) {
                        keys.add(e.getInterviewId());
                    }
                }
                for (ExpInterviewScheduleInterviewer m : interviewerRepository.findAll()) {
                    if (keys.contains(m.getInterviewId())) {
                        interviewerRepository.delete(m);
                    }
                }
                interviewerRepository.flush();
                for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
                    if (keys.contains(e.getInterviewId())) {
                        scheduleRepository.delete(e);
                    }
                }
                return null;
            }
        });
        refresh(base, new HashSet<String>());
    }

    /** 채용 쪽이 오류 없이 0건을 주면(쓸 수 있는 줄이 하나도 없어도) 있던 일정을 지우지 않고 멈춘다(2026-12-23). */
    @Test
    void emptyAnswerDoesNotRemoveSchedules() throws Exception {
        api(HttpMethod.POST, login(WHO), BASE + "/applicant-sync", null).expect(200);
        int before = schedules.rows().size();
        ObjectNode bad = row("T3-BAD", NEXT, "TECH", "", "10:00", "11:00", "");
        for (List<ObjectNode> none : Arrays.asList(new ArrayList<ObjectNode>(), new ArrayList<ObjectNode>(Arrays.asList(bad)))) {
            assertThatThrownBy(() -> refresh(none, new HashSet<String>())).isInstanceOf(ApiException.class).hasMessageContaining("0건");
            assertThat(schedules.rows()).hasSize(before);
        }
    }

    private ExpInterviewSchedules.Result refresh(final List<ObjectNode> rows, final Set<String> started) {
        return refresh(rows, started, Times.now());
    }

    /** now: 받는 때(면접 시각이 지났는지를 이 시각으로 본다) */
    private ExpInterviewSchedules.Result refresh(final List<ObjectNode> rows, final Set<String> started, final LocalDateTime now) {
        return new TransactionTemplate(transactionManager).execute(new TransactionCallback<ExpInterviewSchedules.Result>() {
            @Override
            public ExpInterviewSchedules.Result doInTransaction(org.springframework.transaction.TransactionStatus status) {
                return schedules.refresh(rows, started, WHO, now);
            }
        });
    }

    private String status(String id) {
        return scheduleRepository.findByScheduleNumber(id).get().getMatchStatus();
    }

    private ObjectNode find(String id) {
        for (ObjectNode r : schedules.rows()) {
            if (id.equals(r.get("interview_id").asText())) {
                return r;
            }
        }
        return null;
    }

    private static JsonNode member(ObjectNode row, String employeeNo) {
        for (JsonNode v : row.get("interviewers")) {
            if (employeeNo.equals(v.get("knox_id").asText())) {
                return v;
            }
        }
        return null;
    }

    private static ArrayNode members(String... employeeNos) {
        ArrayNode array = Json.array();
        for (String no : employeeNos) {
            ObjectNode o = array.addObject();
            // 사람 ID 는 녹스아이디다(2026-12-18). 뷰의 사번 칸은 읽지 않으므로 다른 값을 둔다
            o.put("employee_no", "S" + no);
            o.put("knox_id", no);
        }
        return array;
    }

    private static ObjectNode row(String id, String applicantId, String type, String date, String start, String end, String room,
            String... employeeNos) {
        ObjectNode r = Json.object();
        r.put("interview_id", id);
        r.put("applicant_id", applicantId);
        r.put("interview_type", type);
        r.put("interview_date", date);
        r.put("start_time", start);
        r.put("end_time", end);
        r.put("room_name", room);
        r.set("interviewers", members(employeeNos));
        return r;
    }
}
