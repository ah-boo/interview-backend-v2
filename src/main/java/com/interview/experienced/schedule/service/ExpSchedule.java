package com.interview.experienced.schedule.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.room.entity.ExpInterviewSession;

/**
 * 가져온 면접 일정의 줄을 면접 방(`ITV_EXP_INTV_SESS`) · 에이전트와 이어 화면의 한 줄로 만든다. 일정 탭과 면접 평가 탭이 같이 쓴다.
 * 면접은 면접 키(EIV…)로 가리킨다. 상태는 그 면접의 방에서 온다: SCHEDULED(방이 없거나 시작 전) · IN_PROGRESS(진행 중) · DONE(끝남).
 * 아무도 시작하지 않은 면접은 면접 시간이 지나도 SCHEDULED 로 남는다.
 */
@Component
public class ExpSchedule {

    /** 면접 일정의 한 줄과 그 뒤의 것들. */
    public static final class Row {
    public     ObjectNode source;
        ExpInterviewSession room;
    public     AgentConfigDtos.AgentDto agent;
    public     String status;
    public     LocalDateTime start;
    public     LocalDateTime end;
    public     ObjectNode view;
    }

    /** 그 줄의 면접 키(EIV…. 방 · 메모 · 평가 · 리포트 · 메일이 이 키로 잇는다). 일정 줄이 없으면 빈 글자. */
    public static String keyOf(Row row) {
        return row.source == null ? "" : row.source.path("interview_key").asText("");
    }

    /** 면접 하나의 일정을 찾은 것: 면접 키와 가져온 일정의 줄(보통 하나). */
    static final class Found {
        String key;
        List<ObjectNode> sources = new ArrayList<ObjectNode>();

        /** 그 줄들의 지원자 ID(보통 하나). */
        List<String> applicantIds() {
            List<String> ids = new ArrayList<String>();
            for (ObjectNode src : sources) {
                if (!ids.contains(s(src, "applicant_id"))) {
                    ids.add(s(src, "applicant_id"));
                }
            }
            return ids;
        }
    }

    /** 면접 키(EIV…)로 그 면접의 일정을 찾는다. 면접 하나만 볼 때 일정 전체를 잇지 않으려고 쓴다. 없으면 null. */
    Found find(ExpStore.Snapshot data, String interviewKey) {
        if (interviewKey == null || interviewKey.isEmpty()) {
            return null;
        }
        Found found = new Found();
        found.key = interviewKey;
        for (ObjectNode src : data.rows(ExpKinds.INTERVIEW)) {
            if (interviewKey.equals(s(src, "interview_key"))) {
                found.sources.add(src);
            }
        }
        return found.sources.isEmpty() ? null : found;
    }

    /** 찾은 면접 하나의 줄({@link #rows} 의 그 줄과 같다). ctx 는 그 지원자와 그 면접을 읽어 둔 것이어야 한다. */
    public List<Row> rows(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, Found found) {
        List<Row> out = new ArrayList<Row>();
        for (ObjectNode src : found.sources) {
            out.add(row(data, ctx, src));
        }
        return out;
    }

    public List<Row> rows(ExpStore.Snapshot data, ExpQuestions.Ctx ctx) {
        if (!ctx.all()) {
            throw new IllegalStateException("일정 전체의 줄은 채용 전체를 읽은 것으로 만든다.");
        }
        List<Row> out = new ArrayList<Row>();
        for (ObjectNode src : data.rows(ExpKinds.INTERVIEW)) {
            out.add(row(data, ctx, src));
        }
        return out;
    }

    private static Row row(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ObjectNode src) {
        Row row = new Row();
        row.source = src;
        row.room = ctx.roomOf(s(src, "interview_key"));
        ObjectNode applicant = data.applicant(s(src, "applicant_id"));
        // 일정에 저장된 면접 종류를 먼저 쓴다(ExpScheduleItems.agentOf 와 같은 규칙)
        row.agent = ExpScheduleItems.agentOf(ctx.experienced(), s(src, "agent_id"),
                applicant == null ? null : s(applicant, "applicant_type"), s(src, "interview_type"));
        row.start = ExpViews.at(s(src, "interview_date"), s(src, "start_time"));
        row.end = ExpViews.at(s(src, "interview_date"), s(src, "end_time"));
        row.status = statusOf(row.room);
        row.view = view(data, row);
        return row;
    }

    /** 방이 없거나 시작 전이면 SCHEDULED, 진행 중이면 IN_PROGRESS, 끝났으면 DONE. */
    static String statusOf(ExpInterviewSession room) {
        return statusOf(room == null ? null : room.getSessionStatus());
    }

    /** 방의 상태 글자로 본 면접의 상태(방이 없으면 null 을 준다). */
    static String statusOf(String sessionStatus) {
        if (ExpInterviewSession.LIVE.equals(sessionStatus)) {
            return "IN_PROGRESS";
        }
        if (ExpInterviewSession.ENDED.equals(sessionStatus)) {
            return "DONE";
        }
        return "SCHEDULED";
    }

    /** 면접 종류의 이름: 그 유형의 면접 종류 이름, 없으면 정해 둔 이름 또는 코드. */
    public static String kindName(AgentConfigDtos.AgentDto agent, String code) {
        return agent != null ? agent.getName() : InterviewType.firstName(Track.EXPERIENCED, code);
    }

    private static ObjectNode view(ExpStore.Snapshot data, Row row) {
        ObjectNode src = row.source;
        List<String[]> members = new ArrayList<String[]>();
        for (JsonNode v : src.path("interviewers")) {
            members.add(new String[] { s(v, "employee_no"), s(v, "name"), s(v, "dept_name"), s(v, "knox_id"),
                    v.path("attended").asBoolean(false) ? "Y" : "" });
        }
        LocalDateTime endedAt = row.room != null && row.room.getEndedAt() != null ? row.room.getEndedAt() : row.end;
        return viewOf(keyOf(row), ExpViews.applicantRef(data, s(src, "applicant_id")), s(src, "interview_type"), row.agent,
                s(src, "match_status"), s(src, "interview_date"), s(src, "start_time"), s(src, "end_time"), row.start, endedAt,
                s(src, "room_name"), members, row.status);
    }

    /**
     * 일정 한 줄의 응답을 값만 받아 만든다(스냅숏으로 읽은 것과 조회 매퍼로 읽은 것이 같은 응답을 내게 한 곳에 둔다. 2026-12-06).
     * interviewers 의 한 줄은 { 사용자 ID, 이름, 부서, 녹스아이디, 참석("Y" 또는 빈 글) }. 글은 앞뒤 빈칸을 뺀 것을 받는다.
     */
    static ObjectNode viewOf(String interviewKey, ObjectNode applicantRef, String kindCode, AgentConfigDtos.AgentDto agent, String matchStatus,
            String date, String startTime, String endTime, LocalDateTime start, LocalDateTime endedAt, String roomName,
            List<String[]> interviewers, String status) {
        ObjectNode o = Json.object();
        // 면접 키(EIV…). 면접 방 · 메모 · 질문 API 가 이 키를 쓴다
        o.put("interviewId", interviewKey);
        o.set("applicant", applicantRef);
        o.put("interviewType", kindCode);
        o.put("interviewTypeName", kindName(agent, kindCode));
        // 면접 종류 코드와 맞는 면접 종류가 없는 일정(코드가 없거나, 사용 여부가 N이고 만든 질문도 없는 면접 종류)
        o.put("kindMissing", agent == null || !agent.isShown());
        // 맞춘 결과(저장한 값): MATCHED · DUPLICATE · UNKNOWN_KIND · NO_TYPE · NO_APPLICANT
        o.put("matchStatus", matchStatus);
        o.put("date", date);
        o.put("startTime", startTime);
        o.put("endTime", endTime);
        o.put("scheduledAt", ExpViews.iso(start));
        o.put("endedAt", ExpViews.iso(endedAt));
        o.put("room", roomName);
        ArrayNode members = o.putArray("interviewers");
        for (String[] v : interviewers) {
            ObjectNode m = members.addObject();
            m.put("employeeNo", v[0]);
            m.put("name", v[1]);
            m.put("department", v[2]);
            m.put("knoxId", v[3]);
            // 면접일에 면접 방에 들어왔는가(ATND_YN. 2026-12-18)
            m.put("attended", v.length > 4 && "Y".equals(v[4]));
        }
        o.put("status", status);
        return o;
    }
}
