package com.interview.experienced.generation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;

import lombok.RequiredArgsConstructor;

/**
 * 경력 HR면접(HR)이 보는 "앞 면접"(그 지원자의 기술면접 TECH)의 결과(2026-12-21 사용자 결정. API 명세 11.3 · 18.5 「앞선 기술면접 결과」).
 * - 앞 면접: 그 지원자의 짝이 맞은(MATCHED) TECH 일정 하나. 방이 끝났고(ENDED) AI 리포트(`ITV_EXP_INTV_RPT`)에 내용이 있을 때만 "결과가 있다".
 *   리포트를 다시 만드는 중(다시 받아 적은 말로)이어도 앞에 만든 내용이 있으면 그것을 쓴다.
 * - Agent 가 읽어 가는 지원자 자료에 싣는 값({@link #partsFor})과 화면에 주는 요약({@link #viewOf})을 리포트 내용(API 명세 4.3 ReportContent)에서 옮긴다.
 *   받아 적은 대화 · 지원자 이름 · 면접위원 이름은 싣지 않는다(리포트의 qaHighlights · quote · seqs 도 옮기지 않는다).
 * - 길이는 여기서 자른다: 글은 줄마다 300자, 목록은 5줄, checkResults 는 10줄.
 * 질문을 만들 때 실은 값을 따로 저장하지 않는다(새 표 · 새 칸 없음). 화면의 값은 읽는 때의 리포트다.
 * 기다리는지(waitingFor)는 {@link ExpQuestions} 가 일정 · 방과 함께 가른다.
 */
@Component
@RequiredArgsConstructor
public class ExpPreviousInterviews {

    /** 앞 면접의 면접 종류 코드(기술면접)와 그것을 보는 면접 종류 코드(HR면접). */
    static final String PREVIOUS_KIND = InterviewType.TECH;
    static final String WAITING_KIND = InterviewType.HR;

    static final int MAX_TEXT = 300;
    static final int MAX_LINES = 5;
    static final int MAX_CHECK_RESULTS = 10;

    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewReportRepository interviewReportRepository;
    private final AgentConfigService agentConfigService;
    private final ExperiencedProperties props;

    /** 끝난 앞 면접과 그 AI 리포트. */
    public static final class Found {
    public     String interviewType;
    public     String interviewTypeName;
        LocalDateTime endedAt;
    public     JsonNode content;
    }

    /** 이 면접 종류가 앞 면접의 결과를 보는가: 설정이 켜져 있고 HR면접(HR)이다. */
    boolean applies(String interviewKindCode) {
        return props.isHrAfterJob() && WAITING_KIND.equals(interviewKindCode);
    }

    /** 그 지원자의 끝난 기술면접과 AI 리포트. 일정이 없거나 · 끝나지 않았거나 · 리포트 내용이 없으면 null. */
    Found find(String applicantId) {
        ExpInterviewSchedule job = null;
        for (ExpInterviewSchedule s : scheduleRepository.findByApplicantNumberAndInterviewKindCodeAndDeletedFalse(applicantId, PREVIOUS_KIND)) {
            if (ExpInterviewSchedule.MATCHED.equals(s.getMatchStatus())) {
                job = s;
            }
        }
        if (job == null) {
            return null;
        }
        ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(job.getInterviewId()).orElse(null);
        if (room == null || !ExpInterviewSession.ENDED.equals(room.getSessionStatus())) {
            return null;
        }
        ExpInterviewReport report = interviewReportRepository.findById(job.getInterviewId()).orElse(null);
        if (report == null || report.isDeleted() || report.getContent() == null || !report.getContent().isObject()
                || report.getContent().size() == 0) {
            return null;
        }
        Found found = new Found();
        found.interviewType = PREVIOUS_KIND;
        found.interviewTypeName = InterviewType.firstName(Track.EXPERIENCED, PREVIOUS_KIND);
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getId().equals(job.getAgentId()) && a.getName() != null && !a.getName().trim().isEmpty()) {
                found.interviewTypeName = a.getName().trim();
            }
        }
        found.endedAt = room.getEndedAt();
        found.content = report.getContent();
        return found;
    }

    /**
     * 지원자 조회의 「앞선 기술면접 결과」에 싣는 값(API 명세 18.5. 옮기는 규칙은 4.1). 그 면접 종류가 보지 않거나({@link #applies}) 끝난 기술면접의 AI 리포트가 없으면 null(보내지 않는다).
     */
    List<AgentDtos.PreviousInterviewPart> partsFor(String applicantId, String interviewKindCode) {
        if (!applies(interviewKindCode)) {
            return null;
        }
        Found found = find(applicantId);
        return found == null ? null : Collections.singletonList(part(found));
    }

    /** 확인 결과의 상태 코드를 사람이 읽는 이름으로. AI 가 읽는 글과 메일에는 코드 대신 이 이름을 싣는다(코드를 주면 AI 가 "PARTIAL" 을 그대로 옮겨 적는다). */
    public static String statusName(String status) {
        return "CONFIRMED".equals(status) ? "확인됨" : "PARTIAL".equals(status) ? "일부 확인" : "확인 안 됨";
    }

    public static AgentDtos.PreviousInterviewPart part(Found found) {
        JsonNode c = found.content;
        AgentDtos.PreviousInterviewPart p = new AgentDtos.PreviousInterviewPart();
        // Agent 에는 Agent 가 아는 면접 유형(JOB)으로 보낸다. 화면에 주는 값(viewOf)은 우리 코드(TECH)다
        p.setInterviewType(InterviewType.of(found.interviewType).name());
        p.setInterviewTypeName(found.interviewTypeName);
        p.setHeadline(cut(c.path("headline").asText("")));
        p.setOverallComment(cut(c.path("overallComment").asText("")));
        p.setStrengths(lines(c.path("strengths")));
        p.setConcerns(lines(c.path("concerns")));
        p.setNextRoundChecks(lines(c.path("nextRoundChecks")));
        List<AgentDtos.PreviousCheckResult> results = new ArrayList<AgentDtos.PreviousCheckResult>();
        for (JsonNode r : c.path("checkResults")) {
            String title = cut(r.path("title").asText(""));
            if (title.isEmpty() || results.size() >= MAX_CHECK_RESULTS) {
                continue;
            }
            // 지원자의 말(quote)과 발화 번호(seqs)는 옮기지 않는다
            results.add(new AgentDtos.PreviousCheckResult(title, r.path("status").asText(""), cut(r.path("finding").asText(""))));
        }
        p.setCheckResults(results);
        return p;
    }

    /**
     * 화면에 주는 요약(API 명세 11.3): { interviewType, interviewTypeName, endedAt, headline, strengths[], concerns[], nextRoundChecks[] }.
     * 그 면접 종류가 보지 않거나 끝난 기술면접의 AI 리포트가 없으면 null 노드.
     */
    JsonNode viewOf(String applicantId, String interviewKindCode) {
        Found found = applies(interviewKindCode) ? find(applicantId) : null;
        if (found == null) {
            return Json.object().nullNode();
        }
        AgentDtos.PreviousInterviewPart p = part(found);
        ObjectNode o = Json.object();
        o.put("interviewType", found.interviewType);
        o.put("interviewTypeName", p.getInterviewTypeName());
        o.put("endedAt", ExpViews.iso(found.endedAt));
        o.put("headline", p.getHeadline());
        put(o.putArray("strengths"), p.getStrengths());
        put(o.putArray("concerns"), p.getConcerns());
        put(o.putArray("nextRoundChecks"), p.getNextRoundChecks());
        return o;
    }

    private static void put(ArrayNode to, List<String> lines) {
        for (String line : lines) {
            to.add(line);
        }
    }

    /** 빈 줄을 빼고 앞에서 5줄, 줄마다 300자. */
    private static List<String> lines(JsonNode array) {
        List<String> out = new ArrayList<String>();
        for (JsonNode x : array) {
            String line = cut(x.asText(""));
            if (!line.isEmpty() && out.size() < MAX_LINES) {
                out.add(line);
            }
        }
        return out;
    }

    private static String cut(String s) {
        String t = s == null ? "" : s.trim();
        return t.length() <= MAX_TEXT ? t : t.substring(0, MAX_TEXT);
    }
}
