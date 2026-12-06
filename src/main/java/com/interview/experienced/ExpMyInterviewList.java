package com.interview.experienced;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.agentconfig.Track;
import com.interview.auth.CurrentUser;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.user.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원의 내 경력 면접 목록을 조회 매퍼로 읽어 만든다(GET /me/experienced/interviews. API 명세 12.2. 2026-12-06).
 * 전에는 일정 · 지원자 · 방 · 질문 묶음을 통째로 읽은 뒤 내 것을 골랐다(ExperiencedMyService 의 옛 구현). 이제 내 면접만 조인으로 읽는다.
 * 응답의 한 줄은 일정 화면과 같은 곳에서 만든다(ExpSchedule.viewOf, ExperiencedScheduleService.reportView): 옛 구현과 같은 응답이 나온다.
 */
@Component
@RequiredArgsConstructor
public class ExpMyInterviewList {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final ExperiencedMyQueryMapper queryMapper;
    private final AgentConfigService agentConfigService;
    private final PersonDirectory people;
    private final ExperiencedProperties props;
    private final ExpReportWork reportWork;

    /** { items[] }: 내가 면접위원인 면접(시각 순). 끝난 면접에는 AI 리포트 작업의 상태가 붙는다. */
    @Transactional(readOnly = true)
    public ObjectNode list(CurrentUser user) {
        // 숨기는 지원자: 마지막 면접일 + hide-days 가 오늘보다 앞 = 마지막 면접 시작이 (오늘 - hide-days) 0시보다 앞
        LocalDateTime hideBefore = Times.today().minusDays(props.getHideDays()).atStartOfDay();
        List<ExpMyInterviewRow> rows = queryMapper.findMyInterviews(user.getEmployeeNo(), hideBefore);

        // 그 면접들의 면접위원(이름 · 부서는 사내 사람 정보)
        List<String> keys = new ArrayList<String>();
        for (ExpMyInterviewRow r : rows) {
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
                numbers.add(m.getEmployeeNumber());
            }
        }
        Map<String, PersonDirectory.Person> persons = people.findAll(numbers);
        List<AgentConfigDtos.AgentDto> agents = experiencedAgents();

        List<ObjectNode> items = new ArrayList<ObjectNode>();
        for (ExpMyInterviewRow r : rows) {
            String kind = t(r.getInterviewKindCode());
            String type = r.getFoundApplicantNumber() == null ? "" : t(r.getApplicantType());
            AgentConfigDtos.AgentDto agent = agentOf(agents, type, kind);
            String date = r.getStartAt().toLocalDate().toString();
            String startTime = r.getStartAt().format(HM);
            String endTime = r.getEndAt() == null ? "" : r.getEndAt().format(HM);
            LocalDateTime end = ExpViews.at(date, endTime);
            String status = ExpSchedule.statusOf(r.getSessionStatus());
            List<String[]> members = new ArrayList<String[]>();
            List<ExpInterviewerRow> list = membersOf.get(r.getInterviewId());
            if (list != null) {
                for (ExpInterviewerRow m : list) {
                    PersonDirectory.Person p = persons.get(m.getEmployeeNumber());
                    members.add(new String[] { t(m.getEmployeeNumber()), p == null || p.getName() == null || p.getName().isEmpty() ? "-" : t(p.getName()),
                            p == null ? "" : t(p.getDepartmentName()), t(m.getKnoxId()) });
                }
            }
            ObjectNode applicant = ExpViews.applicantRef(t(r.getApplicantNumber()),
                    r.getFoundApplicantNumber() == null ? "" : t(r.getApplicantName()), type,
                    r.getFoundApplicantNumber() == null ? "" : t(r.getApplyDepartmentCode()),
                    r.getFoundApplicantNumber() == null ? "" : t(r.getApplyDepartmentName()));
            ObjectNode item = ExpSchedule.viewOf(t(r.getInterviewId()), applicant, kind, agent, t(r.getMatchStatus()), date, startTime, endTime,
                    ExpViews.at(date, startTime), r.getSessionEndedAt() != null ? r.getSessionEndedAt() : end, t(r.getPlaceName()), members, status);
            if ("DONE".equals(status)) {
                item.set("report", ExperiencedScheduleService.reportView(agent, r.getReportInterviewId() != null, r.getReportStatus(),
                        r.getReportAttemptCount() == null ? 0 : r.getReportAttemptCount().intValue(), r.getReportGeneratedAt(),
                        r.getReportFailureReason(), r.getReportSkipReason(), r.getReportNextAttemptAt(), reportWork.maxAttempts()));
            } else {
                item.putNull("report");
            }
            items.add(item);
        }
        // 시각 순(같은 시각이면 일정 번호 순: 읽어 온 순서를 지킨다)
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

    private List<AgentConfigDtos.AgentDto> experiencedAgents() {
        List<AgentConfigDtos.AgentDto> out = new ArrayList<AgentConfigDtos.AgentDto>();
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getTrack() == Track.EXPERIENCED) {
                out.add(a);
            }
        }
        return out;
    }

    /** 그 유형 · 그 면접 종류 코드의 면접 종류(ExpQuestions.Ctx.agentOf 와 같다). 없으면 null. */
    private static AgentConfigDtos.AgentDto agentOf(List<AgentConfigDtos.AgentDto> agents, String typeCode, String interviewType) {
        for (AgentConfigDtos.AgentDto a : agents) {
            if (typeCode.equals(a.getApplicantType()) && interviewType.equals(a.getInterviewType())) {
                return a;
            }
        }
        return null;
    }

    /** 빈 칸은 빈 글로, 글은 앞뒤 빈칸을 뺀다(스냅숏의 줄을 읽는 ExpStore.s 와 같다). */
    private static String t(String text) {
        return text == null ? "" : text.trim();
    }
}
