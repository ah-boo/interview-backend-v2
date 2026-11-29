package com.interview.myquestion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.AgentClient;
import com.interview.agent.AgentException;
import com.interview.agent.dto.AgentDtos;
import com.interview.auth.CurrentUser;
import com.interview.briefing.BriefingService;
import com.interview.common.ApiException;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.persona.Persona;
import com.interview.persona.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원마다 다시 만든 질문(내 화면에만 쓰는 질문). 신입 조 면접과 경력 면접 전 화면이 같이 쓴다.
 *
 * 다시 만들기는 화면이 응답으로 새 질문을 바로 받으므로 **요청 안에서 Agent 를 부른다**(AGENTS.md 5장 5번의 예외).
 * 그래서 이 클래스의 메서드에는 트랜잭션을 걸지 않는다: Agent 호출은 트랜잭션 밖이고, 저장(repository.save)만 짧은 트랜잭션이다.
 *
 * Agent 요청은 기존 사전 리포트 요청(BriefingRequest)에 parts=QUESTIONS 와 고른 페르소나를 넣은 것이다.
 * 다시 만드는 이유 코드와 적은 글은 저장만 한다. BriefingRequest 에 그것을 실을 칸이 없어 Agent 로는 가지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MyQuestionService {

    /** 질문을 다시 만드는 이유(화면의 이름은 프런트의 REGEN_REASON). */
    public static final List<String> REASONS = Collections
            .unmodifiableList(Arrays.asList("NOT_FIT", "TOO_GENERAL", "ALREADY_KNOWN", "GO_DEEPER", "TONE"));
    private static final int NOTE_MAX = 200;

    private final MyQuestionSetRepository repository;
    private final BriefingService briefingService;
    private final PersonaService personaService;
    private final AgentClient agentClient;

    /** 내가 다시 만든 것. 없으면 null. */
    public MyQuestionSet find(Long interviewId, Long userId) {
        if (interviewId == null || userId == null) {
            return null;
        }
        return repository.findByInterviewIdAndUserId(interviewId, userId).orElse(null);
    }

    /** 여러 면접에서 내가 다시 만든 것(면접 id → 기록). */
    public Map<Long, MyQuestionSet> findMine(Long userId, Collection<Long> interviewIds) {
        Map<Long, MyQuestionSet> out = new HashMap<Long, MyQuestionSet>();
        for (List<Long> chunk : Chunks.of(new ArrayList<Long>(interviewIds))) {
            for (MyQuestionSet s : repository.findByUserIdAndInterviewIdIn(userId, chunk)) {
                out.put(s.getInterviewId(), s);
            }
        }
        return out;
    }

    /**
     * 그 면접의 질문을 나만 다시 만든다. body: { personaId(없으면 페르소나 없이), reasons[], note }.
     * maxQuestions: 그 에이전트의 최대 질문 수. followUps: 질문마다 예상 꼬리 질문 수(null 이면 기존 요청이 정한 대로).
     * idPrefix: 질문 id 의 앞부분(에이전트 번호). 화면이 "물었음" 표시를 질문 id 로 구분한다.
     * 쓸 수 없는 페르소나면 400 PERSONA_NOT_AVAILABLE, Agent 가 만들지 못하면 502 REGEN_FAILED.
     */
    public MyQuestionSet regenerate(Long interviewId, CurrentUser user, JsonNode body, int maxQuestions, Integer followUps,
            String idPrefix) {
        Persona persona = null;
        JsonNode pid = body == null ? null : body.get("personaId");
        if (pid != null && !pid.isNull()) {
            try {
                persona = personaService.requireAvailable(pid.asLong());
            } catch (ApiException e) {
                throw ApiException.badRequest("PERSONA_NOT_AVAILABLE", "쓸 수 없는 페르소나입니다.");
            }
        }
        List<String> reasons = new ArrayList<String>();
        if (body != null && body.path("reasons").isArray()) {
            for (JsonNode r : body.path("reasons")) {
                if (REASONS.contains(r.asText()) && !reasons.contains(r.asText())) {
                    reasons.add(r.asText());
                }
            }
        }
        String note = body == null || body.path("note").isNull() ? "" : body.path("note").asText("").trim();
        if (note.length() > NOTE_MAX) {
            note = note.substring(0, NOTE_MAX);
        }

        AgentDtos.BriefingRequest request = briefingService.buildRequest(interviewId);
        request.setParts(Collections.singletonList("QUESTIONS"));
        // Agent 가 요약을 새로 만들지 않게 저장된 요약을 싣는다(모델 호출이 세 번에서 두 번으로 준다. 2026-11-29 검토 23번)
        request.setSummary(briefingService.summaryOf(interviewId));
        request.setPersona(BriefingService.personaPart(persona));
        int total = Math.max(1, maxQuestions);
        AgentDtos.QuestionCount base = request.getQuestionCount();
        int jdBase = base == null ? 1 : base.getJd();
        int resumeBase = base == null ? 1 : base.getResume();
        int jd = total * jdBase / Math.max(1, jdBase + resumeBase);
        request.setQuestionCount(new AgentDtos.QuestionCount(jd, total - jd));
        if (followUps != null) {
            request.setPredictedFollowUps(Math.max(0, followUps));
        }
        AgentDtos.BriefingResponse response;
        try {
            response = agentClient.createBriefing(request);
        } catch (AgentException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }

        MyQuestionSet set = find(interviewId, user.getId());
        if (set == null) {
            set = new MyQuestionSet();
            set.setInterviewId(interviewId);
            set.setUserId(user.getId());
        }
        int round = set.getRound() + 1;
        ArrayNode questions = Json.array();
        if (response != null && response.getQuestions() != null) {
            for (AgentDtos.GeneratedQuestion g : response.getQuestions()) {
                if (g.getText() == null || g.getText().trim().isEmpty()) {
                    continue;
                }
                if (questions.size() >= total) {
                    break;
                }
                int order = questions.size() + 1;
                ObjectNode q = questions.addObject();
                q.put("id", idPrefix + "-r" + round + "-" + order);
                q.put("order", order);
                q.put("text", g.getText().trim());
                ArrayNode fs = q.putArray("followUps");
                if (g.getFollowUps() != null) {
                    for (String f : g.getFollowUps()) {
                        if (f != null && !f.trim().isEmpty()) {
                            fs.add(f.trim());
                        }
                    }
                }
                q.put("typeName", g.getCategory() == null ? "" : g.getCategory());
                q.put("priority", order);
                q.putArray("basis");
                q.put("fallback", g.isFallback());
            }
        }
        if (questions.size() == 0) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "AI가 질문을 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        set.setPersonaId(persona == null ? null : persona.getId());
        set.setReasons(reasons);
        set.setNote(note.isEmpty() ? null : note);
        set.setRound(round);
        set.setCreatedAt(Times.now());
        set.setQuestions(questions);
        return repository.save(set);
    }

    /** 다시 만든 것을 버린다(처음 질문으로). 없으면 아무 일도 하지 않는다. */
    public void reset(Long interviewId, Long userId) {
        MyQuestionSet set = find(interviewId, userId);
        if (set != null) {
            repository.delete(set);
        }
    }

    /** 다시 만들 때 고른 페르소나(지금도 쓸 수 있을 때만). 없거나 꺼졌으면 null. */
    public Persona personaOf(MyQuestionSet set) {
        if (set == null || set.getPersonaId() == null) {
            return null;
        }
        try {
            return personaService.requireAvailable(set.getPersonaId());
        } catch (ApiException e) {
            return null;
        }
    }

    /** 화면의 regen: { personaId, personaName, personaTone, reasons[], note, at, round }. 다시 만들지 않았으면 null. */
    public ObjectNode regenView(MyQuestionSet set) {
        if (set == null) {
            return null;
        }
        Persona persona = personaOf(set);
        ObjectNode o = Json.object();
        if (persona == null) {
            o.putNull("personaId");
        } else {
            o.put("personaId", persona.getId());
        }
        o.put("personaName", persona == null ? "" : persona.getName());
        o.put("personaTone", persona == null || persona.getTone() == null ? PersonaService.DEFAULT_TONE : persona.getTone());
        ArrayNode rs = o.putArray("reasons");
        if (set.getReasons() != null) {
            for (String r : set.getReasons()) {
                rs.add(r);
            }
        }
        o.put("note", set.getNote() == null ? "" : set.getNote());
        o.put("at", Times.toOffset(set.getCreatedAt()).toString());
        o.put("round", set.getRound());
        return o;
    }

    /** 화면의 페르소나 한 줄: { id, name, tone }. 없으면 null. */
    public static ObjectNode personaView(Persona p) {
        if (p == null) {
            return null;
        }
        ObjectNode o = Json.object();
        o.put("id", p.getId());
        o.put("name", p.getName());
        o.put("tone", p.getTone() == null ? PersonaService.DEFAULT_TONE : p.getTone());
        return o;
    }
}
