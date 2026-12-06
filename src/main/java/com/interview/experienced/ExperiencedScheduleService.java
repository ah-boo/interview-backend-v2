package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 면접 일정(가져온 일정을 보기만 한다) · 면접 평가(끝난 면접마다 AI 리포트의 상태와 내용).
 * - AI 리포트는 표 `experienced_interview_report`(면접마다 한 줄)를 읽어 보여 준다. 여기서 만들지 않는다:
 *   면접 방을 끝내면 {@link ExpReportWork} 가 줄을 넣고 만든다(실패하면 정해 둔 횟수까지 다시 시도한다).
 * - 메일: 다시 받아 적은 전사로 만든 리포트가 저장되면 면접위원에게 보낸다({@link ExpMailWork}). 여기서는 표 `experienced_mail_delivery` 를 읽어 보여 준다.
 *   메일 설정이 꺼져 있으면(app.mail.mode=off. 기본) 면접위원마다 "보내지 않음"(SKIPPED, 까닭 MAIL_OFF)으로 응답한다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedScheduleService {

    /** 메일을 보내지 않는 까닭: 메일을 보내는 설정이 꺼져 있다. */
    static final String MAIL_OFF = ExpMailWork.MAIL_OFF;

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpSchedule schedule;
    private final ExpInterviewReportRepository reportRepository;
    private final ExpMailDeliveryRepository mailRepository;
    private final ExpMailWork mailService;
    private final ExpReportWork reportWork;
    private final ExpRoomAccess roomAccess;
    private final ExpRoomQuestions roomQuestions;
    private final ExpScheduleList scheduleList;

    /**
     * 면접 일정. q(이름 · 지원자 ID), date(YYYY-MM-DD)로 거른다. days 는 검색에 맞는 날만, 나머지 숫자는 전체의 것이다.
     * 조회 매퍼로 읽는다(2026-12-06. {@link ExpScheduleList}). 전에는 일정 전체를 읽어 메모리에서 거르고 셌다.
     */
    @Transactional(readOnly = true)
    public ObjectNode schedule(String q, String date) {
        return scheduleList.schedule(q, date);
    }

    /**
     * 옛 구현: 스냅숏(일정 · 지원자 · 방 · 질문 묶음 전체)으로 만든다. 새 구현과 응답이 같은지 견주는 테스트만 부른다
     * (ExpScheduleListParityTest). 견주기가 자리 잡으면 지운다.
     */
    @Transactional(readOnly = true)
    ObjectNode scheduleBySnapshot(String q, String date) {
        ExpStore.Snapshot data = store.snapshot();
        List<ExpSchedule.Row> all = schedule.rows(data, questions.context(data));
        String k = q == null ? "" : q.trim().toLowerCase();
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        Map<String, Integer> days = new TreeMap<String, Integer>();
        for (ExpSchedule.Row r : all) {
            JsonNode a = r.view.path("applicant");
            if (!k.isEmpty() && !a.path("name").asText("").toLowerCase().contains(k)
                    && !a.path("applicantId").asText("").toLowerCase().contains(k)) {
                continue;
            }
            String day = r.view.path("date").asText("");
            days.put(day, Integer.valueOf(days.containsKey(day) ? days.get(day).intValue() + 1 : 1));
            if (date != null && !date.trim().isEmpty() && !date.trim().equals(day)) {
                continue;
            }
            rows.add(r.view);
        }
        Collections.sort(rows, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                int c = x.path("scheduledAt").asText("").compareTo(y.path("scheduledAt").asText(""));
                return c != 0 ? c : x.path("room").asText("").compareTo(y.path("room").asText(""));
            }
        });
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (ObjectNode r : rows) {
            items.add(r);
        }
        ArrayNode dayList = out.putArray("days");
        for (Map.Entry<String, Integer> e : days.entrySet()) {
            ObjectNode d = dayList.addObject();
            d.put("date", e.getKey());
            d.put("count", e.getValue().intValue());
        }
        out.put("total", all.size());
        Set<String> allDays = new HashSet<String>();
        Set<String> scheduled = new HashSet<String>();
        Set<String> members = new HashSet<String>();
        int kindMissing = 0;
        // 면접 종류마다 건수(일정에 들어 있는 면접 종류 코드마다. 유형마다 이름이 다르면 " / "로 잇는다)
        Map<String, List<String>> typeNames = new LinkedHashMap<String, List<String>>();
        Map<String, Integer> typeCounts = new HashMap<String, Integer>();
        for (ExpSchedule.Row r : all) {
            allDays.add(r.view.path("date").asText(""));
            scheduled.add(r.view.path("applicant").path("applicantId").asText(""));
            for (JsonNode v : r.view.path("interviewers")) {
                members.add(v.path("employeeNo").asText(""));
            }
            if (r.view.path("kindMissing").asBoolean()) {
                kindMissing++;
            }
            String code = r.view.path("interviewType").asText("");
            String name = r.view.path("interviewTypeName").asText("");
            if (!typeNames.containsKey(code)) {
                typeNames.put(code, new ArrayList<String>());
                typeCounts.put(code, Integer.valueOf(0));
            }
            if (!typeNames.get(code).contains(name)) {
                typeNames.get(code).add(name);
            }
            typeCounts.put(code, Integer.valueOf(typeCounts.get(code).intValue() + 1));
        }
        out.put("dayCount", allDays.size());
        ArrayNode byType = out.putArray("byType");
        for (Map.Entry<String, List<String>> e : typeNames.entrySet()) {
            ObjectNode t = byType.addObject();
            t.put("interviewType", e.getKey());
            t.put("interviewTypeName", ExpStore.join(" / ", e.getValue().toArray(new String[0])));
            t.put("count", typeCounts.get(e.getKey()).intValue());
        }
        out.put("kindMissing", kindMissing);
        ArrayNode unscheduled = out.putArray("unscheduled");
        for (ObjectNode a : data.rows(ExpKinds.APPLICANT)) {
            if (!scheduled.contains(s(a, "applicant_id"))) {
                unscheduled.add(ExpViews.applicantRef(data, s(a, "applicant_id")));
            }
        }
        out.put("applicantCount", data.rows(ExpKinds.APPLICANT).size());
        out.set("lastSync", store.syncView(data));
        // 일정에 들어 있는 면접위원 수(면접위원 권한의 근거가 된다)
        out.put("interviewerCount", members.size());
        return out;
    }

    // ---- 면접 평가(AI 리포트) ----

    /** 끝난 면접 한 건의 리포트 · 메일 상태. */
    static final class Work {
        ExpSchedule.Row row;
        ObjectNode report;
        /** 새 표의 리포트 줄. 아직 없으면 null. */
        ExpInterviewReport made;
        ObjectNode mail;
        /** 면접위원마다: 일정의 면접위원 한 줄 + 메일 상태. */
        List<ObjectNode> mails;
        String state;
    }

    /** 면접 하나만 읽은 것: 그 면접의 일정 줄(보통 하나)과, 그 지원자 · 그 면접만 읽어 둔 것. */
    static final class One {
        ExpQuestions.Ctx ctx;
        List<ExpSchedule.Row> rows;
    }

    /** 면접 키(EIV…)로 그 면접만 읽는다(일정 전체와 채용 전체를 읽지 않는다). 일정에 없는 면접이면 null. */
    One one(ExpStore.Snapshot data, String interviewId) {
        ExpSchedule.Found found = schedule.find(data, interviewId);
        if (found == null) {
            return null;
        }
        One one = new One();
        one.ctx = questions.context(data, found.applicantIds(), Collections.singletonList(found.key));
        one.rows = schedule.rows(data, one.ctx, found);
        return one;
    }

    List<Work> ended(ExpStore.Snapshot data) {
        List<ExpSchedule.Row> done = new ArrayList<ExpSchedule.Row>();
        for (ExpSchedule.Row r : schedule.rows(data, questions.context(data))) {
            if ("DONE".equals(r.status)) {
                done.add(r);
            }
        }
        return works(done);
    }

    /** 끝난 면접 한 건의 리포트 · 메일 상태(그 면접의 것만 읽는다). 끝난 면접이 아니면 null. */
    Work workOf(ExpSchedule.Row row) {
        if (!"DONE".equals(row.status)) {
            return null;
        }
        return works(Collections.singletonList(row)).get(0);
    }

    /** 끝난 면접의 줄마다 리포트 · 메일 상태를 붙인다(끝난 때가 늦은 것 먼저). */
    private List<Work> works(List<ExpSchedule.Row> done) {
        // 면접 키(EIV…)로 새 표의 리포트 줄 · 메일 줄을 읽는다
        List<String> numbers = new ArrayList<String>();
        for (ExpSchedule.Row r : done) {
            numbers.add(ExpSchedule.keyOf(r));
        }
        Map<String, ExpInterviewReport> reports = new HashMap<String, ExpInterviewReport>();
        Map<String, Map<String, ExpMailDelivery>> deliveries = new HashMap<String, Map<String, ExpMailDelivery>>();
        for (List<String> chunk : com.interview.common.Chunks.of(numbers)) {
            for (ExpInterviewReport p : reportRepository.findByInterviewIdIn(chunk)) {
                if (!p.isDeleted()) {
                    reports.put(p.getInterviewId(), p);
                }
            }
            for (ExpMailDelivery d : mailRepository.findByInterviewIdIn(chunk)) {
                if (d.isDeleted()) {
                    continue;
                }
                if (!deliveries.containsKey(d.getInterviewId())) {
                    deliveries.put(d.getInterviewId(), new HashMap<String, ExpMailDelivery>());
                }
                deliveries.get(d.getInterviewId()).put(d.getEmployeeNumber(), d);
            }
        }
        boolean mailOn = mailService.enabled();
        List<Work> out = new ArrayList<Work>();
        for (ExpSchedule.Row r : done) {
            Work w = new Work();
            w.row = r;
            w.made = reports.get(ExpSchedule.keyOf(r));
            w.report = reportView(r, w.made, reportWork.maxAttempts());
            String status = w.report.path("status").asText();
            Map<String, ExpMailDelivery> sentTo = deliveries.get(ExpSchedule.keyOf(r));
            w.mails = new ArrayList<ObjectNode>();
            int sent = 0;
            int failed = 0;
            int retrying = 0;
            for (JsonNode v : r.view.path("interviewers")) {
                ExpMailDelivery d = sentTo == null ? null : sentTo.get(v.path("employeeNo").asText(""));
                ObjectNode m = ((ObjectNode) v).deepCopy();
                m.setAll(mailService.view(d, "SKIPPED".equals(status)));
                w.mails.add(m);
                String mailStatus = m.path("status").asText();
                sent += "SUCCEEDED".equals(mailStatus) ? 1 : 0;
                failed += "FAILED".equals(mailStatus) ? 1 : 0;
                retrying += "RETRY".equals(mailStatus) ? 1 : 0;
            }
            int total = w.mails.size();
            w.mail = Json.object();
            w.mail.put("total", total);
            w.mail.put("sent", sent);
            w.mail.put("failed", failed);
            w.mail.put("retrying", retrying);
            // 메일까지 보는 면접인가: 메일 설정이 켜져 있거나, 이미 접수한 메일이 있다
            boolean mailed = mailOn || sentTo != null;
            // 확인 필요: 리포트 작업이나 메일이 실패했다 / 완료: 리포트가 만들어졌고 (메일을 보내는 설정이면) 모두에게 보냈다 / 그 밖은 진행 중
            if ("SKIPPED".equals(status)) {
                w.state = "SKIPPED";
            } else if ("FAILED".equals(status) || failed > 0) {
                w.state = "CHECK";
            } else if ("SUCCEEDED".equals(status) && (!mailed || sent == total)) {
                w.state = "DONE";
            } else {
                w.state = "RUNNING";
            }
            out.add(w);
        }
        Collections.sort(out, new Comparator<Work>() {
            @Override
            public int compare(Work x, Work y) {
                return y.row.view.path("endedAt").asText("").compareTo(x.row.view.path("endedAt").asText(""));
            }
        });
        return out;
    }

    /**
     * AI 리포트의 상태(리포트 줄). 줄이 아직 없으면(끝내는 중): 에이전트가 없거나 꺼져 있는 면접은 SKIPPED(만들지 않음), 그 밖에는 PENDING.
     */
    private static ObjectNode reportView(ExpSchedule.Row r, ExpInterviewReport made, int maxAttempts) {
        if (made == null) {
            return reportView(r.agent, false, null, 0, null, null, null, null, maxAttempts);
        }
        return reportView(r.agent, true, made.getReportStatus(), made.getAttemptCount().intValue(), made.getGeneratedAt(),
                made.getFailureReason(), made.getSkipReason(), made.getNextAttemptAt(), maxAttempts);
    }

    /**
     * 끝난 면접의 AI 리포트 작업 상태를 값만 받아 만든다(스냅숏으로 읽은 것과 조회 매퍼로 읽은 것이 같은 응답을 내게 한 곳에 둔다. 2026-12-06).
     * made: 리포트 줄이 있는가. 없으면 그 면접 종류(agent)로 건너뛰는 까닭을 정한다.
     */
    static ObjectNode reportView(AgentConfigDtos.AgentDto agent, boolean made, String status, int attempts, LocalDateTime generatedAt,
            String failureReason, String skipReason, LocalDateTime nextAttemptAt, int maxAttempts) {
        if (!made) {
            String skip = agent == null ? "NO_AGENT" : !agent.isEnabled() ? "AGENT_OFF" : !agent.isLiveEnabled() ? "LIVE_OFF" : "";
            ObjectNode o = jobView(skip.isEmpty() ? "PENDING" : "SKIPPED", 0, null, "", skip);
            o.put("maxAttempts", maxAttempts);
            return o;
        }
        boolean ok = ExpInterviewReport.SUCCEEDED.equals(status);
        ObjectNode o = jobView(status, attempts, ok ? ExpViews.iso(generatedAt) : null,
                ExpInterviewReport.FAILED.equals(status) && failureReason != null ? failureReason : "", skipReason == null ? "" : skipReason);
        o.put("nextRetryAt", ExpInterviewReport.RETRY.equals(status) ? ExpViews.iso(nextAttemptAt) : null);
        o.put("maxAttempts", maxAttempts);
        return o;
    }

    /** 화면의 AI 리포트: 상태 + 만든 모델 + 내용(다 만든 것만). */
    ObjectNode reportOf(Work w) {
        ObjectNode report = w.report.deepCopy();
        boolean ok = "SUCCEEDED".equals(report.path("status").asText()) && w.made != null;
        report.put("model", !ok || w.made.getAiModelName() == null ? "" : w.made.getAiModelName());
        report.set("content", !ok || w.made.getContent() == null ? null : content(w.made.getContent(), w));
        return report;
    }

    /** 리포트 · 메일의 상태 모양. maxAttempts 는 부르는 쪽이 넣는다. */
    static ObjectNode jobView(String status, int attempts, String doneAt, String error, String skipReason) {
        ObjectNode o = Json.object();
        o.put("status", status);
        o.put("attempts", attempts);
        o.put("maxAttempts", 1);
        o.put("doneAt", doneAt);
        o.put("error", error);
        o.putNull("nextRetryAt");
        o.put("skipReason", skipReason);
        return o;
    }

    /**
     * 끝난 면접 목록. q(이름 · 지원자 ID), state(RUNNING · DONE · CHECK · SKIPPED)로 거른다. counts 는 거르기 전 전체의 것이다.
     * 끝난 면접만 조회 매퍼로 읽는다(2026-12-06. {@link ExpScheduleList#endedRows}). 전에는 일정 · 지원자 · 질문 묶음 전체를 읽은 뒤 끝난 것을 골랐다.
     * 숨기는 지원자(마지막 면접일 + 30일이 지남)의 것은 빠지므로 읽는 줄은 요즘 끝난 면접뿐이다. 상태 판정과 건수는 전과 같은 코드가 한다.
     */
    @Transactional(readOnly = true)
    public ObjectNode reports(String q, String state, Integer page, Integer size) {
        return reportsFrom(works(scheduleList.endedRows()), scheduleList.applicantCount(), q, state, page, size);
    }

    /**
     * 옛 구현: 스냅숏(일정 · 지원자 · 방 · 질문 묶음 전체)으로 만든다. 새 구현과 응답이 같은지 견주는 테스트만 부른다
     * (ExpReportListParityTest). 견주기가 자리 잡으면 지운다.
     */
    @Transactional(readOnly = true)
    ObjectNode reportsBySnapshot(String q, String state, Integer page, Integer size) {
        ExpStore.Snapshot data = store.snapshot();
        return reportsFrom(ended(data), data.rows(ExpKinds.APPLICANT).size(), q, state, page, size);
    }

    /** 끝난 면접들(리포트 · 메일 상태를 붙인 것)로 목록의 응답을 만든다. all 은 거르기 전 전체, applicantCount 는 지원자 수. */
    private ObjectNode reportsFrom(List<Work> all, int applicantCount, String q, String state, Integer page, Integer size) {
        String k = q == null ? "" : q.trim().toLowerCase();
        String st = state == null ? "" : state.trim();
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        int reportDone = 0;
        int mailDone = 0;
        int running = 0;
        int check = 0;
        int skipped = 0;
        for (Work w : all) {
            if ("SUCCEEDED".equals(w.report.path("status").asText())) {
                reportDone++;
            }
            if (!"SKIPPED".equals(w.state) && w.mail.path("sent").asInt() == w.mail.path("total").asInt()) {
                mailDone++;
            }
            if ("RUNNING".equals(w.state)) {
                running++;
            } else if ("CHECK".equals(w.state)) {
                check++;
            } else if ("SKIPPED".equals(w.state)) {
                skipped++;
            }
            JsonNode a = w.row.view.path("applicant");
            if (!st.isEmpty() && !st.equals(w.state)) {
                continue;
            }
            if (!k.isEmpty() && !a.path("name").asText("").toLowerCase().contains(k)
                    && !a.path("applicantId").asText("").toLowerCase().contains(k)) {
                continue;
            }
            ObjectNode row = Json.object();
            for (String field : new String[] { "interviewId", "applicant", "interviewType", "interviewTypeName", "scheduledAt", "endedAt", "room" }) {
                row.set(field, w.row.view.get(field));
            }
            row.set("report", w.report);
            row.set("mail", w.mail);
            row.put("state", w.state);
            rows.add(row);
        }
        PageResponse<ObjectNode> sliced = PageResponse.slice(rows, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (ObjectNode r : sliced.getItems()) {
            items.add(r);
        }
        out.put("page", sliced.getPage());
        out.put("size", sliced.getSize());
        out.put("total", sliced.getTotal());
        ObjectNode counts = out.putObject("counts");
        counts.put("ended", all.size());
        counts.put("reportDone", reportDone);
        counts.put("mailDone", mailDone);
        counts.put("running", running);
        counts.put("check", check);
        counts.put("skipped", skipped);
        out.put("applicantCount", applicantCount);
        return out;
    }

    /** 끝난 면접 한 건: 일정의 한 줄 + 에이전트 + AI 리포트(작업 상태 · 만든 모델 · 내용) + 면접위원마다 메일 상태. */
    @Transactional(readOnly = true)
    public ObjectNode report(String interviewId) {
        ExpStore.Snapshot data = store.snapshot();
        // 이 면접의 것만 읽는다(끝난 면접 전체를 읽지 않는다)
        One one = one(data, interviewId);
        Work found = null;
        if (one != null) {
            for (ExpSchedule.Row r : one.rows) {
                Work w = workOf(r);
                if (w != null) {
                    found = w;
                }
            }
        }
        if (found == null) {
            throw ApiException.notFound("EXP_REPORT_NOT_FOUND", "끝난 면접을 찾을 수 없습니다.");
        }
        ObjectNode out = found.row.view.deepCopy();
        out.put("state", found.state);
        out.set("mail", found.mail);
        out.set("agent", ExpQuestions.agentBrief(found.row.agent));
        out.set("report", reportOf(found));
        ArrayNode mails = out.putArray("mails");
        for (ObjectNode m : found.mails) {
            mails.add(m);
        }
        return out;
    }

    /**
     * 리포트의 내용(Agent 가 만든 모양 그대로 저장돼 있다)을 화면의 모양으로 옮긴다: headline, overall(전체 의견), items(항목마다 이름과 평가), basis(참고한 것의 수).
     * 리포트에는 항목마다의 "아쉬운 점 · 확인하지 못한 것"이 따로 없어 weak · unknown 은 null 이다.
     * basis.questions 는 그 면접의 면접위원마다의 질문 목록(준비된 질문 + 채택한 꼬리 질문)에 나온 서로 다른 질문 수, asked 는 그 가운데
     * 면접위원이 자기 목록에서 물었음으로 표시한 질문 수다(ExpRoomQuestions.basis).
     */
    ObjectNode content(JsonNode c, Work w) {
        ObjectNode o = Json.object();
        o.put("headline", c.path("headline").asText(""));
        o.put("overall", c.path("overallComment").asText(""));
        ArrayNode items = o.putArray("items");
        for (JsonNode comp : c.path("competencies")) {
            ObjectNode item = items.addObject();
            item.put("name", comp.path("name").asText(""));
            item.put("description", "");
            item.put("good", comp.path("assessment").asText(""));
            item.putNull("weak");
            JsonNode evidence = comp.path("evidence");
            if (evidence.isArray() && evidence.size() > 0) {
                item.put("quote", evidence.get(0).asText(""));
            } else {
                item.putNull("quote");
            }
            item.putNull("unknown");
        }
        int total = 0;
        int asked = 0;
        ExpRoomAccess.Interview iv = roomAccess.find(ExpSchedule.keyOf(w.row));
        if (iv != null) {
            int[] counted = roomQuestions.basis(iv, w.row.room);
            total = counted[0];
            asked = counted[1];
        }
        ObjectNode basis = o.putObject("basis");
        basis.put("interviewers", w.row.view.path("interviewers").size());
        basis.put("questions", total);
        basis.put("asked", asked);
        return o;
    }
}
