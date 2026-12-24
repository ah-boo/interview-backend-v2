package com.interview.experienced.room.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.service.FollowUpSettingService;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.generation.entity.ExpQuestion;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.room.dto.ExpRoomDtos.FollowUpInput;
import com.interview.experienced.room.dto.ExpRoomDtos.UtteranceInput;
import com.interview.experienced.room.entity.ExpFollowUpRecommendation;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpFollowUpRecommendationRepository;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaParts;
import com.interview.persona.service.PersonaService;

/**
 * Agent → 백엔드 콜백(API 명세 5장. 2026-12-06 부터 방 ID 는 `ERM…`, 질문 ID 는 `EQI…`/`EFR…`).
 * 받아 적은 말 · 꼬리 질문 추천 · 물었음은 새 표에 바로 쓴다. 지원자의 이름 · 블라인드 항목은 방 정보에 넣지 않는다.
 * 받아 적은 말로 저절로 붙는 물었음은 방의 메인 면접위원(마이크 입장권을 받은 사람)의 목록에만 붙는다.
 */
@Service
public class ExpRoomCallbacks {

    private static final Logger log = LoggerFactory.getLogger(ExpRoomCallbacks.class);
    /** 실시간 꼬리 질문 추천의 지시문 판. Agent 의 꼬리 질문 지시문을 바꾸면 올린다(2026-12-15) */
    public static final String PROMPT_FOLLOW_UP = "follow-up-v1";
    private static final String SYSTEM = AuditedRow.SYSTEM;

    private final ExpRoomAccess access;
    private final ExpRoomQuestions roomQuestions;
    private final ExpRoomService roomService;
    private final ExpReportWork reportWork;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpFollowUpRecommendationRepository recommendationRepository;
    private final FollowUpSettingService followUpSettingService;
    private final PersonaService personaService;

    public ExpRoomCallbacks(ExpRoomAccess access, ExpRoomQuestions roomQuestions, ExpRoomService roomService, ExpReportWork reportWork,
            ExpInterviewSessionRepository sessionRepository, ExpInterviewUtteranceRepository utteranceRepository,
            ExpFollowUpRecommendationRepository recommendationRepository, FollowUpSettingService followUpSettingService,
            PersonaService personaService) {
        this.access = access;
        this.roomQuestions = roomQuestions;
        this.roomService = roomService;
        this.reportWork = reportWork;
        this.sessionRepository = sessionRepository;
        this.utteranceRepository = utteranceRepository;
        this.recommendationRepository = recommendationRepository;
        this.followUpSettingService = followUpSettingService;
        this.personaService = personaService;
    }

    private ExpRoomAccess.Interview interviewOf(ExpInterviewSession room) {
        ExpRoomAccess.Interview iv = access.find(room.getInterviewId());
        if (iv == null) {
            throw ApiException.notFound("ROOM_NOT_FOUND", "방을 찾을 수 없습니다.");
        }
        return iv;
    }

    /**
     * 방을 열 때 Agent 가 한 번 읽는 정보. 질문은 메인 면접위원의 목록(없으면 기본 질문 묶음)에서 숨기지 않은 것.
     * 숨겨 둔 예상 꼬리 질문은 그 준비된 질문의 followUps 로 싣는다(Agent 가 PREPARED 추천으로 보낸다. 2026-12-24).
     */
    @Transactional(readOnly = true)
    public ObjectNode context(String roomId) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = interviewOf(room);
        String main = room.getMainInterviewerId();
        ObjectNode o = Json.object();
        o.put("roomId", room.getId());
        o.put("interviewId", iv.key());
        o.put("status", room.getSessionStatus());
        o.put("track", Track.EXPERIENCED.name());
        String type = iv.agent == null ? iv.schedule.getInterviewKindCode() : iv.agent.getInterviewType();
        o.put("interviewType", ExpQuestions.interviewType(type) == null ? type : ExpQuestions.interviewType(type).name());
        o.put("mode", "OFFLINE");
        o.put("jobTitle", iv.agent == null ? "" : iv.agent.getName());
        o.put("jdText", "");
        o.put("candidateBrief", brief(iv));
        ArrayNode qs = o.putArray("questions");
        List<ObjectNode> list = roomQuestions.list(iv, room, main);
        Map<String, ArrayNode> followUps = new HashMap<String, ArrayNode>();
        for (ObjectNode q : list) {
            if (!q.path("hidden").asBoolean()) {
                ObjectNode c = qs.addObject();
                c.set("id", q.get("id"));
                c.set("source", q.get("source"));
                c.set("category", q.get("category"));
                c.set("text", q.get("text"));
                if (ExpRoomQuestions.SOURCE_PREPARED.equals(q.path("source").asText())) {
                    followUps.put(q.get("id").asText(), c.putArray("followUps"));
                }
            }
        }
        for (ObjectNode q : list) {
            ArrayNode under = q.path("hidden").asBoolean() ? followUps.get(q.path("parentQuestionId").asText()) : null;
            if (under != null) {
                under.addObject().put("id", q.get("id").asText()).put("text", q.get("text").asText());
            }
        }
        o.set("checkPoints", Json.toTree(reportWork.checkPointsOf(iv)));
        // 저장된 실시간 전사의 끝: Agent 가 다시 켜졌을 때 그 뒤 번호부터 이어 가게(앞 대화를 같은 번호로 덮지 않게)
        int lastSeq = 0;
        long lastEndMs = 0L;
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(),
                ExpInterviewUtterance.LIVE)) {
            lastSeq = u.getSequenceNumber().intValue();
            lastEndMs = u.getEndOffsetMilliseconds() == null ? lastEndMs : u.getEndOffsetMilliseconds().longValue();
        }
        o.put("lastSeq", lastSeq);
        o.put("lastEndMs", lastEndMs);
        ExpQuestionSet set = roomQuestions.setOf(iv, main);
        Persona persona = null;
        if (set != null && set.getPersonaId() != null) {
            try {
                persona = personaService.requireAvailable(set.getPersonaId());
            } catch (ApiException e) {
                persona = null;
            }
        }
        if (persona != null) {
            o.set("persona", Json.toTree(PersonaParts.agent(persona)));
        }
        AgentConfigDtos.FollowUpDto f = iv.agent == null ? null : followUpSettingService.get(iv.agent.getId());
        if (f == null) {
            o.putNull("followUp");
        } else {
            ObjectNode fu = o.putObject("followUp");
            fu.put("prompt", f.getPrompt());
            fu.put("count", f.getCount());
            fu.put("ban", f.getBan());
        }
        return o;
    }

    /** 블라인드 처리된 지원자 요약: 그 면접에서 쓸 요약({@link ExpReportWork#summaryOf})의 headline + keyPoints. 사전 리포트가 없으면 빈 글. */
    private String brief(ExpRoomAccess.Interview iv) {
        JsonNode c = reportWork.summaryOf(iv);
        StringBuilder sb = new StringBuilder(c.path("headline").asText(""));
        for (JsonNode k : c.path("keyPoints")) {
            sb.append(sb.length() == 0 ? "" : "\n").append("- ").append(k.asText(""));
        }
        return sb.toString();
    }

    /**
     * 확정 전사 저장(묶음). (방, 순번)이 같으면 덮어쓴다. 이미 다시 받아 적은 방이면 늦게 온 실시간 전사는 버린다(0).
     * 말이 빈 줄은 저장하지 않고 건너뛴다(설계의 `raw_text` 는 비지 않는다). 돌려주는 값: 저장한 줄 수.
     */
    @Transactional
    public int saveLive(String roomId, List<UtteranceInput> items) {
        ExpInterviewSession room = access.requireRoom(roomId);
        // 같은 묶음이 겹쳐 들어와도(Agent 가 시간 초과 뒤 다시 보낼 때) 같은 순번이 두 줄이 되지 않게 한 줄로 세운다(2026-12-17. 유니크가 없다)
        access.lock(room.getInterviewId());
        // 다듬어진 방인가는 잠금 뒤에 DB 에서 바로 읽는다(findById 는 잠금 전에 읽어 둔 값을 준다)
        if (items.isEmpty() || sessionRepository.countRefined(room.getId()) > 0) {
            return 0;
        }
        List<Integer> seqs = new ArrayList<Integer>();
        for (UtteranceInput in : items) {
            seqs.add(in.getSeq());
        }
        Map<Integer, ExpInterviewUtterance> existing = new HashMap<Integer, ExpInterviewUtterance>();
        for (List<Integer> chunk : com.interview.common.Chunks.of(seqs)) {
            for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndSequenceNumberIn(room.getId(),
                    ExpInterviewUtterance.LIVE, chunk)) {
                existing.put(u.getSequenceNumber(), u);
            }
        }
        LocalDateTime now = Times.now();
        int saved = 0;
        for (UtteranceInput in : items) {
            if (textOf(in) == null) {
                log.warn("말이 빈 전사 줄은 저장하지 않습니다 roomId={} seq={}", roomId, in.getSeq());
                continue;
            }
            ExpInterviewUtterance u = existing.get(in.getSeq());
            if (u == null) {
                u = new ExpInterviewUtterance();
                u.setInterviewSessionId(room.getId());
                u.setTranscriptSource(ExpInterviewUtterance.LIVE);
                u.setSequenceNumber(in.getSeq());
                u.stamp(SYSTEM, now);
                existing.put(in.getSeq(), u);
            } else {
                u.touch(SYSTEM, now);
                u.setDeleted(Boolean.FALSE);
            }
            apply(u, in);
            keepKnownQuestion(u);
            utteranceRepository.save(u);
            autoMark(room, in.getMatchedQuestionId(), in.getSeq());
            saved++;
        }
        return saved;
    }

    /**
     * 사후 STT 보정 전사로 전체를 바꾼다(POST). 받으면 그 말로 리포트를 다시 만든다. 말이 빈 줄은 저장하지 않는다. 돌려주는 값: 저장한 줄 수.
     * 말이 있는 줄이 하나도 없으면 400 으로 거절하고 있던 것을 그대로 둔다(2026-12-24).
     * afterSeq 가 있으면(면접 도중 Agent 가 다시 켜져 그 전의 음성이 없다) 그 순번까지는 받아 적은 말(LIVE)을 그대로 옮겨 적고 그 뒤에 붙인다:
     * 뒷부분만으로 전체를 바꿔 앞 대화를 잃지 않게(2026-12-24). 같은 요청이 다시 와도 결과가 같다.
     */
    @Transactional
    public int replaceRefined(String roomId, String sttModel, List<UtteranceInput> items, Integer afterSeq) {
        ExpInterviewSession room = access.requireRoom(roomId);
        if (items.stream().allMatch(in -> textOf(in) == null)) {
            throw ApiException.validation("보정 전사에 말이 있는 줄이 없습니다.");
        }
        // 통째로 바꾸기가 겹치면 둘 다 지우고 둘 다 넣어 두 벌이 된다. 한 줄로 세운다(2026-12-17. 유니크가 없다)
        access.lock(room.getInterviewId());
        // 앞에 받은 것과 같은 글인지 보려고 지우기 전에 적어 둔다(Agent 가 답을 못 받아 같은 글을 다시 보낼 수 있다)
        List<String> before = new ArrayList<String>();
        for (ExpInterviewUtterance u : utteranceRepository
                .findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(), ExpInterviewUtterance.POST)) {
            before.add(same(u));
        }
        List<String> after = new ArrayList<String>();
        // 꼬리 질문 추천의 UTTR_ID 는 LIVE 줄만 가리킨다(saveFollowUps). 외래 키가 없으니 추천을 POST 에도 붙이려면 여기를 함께 고친다
        utteranceRepository.deleteBySessionAndSource(room.getId(), ExpInterviewUtterance.POST);
        room = access.requireRoom(roomId);
        LocalDateTime now = Times.now();
        room.setSpeechRecognitionModelName(sttModel == null || sttModel.trim().isEmpty() ? "unknown" : cut(sttModel, 100));
        room.touch(SYSTEM, now);
        sessionRepository.save(room);
        int saved = 0;
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        if (afterSeq != null && afterSeq.intValue() > 0) {
            for (ExpInterviewUtterance live : utteranceRepository
                    .findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(), ExpInterviewUtterance.LIVE)) {
                if (live.getSequenceNumber().intValue() > afterSeq.intValue()) {
                    break;
                }
                ExpInterviewUtterance u = new ExpInterviewUtterance();
                u.setInterviewSessionId(room.getId());
                u.setTranscriptSource(ExpInterviewUtterance.POST);
                u.setSequenceNumber(live.getSequenceNumber());
                u.stamp(SYSTEM, now);
                u.setSpeaker(live.getSpeaker());
                u.setSpeakerMethod(live.getSpeakerMethod());
                u.setRawText(live.getRawText());
                u.setRefinedText(live.getRefinedText());
                u.setStartOffsetMilliseconds(live.getStartOffsetMilliseconds());
                u.setEndOffsetMilliseconds(live.getEndOffsetMilliseconds());
                u.setQuestionId(live.getQuestionId());
                utteranceRepository.save(u);
                after.add(same(u));
                seen.add(live.getSequenceNumber());
                saved++;
            }
        }
        for (UtteranceInput in : items) {
            if (textOf(in) == null) {
                log.warn("말이 빈 보정 전사 줄은 저장하지 않습니다 roomId={} seq={}", roomId, in.getSeq());
                continue;
            }
            if (!seen.add(in.getSeq())) {
                log.warn("순번이 겹친 보정 전사 줄은 처음 것만 저장합니다 roomId={} seq={}", roomId, in.getSeq());
                continue;
            }
            ExpInterviewUtterance u = new ExpInterviewUtterance();
            u.setInterviewSessionId(room.getId());
            u.setTranscriptSource(ExpInterviewUtterance.POST);
            u.setSequenceNumber(in.getSeq());
            u.stamp(SYSTEM, now);
            apply(u, in);
            keepKnownQuestion(u);
            utteranceRepository.save(u);
            after.add(same(u));
            saved++;
        }
        // 같은 글을 다시 받았으면 리포트 · 메일을 다시 만들지 않는다(받을 때마다 다시 만들면 같은 메일이 여러 번 나간다).
        // 다만 리포트가 실패로 끝나 있으면 다시 만든다(다시 만들 다른 계기가 없다)
        if (ExpInterviewSession.ENDED.equals(room.getSessionStatus())
                && (!after.equals(before) || reportWork.failed(room.getInterviewId()))) {
            reportWork.refined(room.getInterviewId());
        }
        return saved;
    }

    /** 두 말이 같은지 견줄 값(순번 · 화자 · 글 · 시각 · 질문). */
    private static String same(ExpInterviewUtterance u) {
        return u.getSequenceNumber() + "|" + u.getSpeaker() + "|" + u.getSpeakerMethod() + "|" + u.getRawText() + "|" + u.getRefinedText()
                + "|" + u.getStartOffsetMilliseconds() + "|" + u.getEndOffsetMilliseconds() + "|" + u.getQuestionId();
    }

    /**
     * 꼬리 질문 추천 저장. 준비된 질문을 추천한 것(PREPARED)은 메인 면접위원 목록의 예상 꼬리 질문을 가리킨다:
     * Agent 가 보낸 질문 ID(preparedQuestionId. 2026-12-24)로 먼저 찾고, 없으면 글이 같은 것. 둘 다 없으면 ANSWER 로 남긴다.
     */
    @Transactional
    public int saveFollowUps(String roomId, Integer basedOnSeq, List<FollowUpInput> items, String model) {
        ExpInterviewSession room = access.requireRoom(roomId);
        ExpRoomAccess.Interview iv = interviewOf(room);
        access.lock(iv.key()); // 같은 추천을 겹쳐 받아도 한 줄
        List<ExpQuestion> mainList = roomQuestions.questionsOf(roomQuestions.setOf(iv, room.getMainInterviewerId()));
        Set<String> knownQuestions = new HashSet<String>();
        for (ExpQuestion q : mainList) {
            knownQuestions.add(q.getId());
        }
        // 그 말과, 그 말까지에서 마지막으로 물은 질문
        String utteranceId = null;
        String parent = null;
        for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(),
                ExpInterviewUtterance.LIVE)) {
            if (basedOnSeq == null || u.getSequenceNumber().intValue() > basedOnSeq.intValue()) {
                break;
            }
            if (u.getSequenceNumber().intValue() == basedOnSeq.intValue()) {
                utteranceId = u.getId();
            }
            if (u.getQuestionId() != null && knownQuestions.contains(u.getQuestionId())) {
                parent = u.getQuestionId();
            }
        }
        LocalDateTime now = Times.now();
        int saved = 0;
        for (FollowUpInput in : items) {
            String clientKey = in.getClientId() == null ? null : cut(in.getClientId(), 50);
            if (clientKey != null && recommendationRepository.existsByInterviewSessionIdAndAgentRecommendationKey(room.getId(), clientKey)) {
                continue; // Agent 가 같은 추천을 다시 보냈다(이미 저장했다)
            }
            ExpFollowUpRecommendation r = new ExpFollowUpRecommendation();
            r.setInterviewSessionId(room.getId());
            r.setUtteranceId(utteranceId);
            ExpQuestion prepared = null;
            if ("PREPARED".equals(in.getOrigin())) {
                for (ExpQuestion q : mainList) {
                    if (q.getParentQuestionId() != null && q.getId().equals(in.getPreparedQuestionId())) {
                        prepared = q;
                    }
                }
                for (ExpQuestion q : mainList) {
                    if (prepared == null && q.getParentQuestionId() != null && q.getQuestionText().equals(in.getText())) {
                        prepared = q;
                    }
                }
            }
            // 미리 만든 추천은 그 예상 꼬리 질문의 부모 질문에 잇는다(물은 말이 아직 저장되지 않았어도 안다)
            r.setQuestionId(prepared == null ? parent : prepared.getParentQuestionId());
            r.setOriginKind(prepared == null ? ExpFollowUpRecommendation.ANSWER : ExpFollowUpRecommendation.PREPARED);
            r.setPreparedQuestionId(prepared == null ? null : prepared.getId());
            r.setRecommendationText(cut(in.getText(), 1000));
            r.setRationale(in.getRationale() == null ? null : cut(in.getRationale(), 500));
            r.setAgentRecommendationKey(clientKey);
            r.setAiModelName(model == null || model.trim().isEmpty() ? null : cut(model.trim(), 100));
            r.setPromptVersion(prepared == null ? PROMPT_FOLLOW_UP : null); // 미리 만든 추천은 지시문으로 만든 것이 아니다
            r.stamp(SYSTEM, now);
            recommendationRepository.saveAndFlush(r); // 같은 묶음 안의 같은 키도 위의 확인에 걸리게
            saved++;
        }
        return saved;
    }

    /**
     * 방에서 일어난 일. QUESTION_ASKED 는 메인 면접위원의 물었음으로 남긴다. 그 밖은 로그를 남긴다.
     * POST_STT_FAILED 의 willRetry 가 false 면 다시 받아 적은 말이 오지 않는다: 받아 적은 말로 만든 리포트로 메일을 보낸다(2026-12-24).
     */
    @Transactional
    public void event(String roomId, String type, String message, JsonNode data) {
        ExpInterviewSession room = access.requireRoom(roomId);
        if ("QUESTION_ASKED".equals(type) && data != null && data.hasNonNull("questionId")) {
            autoMark(room, data.get("questionId").asText(), data.hasNonNull("seq") ? Integer.valueOf(data.get("seq").asInt()) : null);
            return;
        }
        log.info("면접 방의 일 roomId={} type={} message={}", roomId, type, message == null ? "" : cut(message, 200));
        if ("POST_STT_FAILED".equals(type) && data != null && data.path("willRetry").isBoolean() && !data.path("willRetry").asBoolean()) {
            access.lock(room.getInterviewId()); // 늦게 온 다시 받아 적은 말(replaceRefined)과 겹쳐도 한 줄
            if (sessionRepository.countRefined(room.getId()) == 0) {
                reportWork.noRefined(room.getInterviewId());
            }
        }
    }

    /**
     * 받아 적은 말이 질문과 맞으면 메인 면접위원의 물었음으로 표시한다(메인이 없으면 하지 않는다).
     * 표시는 준비된 질문(EQI)이나 이 방의 꼬리 질문 추천(EFR)만 가리킨다(설계의 참조). 모르는 ID 는 버린다.
     */
    private void autoMark(ExpInterviewSession room, String questionId, Integer seq) {
        String main = room.getMainInterviewerId();
        if (questionId == null || questionId.isEmpty() || main == null) {
            return;
        }
        ExpFollowUpRecommendation rec = recommendationRepository.findById(questionId).orElse(null);
        boolean recommendation = rec != null && room.getId().equals(rec.getInterviewSessionId());
        if (!recommendation && !roomQuestions.isQuestion(questionId)) {
            log.info("모르는 질문 ID 라 물었음으로 표시하지 않습니다 roomId={} questionId={}", room.getId(), cut(questionId, 30));
            return;
        }
        access.lock(room.getInterviewId()); // 사람이 누른 표시와 겹쳐도 한 줄
        roomService.mark(recommendation ? null : questionId, recommendation ? questionId : null, main, true, seq, room);
    }

    /** 받아 적은 말의 question_id 칸은 준비된 질문(EQI)만 가리킨다(설계의 참조). 채택한 추천(EFR) · 모르는 ID 면 비운다(물었음 표시는 따로 남는다). */
    private void keepKnownQuestion(ExpInterviewUtterance u) {
        if (u.getQuestionId() != null && !roomQuestions.isQuestion(u.getQuestionId())) {
            u.setQuestionId(null);
        }
    }

    /** 설계의 CHECK 가 받는 화자 값(SPEAKER 값). */
    private static final Set<String> SPEAKERS = new HashSet<String>(java.util.Arrays.asList("INTERVIEWER", "CANDIDATE", "UNKNOWN"));
    /** 설계의 CHECK 가 받는 화자 판정 방법(SPEAKER_METHOD 값). 판정하지 못함(NONE)은 비운다. */
    private static final Set<String> SPEAKER_METHODS = new HashSet<String>(
            java.util.Arrays.asList("MANUAL", "QUESTION_MATCH", "RULE", "LLM", "CHANNEL"));

    /**
     * 저장할 원문: rawText, 비어 있으면 refinedText(원문 칸은 비지 않는다). 둘 다 비어 있으면(빈칸뿐이어도) null 이고 그 줄은 저장하지 않는다.
     * 엔티티에 nullable = false 를 걸지 않고 여기서 거른다: Oracle 은 빈 글을 NULL 로 본다(AGENTS.md 2장).
     */
    static String textOf(UtteranceInput in) {
        String raw = in.getRawText() == null || in.getRawText().trim().isEmpty() ? in.getRefinedText() : in.getRawText();
        return raw == null || raw.trim().isEmpty() ? null : cut(raw, 1000);
    }

    /** 표가 받는 화자 값으로 맞춘다: 모르는 값은 UNKNOWN(판정하지 못함)으로 두고 로그를 남긴다. 묶음 전체를 거절하면 다른 말까지 잃는다. */
    static String speakerOf(String speaker) {
        if (speaker == null || speaker.isEmpty()) {
            return "UNKNOWN";
        }
        if (!SPEAKERS.contains(speaker)) {
            log.warn("모르는 화자 값이라 UNKNOWN 으로 저장합니다: {}", cut(speaker, 30));
            return "UNKNOWN";
        }
        return speaker;
    }

    /** 표가 받는 판정 방법으로 맞춘다: NONE · 모르는 값은 비운다(모르는 값은 로그를 남긴다). */
    static String speakerMethodOf(String method) {
        if (method == null || method.isEmpty() || "NONE".equals(method)) {
            return null;
        }
        if (!SPEAKER_METHODS.contains(method)) {
            log.warn("모르는 화자 판정 방법이라 비워서 저장합니다: {}", cut(method, 30));
            return null;
        }
        return method;
    }

    private static void apply(ExpInterviewUtterance u, UtteranceInput in) {
        if (longer(in.getRawText(), 1000) || longer(in.getRefinedText(), 1000)) {
            // Agent 는 900자쯤에서 말을 나눠 보낸다(2026-12-24). 그래도 넘으면 뒤가 사라지므로 알 수 있게 남긴다(내용은 적지 않는다)
            log.warn("받아 적은 말이 1,000자를 넘어 뒤를 잘랐습니다 seq={} 원문={}자 다듬은 글={}자", in.getSeq(),
                    in.getRawText() == null ? 0 : in.getRawText().length(), in.getRefinedText() == null ? 0 : in.getRefinedText().length());
        }
        u.setSpeaker(speakerOf(in.getSpeaker()));
        u.setSpeakerMethod(speakerMethodOf(in.getSpeakerMethod()));
        u.setRawText(textOf(in));
        u.setRefinedText(cut(in.getRefinedText(), 1000));
        u.setStartOffsetMilliseconds(in.getStartMs());
        u.setEndOffsetMilliseconds(in.getEndMs());
        u.setQuestionId(in.getMatchedQuestionId() == null || in.getMatchedQuestionId().isEmpty() ? null : cut(in.getMatchedQuestionId(), 20));
    }

    private static boolean longer(String s, int max) {
        return s != null && s.length() > max;
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
