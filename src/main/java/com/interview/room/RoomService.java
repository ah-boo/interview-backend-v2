package com.interview.room;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.evaluation.EvaluationService;
import com.interview.interview.Interview;
import com.interview.interview.InterviewAccess;
import com.interview.interview.InterviewStatus;
import com.interview.interview.LiveProperties;
import com.interview.job.AiJobService;
import com.interview.job.JobType;
import com.interview.question.Question;
import com.interview.question.QuestionService;
import com.interview.question.QuestionSource;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/** 면접 방의 상태 전이와 입장권. API 명세 2.7. */
@Service
@RequiredArgsConstructor
public class RoomService {

    private final RoomRepository roomRepository;
    private final FollowUpRepository followUpRepository;
    private final RoomEventRepository roomEventRepository;
    private final UtteranceRepository utteranceRepository;
    private final TranscriptService transcriptService;
    private final InterviewAccess interviewAccess;
    private final RoomTicketService ticketService;
    private final QuestionService questionService;
    private final AiJobService jobService;
    private final EvaluationService evaluationService;
    private final LiveProperties liveProps;
    private final RoomProperties roomProps;
    private final UserService userService;
    private final org.springframework.context.ApplicationEventPublisher events;

    /** 방 만들기. 이미 있으면 그 방을 돌려준다. */
    @Transactional
    public RoomDtos.RoomDto createOrGet(Long interviewId, CurrentUser user) {
        Interview interview = interviewAccess.requireWritable(interviewId, user);
        Room room = roomRepository.findByInterviewId(interviewId).orElse(null);
        if (room == null) {
            if (interview.getStatus() == InterviewStatus.CANCELED) {
                throw ApiException.conflict("INTERVIEW_CANCELED", "취소된 면접입니다.");
            }
            room = new Room();
            room.setInterviewId(interviewId);
            room.setStatus(RoomStatus.CREATED);
            room.setCreatedAt(Times.now());
            roomRepository.save(room);
            events.publishEvent(new RoomChangedEvent(interviewId));
        }
        return toDto(room);
    }

    /** 방 조회. 그 방의 면접에 배정된 면접관 또는 ADMIN. */
    @Transactional(readOnly = true)
    public RoomDtos.RoomDto get(Long roomId, CurrentUser user) {
        return toDto(requireReadableRoom(roomId, user));
    }

    /**
     * CREATED → LIVE, 면접 IN_PROGRESS.
     * 면접일(면접의 일정 날짜, 한국 시간)에만 시작할 수 있다(app.room.start-only-on-interview-day). 날짜만 보고 시각은 보지 않는다.
     * 일정이 없는 면접은 면접일이 오늘이 아닌 것으로 본다.
     */
    @Transactional
    public RoomDtos.RoomDto start(Long roomId, CurrentUser user) {
        Room room = requireRoom(roomId);
        Interview interview = interviewAccess.requireWritable(room.getInterviewId(), user);
        if (room.getStatus() == RoomStatus.LIVE) {
            throw ApiException.conflict("ROOM_ALREADY_LIVE", "이미 진행 중인 방입니다.");
        }
        if (room.getStatus() == RoomStatus.ENDED) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        if (roomProps.isStartOnlyOnInterviewDay() && (interview.getScheduledAt() == null
                || !interview.getScheduledAt().toLocalDate().equals(Times.today()))) {
            throw ApiException.conflict("INTERVIEW_NOT_TODAY", "면접일에만 면접을 시작할 수 있습니다.");
        }
        // 상태가 CREATED 일 때만 바꾼다: 동시에 "면접 시작"을 눌러도 한 번만 시작된다(2026-11-29 검토).
        if (roomRepository.startIfStatus(roomId, RoomStatus.CREATED, RoomStatus.LIVE, Times.now()) == 0) {
            throw requireRoom(roomId).getStatus() == RoomStatus.ENDED
                    ? ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.")
                    : ApiException.conflict("ROOM_ALREADY_LIVE", "이미 진행 중인 방입니다.");
        }
        // 위의 update 가 영속성 컨텍스트를 비우므로 방과 면접을 다시 읽는다.
        room = requireRoom(roomId);
        interviewAccess.requireExisting(room.getInterviewId()).setStatus(InterviewStatus.IN_PROGRESS);
        events.publishEvent(new RoomChangedEvent(room.getInterviewId()));
        return toDto(room);
    }

    /**
     * LIVE → ENDED, 면접 EVALUATING. AI 평가 작업을 접수한다.
     * 그 작업이 Agent finalize → AI 평가 → 보고서(LIVE) 순으로 이어진다(evaluation.AiEvaluationJobHandler).
     * 실시간 기능을 쓰지 않는 면접(app.live.*, liveEnabled = false)은 상태만 바꾸고 작업을 접수하지 않는다.
     */
    @Transactional
    public RoomDtos.RoomDto end(Long roomId, CurrentUser user) {
        Room room = requireRoom(roomId);
        Interview interview = interviewAccess.requireWritable(room.getInterviewId(), user);
        if (room.getStatus() == RoomStatus.ENDED) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        if (room.getStatus() != RoomStatus.LIVE) {
            throw ApiException.conflict("ROOM_NOT_LIVE", "시작하지 않은 방입니다.");
        }
        // 상태가 LIVE 일 때만 바꾼다: 두 면접위원이 동시에 "면접 종료"를 눌러도 한 요청만 통과해
        // AI 평가 · 리포트 작업이 한 번만 접수된다(2026-11-29 검토).
        if (roomRepository.endIfStatus(roomId, RoomStatus.LIVE, RoomStatus.ENDED, Times.now(), user.getId()) == 0) {
            throw requireRoom(roomId).getStatus() == RoomStatus.ENDED
                    ? ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.")
                    : ApiException.conflict("ROOM_NOT_LIVE", "시작하지 않은 방입니다.");
        }
        // 위의 update 가 영속성 컨텍스트를 비우므로 방과 면접을 다시 읽는다.
        room = requireRoom(roomId);
        interview = interviewAccess.requireExisting(room.getInterviewId());
        interview.setStatus(InterviewStatus.EVALUATING);
        events.publishEvent(new RoomChangedEvent(interview.getId()));
        // 면접 중에 이미 모두 평가를 제출했다면 바로 DONE 이 된다.
        evaluationService.completeIfAllSubmitted(interview.getId());

        // 실시간 기능을 쓰지 않는 면접은 상태만 바꾼다: Agent 마무리도, AI 평가·보고서 작업도 없다.
        if (!liveProps.enabledFor(interview.getTrack())) {
            return toDto(room);
        }
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("finalizeRoomId", room.getId());
        payload.put("reportBasis", "LIVE");
        jobService.submit(JobType.AI_EVALUATION, interview.getId(), payload);
        return toDto(room);
    }

    /** 입장권. audio=true 는 마이크를 보내는 단말(방마다 하나, 중복 검사는 Agent 가 한다). 실시간 기능을 쓰지 않는 면접이면 409 LIVE_DISABLED. */
    @Transactional(readOnly = true)
    public RoomDtos.Ticket ticket(Long roomId, boolean audio, CurrentUser user) {
        Room room = requireRoom(roomId);
        Interview interview = interviewAccess.requireWritable(room.getInterviewId(), user);
        if (!liveProps.enabledFor(interview.getTrack())) {
            throw ApiException.conflict("LIVE_DISABLED", "실시간 기능(녹음·전사)을 쓰지 않는 면접입니다.");
        }
        if (room.getStatus() == RoomStatus.ENDED) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        return ticketService.issue(roomId, user, audio);
    }

    @Transactional(readOnly = true)
    public List<RoomDtos.UtteranceDto> utterances(Long roomId, Integer afterSeq, CurrentUser user) {
        requireReadableRoom(roomId, user);
        List<RoomDtos.UtteranceDto> items = new ArrayList<RoomDtos.UtteranceDto>();
        for (Utterance u : transcriptService.list(roomId, afterSeq)) {
            items.add(new RoomDtos.UtteranceDto(u));
        }
        return items;
    }

    @Transactional(readOnly = true)
    public List<RoomDtos.FollowUpDto> followUps(Long roomId, CurrentUser user) {
        requireReadableRoom(roomId, user);
        List<RoomDtos.FollowUpDto> items = new ArrayList<RoomDtos.FollowUpDto>();
        for (FollowUp f : followUpRepository.findByRoomIdOrderByIdAsc(roomId)) {
            items.add(new RoomDtos.FollowUpDto(f));
        }
        return items;
    }

    /** 꼬리질문 후보를 질문으로 채택한다. 이미 채택된 후보면 그때 만든 질문을 돌려준다. */
    @Transactional
    public Question useFollowUp(Long followUpId, CurrentUser user) {
        return useFollowUp(followUpId, null, user);
    }

    /** method: 채택한 방법 CLICK(눌러서) · SPOKEN(말로 물어 저절로). null 이면 CLICK. 다른 값이면 400. */
    @Transactional
    public Question useFollowUp(Long followUpId, String method, CurrentUser user) {
        String how = method == null ? "CLICK" : method;
        if (!"CLICK".equals(how) && !"SPOKEN".equals(how)) {
            throw ApiException.badRequest("VALIDATION_FAILED", "채택 방법(CLICK · SPOKEN)을 확인해 주세요.");
        }
        FollowUp followUp = followUpRepository.findById(followUpId)
                .orElseThrow(() -> ApiException.notFound("FOLLOW_UP_NOT_FOUND", "꼬리질문 후보를 찾을 수 없습니다."));
        Room room = requireRoom(followUp.getRoomId());
        interviewAccess.requireWritable(room.getInterviewId(), user);
        // 누가 채택했는지는 듣는 쪽이 남긴다(이 요청이 저장된 뒤에)
        events.publishEvent(new FollowUpUsedEvent(room.getInterviewId(), followUpId, user.getId(), how));
        Question adopted = adoptedQuestion(room.getInterviewId(), followUp);
        if (adopted != null) {
            return adopted;
        }
        if (!followUp.isUsed()) {
            // 아직 채택되지 않았을 때만 "채택됨"으로 바꾼다: 같은 후보를 동시에 채택해도 질문은 하나만 생긴다(2026-11-29 검토).
            int claimed = roomRepository.claimFollowUp(followUpId);
            // 위의 update 가 영속성 컨텍스트를 비우므로 후보를 다시 읽는다.
            followUp = followUpRepository.findById(followUpId)
                    .orElseThrow(() -> ApiException.notFound("FOLLOW_UP_NOT_FOUND", "꼬리질문 후보를 찾을 수 없습니다."));
            if (claimed == 0) {
                // 다른 요청이 먼저 채택했다: 그때 만든 질문을 돌려준다(그 질문이 지워졌으면 전처럼 새로 만든다).
                adopted = adoptedQuestion(room.getInterviewId(), followUp);
                if (adopted != null) {
                    return adopted;
                }
            }
        }
        // 근거가 된 발화가 어떤 질문의 답이었는지 알면 그 질문을 부모로 건다.
        Long parentQuestionId = null;
        if (followUp.getBasedOnSeq() != null) {
            for (Utterance u : utteranceRepository.findByRoomIdOrderBySeqAsc(room.getId())) {
                if (u.getSeq() > followUp.getBasedOnSeq()) {
                    break;
                }
                if (u.getMatchedQuestionId() != null) {
                    parentQuestionId = u.getMatchedQuestionId();
                }
            }
        }
        Question question = questionService.append(room.getInterviewId(), QuestionSource.FOLLOW_UP, "꼬리질문",
                followUp.getText(), followUp.getRationale() == null ? null : cut(followUp.getRationale(), 1000),
                parentQuestionId);
        followUp.setUsed(true);
        followUp.setQuestionId(question.getId());
        return question;
    }

    /** 이 후보를 채택해 만든 질문. 채택되지 않았거나 그 질문이 없으면 null. */
    private Question adoptedQuestion(Long interviewId, FollowUp followUp) {
        if (followUp.isUsed() && followUp.getQuestionId() != null) {
            for (Question q : questionService.list(interviewId)) {
                if (q.getId().equals(followUp.getQuestionId())) {
                    return q;
                }
            }
        }
        return null;
    }

    /** Agent 콜백: 꼬리질문 후보 저장. */
    @Transactional
    public int saveFollowUps(Long roomId, Integer basedOnSeq, List<FollowUpInput> items) {
        requireRoom(roomId);
        for (FollowUpInput in : items) {
            FollowUp f = new FollowUp();
            f.setRoomId(roomId);
            f.setBasedOnSeq(basedOnSeq);
            f.setClientId(in.getClientId());
            f.setText(cut(in.getText(), 1000));
            f.setRationale(in.getRationale() == null ? null : cut(in.getRationale(), 1000));
            f.setOrigin(in.getOrigin() == null ? FollowUpOrigin.ANSWER : in.getOrigin());
            f.setCreatedAt(Times.now());
            followUpRepository.save(f);
        }
        return items.size();
    }

    /** 방에서 일어난 일을 기록한다(Agent 콜백의 events, 백엔드의 FINALIZE_FAILED). */
    @Transactional
    public void recordEvent(Long roomId, String type, String message, JsonNode data) {
        Room room = requireRoom(roomId);
        RoomEvent event = new RoomEvent();
        event.setRoomId(roomId);
        event.setType(cut(type, 50));
        event.setMessage(message == null ? null : cut(message, 1000));
        event.setData(data);
        event.setCreatedAt(Times.now());
        roomEventRepository.save(event);
        if ("QUESTION_ASKED".equals(type) && data != null && data.hasNonNull("questionId")) {
            questionService.markAsked(room.getInterviewId(), data.get("questionId").asLong(),
                    data.hasNonNull("seq") ? data.get("seq").asInt() : null);
        }
    }

    /** 여러 면접의 방을 한꺼번에 읽는다(방이 없는 면접은 빠진다). 다른 기능이 면접의 시작 · 종료를 모아 볼 때 쓴다. */
    @Transactional(readOnly = true)
    public List<Room> findByInterviewIds(java.util.Collection<Long> interviewIds) {
        List<Room> out = new java.util.ArrayList<Room>();
        for (List<Long> chunk : com.interview.common.Chunks.of(interviewIds)) {
            out.addAll(roomRepository.findByInterviewIdIn(chunk));
        }
        return out;
    }

    /** 그 방의 꼬리 질문 후보(넣은 순서). 권한을 보지 않는다(다른 기능이 서버 안에서 읽을 때 쓴다). */
    @Transactional(readOnly = true)
    public List<FollowUp> followUpsOf(Long roomId) {
        return followUpRepository.findByRoomIdOrderByIdAsc(roomId);
    }

    public Room requireRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "방을 찾을 수 없습니다."));
    }

    /** 없는 방이면 404, 그 방의 면접에 배정되지 않은 면접관이면 403. */
    private Room requireReadableRoom(Long roomId, CurrentUser user) {
        Room room = requireRoom(roomId);
        interviewAccess.requireReadable(room.getInterviewId(), user);
        return room;
    }

    private RoomDtos.RoomDto toDto(Room room) {
        return new RoomDtos.RoomDto(room, transcriptService.lastSeq(room.getId()), endedByName(room));
    }

    /** 면접을 끝낸 사용자의 이름. 끝나지 않았거나 끝낸 사람을 모르면 null. */
    private String endedByName(Room room) {
        if (room.getStatus() != RoomStatus.ENDED || room.getEndedByUserId() == null) {
            return null;
        }
        UserAccount endedBy = userService.mapByIds(java.util.Collections.singletonList(room.getEndedByUserId()))
                .get(room.getEndedByUserId());
        return endedBy == null ? null : endedBy.getName();
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** Agent 가 보내는 꼬리질문 후보 한 건. */
    @lombok.Getter
    @lombok.Setter
    public static class FollowUpInput {
        private String clientId;
        @javax.validation.constraints.NotBlank
        private String text;
        private String rationale;
        /** 꼬리 질문의 출처(선택). 보내지 않으면 ANSWER 로 저장한다. */
        private FollowUpOrigin origin;
    }
}
