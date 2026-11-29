package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.briefing.Briefing;
import com.interview.candidate.Candidate;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewPersonas;
import com.interview.interview.InterviewService;
import com.interview.myquestion.MyQuestionService;
import com.interview.myquestion.MyQuestionSet;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 신입(API 명세의 "면접위원" 장. 제안): 내가 평가위원으로 들어 있는 조, 조의 지원자마다 사전 리포트와 질문.
 * - 로그인한 사람의 사번이 그 조의 면접위원 줄에 있어야 한다. 아니면 404 GROUP_NOT_FOUND(관리자도 같다).
 * - 질문은 관리자 화면(신입 > 지원자 · 질문)의 생성 결과와 같은 것이다. 내가 다시 만들었으면 그 질문과 기록(regen)을 준다.
 * - 다시 만들기 · 처음 질문으로는 면접일이 지난 조에서 할 수 없다(409 GROUP_CLOSED).
 * 다시 만들기는 요청 안에서 Agent 를 부른다({@link MyQuestionService}). 그래서 여기에 트랜잭션을 걸지 않는다.
 */
@Service
@RequiredArgsConstructor
public class NewGradMyService {

    private final NewGradStore store;
    private final NewGradQuestions questions;
    private final InterviewService interviewService;
    private final InterviewPersonas interviewPersonas;
    private final MyQuestionService myQuestions;

    /** 내가 들어가는 조(날짜 → 조 코드 순). */
    public ObjectNode groups(CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            if (g.hasMember(user.getEmployeeNo())) {
                items.add(groupView(g, false));
            }
        }
        return out;
    }

    /** 조 하나(내가 들어가는 조만). */
    public ObjectNode group(String code, CurrentUser user) {
        return groupView(myGroup(store.snapshot(), code, user), true);
    }

    private static NewGradGroups.Group myGroup(NewGradStore.Snapshot data, String code, CurrentUser user) {
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            if (g.code.equals(code) && g.hasMember(user.getEmployeeNo())) {
                return g;
            }
        }
        throw ApiException.notFound("GROUP_NOT_FOUND", "내가 들어가는 조가 아닙니다.");
    }

    /** { groupCode, date, (locked), interviewers[{ employeeNo, name, department }], applicants[{ order, applicantNo, name, … }] } */
    private static ObjectNode groupView(NewGradGroups.Group g, boolean withLocked) {
        ObjectNode o = Json.object();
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
    public ObjectNode applicant(String code, String applicantNo, CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        // 이 지원자의 것만 읽는다(채용 전체를 읽지 않는다)
        return view(data, questions.context(data, Collections.singletonList(applicantNo)), myGroup(data, code, user), applicantNo, user);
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

    private ObjectNode view(NewGradStore.Snapshot data, NewGradQuestions.Ctx ctx, NewGradGroups.Group g, String applicantNo,
            CurrentUser user) {
        ObjectNode row = scheduleRow(g, applicantNo);
        ObjectNode info = infoRow(data, applicantNo);
        List<NewGradQuestions.QSet> sets = ctx.setsOf(info);
        List<Long> interviewIds = new ArrayList<Long>();
        Briefing briefing = null;
        for (NewGradQuestions.QSet set : sets) {
            if (set.interview == null) {
                continue;
            }
            interviewIds.add(set.interview.getId());
            Briefing b = ctx.briefings.get(set.interview.getId());
            if (briefing == null && b != null && b.getSummary() != null && b.getGeneratedAt() != null) {
                briefing = b;
            }
        }
        Map<Long, MyQuestionSet> mine = myQuestions.findMine(user.getId(), interviewIds);

        ObjectNode out = Json.object();
        ObjectNode applicant = applicantRef(row);
        applicant.put("applicantType", NewGradCandidates.typeCode(info));
        applicant.put("finalEducation", s(info, "final_education"));
        out.set("applicant", applicant);
        out.set("brief", NewGradBrief.of(data, applicantNo, briefing));
        ArrayNode interviews = out.putArray("interviews");
        for (NewGradQuestions.QSet set : sets) {
            ObjectNode o = interviews.addObject();
            o.put("interviewType", set.agent.getInterviewType());
            o.put("interviewTypeName", set.agent.getName());
            o.set("agent", NewGradQuestions.agentBrief(set.agent));
            MyQuestionSet my = set.interview == null ? null : mine.get(set.interview.getId());
            // 따로 고르지 않으면 쓰이는 페르소나: 그 면접에 적용되는 페르소나(기존 규칙). 아직 면접이 없으면(만들기 전) 모른다
            o.set("defaultPersona", set.interview == null ? null : MyQuestionService.personaView(interviewPersonas.effective(set.interview)));
            if (my != null) {
                o.set("questions", my.getQuestions() == null ? Json.array() : my.getQuestions());
                o.set("regen", myQuestions.regenView(my));
                o.put("note", "");
                continue;
            }
            boolean readable = set.interview != null && !"RUNNING".equals(set.status) && !"NONE".equals(set.status);
            ArrayNode qs = readable ? questions.questions(set.interview.getId()) : Json.array();
            o.set("questions", qs);
            o.putNull("regen");
            // 질문이 없을 때의 까닭(만들기 전 · 실패 · 만드는 중)
            o.put("note", qs.size() > 0 ? "" : "RUNNING".equals(set.status) ? "질문을 만드는 중입니다." : set.reason);
        }
        return out;
    }

    /**
     * 그 지원자의 질문을 나만 다시 만든다. body: { interviewType, personaId, reasons[], note }.
     * 면접 종류를 고르지 않았으면 400 INTERVIEW_TYPE_INVALID, 만들 수 없는 면접 종류(꺼짐 · 맞는 면접 유형 없음 · 지원자 정보 없음)면 409 REGEN_NO_AGENT.
     */
    public ObjectNode regenerate(String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        NewGradGroups.Group g = myGroup(data, code, user);
        scheduleRow(g, applicantNo);
        if (g.locked) {
            throw ApiException.conflict("GROUP_CLOSED", "면접일이 지난 조에서는 질문을 다시 만들 수 없습니다.");
        }
        NewGradQuestions.QSet set = pick(ctx, data, applicantNo, body);
        if (set == null) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류를 골라 주세요.");
        }
        Candidate candidate = ctx.candidateByNo.get(applicantNo);
        if (!set.agent.isEnabled() || set.type == null || candidate == null) {
            throw ApiException.conflict("REGEN_NO_AGENT", "질문을 만들 에이전트가 없습니다.");
        }
        Interview interview = set.interview;
        if (interview == null) {
            // 관리자 화면에서 아직 만들지 않은 지원자: 면접만 만들어 두고 내 질문을 만든다(처음 질문은 여전히 "만들기 전"이다)
            interview = interviewService.createBare(candidate, set.type);
        }
        // 조 면접 화면에는 실시간 꼬리 질문 추천이 없으므로 예상 꼬리 질문을 늘 함께 만든다
        myQuestions.regenerate(interview.getId(), user, body, set.agent.getMaxQuestions(), Integer.valueOf(set.agent.getMaxFollowUps()),
                String.valueOf(set.agent.getId()));
        NewGradStore.Snapshot fresh = store.snapshot();
        return view(fresh, questions.context(fresh, Collections.singletonList(applicantNo)), myGroup(fresh, code, user), applicantNo, user);
    }

    /** 다시 만든 것을 버리고 처음 질문으로 돌아간다. body: { interviewType } */
    public ObjectNode reset(String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        NewGradGroups.Group g = myGroup(data, code, user);
        scheduleRow(g, applicantNo);
        if (g.locked) {
            throw ApiException.conflict("GROUP_CLOSED", "면접일이 지난 조에서는 질문을 바꿀 수 없습니다.");
        }
        NewGradQuestions.QSet set = pick(ctx, data, applicantNo, body);
        if (set != null && set.interview != null) {
            myQuestions.reset(set.interview.getId(), user.getId());
        }
        return view(data, ctx, g, applicantNo, user);
    }

    private static NewGradQuestions.QSet pick(NewGradQuestions.Ctx ctx, NewGradStore.Snapshot data, String applicantNo, JsonNode body) {
        String type = body == null ? "" : body.path("interviewType").asText("");
        for (NewGradQuestions.QSet set : ctx.setsOf(infoRow(data, applicantNo))) {
            if (set.agent.getInterviewType().equals(type)) {
                return set;
            }
        }
        return null;
    }
}
