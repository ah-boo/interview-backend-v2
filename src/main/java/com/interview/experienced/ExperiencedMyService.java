package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.briefing.Briefing;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewPersonas;
import com.interview.memo.MyMemoService;
import com.interview.myquestion.MyQuestionService;
import com.interview.myquestion.MyQuestionSet;
import com.interview.persona.Persona;
import com.interview.report.ReportDto;
import com.interview.report.ReportService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 경력(API 명세의 "면접위원" 장. 제안): 내가 면접위원인 면접, 면접 하나의 사전 리포트와 준비된 질문, 끝난 뒤의 AI 리포트.
 * - 로그인한 사람의 사번이 가져온 일정의 면접위원에 있어야 한다. 아니면 404 MY_INTERVIEW_NOT_FOUND(관리자도 같다).
 * - 면접 번호는 우리 면접(IV_INTERVIEW)의 id 다. 면접 방 · 내 메모 · 질문 API 가 같은 번호를 쓴다.
 * - 질문은 관리자 화면(경력 > 지원자 · 질문)의 생성 결과와 같은 것이다. 내가 다시 만들었으면 그 질문과 기록(regen)을 준다.
 *   면접 방의 질문 목록(GET /interviews/{id}/questions)은 다시 만든 질문으로 바뀌지 않는다(면접위원마다 따로인 "물었음"이 아직 없다).
 * - 다시 만들기 · 처음 질문으로는 누가 면접을 시작한 뒤에는 할 수 없다(409 REGEN_LOCKED).
 * 다시 만들기는 요청 안에서 Agent 를 부른다({@link MyQuestionService}). 그래서 여기에 트랜잭션을 걸지 않는다.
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
    private final ReportService reportService;
    private final MyMemoService memoService;
    private final InterviewPersonas interviewPersonas;
    private final MyQuestionService myQuestions;

    private static boolean mine(ExpSchedule.Row row, CurrentUser user) {
        for (JsonNode v : row.source.path("interviewers")) {
            if (s(v, "employee_no").equals(user.getEmployeeNo())) {
                return true;
            }
        }
        return false;
    }

    /** 내가 면접위원인 면접(시각 순). 끝난 면접에는 AI 리포트 작업의 상태가 붙는다. */
    public ObjectNode interviews(CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        List<ObjectNode> items = new ArrayList<ObjectNode>();
        List<ExperiencedScheduleService.Work> ended = null;
        for (ExpSchedule.Row row : schedule.rows(data, questions.context(data))) {
            if (row.interview == null || !mine(row, user)) {
                continue;
            }
            ObjectNode item = row.view.deepCopy();
            if ("DONE".equals(row.status)) {
                if (ended == null) {
                    ended = scheduleService.ended(data);
                }
                ExperiencedScheduleService.Work w = workOf(ended, row.interview.getId());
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

    private static ExperiencedScheduleService.Work workOf(List<ExperiencedScheduleService.Work> ended, Long interviewId) {
        for (ExperiencedScheduleService.Work w : ended) {
            if (w.row.interview.getId().equals(interviewId)) {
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
            if (row.interview != null && mine(row, user)) {
                return row;
            }
        }
        throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
    }

    /** 면접 하나: 일정 줄 + agent, brief, myPersona, defaultPersona, regen, durationMinutes, followUp, myMemo, regenLocked, questions, questionNote, report, myMail */
    public ObjectNode interview(String id, CurrentUser user) {
        ExpStore.Snapshot data = store.snapshot();
        ExperiencedScheduleService.One one = myOne(data, id);
        return view(data, one.ctx, myRow(one, user), user);
    }

    private ObjectNode view(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ExpSchedule.Row row, CurrentUser user) {
        Interview interview = row.interview;
        String applicantId = s(row.source, "applicant_id");
        ObjectNode out = row.view.deepCopy();
        out.set("agent", row.agent == null ? null : ExpQuestions.agentBrief(row.agent));

        // 사전 리포트: 이 면접의 브리핑, 없으면 그 지원자의 다른 면접 가운데 요약이 있는 것
        Briefing briefing = usable(ctx.briefings.get(interview.getId()));
        ExpQuestions.QSet mySet = null;
        for (ExpQuestions.QSet set : ctx.setsOf(data.applicant(applicantId))) {
            if (set.interview != null && set.interview.getId().equals(interview.getId())) {
                mySet = set;
            }
            if (briefing == null && set.interview != null) {
                briefing = usable(ctx.briefings.get(set.interview.getId()));
            }
        }
        Set<Integer> failed = new HashSet<Integer>();
        for (JsonNode f : attachments.filesOf(data, attachments.of(applicantId), applicantId)) {
            if ("FAILED".equals(f.path("status").asText())) {
                failed.add(Integer.valueOf(f.path("seq").asInt()));
            }
        }
        out.set("brief", ExpBrief.of(data, applicantId, briefing, failed));

        MyQuestionSet my = myQuestions.find(interview.getId(), user.getId());
        // 따로 고르지 않으면 쓰이는 페르소나: 그 면접에 적용되는 페르소나(기존 규칙)
        Persona base = interviewPersonas.effective(interview);
        Persona now = my == null ? base : myQuestions.personaOf(my);
        out.set("myPersona", MyQuestionService.personaView(now));
        out.set("defaultPersona", MyQuestionService.personaView(base));
        out.set("regen", myQuestions.regenView(my));
        long minutes = row.start == null || row.end == null ? 0 : Duration.between(row.start, row.end).toMinutes();
        out.put("durationMinutes", minutes);
        // 면접 방의 꼬리 질문 추천: pick = 한 번에 추천하는 수(에이전트의 꼬리 질문 추천 설정), max = 질문 하나에 자동으로 추천하는 횟수(app.experienced.follow-up-max)
        ObjectNode followUp = out.putObject("followUp");
        followUp.put("pick", row.agent == null ? 0 : row.agent.getFollowUpCount());
        followUp.put("max", props.getFollowUpMax());
        String memo = "";
        try {
            memo = memoService.get(interview.getId(), user).getMemo();
        } catch (ApiException e) {
            // 일정에는 있지만 면접 배정에 없는 사람(그대로 둔 지난 면접 등)은 메모가 없다
            memo = "";
        }
        out.put("myMemo", memo == null ? "" : memo);
        // 면접이 시작되면(진행 중 · 완료) 질문을 다시 만들 수 없다
        out.put("regenLocked", !"SCHEDULED".equals(row.status));

        ArrayNode qs;
        String note = "";
        if (my != null) {
            qs = my.getQuestions() == null || !my.getQuestions().isArray() ? Json.array() : (ArrayNode) my.getQuestions().deepCopy();
        } else {
            boolean readable = mySet == null || !("RUNNING".equals(mySet.status) || "NONE".equals(mySet.status));
            qs = readable ? questions.questions(interview.getId()) : Json.array();
            if (qs.size() == 0) {
                note = mySet == null ? "맞는 면접 종류가 없어 질문을 만들지 않았습니다."
                        : "RUNNING".equals(mySet.status) ? "질문을 만드는 중입니다." : mySet.reason;
            }
        }
        // baseText · rewritten: 페르소나의 표현을 덧입히기 전의 문장과 덧입혔는지. 여기서는 Agent 가 만든 문장 그대로라 같은 글 · false 다
        for (JsonNode q : qs) {
            ((ObjectNode) q).put("baseText", q.path("text").asText(""));
            ((ObjectNode) q).put("rewritten", false);
        }
        out.set("questions", qs);
        out.put("questionNote", note);

        // 끝난 면접에만: AI 리포트와 내게 보내는 메일의 상태
        if ("DONE".equals(row.status)) {
            ExperiencedScheduleService.Work w = scheduleService.workOf(row);
            if (w == null) {
                out.putNull("report");
            } else {
                ObjectNode report = w.report.deepCopy();
                ReportDto made = "SUCCEEDED".equals(report.path("status").asText()) ? reportService.latest(interview.getId()) : null;
                report.put("model", made == null || made.getModel() == null ? "" : made.getModel());
                report.set("content", made == null || made.getContent() == null ? null : scheduleService.content(made.getContent(), w));
                out.set("report", report);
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
        } else {
            out.putNull("report");
            out.putNull("myMail");
        }
        return out;
    }

    private static Briefing usable(Briefing b) {
        return b != null && b.getSummary() != null && b.getGeneratedAt() != null ? b : null;
    }

    /** 그 면접의 질문을 나만 다시 만든다. body: { personaId, reasons[], note } */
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
        // 예상 꼬리 질문은 기존 요청이 정한 대로(실시간 기능을 쓰지 않는 면접에서만 만든다)
        myQuestions.regenerate(row.interview.getId(), user, body, row.agent.getMaxQuestions(), null, String.valueOf(row.agent.getId()));
        return view(data, ctx, row, user);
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
        myQuestions.reset(row.interview.getId(), user.getId());
        return view(data, ctx, row, user);
    }
}
