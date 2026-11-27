package com.interview.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 면접은 면접일(면접의 일정 날짜)에만 시작할 수 있다: 아니면 409 INTERVIEW_NOT_TODAY.
 * 날짜만 보고 시각은 보지 않는다. 설정 app.room.start-only-on-interview-day 로 끌 수 있다.
 */
class RoomStartDayTest extends FixtureTestSupport {

    @Autowired
    private RoomProperties roomProps;

    private boolean before;
    private String admin;

    /** 이 테스트가 보는 것은 기본 설정(켬)의 동작이다. 끝나면 테스트 전의 값으로 되돌린다. */
    @BeforeEach
    void useDefault() throws Exception {
        before = roomProps.isStartOnlyOnInterviewDay();
        roomProps.setStartOnlyOnInterviewDay(true);
        admin = login("E1001");
    }

    @AfterEach
    void restore() {
        roomProps.setStartOnlyOnInterviewDay(before);
    }

    @Test
    void startIsAllowedOnlyOnTheInterviewDay() throws Exception {
        long interviewId = newInterviewOf("START-DAY-1");
        long roomId = newRoom(interviewId);
        String start = "/api/v1/rooms/" + roomId + "/start";

        // 일정이 없는 면접: 면접일이 오늘이 아닌 것으로 본다.
        assertNotToday(api(HttpMethod.POST, admin, start, null));

        // 내일, 어제: 막는다. 방과 면접의 상태는 그대로다.
        schedule(interviewId, Times.today().plusDays(1), "09:00");
        assertNotToday(api(HttpMethod.POST, admin, start, null));
        schedule(interviewId, Times.today().minusDays(1), "09:00");
        assertNotToday(api(HttpMethod.POST, admin, start, null));
        assertThat(apiGet(admin, "/api/v1/rooms/" + roomId).expect(200).json.get("status").asText()).isEqualTo("CREATED");
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("status").asText()).isEqualTo("SCHEDULED");

        // 오늘: 시각은 보지 않는다(하루의 맨 끝 시각이어도 된다).
        schedule(interviewId, Times.today(), "23:59");
        assertThat(api(HttpMethod.POST, admin, start, null).expect(200).json.get("status").asText()).isEqualTo("LIVE");
    }

    @Test
    void endedRoomIsCheckedBeforeTheDay() throws Exception {
        long interviewId = newInterviewOf("START-DAY-2");
        long roomId = newRoom(interviewId);
        schedule(interviewId, Times.today(), "10:00");
        api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
        api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/end", null).expect(200);

        // 끝난 방은 면접일이 아니어도 "끝난 방" 오류가 먼저다.
        schedule(interviewId, Times.today().plusDays(1), "10:00");
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_ALREADY_ENDED");
    }

    @Test
    void settingTurnsTheCheckOff() throws Exception {
        long interviewId = newInterviewOf("START-DAY-3");
        long roomId = newRoom(interviewId);
        schedule(interviewId, Times.today().plusDays(3), "10:00");
        assertNotToday(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null));

        roomProps.setStartOnlyOnInterviewDay(false);
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(200).json.get("status").asText())
                .isEqualTo("LIVE");
    }

    private static void assertNotToday(Result result) {
        result.expect(409);
        assertThat(result.json.get("code").asText()).isEqualTo("INTERVIEW_NOT_TODAY");
        assertThat(result.json.get("message").asText()).isEqualTo("면접일에만 면접을 시작할 수 있습니다.");
    }

    private long newInterviewOf(String applicantNo) throws Exception {
        String jobTitle = "면접일검증직무 " + applicantNo;
        long recruitmentId = newRecruitment(admin, Track.NEW_GRAD, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.NEW_GRAD, applicantNo, jobTitle, ApplicantType.OPEN);
        return newInterview(admin, candidate.getId(), "JOB", "E1002");
    }

    private long newRoom(long interviewId) throws Exception {
        return api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asLong();
    }

    private void schedule(long interviewId, LocalDate date, String time) throws Exception {
        api(HttpMethod.PATCH, admin, "/api/v1/interviews/" + interviewId, "{\"scheduledAt\":\"" + date + "T" + time + ":00+09:00\"}")
                .expect(200);
    }
}
