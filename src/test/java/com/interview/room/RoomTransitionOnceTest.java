package com.interview.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.job.AiJob;
import com.interview.job.AiJobRepository;
import com.interview.job.JobType;
import com.interview.question.Question;
import com.interview.question.QuestionRepository;
import com.interview.question.QuestionSource;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 방의 시작 · 종료와 꼬리 질문 채택은 한 번만 된다(2026-11-29 검토).
 * 상태를 조건부 update 로 바꾸므로, 이미 바뀐 뒤에 한 번 더 바꾸려 하면 바뀐 줄이 0 이고 뒤 작업(AI 평가, 질문 만들기)이 다시 접수되지 않는다.
 * 동시에 누르는 것은 스레드로 재현하지 않고 "이미 그 상태가 된 뒤에 한 번 더"로 확인한다.
 */
class RoomTransitionOnceTest extends FixtureTestSupport {

    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private FollowUpRepository followUpRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private AiJobRepository jobRepository;
    @Autowired
    private TransactionTemplate tx;

    private Long followUpId;

    @AfterEach
    void cleanUp() {
        if (followUpId != null) {
            followUpRepository.deleteById(followUpId);
        }
    }

    /** 새 채용 · 지원자 · 면접(오늘 일정)을 만들고 방을 연다. 방 id 를 돌려준다. */
    private long room(String admin, String applicantNo, String jobTitle) throws Exception {
        long recruitmentId = newRecruitment(admin, Track.EXPERIENCED, jobTitle);
        Candidate candidate = newCandidate(recruitmentId, Track.EXPERIENCED, applicantNo, jobTitle, ApplicantType.OPEN);
        long interviewId = newInterview(admin, candidate.getId(), "JOB", "E1002");
        scheduleToday(admin, interviewId);
        return api(HttpMethod.POST, admin, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asLong();
    }

    private int evaluationJobs(long interviewId) {
        int n = 0;
        for (AiJob job : jobRepository.findByInterviewIdOrderByIdDesc(interviewId)) {
            if (job.getType() == JobType.AI_EVALUATION) {
                n++;
            }
        }
        return n;
    }

    @Test
    void startAndEndHappenOnlyOnce() throws Exception {
        String admin = login("E1001");
        final long roomId = room(admin, "ONCE-ROOM-1", "한번만검증직무");
        long interviewId = roomRepository.findById(roomId).get().getInterviewId();
        Long adminId = userRepository.findByEmployeeNo("E1001").get().getId();

        // 시작: 한 번은 되고, 한 번 더 누르면 409. 시작 시각은 처음 것이 남는다.
        JsonNode live = api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(200).json;
        assertThat(live.get("status").asText()).isEqualTo("LIVE");
        assertThat(live.get("startedAt").isNull()).isFalse();
        assertThat(apiGet(admin, "/api/v1/interviews/" + interviewId).expect(200).json.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_ALREADY_LIVE");
        // 서비스의 앞 검사를 지나친 두 번째 요청(동시에 누른 경우)이 만나는 것: 조건이 맞지 않아 바뀐 줄이 0 이다.
        Integer startedAgain = tx.execute(
                s -> roomRepository.startIfStatus(roomId, RoomStatus.CREATED, RoomStatus.LIVE, Times.now().plusHours(1)));
        assertThat(startedAgain).isEqualTo(0);
        assertThat(apiGet(admin, "/api/v1/rooms/" + roomId).expect(200).json.get("startedAt").asText())
                .isEqualTo(live.get("startedAt").asText());

        // 종료: 한 번은 되고 AI 평가 작업이 하나 접수된다(경력은 실시간 기능을 쓴다).
        JsonNode ended = api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/end", null).expect(200).json;
        assertThat(ended.get("status").asText()).isEqualTo("ENDED");
        assertThat(ended.get("endedAt").isNull()).isFalse();
        assertThat(ended.get("endedBy").isNull()).isFalse();
        assertThat(evaluationJobs(interviewId)).isEqualTo(1);

        // 한 번 더 누르면 409 이고 작업은 늘지 않는다.
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/end", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_ALREADY_ENDED");
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/start", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_ALREADY_ENDED");
        Integer endedAgain = tx.execute(
                s -> roomRepository.endIfStatus(roomId, RoomStatus.LIVE, RoomStatus.ENDED, Times.now(), Long.valueOf(-1L)));
        assertThat(endedAgain).isEqualTo(0);
        Room room = roomRepository.findById(roomId).get();
        assertThat(room.getStatus()).isEqualTo(RoomStatus.ENDED);
        assertThat(room.getEndedByUserId()).isEqualTo(adminId);
        assertThat(evaluationJobs(interviewId)).isEqualTo(1);
    }

    @Test
    void endBeforeStartIsStillRefused() throws Exception {
        String admin = login("E1001");
        long roomId = room(admin, "ONCE-ROOM-2", "시작전종료검증직무");
        assertThat(api(HttpMethod.POST, admin, "/api/v1/rooms/" + roomId + "/end", null).expect(409).json.get("code").asText())
                .isEqualTo("ROOM_NOT_LIVE");
        assertThat(roomRepository.findById(roomId).get().getStatus()).isEqualTo(RoomStatus.CREATED);
    }

    @Test
    void followUpBecomesOneQuestionEvenWhenUsedTwice() throws Exception {
        String admin = login("E1001");
        long roomId = room(admin, "ONCE-ROOM-3", "꼬리질문한번검증직무");
        long interviewId = roomRepository.findById(roomId).get().getInterviewId();

        FollowUp f = new FollowUp();
        f.setRoomId(roomId);
        f.setText("그때 본인이 맡은 부분은 무엇이었습니까?");
        f.setOrigin(FollowUpOrigin.ANSWER);
        f.setCreatedAt(Times.now());
        followUpId = followUpRepository.save(f).getId();
        final Long id = followUpId;

        long first = api(HttpMethod.POST, admin, "/api/v1/follow-ups/" + id + "/use", null).expect(200).json.get("id").asLong();
        long second = api(HttpMethod.POST, admin, "/api/v1/follow-ups/" + id + "/use", null).expect(200).json.get("id").asLong();
        assertThat(second).isEqualTo(first);

        // 이미 채택된 후보는 다시 잡히지 않는다(동시에 누른 두 번째 요청이 만나는 것).
        Integer claimedAgain = tx.execute(s -> roomRepository.claimFollowUp(id));
        assertThat(claimedAgain).isEqualTo(0);
        FollowUp saved = followUpRepository.findById(id).get();
        assertThat(saved.isUsed()).isTrue();
        assertThat(saved.getQuestionId()).isEqualTo(Long.valueOf(first));

        List<Question> adopted = new ArrayList<Question>();
        for (Question q : questionRepository.findByInterviewIdOrderByOrderNoAscIdAsc(interviewId)) {
            if (q.getSource() == QuestionSource.FOLLOW_UP) {
                adopted.add(q);
            }
        }
        assertThat(adopted).hasSize(1);
    }
}
