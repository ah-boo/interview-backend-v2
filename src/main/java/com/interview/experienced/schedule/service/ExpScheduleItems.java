package com.interview.experienced.schedule.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.common.Chunks;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.schedule.dto.ExpInterviewerRow;
import com.interview.experienced.schedule.dto.ExpScheduleRow;
import com.interview.experienced.schedule.mapper.ExperiencedScheduleQueryMapper;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 조회 매퍼로 읽은 경력 면접 일정의 줄(ExpScheduleRow)을 응답의 한 줄로 만든다(2026-12-06).
 * 내 경력 면접 목록(ExpMyInterviewList)과 면접 일정(ExpScheduleList)이 함께 쓴다.
 * 한 줄의 모양은 스냅숏으로 만들 때와 같은 곳에서 만든다(ExpSchedule.viewOf, ExpViews.applicantRef).
 */
@Component
@RequiredArgsConstructor
public class ExpScheduleItems {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final ExperiencedScheduleQueryMapper queryMapper;
    private final AgentConfigService agentConfigService;
    private final PersonDirectory people;

    /** 만든 한 줄: 읽은 줄, 그 면접의 면접 종류(없으면 null), 상태, 응답의 한 줄. */
    public static final class Item {
    public     ExpScheduleRow row;
    public     AgentConfigDtos.AgentDto agent;
    public     String status;
    public     ObjectNode view;
    }

    /** 읽은 줄마다 한 줄을 만든다(순서는 그대로). 면접위원은 그 면접들의 것만 읽고, 이름 · 부서는 사내 사람 정보에서 찾는다. */
    public List<Item> build(List<? extends ExpScheduleRow> rows) {
        List<String> keys = new ArrayList<String>();
        for (ExpScheduleRow r : rows) {
            keys.add(r.getInterviewId());
        }
        Map<String, List<ExpInterviewerRow>> membersOf = new HashMap<String, List<ExpInterviewerRow>>();
        Set<String> numbers = new LinkedHashSet<String>();
        for (List<String> chunk : Chunks.of(keys)) {
            for (ExpInterviewerRow m : queryMapper.findInterviewers(chunk)) {
                List<ExpInterviewerRow> list = membersOf.get(m.getInterviewId());
                if (list == null) {
                    list = new ArrayList<ExpInterviewerRow>();
                    membersOf.put(m.getInterviewId(), list);
                }
                list.add(m);
                numbers.add(m.getUserId());
            }
        }
        Map<String, PersonDirectory.Person> persons = people.findAll(numbers);
        List<AgentConfigDtos.AgentDto> agents = experiencedAgents();

        List<Item> out = new ArrayList<Item>();
        for (ExpScheduleRow r : rows) {
            Item item = new Item();
            item.row = r;
            String kind = t(r.getInterviewKindCode());
            String type = typeOf(r);
            item.agent = agentOf(agents, t(r.getAgentId()), r.getFoundApplicantNumber() == null ? null : type, kind);
            String date = r.getStartAt().toLocalDate().toString();
            String startTime = r.getStartAt().format(HM);
            String endTime = r.getEndAt() == null ? "" : r.getEndAt().format(HM);
            LocalDateTime end = ExpViews.at(date, endTime);
            item.status = ExpSchedule.statusOf(r.getSessionStatus());
            List<String[]> members = new ArrayList<String[]>();
            List<ExpInterviewerRow> list = membersOf.get(r.getInterviewId());
            if (list != null) {
                for (ExpInterviewerRow m : list) {
                    PersonDirectory.Person p = persons.get(m.getUserId());
                    members.add(new String[] { t(m.getUserId()), p == null || p.getName() == null || p.getName().isEmpty() ? "-" : t(p.getName()),
                            p == null ? "" : t(p.getDepartmentName()), t(m.getUserId()), "Y".equals(m.getAttended()) ? "Y" : "" });
                }
            }
            boolean found = r.getFoundApplicantNumber() != null;
            ObjectNode applicant = ExpViews.applicantRef(t(r.getApplicantNumber()), found ? t(r.getApplicantName()) : "", type,
                    found ? t(r.getApplyDepartmentCode()) : "", found ? t(r.getApplyDepartmentName()) : "");
            item.view = ExpSchedule.viewOf(t(r.getInterviewId()), applicant, kind, item.agent, t(r.getMatchStatus()), date, startTime, endTime,
                    ExpViews.at(date, startTime), r.getSessionEndedAt() != null ? r.getSessionEndedAt() : end, t(r.getPlaceName()), members,
                    item.status);
            out.add(item);
        }
        return out;
    }

    /**
     * 읽은 줄을 스냅숏으로 만든 줄(ExpSchedule.Row)의 모양으로 바꾼다: 면접 키 · 면접 종류 · 상태 · 응답의 한 줄만 채운다.
     * 끝난 면접의 리포트 · 메일 상태를 붙이는 코드(ExperiencedScheduleService.works)를 그대로 쓰려고 둔다(상태 판정을 한 곳에 둔다).
     */
    List<ExpSchedule.Row> asRows(List<? extends ExpScheduleRow> rows) {
        List<ExpSchedule.Row> out = new ArrayList<ExpSchedule.Row>();
        for (Item item : build(rows)) {
            ExpSchedule.Row row = new ExpSchedule.Row();
            row.source = com.interview.common.json.Json.object();
            row.source.put("interview_key", t(item.row.getInterviewId()));
            row.agent = item.agent;
            row.status = item.status;
            row.view = item.view;
            out.add(row);
        }
        return out;
    }

    /** 경력의 면접 종류 전부(쓰지 않는 것 포함. ExpQuestions.Ctx.experienced 와 같다). */
    List<AgentConfigDtos.AgentDto> experiencedAgents() {
        List<AgentConfigDtos.AgentDto> out = new ArrayList<AgentConfigDtos.AgentDto>();
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getTrack() == Track.EXPERIENCED) {
                out.add(a);
            }
        }
        return out;
    }

    /**
     * 그 일정의 면접 종류: 일정에 저장된 것(agent_id)을 먼저 쓴다. 방 · 질문이 그 저장된 것을 쓰므로 화면도 같은 것을 보여야 한다
     * (지원자의 유형이나 면접 종류의 코드가 일정을 맞춘 뒤에 바뀌어도 어긋나지 않는다. 2026-12-07).
     * 저장된 것이 없으면(맞추지 못한 일정) 유형 · 면접 종류 코드로 찾는다.
     * typeCode 가 null 이면 지원자 줄이 없는 일정이라 유형으로 찾지 않는다(빈 유형은 신입박사(석사) 에이전트로 찾으므로 둘을 가른다. 2026-12-29).
     */
    static AgentConfigDtos.AgentDto agentOf(List<AgentConfigDtos.AgentDto> agents, String agentId, String typeCode, String interviewType) {
        if (agentId != null && !agentId.isEmpty()) {
            for (AgentConfigDtos.AgentDto a : agents) {
                if (agentId.equals(a.getId())) {
                    return a;
                }
            }
        }
        return typeCode == null ? null : agentOf(agents, typeCode, interviewType);
    }

    /** 그 유형 · 그 면접 종류 코드의 면접 종류(ExpQuestions.Ctx.agentOf 와 같다). 없으면 null. */
    static AgentConfigDtos.AgentDto agentOf(List<AgentConfigDtos.AgentDto> agents, String typeCode, String interviewType) {
        // 지원자의 유형을 에이전트 유형으로 바꿔 찾는다(2026-12-29)
        String agentType = ExpTypes.agentType(typeCode);
        for (AgentConfigDtos.AgentDto a : agents) {
            if (agentType.equals(a.getApplicantType()) && interviewType.equals(a.getInterviewType())) {
                return a;
            }
        }
        return null;
    }

    /** 그 줄의 지원자 유형(지원자 줄이 없으면 빈 글). */
    private static String typeOf(ExpScheduleRow r) {
        return r.getFoundApplicantNumber() == null ? "" : t(r.getApplicantType());
    }

    /** 빈 칸은 빈 글로, 글은 앞뒤 빈칸을 뺀다(스냅숏의 줄을 읽는 ExpStore.s 와 같다). */
    static String t(String text) {
        return text == null ? "" : text.trim();
    }
}
