package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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
import com.interview.persona.Persona;
import com.interview.persona.PersonaParts;
import com.interview.persona.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 경력(API 명세의 "면접위원" 장. 제안): 내가 면접위원인 면접, 면접 하나의 사전 리포트와 준비된 질문, 끝난 뒤의 AI 리포트.
 * - 로그인한 사람의 사번이 가져온 일정의 면접위원에 있어야 한다. 아니면 404 MY_INTERVIEW_NOT_FOUND(관리자도 같다).
 * - 면접은 면접 키(EIV…)로 가리킨다. 면접 방 · 내 메모 · 질문 API 가 같은 키를 쓴다.
 * - 사전 리포트는 그 지원자의 지금 쓰는 사전 리포트다.
 * - 기본 질문은 관리자 화면(경력 > 지원자 · 질문)의 기본 질문 묶음이다.
 *   내가 다시 만들었으면 내 질문 묶음(`experienced_question_set` 의 만든 쪽 INTERVIEWER · 내 사번)의 질문과 기록(regen)을 준다.
 *   면접 방의 질문 목록(GET /interviews/{id}/questions)도 같은 묶음을 읽는다(물었음은 면접위원마다 따로다).
 * - 내가 다시 만든 뒤에 기본 질문이 새로 만들어졌으면(첨부파일 다시 추출 · 관리자의 다시 만들기) `defaultRenewed` 가 true 다. 내 질문은 그대로다.
 * - 끝난 면접에는 AI 리포트(새 표 `experienced_interview_report`) · 내게 보내는 메일의 상태 · 내 평가(리포트 항목마다 적는 글. 나만 본다)가 붙는다.
 * - 다시 만들기 · 처음 질문으로는 누가 면접을 시작한 뒤에는 할 수 없다(409 REGEN_LOCKED).
 * 다시 만들기는 요청 안에서 Agent 를 부른다({@link ExpGeneration#generateForInterviewer}). 그래서 여기에 트랜잭션을 걸지 않는다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedMyService {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpSchedule schedule;
    private final ExpAttachments attachments;
    private final ExperiencedScheduleService scheduleService;
    private final ExperiencedProperties props;
    private final ExpEvaluations evaluations;
    private final ExpRoomService roomService;
    private final ExpQuestionSetRepository setRepository;
    private final ExpGeneration generation;
    private final ExpMyInterviewList myInterviewList;
    private final PersonaService personaService;

    private static boolean mine(ExpSchedule.Row row, CurrentUser user) {
        for (JsonNode v : row.source.path("interviewers")) {
            if (s(v, "employee_no").equals(user.getEmployeeNo())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 내가 면접위원인 면접(시각 순). 끝난 면접에는 AI 리포트 작업의 상태가 붙는다.
     * 조회 매퍼로 내 면접만 읽는다(2026-12-06. {@link ExpMyInterviewList}). 전에는 일정 전체를 읽은 뒤 내 것을 골랐다.
     */
    public ObjectNode interviews(CurrentUser user) {
        return myInterviewList.list(user);
    }

    /**
     * 옛 구현: 스냅숏(일정 · 지원자 · 방 · 질문 묶음 전체)으로 만든다. 새 구현과 응답이 같은지 견주는 테스트만 부른다
     * (ExpMyInterviewListParityTest). 견주기가 자리 잡으면 지운다.
     */
    ObjectNode interviewsBySnapshot(CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        List<ObjectNode> items = new ArrayList<ObjectNode>();
        List<ExperiencedScheduleService.Work> ended = null;
        for (ExpSchedule.Row row : schedule.rows(data, questions.context(data))) {
            if (ExpSchedule.keyOf(row).isEmpty() || !mine(row, user)) {
                continue;
            }
            ObjectNode item = row.view.deepCopy();
            if ("DONE".equals(row.status)) {
                if (ended == null) {
                    ended = scheduleService.ended(data);
                }
                ExperiencedScheduleService.Work w = workOf(ended, ExpSchedule.keyOf(row));
                item.set("report", w == null ? null : w.report);
            } else {
                item.putNull("report");
            }
            items.add(item);
        }
        Collections.sort(items, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                return x.path("scheduledAt").asText("").compareTo(y.path("scheduledAt").asText(""));
            }
        });
        ObjectNode out = Json.object();
        out.putArray("items").addAll(items);
        return out;
    }

    private static ExperiencedScheduleService.Work workOf(List<ExperiencedScheduleService.Work> ended, String interviewKey) {
        for (ExperiencedScheduleService.Work w : ended) {
            if (ExpSchedule.keyOf(w.row).equals(interviewKey)) {
                return w;
            }
        }
        return null;
    }

    /** 그 면접만 읽은 것(일정 전체와 채용 전체를 읽지 않는다). 일정에 없는 면접이면 404. */
    private ExperiencedScheduleService.One myOne(ExpStore.Snapshot data, String id) {
        ExperiencedScheduleService.One one = scheduleService.one(data, id);
        if (one == null) {
            throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
        }
        return one;
    }

    /** 내가 면접위원인 면접의 일정 줄. 아니면 404. */
    private static ExpSchedule.Row myRow(ExperiencedScheduleService.One one, CurrentUser user) {
        for (ExpSchedule.Row row : one.rows) {
            if (!ExpSchedule.keyOf(row).isEmpty() && mine(row, user)) {
                return row;
            }
        }
        throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
    }

    /** 면접 하나: 일정 줄 + agent, brief, myPersona, defaultPersona, regen, durationMinutes, followUp, myMemo, regenLocked, questions, questionNote, report, myMail, myEvaluation */
    public ObjectNode interview(String id, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExperiencedScheduleService.One one = myOne(data, id);
        return view(data, one.ctx, myRow(one, user), user);
    }

    /** 그 지원자 × 그 에이전트에서 내가 다시 만든 묶음들(지우지 않은 것). */
    private List<ExpQuestionSet> mySets(String applicantId, String agentId, String employeeNo) {
        List<ExpQuestionSet> mine = new ArrayList<ExpQuestionSet>();
        if (agentId == null || employeeNo == null) {
            return mine;
        }
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicantId))) {
            if (!s.isDefaultSet() && s.getAgentId().equals(agentId) && employeeNo.equals(s.getInterviewerEmployeeNumber())) {
                mine.add(s);
            }
        }
        return mine;
    }

    private Persona personaOf(ExpQuestionSet set) {
        if (set.getPersonaId() == null) {
            return null;
        }
        try {
            return personaService.requireAvailable(set.getPersonaId());
        } catch (ApiException e) {
            return null;
        }
    }

    /** 화면의 regen: { personaId, personaName, personaTone, reasons[], note, at, round }. 이유 · 메모는 새 표에 두지 않아 늘 비어 있다. */
    private static ObjectNode regenView(ExpQuestionSet my, Persona persona, int round) {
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

    private ObjectNode view(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ExpSchedule.Row row, CurrentUser user) {
        String applicantId = s(row.source, "applicant_id");
        ObjectNode out = row.view.deepCopy();
        out.set("agent", row.agent == null ? null : ExpQuestions.agentBrief(row.agent));

        // 이 면접의 면접 종류(에이전트)의 기본 질문 묶음
        ExpQuestions.QSet mySet = null;
        for (ExpQuestions.QSet set : ctx.setsOf(data.applicant(applicantId))) {
            if (row.agent != null && set.agent.getId().equals(row.agent.getId())) {
                mySet = set;
            }
        }
        Set<Integer> failed = new HashSet<Integer>();
        for (JsonNode f : attachments.filesOf(data, attachments.of(applicantId), applicantId)) {
            if ("FAILED".equals(f.path("status").asText())) {
                failed.add(Integer.valueOf(f.path("seq").asInt()));
            }
        }
        // 사전 리포트: 그 지원자의 지금 쓰는 사전 리포트
        out.set("brief", ExpBrief.of(data, applicantId, ctx.reportContent(applicantId), failed));

        // 내가 다시 만든 질문: 내 묶음(지금 쓰는 줄)
        ExpQuestionSet mine = null;
        int round = 0;
        for (ExpQuestionSet s : mySets(applicantId, row.agent == null ? null : row.agent.getId(), user.getEmployeeNo())) {
            if (s.isDone()) {
                round++;
            }
            if (s.isCurrent()) {
                mine = s;
            }
        }
        // 따로 고르지 않으면 쓰이는 페르소나: 기본 질문 묶음을 만들 때 쓴 페르소나
        Persona base = mySet == null || mySet.current == null ? null : personaOf(mySet.current);
        Persona now = mine != null ? personaOf(mine) : base;
        out.set("myPersona", PersonaParts.brief(now));
        out.set("defaultPersona", PersonaParts.brief(base));
        out.set("regen", mine != null ? regenView(mine, now, round) : null);
        // 내가 다시 만든 뒤에 기본 질문이 새로 만들어졌는가(내 질문은 그대로다. 화면이 알려 주기만 한다)
        out.put("defaultRenewed", mine != null && mine.getGeneratedAt() != null && mySet != null && mySet.current != null
                && mySet.current.getGeneratedAt() != null && mySet.current.getGeneratedAt().isAfter(mine.getGeneratedAt()));
        long minutes = row.start == null || row.end == null ? 0 : Duration.between(row.start, row.end).toMinutes();
        out.put("durationMinutes", minutes);
        // 면접 방의 꼬리 질문 추천: pick = 한 번에 추천하는 수(에이전트의 꼬리 질문 추천 설정), max = 질문 하나에 자동으로 추천하는 횟수(app.experienced.follow-up-max)
        ObjectNode followUp = out.putObject("followUp");
        followUp.put("pick", row.agent == null ? 0 : row.agent.getFollowUpCount());
        followUp.put("max", props.getFollowUpMax());
        out.put("myMemo", roomService.memoText(ExpSchedule.keyOf(row), user.getEmployeeNo()));
        // 면접이 시작되면(진행 중 · 완료) 질문을 다시 만들 수 없다
        out.put("regenLocked", !"SCHEDULED".equals(row.status));
        // 날짜 규칙으로 지금 면접을 시작할 수 있는가(화면의 "면접 시작" 단추. 방을 시작할 때의 확인과 같은 규칙)
        out.put("startableToday", roomService.startableToday(row.start));

        ArrayNode qs;
        String note = "";
        if (mine != null) {
            qs = questions.questions(mine.getId());
        } else {
            // 기본 질문: 지금 쓰는 기본 질문 묶음(면접 방이 읽는 질문과 같은 ID)
            qs = mySet != null && mySet.current != null ? questions.questions(mySet.current.getId()) : Json.array();
            if (qs.size() == 0) {
                note = mySet == null ? "맞는 면접 종류가 없어 질문을 만들지 않았습니다."
                        : mySet.inFlight() ? "질문을 만드는 중입니다." : mySet.reason;
            }
        }
        // baseText · rewritten: 페르소나의 표현을 덧입히기 전의 문장과 덧입혔는지. 여기서는 Agent 가 만든 문장 그대로라 같은 글 · false 다
        for (JsonNode q : qs) {
            ((ObjectNode) q).put("baseText", q.path("text").asText(""));
            ((ObjectNode) q).put("rewritten", false);
            // 고른 질문만 다시 만든 내 묶음에서 새로 만든 질문(2026-12-06). 그 밖은 늘 false
            if (!q.has("regenerated")) {
                ((ObjectNode) q).put("regenerated", false);
            }
        }
        out.set("questions", qs);
        out.put("questionNote", note);

        // 끝난 면접에만: AI 리포트와 내게 보내는 메일의 상태
        if ("DONE".equals(row.status)) {
            ExperiencedScheduleService.Work w = scheduleService.workOf(row);
            if (w == null) {
                out.putNull("report");
            } else {
                out.set("report", scheduleService.reportOf(w));
            }
            // 내게 보내는 메일: 그 면접의 면접위원 줄 가운데 내 사번의 것
            ObjectNode myMail = null;
            if (w != null) {
                for (ObjectNode m : w.mails) {
                    if (user.getEmployeeNo() != null && user.getEmployeeNo().equals(m.path("employeeNo").asText())) {
                        myMail = ExperiencedScheduleService.jobView(m.path("status").asText(), m.path("attempts").asInt(),
                                m.path("doneAt").asText(null), m.path("error").asText(""), m.path("skipReason").asText(""));
                        myMail.set("maxAttempts", m.get("maxAttempts"));
                        myMail.set("nextRetryAt", m.get("nextRetryAt"));
                    }
                }
            }
            out.set("myMail", myMail != null ? myMail : ExperiencedScheduleService.jobView("SKIPPED", 0, null, "", ExperiencedScheduleService.MAIL_OFF));
            // 내 평가: 리포트 항목마다 내가 적은 글(나만 본다)
            out.set("myEvaluation", evaluations.view(ExpSchedule.keyOf(row), row.agent == null ? null : row.agent.getId(), user.getEmployeeNo()));
        } else {
            out.putNull("report");
            out.putNull("myMail");
            out.putNull("myEvaluation");
        }
        return out;
    }

    /**
     * 그 면접의 질문을 나만 다시 만든다. body: { personaId, reasons[], note }(이유 · 메모는 받기만 하고 두지 않는다).
     * body 에 questionIds[] 가 있으면 지금 내게 보이는 질문 가운데 그 질문만 다시 만든다(2026-12-06. 지금 적용된 페르소나로. personaId 는 보지 않는다).
     * 쓸 수 없는 페르소나면 400 PERSONA_NOT_AVAILABLE, Agent 가 만들지 못하면 502 REGEN_FAILED(다시 시도하지 않는다. 앞의 질문이 그대로 쓰인다).
     */
    public ObjectNode regenerate(String id, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExperiencedScheduleService.One one = myOne(data, id);
        ExpQuestions.Ctx ctx = one.ctx;
        ExpSchedule.Row row = myRow(one, user);
        if (!"SCHEDULED".equals(row.status)) {
            throw ApiException.conflict("REGEN_LOCKED", "면접이 시작된 뒤에는 질문을 다시 만들 수 없습니다.");
        }
        if (row.agent == null || !row.agent.isEnabled()) {
            throw ApiException.conflict("REGEN_NO_AGENT", "질문을 만들 에이전트가 없습니다.");
        }
        String applicantId = s(row.source, "applicant_id");
        if (ExpQuestions.interviewType(row.agent.getInterviewType()) == null || data.applicant(applicantId) == null
                || user.getEmployeeNo() == null) {
            throw ApiException.conflict("REGEN_NO_AGENT", "질문을 만들 에이전트가 없습니다.");
        }
        Set<String> picked = new LinkedHashSet<String>();
        JsonNode ids = body == null ? null : body.get("questionIds");
        if (ids != null && ids.isArray()) {
            for (JsonNode v : ids) {
                picked.add(v.asText(""));
            }
        }
        if (!picked.isEmpty()) {
            return regeneratePicked(data, ctx, row, applicantId, picked, user);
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
        // 예상 꼬리 질문은 실시간 기능을 쓰지 않는 면접 종류에서만 만든다(엔진이 에이전트의 설정대로 한다)
        ExpQuestionSet made = generation.generateForInterviewer(applicantId, row.agent, user.getEmployeeNo(),
                persona == null ? null : persona.getId());
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        return view(data, ctx, row, user);
    }

    private static ApiException changed() {
        return ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
    }

    /**
     * 고른 질문만 다시 만든다(API 명세 12.2. 2026-12-06). 바탕은 지금 내게 보이는 질문이다:
     * 내 묶음이 있으면 그 묶음, 없으면 기본 질문 묶음. 보이는 질문이 아니면 409 QUESTION_CHANGED.
     */
    private ObjectNode regeneratePicked(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ExpSchedule.Row row, String applicantId, Set<String> picked,
            CurrentUser user) {
        ExpQuestionSet mine = null;
        for (ExpQuestionSet s : mySets(applicantId, row.agent.getId(), user.getEmployeeNo())) {
            if (s.isCurrent()) {
                mine = s;
            }
        }
        String baseSetId;
        String personaId = null;
        // 화면의 질문 id → 바탕 묶음의 질문 id
        Map<String, String> shown = new HashMap<String, String>();
        if (mine != null) {
            baseSetId = mine.getId();
            personaId = mine.getPersonaId();
            for (String qid : questions.topIds(baseSetId)) {
                shown.put(qid, qid);
            }
        } else {
            ExpQuestions.QSet def = null;
            for (ExpQuestions.QSet set : ctx.setsOf(data.applicant(applicantId))) {
                if (set.agent.getId().equals(row.agent.getId())) {
                    def = set;
                }
            }
            if (def == null || def.current == null) {
                throw changed();
            }
            baseSetId = def.current.getId();
            for (String qid : questions.topIds(baseSetId)) {
                shown.put(qid, qid);
            }
        }
        Set<String> selected = new LinkedHashSet<String>();
        for (String id : picked) {
            String to = shown.get(id);
            if (to == null) {
                throw changed();
            }
            selected.add(to);
        }
        ExpQuestionSet made = generation.generateForInterviewer(applicantId, row.agent, user.getEmployeeNo(), personaId, baseSetId, selected);
        if (made == null || !made.isDone()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "REGEN_FAILED", "질문을 다시 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        return view(data, ctx, row, user);
    }

    /**
     * 끝난 면접에 내 평가를 적는다. body: { items: [{ itemId, result }] } → 면접 하나(위와 같은 모양).
     * 끝나지 않은 면접이면 409 EVAL_NOT_DONE, 글이 1,000자를 넘으면 400 EVAL_TOO_LONG.
     */
    public ObjectNode evaluate(String id, JsonNode body, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExperiencedScheduleService.One one = myOne(data, id);
        ExpSchedule.Row row = myRow(one, user);
        if (!"DONE".equals(row.status)) {
            throw ApiException.conflict("EVAL_NOT_DONE", "면접이 끝난 뒤에 평가를 적을 수 있습니다.");
        }
        evaluations.save(ExpSchedule.keyOf(row), row.agent == null ? null : row.agent.getId(), user.getEmployeeNo(), body);
        return view(data, one.ctx, row, user);
    }

    /** 다시 만든 것을 버리고 처음 질문으로 돌아간다. */
    public ObjectNode reset(String id, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExperiencedScheduleService.One one = myOne(data, id);
        ExpQuestions.Ctx ctx = one.ctx;
        ExpSchedule.Row row = myRow(one, user);
        if (!"SCHEDULED".equals(row.status)) {
            throw ApiException.conflict("REGEN_LOCKED", "면접이 시작된 뒤에는 질문을 바꿀 수 없습니다.");
        }
        if (row.agent != null && user.getEmployeeNo() != null) {
            generation.removeInterviewerSets(s(row.source, "applicant_id"), row.agent.getId(), user.getEmployeeNo());
        }
        return view(data, ctx, row, user);
    }
}
