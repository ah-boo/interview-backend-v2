package com.interview.experienced.schedule.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;
import com.interview.experienced.applicant.dto.ExpApplicantRefRow;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.schedule.dto.ExpScheduleCountRow;
import com.interview.experienced.schedule.dto.ExpScheduleRow;
import com.interview.experienced.schedule.mapper.ExperiencedScheduleQueryMapper;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력 > 면접 일정을 조회 매퍼로 읽어 만든다(GET /experienced/schedule. API 명세 11.2. 2026-12-06).
 * 전에는 일정 · 지원자 · 방 · 질문 묶음을 통째로 읽어 메모리에서 거르고 셌다(ExperiencedScheduleService 의 옛 구현).
 * 이제 화면에 보일 줄만 읽고(검색어 · 날짜는 SQL 의 조건), 날짜별 건수 · 면접 종류별 건수 · 전체 수는 집계로 읽는다.
 * 한 줄의 모양은 스냅숏으로 만들 때와 같은 곳에서 만든다(ExpScheduleItems): 옛 구현과 같은 응답이 나온다.
 */
@Component
@RequiredArgsConstructor
public class ExpScheduleList {

    private final ExperiencedScheduleQueryMapper queryMapper;
    private final ExpScheduleItems scheduleItems;
    private final ExpStore store;
    private final ExperiencedProperties props;

    /**
     * 면접 일정. q(이름 · 지원자 ID), date(YYYY-MM-DD. 그날만) 또는 from · to(YYYY-MM-DD. 두 날 포함)로 거른다. days 는 검색에 맞는 날만, 나머지 숫자는 전체의 것이다.
     * page · size 를 주면 거른 일정을 시각 순으로 줄 세운 뒤 그 쪽만 싣는다(2026-12-07. 둘 다 없으면 모두).
     */
    @Transactional(readOnly = true)
    public ObjectNode schedule(String q, String date, String from, String to, Integer page, Integer size) {
        // 숨기는 지원자: 마지막 면접일 + hide-days 가 오늘보다 앞 = 마지막 면접 시작이 (오늘 - hide-days) 0시보다 앞
        LocalDateTime hideBefore = Times.today().minusDays(props.getHideDays()).atStartOfDay();
        String k = q == null ? "" : q.trim().toLowerCase();
        String pattern = k.isEmpty() ? null : "%" + likeLiteral(k) + "%";

        // 화면에 보일 줄: 검색어와 날짜(또는 기간)에 맞는 것만. 날짜 꼴이 아닌 값은 맞는 날이 없다(줄이 없다)
        String day = trim(date);
        LocalDateTime start = null;
        LocalDateTime end = null;
        boolean none = false;
        if (!day.isEmpty()) {
            LocalDate picked = parse(day);
            none = picked == null;
            start = none ? null : picked.atStartOfDay();
            end = none ? null : picked.plusDays(1).atStartOfDay();
        } else {
            if (!trim(from).isEmpty()) {
                LocalDate first = parse(trim(from));
                none = first == null;
                start = none ? null : first.atStartOfDay();
            }
            if (!trim(to).isEmpty()) {
                LocalDate last = parse(trim(to));
                none = none || last == null;
                end = last == null ? null : last.plusDays(1).atStartOfDay();
            }
        }
        List<ExpScheduleRow> found = none ? new ArrayList<ExpScheduleRow>()
                : new ArrayList<ExpScheduleRow>(queryMapper.findSchedule(pattern, start, end, hideBefore));
        // 시각(분까지) 순, 같으면 장소 순(그것도 같으면 일정 번호 순: 읽어 온 순서를 지킨다). 응답의 scheduledAt · room 과 같은 값으로 줄 세운다.
        // 줄 세운 뒤 쪽을 자르고, 실을 줄만 응답의 모양으로 만든다(면접위원 · 사람 정보도 그 줄의 것만 읽는다)
        Collections.sort(found, new Comparator<ExpScheduleRow>() {
            @Override
            public int compare(ExpScheduleRow x, ExpScheduleRow y) {
                int c = x.getStartAt().truncatedTo(ChronoUnit.MINUTES).compareTo(y.getStartAt().truncatedTo(ChronoUnit.MINUTES));
                return c != 0 ? c : ExpScheduleItems.t(x.getPlaceName()).compareTo(ExpScheduleItems.t(y.getPlaceName()));
            }
        });
        ObjectNode out = Json.object();
        List<ExpScheduleRow> shown = found;
        if (page != null || size != null) {
            PageResponse<ExpScheduleRow> sliced = PageResponse.slice(found, page, size);
            shown = sliced.getItems();
            out.put("page", sliced.getPage());
            out.put("size", sliced.getSize());
        } else {
            out.put("page", 0);
            out.put("size", found.size());
        }
        out.put("matched", found.size());
        ArrayNode items = out.putArray("items");
        for (ExpScheduleItems.Item item : scheduleItems.build(shown)) {
            items.add(item.view);
        }

        // 날짜별 건수: 검색어에 맞는 것만(날짜로 거르기 전)
        Map<String, Long> days = new TreeMap<String, Long>();
        for (ExpScheduleCountRow c : queryMapper.countByDay(pattern, hideBefore)) {
            days.put(c.getDayStart().toLocalDate().toString(), c.getRowCount());
        }
        ArrayNode dayList = out.putArray("days");
        for (Map.Entry<String, Long> e : days.entrySet()) {
            ObjectNode d = dayList.addObject();
            d.put("date", e.getKey());
            d.put("count", e.getValue().intValue());
        }

        // 나머지 숫자는 전체의 것
        ExpScheduleCountRow all = queryMapper.countAll(hideBefore);
        out.put("total", all.getRowCount().intValue());
        out.put("dayCount", all.getDayCount().intValue());

        // 면접 종류마다 건수(일정에 들어 있는 면접 종류 코드마다. 유형마다 이름이 다르면 " / "로 잇는다).
        // 코드와 이름의 순서는 일정 번호가 앞선 것 먼저다(옛 구현이 일정 번호 순으로 훑으며 처음 나온 순서로 적었다)
        List<ExpScheduleCountRow> groups = new ArrayList<ExpScheduleCountRow>(queryMapper.countByKindAndType(hideBefore));
        Collections.sort(groups, new Comparator<ExpScheduleCountRow>() {
            @Override
            public int compare(ExpScheduleCountRow x, ExpScheduleCountRow y) {
                return x.getFirstScheduleNumber().compareTo(y.getFirstScheduleNumber());
            }
        });
        List<AgentConfigDtos.AgentDto> agents = scheduleItems.experiencedAgents();
        int kindMissing = 0;
        Map<String, List<String>> typeNames = new LinkedHashMap<String, List<String>>();
        Map<String, Integer> typeCounts = new HashMap<String, Integer>();
        for (ExpScheduleCountRow g : groups) {
            String code = ExpScheduleItems.t(g.getInterviewKindCode());
            // 지원자 줄이 없는 일정은 유형으로 찾지 않는다(빈 유형과 가른다. ExpScheduleItems.agentOf 와 같다)
            AgentConfigDtos.AgentDto agent = g.getApplicantCount() == 0 ? null
                    : ExpScheduleItems.agentOf(agents, ExpScheduleItems.t(g.getApplicantType()), code);
            int count = g.getRowCount().intValue();
            if (agent == null || !agent.isShown()) {
                kindMissing += count;
            }
            String name = ExpSchedule.kindName(agent, code);
            if (!typeNames.containsKey(code)) {
                typeNames.put(code, new ArrayList<String>());
                typeCounts.put(code, Integer.valueOf(0));
            }
            if (!typeNames.get(code).contains(name)) {
                typeNames.get(code).add(name);
            }
            typeCounts.put(code, Integer.valueOf(typeCounts.get(code).intValue() + count));
        }
        ArrayNode byType = out.putArray("byType");
        for (Map.Entry<String, List<String>> e : typeNames.entrySet()) {
            ObjectNode t = byType.addObject();
            t.put("interviewType", e.getKey());
            t.put("interviewTypeName", ExpStore.join(" / ", e.getValue().toArray(new String[0])));
            t.put("count", typeCounts.get(e.getKey()).intValue());
        }
        out.put("kindMissing", kindMissing);

        // 면접 일정이 없는 지원자
        ArrayNode unscheduled = out.putArray("unscheduled");
        for (ExpApplicantRefRow a : queryMapper.findUnscheduled()) {
            unscheduled.add(ExpViews.applicantRef(ExpScheduleItems.t(a.getApplicantNumber()), ExpScheduleItems.t(a.getName()),
                    ExpScheduleItems.t(a.getApplicantType()), ExpScheduleItems.t(a.getApplyDepartmentCode()),
                    ExpScheduleItems.t(a.getApplyDepartmentName())));
        }
        ExpScheduleCountRow applicants = queryMapper.countApplicants(hideBefore, Times.today().atStartOfDay());
        out.put("applicantCount", applicants.getApplicantCount().intValue());
        out.set("lastSync", store.syncView(applicants.getKeptCount().intValue()));
        // 면접 일정 받기는 지원자 정보 받기와 따로 돈다(2026-12-17): 화면의 "마지막으로 가져온 때"는 이것을 쓴다
        out.set("lastScheduleSync", store.scheduleSyncView());
        // 일정에 들어 있는 면접위원 수(면접위원 권한의 근거가 된다)
        out.put("interviewerCount", (int) queryMapper.countInterviewers(hideBefore));
        return out;
    }

    /** 끝난 면접의 줄(일정 번호 순. 숨기는 지원자의 것은 뺀다). AI 리포트 목록이 리포트 · 메일 상태를 붙여 쓴다. */
    @Transactional(readOnly = true)
    public List<ExpSchedule.Row> endedRows() {
        return scheduleItems.asRows(queryMapper.findEnded(hideBefore()));
    }

    /** 지원자 수(숨기는 지원자는 뺀다). */
    @Transactional(readOnly = true)
    public int applicantCount() {
        return queryMapper.countApplicants(hideBefore(), Times.today().atStartOfDay()).getApplicantCount().intValue();
    }

    /** 숨기는 지원자를 가르는 시각: 마지막 면접 시작이 이보다 앞이면 숨긴다. */
    private LocalDateTime hideBefore() {
        return Times.today().minusDays(props.getHideDays()).atStartOfDay();
    }

    private static String trim(String text) {
        return text == null ? "" : text.trim();
    }

    private static LocalDate parse(String day) {
        try {
            return LocalDate.parse(day);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** LIKE 에서 글자 그대로 찾도록 \ % _ 앞에 \ 를 붙인다(XML 의 ESCAPE '\' 와 짝이다). */
    static String likeLiteral(String text) {
        StringBuilder out = new StringBuilder(text.length() + 4);
        for (char c : text.toCharArray()) {
            if (c == '\\' || c == '%' || c == '_') {
                out.append('\\');
            }
            out.append(c);
        }
        return out.toString();
    }
}
