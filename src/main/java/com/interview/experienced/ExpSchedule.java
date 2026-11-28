package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewStatus;
import com.interview.room.Room;
import com.interview.room.RoomService;

import lombok.RequiredArgsConstructor;

/**
 * 가져온 면접 일정의 줄을 우리 면접(IV_INTERVIEW) · 방 · 에이전트와 이어 화면의 한 줄로 만든다. 일정 탭과 면접 평가 탭이 같이 쓴다.
 * 상태는 면접의 상태에서 온다: SCHEDULED(시작 전) · IN_PROGRESS(면접 방에서 시작함) · DONE(면접 방에서 끝냄).
 * 아무도 시작하지 않은 면접은 면접 시간이 지나도 SCHEDULED 로 남는다.
 */
@Component
@RequiredArgsConstructor
class ExpSchedule {

    private final ExpInterviewLinkRepository linkRepository;
    private final RoomService roomService;

    /** 면접 일정의 한 줄과 그 뒤의 것들. */
    static final class Row {
        ObjectNode source;
        ExpInterviewLink link;
        Interview interview;
        Room room;
        AgentConfigDtos.AgentDto agent;
        String status;
        LocalDateTime start;
        LocalDateTime end;
        ObjectNode view;
    }

    List<Row> rows(ExpStore.Snapshot data, ExpQuestions.Ctx ctx) {
        Map<String, ExpInterviewLink> links = new HashMap<String, ExpInterviewLink>();
        List<Long> interviewIds = new ArrayList<Long>();
        for (ExpInterviewLink l : linkRepository.findAll()) {
            links.put(l.getSourceInterviewId(), l);
            interviewIds.add(l.getInterviewId());
        }
        Map<Long, Room> rooms = new HashMap<Long, Room>();
        for (Room room : roomService.findByInterviewIds(interviewIds)) {
            rooms.put(room.getInterviewId(), room);
        }
        List<Row> out = new ArrayList<Row>();
        for (ObjectNode src : data.rows(ExpKinds.INTERVIEW)) {
            Row row = new Row();
            row.source = src;
            row.link = links.get(s(src, "interview_id"));
            row.interview = row.link == null ? null : ctx.interviewById.get(row.link.getInterviewId());
            row.room = row.interview == null ? null : rooms.get(row.interview.getId());
            ObjectNode applicant = data.applicant(s(src, "applicant_id"));
            row.agent = ctx.agentOf(s(applicant, "career_type"), s(src, "interview_type"));
            row.start = ExpViews.at(s(src, "interview_date"), s(src, "start_time"));
            row.end = ExpViews.at(s(src, "interview_date"), s(src, "end_time"));
            row.status = statusOf(row.interview);
            row.view = view(data, row);
            out.add(row);
        }
        return out;
    }

    static String statusOf(Interview i) {
        if (i == null) {
            return "SCHEDULED";
        }
        if (i.getStatus() == InterviewStatus.IN_PROGRESS) {
            return "IN_PROGRESS";
        }
        if (i.getStatus() == InterviewStatus.EVALUATING || i.getStatus() == InterviewStatus.DONE) {
            return "DONE";
        }
        return "SCHEDULED";
    }

    /** 면접 종류의 이름: 그 유형의 면접 종류 이름, 없으면 정해 둔 이름 또는 코드. */
    static String kindName(AgentConfigDtos.AgentDto agent, String code) {
        if (agent != null) {
            return agent.getName();
        }
        return "JOB".equals(code) ? "직무 면접" : "PERSONALITY".equals(code) ? "인성 면접" : code;
    }

    private static ObjectNode view(ExpStore.Snapshot data, Row row) {
        ObjectNode src = row.source;
        ObjectNode o = Json.object();
        // 면접 번호: 우리 면접(IV_INTERVIEW)의 id. 면접 방 · 메모 · 질문 API 가 이 번호를 쓴다. 면접을 만들지 못한 일정(맞는 면접 유형이 없음)은 채용 시스템의 번호 그대로
        if (row.interview != null) {
            o.put("interviewId", row.interview.getId());
        } else {
            o.put("interviewId", s(src, "interview_id"));
        }
        o.set("applicant", ExpViews.applicantRef(data, s(src, "applicant_id")));
        o.put("interviewType", s(src, "interview_type"));
        o.put("interviewTypeName", kindName(row.agent, s(src, "interview_type")));
        // 면접 종류 코드와 맞는 면접 종류가 없는 일정(코드가 없거나 한 번도 쓰지 않은 면접 종류)
        o.put("kindMissing", row.agent == null || (!row.agent.isEnabled() && !row.agent.isEverUsed()));
        o.put("date", s(src, "interview_date"));
        o.put("startTime", s(src, "start_time"));
        o.put("endTime", s(src, "end_time"));
        o.put("scheduledAt", ExpViews.iso(row.start));
        LocalDateTime endedAt = row.room != null && row.room.getEndedAt() != null ? row.room.getEndedAt() : row.end;
        o.put("endedAt", ExpViews.iso(endedAt));
        o.put("room", s(src, "room_name"));
        ArrayNode members = o.putArray("interviewers");
        for (JsonNode v : src.path("interviewers")) {
            ObjectNode m = members.addObject();
            m.put("employeeNo", s(v, "employee_no"));
            m.put("name", s(v, "name"));
            m.put("department", s(v, "dept_name"));
            m.put("knoxId", s(v, "knox_id"));
        }
        o.put("status", row.status);
        return o;
    }
}
