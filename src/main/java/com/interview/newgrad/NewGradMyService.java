package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.persona.PersonaParts;
import com.interview.persona.Persona;
import com.interview.persona.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 신입(API 명세의 "면접위원" 장. 제안): 내가 평가위원으로 들어 있는 조, 조의 지원자마다 사전 리포트와 질문.
 * - 진행 중(OPEN)인 채용 시즌의 조만 본다. 목록은 그런 시즌을 모두 훑고, 조 하나는 시즌 · 면접 종류 · 조 코드로 가린다
 *   (인성 A1 과 직무 A1 은 다른 조다). 준비 중 · 마감 · 지운 시즌이면 404 SEASON_NOT_OPEN.
 * - 조 면접에서는 그 조의 면접 종류의 질문만 준다(인성 조에서는 인성 면접, 직무 조에서는 직무 면접).
 * - 로그인한 사람의 사번이 그 조의 면접위원 줄에 있어야 한다. 아니면 404 GROUP_NOT_FOUND(관리자도 같다).
 * - 질문은 관리자 화면(신입 > 지원자 · 질문)의 생성 결과와 같은 것이다(기본 질문 묶음). 내가 다시 만들었으면 내 질문 묶음
 *   (`new_grad_question_set` 의 만든 쪽 INTERVIEWER · 내 사번)의 질문과 기록(regen)을 준다.
 * - 다시 만들기 · 처음 질문으로는 면접일이 지난 조에서 할 수 없다(409 GROUP_CLOSED).
 * - 물었음 표시(2026-12-05): 지금 내게 보이는 질문(내 묶음, 없으면 기본 묶음)에 나만의 표시를 한다({@link NewGradAskedMarks}).
 *   질문을 다시 만들거나 처음 질문으로 돌아가면 그때 보이던 질문에 한 내 표시를 지운다.
 * 다시 만들기는 요청 안에서 Agent 를 부른다({@link NewGradGeneration#generateForInterviewer}). 그래서 여기에 트랜잭션을 걸지 않는다.
 * 시즌 없는 앞 판의 경로는 없앴다(2026-12-05. 프런트가 시즌별 경로로 옮겼다). seasonId · type 이 null 인 갈래는 부르는 곳이 없다.
 */
@Service
@RequiredArgsConstructor
public class NewGradMyService {

    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final NewGradQuestions questions;
    private final NewGradQuestionSetRepository setRepository;
    private final NewGradGeneration generation;
    private final PersonaService personaService;
    private final NewGradQuestionRepository questionRepository;
    private final NewGradAskedMarks askedMarks;
    private final NewGradMyGroupList myGroupList;

    /** 내가 들어가는 조: 진행 중인 시즌 모두에서(날짜 → 시즌 → 면접 종류 → 조 코드 순. 날짜 없는 조는 맨 뒤). 조회 매퍼로 내 조만 읽는다. */
    public ObjectNode groups(CurrentUser user) {
        return myGroupList.groups(user);
    }

    /** 조 하나(내가 들어가는 조만). */
    public ObjectNode group(String seasonId, String type, String code, CurrentUser user) {
        NewGradRecruitment season = season(seasonId);
        // 조의 지원자 이름 · 지원부문만 쓰므로 좁은 칸만 읽는다(2026-12-07)
        return groupView(season, myGroup(store.scheduleSnapshot(season), type, code, user), true);
    }

    /** 그 시즌에서 지원자 한 명의 지원자 정보만 읽는다(면접 일정은 시즌 전체. 2026-12-07). */
    private NewGradStore.Snapshot one(NewGradRecruitment season, String applicantNo) {
        return store.snapshot(season, Collections.singletonList(applicantNo));
    }

    /** 면접위원이 볼 수 있는 시즌: 진행 중인 것만. 시즌 없는 앞 판의 경로(null)는 기본 시즌. */
    private NewGradRecruitment season(String seasonId) {
        if (seasonId == null) {
            return seasons.defaultSeason();
        }
        NewGradRecruitment season = seasons.find(seasonId);
        if (season == null || !NewGradRecruitment.OPEN.equals(season.getStatus())) {
            throw ApiException.notFound("SEASON_NOT_OPEN", "진행 중인 채용 시즌의 조가 아닙니다. 신입 면접 목록으로 돌아가 주세요.");
        }
        return season;
    }

    /** type 이 null 이면(앞 판의 경로) 면접 종류를 가리지 않고 조 코드가 같은 첫 조. */
    private static NewGradGroups.Group myGroup(NewGradStore.Snapshot data, String type, String code, CurrentUser user) {
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            if ((type == null || type.equals(g.kind)) && g.code.equals(code) && g.hasMember(user.getEmployeeNo())) {
                return g;
            }
        }
        throw ApiException.notFound("GROUP_NOT_FOUND", "내가 들어가는 조가 아닙니다.");
    }

    /**
     * { seasonId, seasonName, interviewType, interviewTypeName, groupCode, date, (locked), interviewers[{ employeeNo, name, department }],
     * applicants[{ order, applicantNo, name, … }] }
     */
    static ObjectNode groupView(NewGradRecruitment season, NewGradGroups.Group g, boolean withLocked) {
        ObjectNode o = Json.object();
        o.put("seasonId", season.getId());
        o.put("seasonName", season.getName());
        o.put("interviewType", g.kind);
        o.put("interviewTypeName", NewGradKinds.kindName(g.kind));
        o.put("groupCode", g.code);
        o.put("date", g.date);
        if (withLocked) {
            // locked: 면접일이 지난 조(면접일 다음 날부터). 볼 수만 있다
            o.put("locked", g.locked);
        }
        ArrayNode ms = o.putArray("interviewers");
        for (ObjectNode r : g.members) {
            ObjectNode m = ms.addObject();
            m.put("employeeNo", s(r, "employee_no"));
            m.put("name", s(r, "name"));
            m.put("department", s(r, "department"));
        }
        ArrayNode as = o.putArray("applicants");
        for (ObjectNode r : g.applicants) {
            as.add(applicantRef(r));
        }
        return o;
    }

    private static ObjectNode applicantRef(ObjectNode scheduleRow) {
        ObjectNode a = Json.object();
        a.put("order", n(scheduleRow, "order_no"));
        a.put("applicantNo", s(scheduleRow, "applicant_no"));
        a.put("name", s(scheduleRow, "name"));
        a.put("applyDivision", s(scheduleRow, "division"));
        a.put("jobCategory", s(scheduleRow, "job_category"));
        a.put("majorField", s(scheduleRow, "major_field"));
        return a;
    }

    /** 조 면접에서 지원자 한 명: { applicant, brief, interviews[{ interviewType, interviewTypeName, agent, questions, regen, note, defaultPersona }] } */
    public ObjectNode applicant(String seasonId, String type, String code, String applicantNo, CurrentUser user) {
        // 이 지원자의 것만 읽는다(2026-12-07. 지원자 정보는 그 지원자의 줄만, 조를 찾는 면접 일정은 시즌 전체)
        NewGradStore.Snapshot data = one(season(seasonId), applicantNo);
        return view(data, questions.context(data, Collections.singletonList(applicantNo)), myGroup(data, type, code, user), type != null,
                applicantNo, user);
    }

    private static ObjectNode scheduleRow(NewGradGroups.Group g, String applicantNo) {
        for (ObjectNode r : g.applicants) {
            if (s(r, "applicant_no").equals(applicantNo)) {
                return r;
            }
        }
        throw ApiException.notFound("GROUP_APPLICANT_NOT_FOUND", "이 조의 지원자가 아닙니다.");
    }

    /** 지원자 정보(기본사항)의 줄. 올라오지 않았으면 접수번호만 든 줄(유형은 공채로 본다). */
    private static ObjectNode infoRow(NewGradStore.Snapshot data, String applicantNo) {
        List<ObjectNode> basics = data.of(NewGradKinds.APPLICANT, applicantNo);
        if (!basics.isEmpty()) {
            return basics.get(0);
        }
        ObjectNode empty = Json.object();
        empty.put("applicant_no", applicantNo);
        return empty;
    }

    /** 그 지원자 × 그 에이전트에서 내가 다시 만든 묶음들(지우지 않은 것). */
    private List<NewGradQuestionSet> mySets(String recruitmentId, String applicantNo, String agentId, String employeeNo) {
        List<NewGradQuestionSet> mine = new ArrayList<NewGradQuestionSet>();
        if (recruitmentId == null || employeeNo == null) {
            return mine;
        }
        for (NewGradQuestionSet s : setRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(recruitmentId,
                Collections.singletonList(applicantNo))) {
            if (!s.isDefaultSet() && s.getAgentId().equals(agentId) && employeeNo.equals(s.getInterviewerEmployeeNumber())) {
                mine.add(s);
            }
        }
        return mine;
    }

    /**
     * 화면의 regen: { at, round, mains, follows, personaId, personaName, personaTone, reasons[], note }. 이유 · 메모는 새 표에 두지 않아 늘 비어 있다.
     * counts: { 다시 만든 질문 수, 따로 다시 만든 예상 꼬리 질문 수 }(2026-12-10). 페르소나 세 칸은 마지막으로 다시 만들 때 고른 것이다(화면은 질문마다의 것을 쓴다).
     */
    private ObjectNode regenView(NewGradQuestionSet my, int round, int[] counts) {
        Persona persona = null;
        if (my.getPersonaId() != null) {
            try {
                persona = personaService.requireAvailable(my.getPersonaId());
            } catch (ApiException e) {
                persona = null;
            }
        }
        ObjectNode o = Json.object();
        if (persona == null) {
            o.putNull("personaId");
            o.put("personaName", "");
            o.putNull("personaTone");
        } else {
            o.put("personaId", persona.getId());
            o.put("personaName", persona.getName());
            o.put("personaTone", persona.getTone());
        }
        o.putArray("reasons");
        o.put("note", "");
        o.put("at", my.getGeneratedAt() == null ? null : Times.toOffset(my.getGeneratedAt()).toString());
        o.put("round", round);
        o.put("mains", counts[0]);
        o.put("follows", counts[1]);
        return o;
    }

    /** 질문마다 붙일 페르소나를 찾는 것: 페르소나 ID → { id, name, tone }. 지금 쓰지 않거나 지운 페르소나는 null(요청 하나 안에서는 한 번만 읽는다). */
    private java.util.function.Function<String, ObjectNode> personaBriefs() {
        final Map<String, ObjectNode> seen = new HashMap<String, ObjectNode>();
        return new java.util.function.Function<String, ObjectNode>() {
            @Override
            public ObjectNode apply(String id) {
                if (!seen.containsKey(id)) {
                    ObjectNode brief = null;
                    try {
                        brief = PersonaParts.brief(personaService.requireAvailable(id));
                    } catch (ApiException e) {
                        brief = null;
                    }
                    seen.put(id, brief);
                }
                ObjectNode brief = seen.get(id);
                return brief == null ? null : brief.deepCopy();
            }
        };
    }

    /** kindOnly: 그 조의 면접 종류의 질문만 준다(시즌 있는 경로). 아니면 그 유형의 면접 종류 모두(앞 판의 경로). */
    private ObjectNode view(NewGradStore.Snapshot data, NewGradQuestions.Ctx ctx, NewGradGroups.Group g, boolean kindOnly, String applicantNo,
            CurrentUser user) {
        ObjectNode row = scheduleRow(g, applicantNo);
        ObjectNode info = infoRow(data, applicantNo);
        List<NewGradQuestions.QSet> sets = ctx.setsOf(info);

        ObjectNode out = Json.object();
        ObjectNode applicant = applicantRef(row);
        applicant.put("applicantType", NewGradCandidates.typeCode(info));
        applicant.put("finalEducation", s(info, "final_education"));
        out.set("applicant", applicant);
        out.set("brief", NewGradBrief.of(data, applicantNo, ctx.reportContent(applicantNo), ctx.blindedOf(applicantNo)));
        // 따로 고르지 않으면 쓰이는 페르소나: 기본 질문을 만들 때 쓰는 것(쓰는 페르소나 가운데 맨 앞)
        ObjectNode defaultPersona = PersonaParts.brief(personaService.resolver().defaultChoice());
        ArrayNode interviews = out.putArray("interviews");
        for (NewGradQuestions.QSet set : sets) {
            if (kindOnly && !set.agent.getInterviewType().equals(g.kind)) {
                continue;
            }
            ObjectNode o = interviews.addObject();
            o.put("interviewType", set.agent.getInterviewType());
            o.put("interviewTypeName", set.agent.getName());
            o.set("agent", NewGradQuestions.agentBrief(set.agent));
            o.set("defaultPersona", defaultPersona);
            // 그 면접 종류의 리포트(요약 + 확인할 점. 2026-12-14. API 명세 12.1)
            o.set("kindSummary", questions.kindSummary(set));
            NewGradQuestionSet my = null;
            int round = 0;
            for (NewGradQuestionSet s : mySets(data.recruitmentId(), applicantNo, set.agent.getId(), user.getEmployeeNo())) {
                if (s.isDone()) {
                    round++;
                }
                if (s.isCurrent()) {
                    my = s;
                }
            }
            if (my != null) {
                ArrayNode mine = questions.questions(my.getId());
                // 질문마다: 내가 다시 만든 것인가, 그때 고른 페르소나(2026-12-10)
                int[] counts = questions.markMine(mine, my.getId(), personaBriefs());
                o.set("questions", mine);
                o.set("regen", regenView(my, round, counts));
                o.put("note", "");
                continue;
            }
            // 기본 질문: 지금 쓰는 묶음의 것(다시 만드는 동안에도 앞의 질문이 보인다)
            ArrayNode qs = set.current == null ? Json.array() : questions.questions(set.current.getId());
            if (set.current != null) {
                // 기본 질문에는 내가 다시 만든 것이 없다(관리자가 고른 질문만 다시 만든 표시도 여기서는 뺀다)
                questions.markMine(qs, set.current.getId(), personaBriefs());
            }
            o.set("questions", qs);
            o.putNull("regen");
            // 질문이 없을 때의 까닭(만들기 전 · 실패 · 만드는 중)
            o.put("note", qs.size() > 0 ? "" : set.inFlight() ? "질문을 만드는 중입니다." : set.reason);
        }
        return out;
    }

    /**
     * 그 지원자의 질문을 나만 다시 만든다. body: { interviewType, questionIds[], personaId }(이유 · 메모는 2026-12-10 에 뺐다. 보내도 보지 않는다).
     * body 에 questionIds[] 가 있으면 지금 내게 보이는 질문 가운데 고른 것만 요청의 페르소나로(없으면 페르소나 없이) 다시 만든다(2026-12-10 바뀜.
     * 앞에는 지금 적용된 페르소나로 만들었다). 예상 꼬리 질문은 "질문 id#f순번"으로 고른다. 보이는 질문 · 꼬리 순번이 아닌 것이 있으면 409 QUESTION_CHANGED.
     * questionIds 가 없으면 모두 다시 만든다(화면은 쓰지 않는다).
     * 면접 종류를 고르지 않았거나 그 조의 면접 종류가 아니면 400 INTERVIEW_TYPE_INVALID, 만들 수 없는 면접 종류(꺼짐 · 맞는 면접 유형 없음 · 지원자 정보 없음)면 409 REGEN_NO_AGENT,
     * 쓸 수 없는 페르소나면 400 PERSONA_NOT_AVAILABLE, Agent 가 만들지 못하면 502 REGEN_FAILED(다시 시도하지 않는다. 앞의 질문이 그대로 쓰인다).
     */
    public ObjectNode regenerate(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradRecruitment season = season(seasonId);
        NewGradStore.Snapshot data = one(season, applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        NewGradGroups.Group g = myGroup(data, type, code, user);
        scheduleRow(g, applicantNo);
        if (g.locked) {
            throw ApiException.conflict("GROUP_CLOSED", "면접일이 지난 조에서는 질문을 다시 만들 수 없습니다.");
        }
        NewGradQuestions.QSet set = pick(ctx, data, type == null ? null : g.kind, applicantNo, body);
        if (set == null) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류를 골라 주세요.");
        }
        if (!set.agent.isEnabled() || set.type == null || data.of(NewGradKinds.APPLICANT, applicantNo).isEmpty()) {
            throw ApiException.conflict("REGEN_NO_AGENT", "질문을 만들 에이전트가 없습니다.");
        }
        String shownBefore = shownSetId(data, set, applicantNo, user);
        Set<String> picked = new LinkedHashSet<String>();
        JsonNode ids = body == null ? null : body.get("questionIds");
        if (ids != null && ids.isArray()) {
            for (JsonNode id : ids) {
                picked.add(id.asText(""));
            }
        }
        Persona persona = null;
        JsonNode pid = body == null ? null : body.get("personaId");
        if (pid != null && !pid.isNull() && !pid.asText("").isEmpty()) {
            try {
                persona = personaService.requireAvailable(pid.asText());
            } catch (ApiException e) {
                throw ApiException.badRequest("PERSONA_NOT_AVAILABLE", "쓸 수 없는 페르소나입니다.");
            }
        }
        if (!picked.isEmpty()) {
            return regeneratePicked(season, data, set, type, code, applicantNo, shownBefore, picked, persona == null ? null : persona.getId(), user);
        }
        // 조 면접 화면에는 실시간 꼬리 질문 추천이 없으므로 예상 꼬리 질문을 늘 함께 만든다(엔진이 에이전트의 설정대로 만든다)
        NewGradQuestionSet made = generation.generateForInterviewer(data.recruitmentId(), applicantNo, set.agent, user.getEmployeeNo(),
                persona == null ? null : persona.getId());
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        // 앞에 보이던 질문에 한 내 물었음 표시는 지운다(새 질문은 표시 없이 시작한다)
        dropAsked(shownBefore, user);
        NewGradStore.Snapshot fresh = one(season, applicantNo);
        return view(fresh, questions.context(fresh, Collections.singletonList(applicantNo)), myGroup(fresh, type, code, user), type != null,
                applicantNo, user);
    }

    /**
     * 고른 질문 · 예상 꼬리 질문("질문 id#f순번")만 고른 페르소나로(personaId. 없으면 페르소나 없이) 다시 만든다.
     * 그대로 둔 질문에 한 내 물었음 표시는 새 줄로 옮기고, 다시 만든 질문의 표시는 지운다.
     */
    private ObjectNode regeneratePicked(NewGradRecruitment season, NewGradStore.Snapshot data, NewGradQuestions.QSet set, String type, String code,
            String applicantNo, String shownBefore, Set<String> picked, String personaId, CurrentUser user) {
        if (shownBefore == null || !questions.validPicks(shownBefore, picked)) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        Map<String, List<String>> shown = shownQuestions(shownBefore);
        NewGradQuestionSet made = generation.generateForInterviewer(data.recruitmentId(), applicantNo, set.agent, user.getEmployeeNo(), personaId,
                shownBefore, picked);
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        List<String> before = new ArrayList<String>();
        for (Map.Entry<String, List<String>> e : shown.entrySet()) {
            before.add(e.getKey());
            before.addAll(e.getValue());
        }
        Set<String> marked = askedMarks.marked(user.getEmployeeNo(), before);
        List<String> carry = new ArrayList<String>();
        Map<String, String> copies = new HashMap<String, String>();
        for (List<String> chunk : com.interview.common.Chunks.of(Collections.singletonList(made.getId()))) {
            for (NewGradQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(chunk)) {
                if (q.getCopiedFromQuestionId() != null) {
                    copies.put(q.getCopiedFromQuestionId(), q.getId());
                }
            }
        }
        for (String old : marked) {
            if (copies.containsKey(old)) {
                carry.add(copies.get(old));
            }
        }
        askedMarks.change(user.getEmployeeNo(), carry, before);
        NewGradStore.Snapshot fresh = one(season, applicantNo);
        return view(fresh, questions.context(fresh, Collections.singletonList(applicantNo)), myGroup(fresh, type, code, user), type != null,
                applicantNo, user);
    }

    /** 다시 만든 것을 내려놓고 처음 질문으로 돌아간다(다시 만든 묶음은 지난 줄로 남는다). body: { interviewType } */
    public ObjectNode reset(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = one(season(seasonId), applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        NewGradGroups.Group g = myGroup(data, type, code, user);
        scheduleRow(g, applicantNo);
        if (g.locked) {
            throw ApiException.conflict("GROUP_CLOSED", "면접일이 지난 조에서는 질문을 바꿀 수 없습니다.");
        }
        NewGradQuestions.QSet set = pick(ctx, data, type == null ? null : g.kind, applicantNo, body);
        if (set != null && data.recruitmentId() != null && user.getEmployeeNo() != null) {
            // 내 묶음의 질문에 한 물었음 표시를 먼저 지운다(기본 질문에 해 둔 표시는 다시 만들 때 이미 지웠다)
            for (NewGradQuestionSet s : mySets(data.recruitmentId(), applicantNo, set.agent.getId(), user.getEmployeeNo())) {
                dropAsked(s.getId(), user);
            }
            generation.retireInterviewerSets(data.recruitmentId(), applicantNo, set.agent.getId(), user.getEmployeeNo());
        }
        return view(data, ctx, g, type != null, applicantNo, user);
    }

    // ---- 물었음 표시(2026-12-05. API 명세 12.1) ----

    /** 그 조에서 내가 해 둔 표시: { items: { 접수번호: ["질문 id", "질문 id#꼬리 순번"] } }. 표시가 없는 지원자는 뺀다. */
    public ObjectNode asked(String seasonId, String type, String code, CurrentUser user) {
        // 지원자는 좁은 칸만 읽는다(2026-12-07. 유형 · 접수번호만 쓴다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(season(seasonId));
        return askedView(data, myGroup(data, type, code, user), user);
    }

    /**
     * 표시 하나를 켜고 끈다. body: { interviewType, questionId, followUp(예상 꼬리 질문이면 0부터의 순번, 질문이면 null), asked }.
     * 꼬리 질문을 켜면 위 질문도 켜고, 질문을 끄면 그 꼬리 질문도 끈다. 지금 내게 보이는 질문이 아니면 409 QUESTION_CHANGED.
     * 면접일이 지난 조에서도 된다(질문을 바꾸는 것만 막는다).
     */
    public ObjectNode markAsked(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = one(season(seasonId), applicantNo);
        NewGradGroups.Group g = myGroup(data, type, code, user);
        scheduleRow(g, applicantNo);
        String kind = body == null ? "" : body.path("interviewType").asText("");
        if (!kind.isEmpty() && !kind.equals(g.kind)) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류를 골라 주세요.");
        }
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        Map<String, List<String>> shown = shownQuestions(shownSetId(data, kindSet(ctx, data, g.kind, applicantNo), applicantNo, user));
        String questionId = body == null ? "" : body.path("questionId").asText("");
        List<String> followUps = shown.get(questionId);
        JsonNode fu = body == null ? null : body.get("followUp");
        int index = fu == null || fu.isNull() ? -1 : fu.asInt(-2);
        if (followUps == null || index < -1 || index >= followUps.size()) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        boolean on = body.path("asked").asBoolean(false);
        List<String> turnOn = new ArrayList<String>();
        List<String> turnOff = new ArrayList<String>();
        if (index < 0) {
            if (on) {
                turnOn.add(questionId);
            } else {
                turnOff.add(questionId);
                turnOff.addAll(followUps);
            }
        } else if (on) {
            turnOn.add(questionId);
            turnOn.add(followUps.get(index));
        } else {
            turnOff.add(followUps.get(index));
        }
        askedMarks.change(user.getEmployeeNo(), turnOn, turnOff);
        return askedView(data, g, user);
    }

    private ObjectNode askedView(NewGradStore.Snapshot data, NewGradGroups.Group g, CurrentUser user) {
        List<String> applicantNos = new ArrayList<String>();
        for (ObjectNode r : g.applicants) {
            applicantNos.add(s(r, "applicant_no"));
        }
        NewGradQuestions.Ctx ctx = questions.context(data, applicantNos);
        ObjectNode out = Json.object();
        ObjectNode items = out.putObject("items");
        for (String applicantNo : applicantNos) {
            Map<String, List<String>> shown = shownQuestions(shownSetId(data, kindSet(ctx, data, g.kind, applicantNo), applicantNo, user));
            List<String> ids = new ArrayList<String>();
            for (Map.Entry<String, List<String>> e : shown.entrySet()) {
                ids.add(e.getKey());
                ids.addAll(e.getValue());
            }
            Set<String> marked = askedMarks.marked(user.getEmployeeNo(), ids);
            if (marked.isEmpty()) {
                continue;
            }
            ArrayNode keys = items.putArray(applicantNo);
            for (Map.Entry<String, List<String>> e : shown.entrySet()) {
                if (marked.contains(e.getKey())) {
                    keys.add(e.getKey());
                }
                for (int i = 0; i < e.getValue().size(); i++) {
                    if (marked.contains(e.getValue().get(i))) {
                        keys.add(e.getKey() + "#" + i);
                    }
                }
            }
        }
        return out;
    }

    /** 그 지원자의 그 면접 종류의 묶음(그 유형에 그 면접 종류가 없으면 null). */
    private static NewGradQuestions.QSet kindSet(NewGradQuestions.Ctx ctx, NewGradStore.Snapshot data, String kind, String applicantNo) {
        for (NewGradQuestions.QSet set : ctx.setsOf(infoRow(data, applicantNo))) {
            if (set.agent.getInterviewType().equals(kind)) {
                return set;
            }
        }
        return null;
    }

    /** 지금 내게 보이는 질문의 묶음 ID: 내가 다시 만든 지금 묶음, 없으면 기본 질문의 지금 묶음(view 와 같은 규칙). 없으면 null. */
    private String shownSetId(NewGradStore.Snapshot data, NewGradQuestions.QSet set, String applicantNo, CurrentUser user) {
        if (set == null) {
            return null;
        }
        for (NewGradQuestionSet s : mySets(data.recruitmentId(), applicantNo, set.agent.getId(), user.getEmployeeNo())) {
            if (s.isCurrent()) {
                return s.getId();
            }
        }
        return set.current == null ? null : set.current.getId();
    }

    /** 그 묶음의 준비된 질문 ID → 그 질문의 예상 꼬리 질문 ID(순서대로. 화면의 followUps[] 와 같은 순서). */
    private Map<String, List<String>> shownQuestions(String questionSetId) {
        Map<String, List<String>> out = new LinkedHashMap<String, List<String>>();
        if (questionSetId == null) {
            return out;
        }
        List<NewGradQuestion> all = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId)));
        Collections.sort(all, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() == null) {
                out.put(q.getId(), new ArrayList<String>());
            }
        }
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() != null && out.containsKey(q.getParentQuestionId())) {
                out.get(q.getParentQuestionId()).add(q.getId());
            }
        }
        return out;
    }

    /** 그 묶음의 질문에 한 내 표시를 지운다. */
    private void dropAsked(String questionSetId, CurrentUser user) {
        List<String> ids = new ArrayList<String>();
        for (Map.Entry<String, List<String>> e : shownQuestions(questionSetId).entrySet()) {
            ids.add(e.getKey());
            ids.addAll(e.getValue());
        }
        askedMarks.drop(user.getEmployeeNo(), ids);
    }

    /**
     * 요청이 고른 면접 종류의 묶음. groupKind(시즌 있는 경로의 그 조의 면접 종류)가 있으면 그 면접 종류만 된다:
     * 요청에 면접 종류가 없으면 그 조의 것으로 보고, 다른 면접 종류를 고르면 null 이다.
     */
    private static NewGradQuestions.QSet pick(NewGradQuestions.Ctx ctx, NewGradStore.Snapshot data, String groupKind, String applicantNo,
            JsonNode body) {
        String type = body == null ? "" : body.path("interviewType").asText("");
        if (groupKind != null) {
            if (type.isEmpty()) {
                type = groupKind;
            } else if (!type.equals(groupKind)) {
                return null;
            }
        }
        for (NewGradQuestions.QSet set : ctx.setsOf(infoRow(data, applicantNo))) {
            if (set.agent.getInterviewType().equals(type)) {
                return set;
            }
        }
        return null;
    }
}
