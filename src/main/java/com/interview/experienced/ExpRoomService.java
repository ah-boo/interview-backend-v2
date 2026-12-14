package com.interview.experienced;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.AgentProperties;
import com.interview.agentconfig.AuditedRow;
import com.interview.auth.AppSecurityProperties;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.user.PersonDirectory;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

/**
 * 경력 면접 방(API 명세 17장. 2026-12-06): 방 열기 · 시작 · 끝 · 입장권 · 받아 적은 말 · 꼬리 질문 추천과 채택 · 내 질문 목록과 물었음 · 내 메모.
 * 방 · 받아 적은 말 · 추천 · 채택 · 물었음 · 메모는 새 표(`experienced_interview_session` 등)에 바로 쓴다. 옛 공통 면접 방(IV_ROOM)은 쓰지 않는다.
 */
@Service
public class ExpRoomService {

    private final ExpRoomAccess access;
    private final ExpRoomQuestions roomQuestions;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpFollowUpRecommendationRepository recommendationRepository;
    private final ExpFollowUpAdoptionRepository adoptionRepository;
    private final ExpQuestionAskedMarkRepository markRepository;
    private final ExpQuestionRepository questionRepository;
    private final ExpInterviewerMemoRepository memoRepository;
    private final ExpReportWork reportWork;
    private final PersonDirectory people;
    private final AppSecurityProperties securityProps;
    private final AgentProperties agentProps;
    private final boolean startOnlyOnInterviewDay;

    public ExpRoomService(ExpRoomAccess access, ExpRoomQuestions roomQuestions, ExpInterviewSessionRepository sessionRepository,
            ExpInterviewUtteranceRepository utteranceRepository, ExpFollowUpRecommendationRepository recommendationRepository,
            ExpFollowUpAdoptionRepository adoptionRepository, ExpQuestionAskedMarkRepository markRepository, ExpQuestionRepository questionRepository,
            ExpInterviewerMemoRepository memoRepository,
            ExpReportWork reportWork, PersonDirectory people, AppSecurityProperties securityProps, AgentProperties agentProps,
            @Value("${app.room.start-only-on-interview-day:true}") boolean startOnlyOnInterviewDay) {
        this.access = access;
        this.roomQuestions = roomQuestions;
        this.sessionRepository = sessionRepository;
        this.utteranceRepository = utteranceRepository;
        this.recommendationRepository = recommendationRepository;
        this.adoptionRepository = adoptionRepository;
        this.markRepository = markRepository;
        this.questionRepository = questionRepository;
        this.memoRepository = memoRepository;
        this.reportWork = reportWork;
        this.people = people;
        this.securityProps = securityProps;
        this.agentProps = agentProps;
        this.startOnlyOnInterviewDay = startOnlyOnInterviewDay;
    }

    // ---- 방 ----

    /** 방 열기. 이미 있으면 그 방. */
    @Transactional
    public ObjectNode open(String interviewKey, CurrentUser user) {
        ExpRoomAccess.Interview iv = access.require(interviewKey, user);
        access.lock(iv.key()); // 둘이 함께 열어도 방은 하나
        ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(iv.key()).orElse(null);
        if (room == null) {
            room = new ExpInterviewSession();
            room.setInterviewId(iv.key());
            room.setSessionStatus(ExpInterviewSession.CREATED);
            room.stamp(user.getEmployeeNo(), Times.now());
            room = sessionRepository.save(room);
        }
        return roomView(room);
    }

    @Transactional(readOnly = true)
    public ObjectNode get(String roomId, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        access.interviewOfRoom(room, user);
        return roomView(room);
    }

    /** CREATED → LIVE. 면접일(일정의 날짜)에만 시작한다(app.room.start-only-on-interview-day). 시작하면 그 면접의 일정 · 면접위원 · 질문 묶음은 다시 불러와도 바뀌지 않는다. */
    @Transactional
    public ObjectNode start(String roomId, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = access.interviewOfRoom(room, user);
        if (ExpInterviewSession.LIVE.equals(room.getSessionStatus())) {
            throw ApiException.conflict("ROOM_ALREADY_LIVE", "이미 진행 중인 방입니다.");
        }
        if (ExpInterviewSession.ENDED.equals(room.getSessionStatus())) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        if (!startableToday(iv.schedule.getStartAt())) {
            throw ApiException.conflict("INTERVIEW_NOT_TODAY", "면접일에만 면접을 시작할 수 있습니다.");
        }
        if (sessionRepository.startIf(roomId, ExpInterviewSession.CREATED, ExpInterviewSession.LIVE, Times.now(), user.getEmployeeNo()) == 0) {
            throw ExpInterviewSession.ENDED.equals(access.requireRoom(roomId).getSessionStatus())
                    ? ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.")
                    : ApiException.conflict("ROOM_ALREADY_LIVE", "이미 진행 중인 방입니다.");
        }
        return roomView(access.requireRoom(roomId));
    }

    /**
     * 날짜 규칙으로 지금 면접을 시작할 수 있는가: 면접일에만 시작하는 규칙(app.room.start-only-on-interview-day)이 켜져 있으면 면접일이 오늘일 때만,
     * 꺼져 있으면 늘. 화면의 "면접 시작" 단추가 이 값을 그대로 쓴다(면접 하나의 startableToday. API 명세 12장).
     */
    public boolean startableToday(LocalDateTime startAt) {
        return !startOnlyOnInterviewDay || (startAt != null && startAt.toLocalDate().equals(Times.today()));
    }

    /** LIVE → ENDED. 실시간 기능을 쓰는 면접이면 AI 리포트를 만들기 시작한다(리포트 줄 PENDING. 아니면 SKIPPED). */
    @Transactional
    public ObjectNode end(String roomId, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = access.interviewOfRoom(room, user);
        if (ExpInterviewSession.ENDED.equals(room.getSessionStatus())) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        if (!ExpInterviewSession.LIVE.equals(room.getSessionStatus())) {
            throw ApiException.conflict("ROOM_NOT_LIVE", "시작하지 않은 방입니다.");
        }
        if (sessionRepository.endIf(roomId, ExpInterviewSession.LIVE, ExpInterviewSession.ENDED, Times.now(), user.getEmployeeNo()) == 0) {
            throw ExpInterviewSession.ENDED.equals(access.requireRoom(roomId).getSessionStatus())
                    ? ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.")
                    : ApiException.conflict("ROOM_NOT_LIVE", "시작하지 않은 방입니다.");
        }
        reportWork.ended(iv);
        return roomView(access.requireRoom(roomId));
    }

    /**
     * 입장권. audio=true 는 마이크를 보내는 단말(방마다 하나. 겹침은 Agent 가 막는다)이고, 그 면접위원이 방의 메인 면접위원이 된다
     * (받아 적은 말로 저절로 붙는 물었음이 그 사람의 목록에 붙는다). 진행 중인 방에서 다른 사람이 이미 메인이면 바꾸지 않는다.
     * 실시간 기능을 쓰지 않는 면접이면 409 LIVE_DISABLED, 끝난 방이면 409 ROOM_ALREADY_ENDED.
     */
    @Transactional
    public ObjectNode ticket(String roomId, boolean audio, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = access.interviewOfRoom(room, user);
        if (!iv.live()) {
            throw ApiException.conflict("LIVE_DISABLED", "실시간 기능(녹음·전사)을 쓰지 않는 면접입니다.");
        }
        if (ExpInterviewSession.ENDED.equals(room.getSessionStatus())) {
            throw ApiException.conflict("ROOM_ALREADY_ENDED", "이미 종료된 방입니다.");
        }
        String main = room.getMainInterviewerEmployeeNumber();
        if (audio && !user.getEmployeeNo().equals(main) && (main == null || !ExpInterviewSession.LIVE.equals(room.getSessionStatus()))) {
            room.setMainInterviewerEmployeeNumber(user.getEmployeeNo());
            room.touch(user.getEmployeeNo(), Times.now());
            sessionRepository.save(room);
        }
        long ttl = securityProps.getRoomTicketTtlSeconds();
        Date now = new Date();
        String jwt = Jwts.builder()
                .setSubject(user.getEmployeeNo())
                .claim("name", user.getName())
                .claim("roomId", room.getId())
                .claim("audio", audio)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + ttl * 1000L))
                .signWith(Keys.hmacShaKeyFor(securityProps.getRoomTicketSecret().getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
        String base = agentProps.getWsBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        ObjectNode o = Json.object();
        o.put("ticket", jwt);
        o.put("agentWsUrl", base + "/ws/v1/rooms/" + room.getId());
        o.put("expiresIn", ttl);
        return o;
    }

    @Transactional(readOnly = true)
    public List<ObjectNode> utterances(String roomId, Integer afterSeq, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        access.interviewOfRoom(room, user);
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        for (ExpInterviewUtterance u : current(room)) {
            if (afterSeq == null || u.getSequenceNumber().intValue() > afterSeq.intValue()) {
                out.add(utteranceView(u));
            }
        }
        return out;
    }

    /** 추천은 모두가 같이 본다. used(채택했는가) · questionId(내 목록에 생긴 질문)는 면접위원마다 다르다. */
    @Transactional(readOnly = true)
    public List<ObjectNode> followUps(String roomId, CurrentUser user) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = access.interviewOfRoom(room, user);
        List<ExpFollowUpRecommendation> recs = roomQuestions.recommendations(room);
        Set<String> adopted = roomQuestions.adoptedBy(recs, user.getEmployeeNo());
        List<ExpQuestion> mine = roomQuestions.questionsOf(roomQuestions.setOf(iv, user.getEmployeeNo()));
        Map<String, Integer> seqOf = new HashMap<String, Integer>();
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdOrderBySequenceNumberAsc(room.getId())) {
            seqOf.put(u.getId(), u.getSequenceNumber());
        }
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        for (ExpFollowUpRecommendation r : recs) {
            ObjectNode o = Json.object();
            o.put("id", r.getId());
            o.put("clientId", r.getAgentRecommendationKey());
            Integer seq = r.getUtteranceId() == null ? null : seqOf.get(r.getUtteranceId());
            if (seq == null) {
                o.putNull("basedOnSeq");
            } else {
                o.put("basedOnSeq", seq.intValue());
            }
            o.put("text", r.getRecommendationText());
            o.put("rationale", r.getRationale());
            o.put("origin", r.getOriginKind());
            boolean used = adopted.contains(r.getId());
            o.put("used", used);
            o.put("questionId", used ? ExpRoomQuestions.questionIdOf(r, mine) : null);
            o.put("createdAt", ExpViews.iso(r.getCreatedAt()));
            out.add(o);
        }
        return out;
    }

    /** 추천을 내 목록에 올린다(채택). method: CLICK · SPOKEN(없으면 CLICK). 돌려주는 값: 내 목록에 생긴(보이게 된) 질문. 이미 채택했으면 그 질문. */
    @Transactional
    public ObjectNode useFollowUp(String recommendationId, String method, CurrentUser user) {
        String how = method == null ? ExpFollowUpAdoption.CLICK : method;
        if (!ExpFollowUpAdoption.CLICK.equals(how) && !ExpFollowUpAdoption.SPOKEN.equals(how)) {
            throw ApiException.badRequest("VALIDATION_FAILED", "채택 방법(CLICK · SPOKEN)을 확인해 주세요.");
        }
        ExpFollowUpRecommendation r = recommendationId == null ? null : recommendationRepository.findById(recommendationId).orElse(null);
        if (r == null || r.isDeleted()) {
            throw ApiException.notFound("FOLLOW_UP_NOT_FOUND", "꼬리질문 후보를 찾을 수 없습니다.");
        }
        ExpInterviewSession room = access.requireRoom(r.getInterviewSessionId());
        ExpRoomAccess.Interview iv = access.interviewOfRoom(room, user);
        access.lock(iv.key()); // 같은 채택이 겹쳐 들어와도 한 줄(기본 키 충돌로 500 이 나지 않게)
        LocalDateTime now = Times.now();
        ExpFollowUpAdoption a = adoptionRepository.findById(new ExpFollowUpAdoptionKey(r.getId(), user.getEmployeeNo())).orElse(null);
        if (a == null) {
            a = new ExpFollowUpAdoption();
            a.setRecommendationId(r.getId());
            a.setEmployeeNumber(user.getEmployeeNo());
            a.setAdoptionMethod(how);
            a.stamp(user.getEmployeeNo(), now);
            a.setFresh(true);
            adoptionRepository.save(a);
        } else if (a.isDeleted()) {
            a.setDeleted(Boolean.FALSE);
            a.touch(user.getEmployeeNo(), now);
            adoptionRepository.save(a);
        }
        adoptionRepository.flush();
        String id = ExpRoomQuestions.questionIdOf(r, roomQuestions.questionsOf(roomQuestions.setOf(iv, user.getEmployeeNo())));
        return find(roomQuestions.list(iv, room, user.getEmployeeNo()), id);
    }

    // ---- 질문 ----

    @Transactional(readOnly = true)
    public List<ObjectNode> questions(String interviewKey, CurrentUser user) {
        return questions(interviewKey, null, user);
    }

    /** personaId(2026-12-15): 글만 그 페르소나의 것으로. 없거나 그 페르소나의 질문이 없으면 기본 질문의 글이다(오류로 두지 않는다. 면접 중에 막히지 않게). */
    @Transactional(readOnly = true)
    public List<ObjectNode> questions(String interviewKey, String personaId, CurrentUser user) {
        ExpRoomAccess.Interview iv = access.require(interviewKey, user);
        ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(iv.key()).orElse(null);
        String pid = personaId == null || personaId.trim().isEmpty() ? null : personaId.trim();
        return roomQuestions.list(iv, room, user.getEmployeeNo(), pid);
    }

    /**
     * 내 물었음 표시를 바꾼다. body: { interviewId(꼭), asked, askedAtSeq? }. 질문 ID(`EQI…`) 또는 채택한 꼬리 질문의 추천 ID(`EFR…`).
     * interviewId(면접 키 `EIV…`)가 없으면 400 VALIDATION, 내가 면접위원인 면접이 아니면 404 MY_INTERVIEW_NOT_FOUND,
     * 그 면접의 내 질문 목록에 없는 ID 면 404 QUESTION_NOT_FOUND.
     * askedAtSeq 를 주지 않으면 지금까지 받아 적은 마지막 말의 순번(없으면 0).
     */
    @Transactional
    public ObjectNode patchQuestion(String questionId, JsonNode body, CurrentUser user) {
        JsonNode key = body == null ? null : body.get("interviewId");
        if (key == null || !key.isTextual() || key.asText().trim().isEmpty()) {
            throw ApiException.badRequest("VALIDATION", "면접(interviewId)을 보내 주세요.");
        }
        Target t = target(key.asText().trim(), questionId, user);
        JsonNode asked = body.get("asked");
        if (asked != null && asked.isBoolean()) {
            access.lock(t.iv.key()); // 같은 표시가 겹쳐 들어와도 한 줄
            Integer at = body.hasNonNull("askedAtSeq") ? Integer.valueOf(body.get("askedAtSeq").asInt()) : null;
            mark(t.question == null ? null : t.question.getId(), t.recommendation == null ? null : t.recommendation.getId(),
                    user.getEmployeeNo(), asked.asBoolean(), at, t.room);
        }
        return find(roomQuestions.list(t.iv, t.room, user.getEmployeeNo()), questionId);
    }

    /** 물었음 표시 하나를 넣거나 지운다(지우면 줄을 실제로 지운다. 새 DB 구상 2절 10.5). 받아 적은 말로 저절로 붙일 때도 쓴다. */
    void mark(String questionId, String recommendationId, String employeeNo, boolean asked, Integer atSeq, ExpInterviewSession room) {
        List<ExpQuestionAskedMark> existing = questionId != null
                ? markRepository.findByEmployeeNumberAndQuestionIdIn(employeeNo, java.util.Collections.singletonList(questionId))
                : markRepository.findByEmployeeNumberAndRecommendationIdIn(employeeNo, java.util.Collections.singletonList(recommendationId));
        if (!asked) {
            markRepository.deleteAll(existing);
            return;
        }
        if (!existing.isEmpty()) {
            return;
        }
        Integer seq = atSeq;
        if (seq == null) {
            int last = 0;
            for (ExpInterviewUtterance u : room == null ? new ArrayList<ExpInterviewUtterance>() : current(room)) {
                last = Math.max(last, u.getSequenceNumber().intValue());
            }
            seq = Integer.valueOf(last);
        }
        ExpQuestionAskedMark m = new ExpQuestionAskedMark();
        m.setEmployeeNumber(employeeNo);
        m.setQuestionId(questionId);
        m.setRecommendationId(recommendationId);
        m.setAskedAtSequenceNumber(seq);
        m.stamp(employeeNo, Times.now());
        markRepository.save(m);
    }

    private static final class Target {
        ExpRoomAccess.Interview iv;
        ExpInterviewSession room;
        ExpQuestion question;
        ExpFollowUpRecommendation recommendation;
    }

    /**
     * 면접 키(내가 면접위원인 것)와, 그 면접의 내 질문 목록에 있는 ID(질문 EQI 또는 채택한 답변 추천 EFR)를 찾는다.
     * 목록에 없으면 404 QUESTION_NOT_FOUND.
     */
    private Target target(String interviewKey, String id, CurrentUser user) {
        Target t = new Target();
        t.iv = access.requireMine(interviewKey, user);
        t.room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(t.iv.key()).orElse(null);
        find(roomQuestions.list(t.iv, t.room, user.getEmployeeNo()), id); // 목록에 없으면 404
        ExpFollowUpRecommendation r = t.room == null ? null : recommendationRepository.findById(id).orElse(null);
        if (r != null && !r.isDeleted() && t.room.getId().equals(r.getInterviewSessionId())) {
            t.recommendation = r;
            return t;
        }
        ExpQuestion q = questionRepository.findById(id).orElse(null);
        if (q == null || q.isDeleted()) {
            throw ApiException.notFound("QUESTION_NOT_FOUND", "질문을 찾을 수 없습니다.");
        }
        t.question = q;
        return t;
    }

    private static ObjectNode find(List<ObjectNode> list, String id) {
        for (ObjectNode o : list) {
            if (o.path("id").asText("").equals(id)) {
                return o;
            }
        }
        throw ApiException.notFound("QUESTION_NOT_FOUND", "질문을 찾을 수 없습니다.");
    }

    // ---- 내 메모 ----

    @Transactional(readOnly = true)
    public ObjectNode memo(String interviewKey, CurrentUser user) {
        ExpRoomAccess.Interview iv = access.requireMine(interviewKey, user);
        return memoView(memoRepository.findById(new ExpInterviewerMemoKey(iv.key(), user.getEmployeeNo())).orElse(null));
    }

    /** 보낸 글을 자르지 않고 그대로 저장한다(앞뒤 공백도 둔다. 칸은 CLOB). 다 지우면 NULL. */
    @Transactional
    public ObjectNode saveMemo(String interviewKey, JsonNode body, CurrentUser user) {
        ExpRoomAccess.Interview iv = access.requireMine(interviewKey, user);
        JsonNode node = body == null ? null : body.get("memo");
        String text = node == null || node.isNull() || !node.isValueNode() ? "" : node.asText("");
        String memo = text.isEmpty() ? null : text;
        LocalDateTime now = Times.now();
        ExpInterviewerMemo row = memoRepository.findById(new ExpInterviewerMemoKey(iv.key(), user.getEmployeeNo())).orElse(null);
        if (row == null) {
            row = new ExpInterviewerMemo();
            row.setInterviewId(iv.key());
            row.setEmployeeNumber(user.getEmployeeNo());
            row.setMemoText(memo);
            row.stamp(user.getEmployeeNo(), now);
            row.setFresh(true);
        } else {
            row.setMemoText(memo);
            row.setDeleted(Boolean.FALSE);
            row.touch(user.getEmployeeNo(), now);
        }
        return memoView(memoRepository.save(row));
    }

    /** 내 메모의 글(면접위원 화면이 같이 쓴다). 없으면 빈 글. */
    @Transactional(readOnly = true)
    public String memoText(String interviewKey, String employeeNo) {
        ExpInterviewerMemo row = employeeNo == null ? null : memoRepository.findById(new ExpInterviewerMemoKey(interviewKey, employeeNo)).orElse(null);
        return row == null || row.isDeleted() || row.getMemoText() == null ? "" : row.getMemoText();
    }

    private static ObjectNode memoView(ExpInterviewerMemo row) {
        ObjectNode o = Json.object();
        boolean has = row != null && !row.isDeleted();
        o.put("memo", has && row.getMemoText() != null ? row.getMemoText() : "");
        o.put("savedAt", has ? ExpViews.iso(row.getUpdatedAt()) : null);
        return o;
    }

    // ---- 모양 ----

    /** 지금 쓰는 받아 적은 말: 다시 받아 적었으면(POST) 그것, 아니면 실시간(LIVE). */
    List<ExpInterviewUtterance> current(ExpInterviewSession room) {
        String source = room.getSpeechRecognitionModelName() != null ? ExpInterviewUtterance.POST : ExpInterviewUtterance.LIVE;
        return utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(), source);
    }

    ObjectNode roomView(ExpInterviewSession room) {
        ObjectNode o = Json.object();
        o.put("id", room.getId());
        o.put("interviewId", room.getInterviewId());
        o.put("status", room.getSessionStatus());
        o.put("createdAt", ExpViews.iso(room.getCreatedAt()));
        o.put("startedAt", ExpViews.iso(room.getStartedAt()));
        o.put("startedBy", ExpInterviewSession.CREATED.equals(room.getSessionStatus()) ? null : nameOf(room.getStartedBy()));
        o.put("endedAt", ExpViews.iso(room.getEndedAt()));
        o.put("endedBy", ExpInterviewSession.ENDED.equals(room.getSessionStatus()) ? nameOf(room.getEndedBy()) : null);
        int last = 0;
        for (ExpInterviewUtterance u : current(room)) {
            last = Math.max(last, u.getSequenceNumber().intValue());
        }
        o.put("lastSeq", last);
        o.put("refined", room.getSpeechRecognitionModelName() != null);
        return o;
    }

    /** 방에 사번으로 저장한 사람(시작 · 끝낸 사람)의 이름. 비었거나 서버(SYSTEM)거나 사내 사람 정보에 없으면 null. */
    private String nameOf(String employeeNo) {
        if (employeeNo == null || employeeNo.isEmpty() || AuditedRow.SYSTEM.equals(employeeNo)) {
            return null;
        }
        return people.nameOf(employeeNo);
    }

    static ObjectNode utteranceView(ExpInterviewUtterance u) {
        ObjectNode o = Json.object();
        o.put("seq", u.getSequenceNumber().intValue());
        o.put("speaker", u.getSpeaker());
        o.put("speakerMethod", u.getSpeakerMethod() == null ? "NONE" : u.getSpeakerMethod());
        o.put("rawText", u.getRawText());
        o.put("refinedText", u.getRefinedText());
        if (u.getStartOffsetMilliseconds() == null) {
            o.putNull("startMs");
        } else {
            o.put("startMs", u.getStartOffsetMilliseconds().longValue());
        }
        if (u.getEndOffsetMilliseconds() == null) {
            o.putNull("endMs");
        } else {
            o.put("endMs", u.getEndOffsetMilliseconds().longValue());
        }
        o.put("matchedQuestionId", u.getQuestionId());
        o.put("source", u.getTranscriptSource());
        return o;
    }
}
