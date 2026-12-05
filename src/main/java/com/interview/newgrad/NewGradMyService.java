package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.myquestion.MyQuestionService;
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

    /** 내가 들어가는 조: 진행 중인 시즌 모두에서(날짜 → 시즌 → 면접 종류 → 조 코드 순. 날짜 없는 조는 맨 뒤). */
    public ObjectNode groups(CurrentUser user) {
        List<ObjectNode> found = new ArrayList<ObjectNode>();
        for (NewGradRecruitment season : seasons.inProgress()) {
            for (NewGradGroups.Group g : NewGradGroups.of(store.snapshot(season))) {
                if (g.hasMember(user.getEmployeeNo())) {
                    found.add(groupView(season, g, false));
                }
            }
        }
        // 시즌 안에서는 이미 날짜 → 면접 종류 → 조 코드 순이다. 날짜로만 다시 견준다(같은 날은 넣은 순서 그대로)
        Collections.sort(found, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode a, ObjectNode b) {
                return dateKey(a).compareTo(dateKey(b));
            }
        });
        ObjectNode out = Json.object();
        out.putArray("items").addAll(found);
        return out;
    }

    private static String dateKey(ObjectNode group) {
        return group.path("date").isNull() || group.path("date").asText("").isEmpty() ? "9" : group.path("date").asText();
    }

    /** 조 하나(내가 들어가는 조만). */
    public ObjectNode group(String seasonId, String type, String code, CurrentUser user) {
        NewGradRecruitment season = season(seasonId);
        return groupView(season, myGroup(store.snapshot(season), type, code, user), true);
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
    private static ObjectNode groupView(NewGradRecruitment season, NewGradGroups.Group g, boolean withLocked) {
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
        NewGradStore.Snapshot data = store.snapshot(season(seasonId));
        // 이 지원자의 것만 읽는다(채용 전체를 읽지 않는다)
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

    /** 화면의 regen: { personaId, personaName, personaTone, reasons[], note, at, round }. 이유 · 메모는 새 표에 두지 않아 늘 비어 있다. */
    private ObjectNode regenView(NewGradQuestionSet my, int round) {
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
        return o;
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
        ObjectNode defaultPersona = MyQuestionService.personaView(personaService.resolver().defaultChoice());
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
                o.set("questions", questions.questions(my.getId()));
                o.set("regen", regenView(my, round));
                o.put("note", "");
                continue;
            }
            // 기본 질문: 지금 쓰는 묶음의 것(다시 만드는 동안에도 앞의 질문이 보인다)
            ArrayNode qs = set.current == null ? Json.array() : questions.questions(set.current.getId());
            o.set("questions", qs);
            o.putNull("regen");
            // 질문이 없을 때의 까닭(만들기 전 · 실패 · 만드는 중)
            o.put("note", qs.size() > 0 ? "" : set.inFlight() ? "질문을 만드는 중입니다." : set.reason);
        }
        return out;
    }

    /**
     * 그 지원자의 질문을 나만 다시 만든다. body: { interviewType, personaId, reasons[], note }(이유 · 메모는 받기만 하고 두지 않는다).
     * 면접 종류를 고르지 않았거나 그 조의 면접 종류가 아니면 400 INTERVIEW_TYPE_INVALID, 만들 수 없는 면접 종류(꺼짐 · 맞는 면접 유형 없음 · 지원자 정보 없음)면 409 REGEN_NO_AGENT,
     * 쓸 수 없는 페르소나면 400 PERSONA_NOT_AVAILABLE, Agent 가 만들지 못하면 502 REGEN_FAILED(다시 시도하지 않는다. 앞의 질문이 그대로 쓰인다).
     */
    public ObjectNode regenerate(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradRecruitment season = season(seasonId);
        NewGradStore.Snapshot data = store.snapshot(season);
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
        Persona persona = null;
        JsonNode pid = body == null ? null : body.get("personaId");
        if (pid != null && !pid.isNull()) {
            try {
                persona = personaService.requireAvailable(pid.asText());
            } catch (ApiException e) {
                throw ApiException.badRequest("PERSONA_NOT_AVAILABLE", "쓸 수 없는 페르소나입니다.");
            }
        }
        // 조 면접 화면에는 실시간 꼬리 질문 추천이 없으므로 예상 꼬리 질문을 늘 함께 만든다(엔진이 에이전트의 설정대로 만든다)
        NewGradQuestionSet made = generation.generateForInterviewer(data.recruitmentId(), applicantNo, set.agent, user.getEmployeeNo(),
                persona == null ? null : persona.getId());
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        NewGradStore.Snapshot fresh = store.snapshot(season);
        return view(fresh, questions.context(fresh, Collections.singletonList(applicantNo)), myGroup(fresh, type, code, user), type != null,
                applicantNo, user);
    }

    /** 다시 만든 것을 버리고 처음 질문으로 돌아간다. body: { interviewType } */
    public ObjectNode reset(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot(season(seasonId));
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        NewGradGroups.Group g = myGroup(data, type, code, user);
        scheduleRow(g, applicantNo);
        if (g.locked) {
            throw ApiException.conflict("GROUP_CLOSED", "면접일이 지난 조에서는 질문을 바꿀 수 없습니다.");
        }
        NewGradQuestions.QSet set = pick(ctx, data, type == null ? null : g.kind, applicantNo, body);
        if (set != null && data.recruitmentId() != null && user.getEmployeeNo() != null) {
            generation.removeInterviewerSets(data.recruitmentId(), applicantNo, set.agent.getId(), user.getEmployeeNo());
        }
        return view(data, ctx, g, type != null, applicantNo, user);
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
