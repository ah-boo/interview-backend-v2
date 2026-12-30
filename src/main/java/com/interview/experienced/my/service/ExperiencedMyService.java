package com.interview.experienced.my.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.json.Json;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.service.ExpBrief;
import com.interview.experienced.generation.service.ExpQuestions;
import com.interview.experienced.room.service.ExpRoomService;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.experienced.schedule.service.ExpSchedule;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaParts;
import com.interview.persona.service.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 경력(API 명세의 "면접위원" 장. 제안): 내가 면접위원인 면접, 면접 하나의 사전 리포트와 준비된 질문, 끝난 뒤의 AI 리포트.
 * - 로그인한 사람의 사번이 가져온 일정의 면접위원에 있어야 한다. 아니면 404 MY_INTERVIEW_NOT_FOUND(관리자도 같다).
 * - 면접은 면접 키(EIV…)로 가리킨다. 면접 방 · 내 메모 · 질문 API 가 같은 키를 쓴다.
 * - 사전 리포트는 그 지원자의 지금 쓰는 사전 리포트다.
 * - 질문은 관리자 화면(경력 > 지원자 · 질문)의 기본 질문 묶음이다. personaId 를 주면 그 페르소나의 질문(페르소나 묶음. API 명세 12.2 "페르소나 칩").
 *   면접 방의 질문 목록(GET /interviews/{id}/questions)도 기본 질문 묶음을 읽는다(물었음은 면접위원마다 따로다).
 * - 면접위원의 질문 다시 만들기 · 처음 질문으로는 2026-12-15 에 없앴다(신입과 같다). 앞에 만든 면접위원 묶음은 DB 에 남지만 보이지 않는다.
 * - 끝난 면접에는 AI 리포트(새 표 `ITV_EXP_INTV_RPT`) · 내게 보내는 메일의 상태 · 내 평가(리포트 항목마다 적는 글. 나만 본다)가 붙는다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedMyService {

    private final ExpStore store;
    private final ExpQuestions questions;
    private final ExpAttachments attachments;
    private final ExperiencedScheduleService scheduleService;
    private final ExperiencedProperties props;
    private final ExpRoomService roomService;
    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewScheduleInterviewerRepository interviewerRepository;
    private final ExpMyInterviewList myInterviewList;
    private final PersonaService personaService;
    private final com.interview.user.service.PersonDirectory people;
    private final com.interview.common.Presence presence;

    /**
     * 면접 방에 "지금 있다"고 알리고, 그 면접의 면접위원이 누가 참석했고 누가 접속 중인지 받는다(2026-12-18. API 명세 12.1).
     * 응답 { onlineSeconds, interviewers[{ employeeNo, name, attended, online, me }] }(녹스아이디 순).
     * 볼 수 있는 사람은 면접 방과 같다: 없는 면접은 404 INTERVIEW_NOT_FOUND, 그 면접의 면접위원이 아니면 403.
     * 면접일에 참석(방 열기가 남긴다)한 내 줄의 마지막 참석 일시만 지금으로 바꾼다. 다른 날이거나 아직 참석이 아니면 읽기만 한다.
     * 화면이 20초쯤마다 부르므로 지원자 · 에이전트 설정은 읽지 않는다(일정 줄 하나와 그 면접의 면접위원 줄만).
     */
    public ObjectNode presence(String interviewKey, CurrentUser user) {
        ExpInterviewSchedule schedule = interviewKey == null || interviewKey.isEmpty() ? null : scheduleRepository.findById(interviewKey).orElse(null);
        if (schedule == null || schedule.isDeleted()) {
            throw ApiException.notFound("INTERVIEW_NOT_FOUND", "면접을 찾을 수 없습니다.");
        }
        List<ExpInterviewScheduleInterviewer> members = interviewerRepository
                .findByInterviewIdAndDeletedFalseOrderByUserIdAsc(schedule.getInterviewId());
        String me = user.getEmployeeNo();
        boolean mine = false;
        for (ExpInterviewScheduleInterviewer m : members) {
            mine = mine || m.getUserId().equals(me);
        }
        if (!mine) {
            throw ApiException.forbidden("이 면접의 면접위원이 아닙니다.");
        }
        java.time.LocalDateTime now = com.interview.common.Times.now();
        boolean seen = schedule.getStartAt() != null && schedule.getStartAt().toLocalDate().equals(com.interview.common.Times.today())
                && interviewerRepository.seen(schedule.getInterviewId(), me, Boolean.TRUE, now) == 1;
        List<String> numbers = new ArrayList<String>();
        for (ExpInterviewScheduleInterviewer m : members) {
            numbers.add(m.getUserId());
        }
        java.util.Map<String, com.interview.user.service.PersonDirectory.Person> persons = people.findAll(numbers);
        ObjectNode out = Json.object();
        out.put("onlineSeconds", presence.onlineSeconds());
        com.fasterxml.jackson.databind.node.ArrayNode list = out.putArray("interviewers");
        for (ExpInterviewScheduleInterviewer m : members) {
            boolean isMe = m.getUserId().equals(me);
            com.interview.user.service.PersonDirectory.Person p = persons.get(m.getUserId());
            // 방금 바꾼 내 줄은 다시 읽지 않고 지금으로 본다
            presence.add(list, m.getUserId(), p == null || p.getName() == null || p.getName().isEmpty() ? "-" : p.getName(),
                    Boolean.TRUE.equals(m.getAttended()) || (isMe && seen), isMe && seen ? now : m.getLastAttendedAt(), isMe, now);
        }
        return out;
    }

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

    /**
     * 면접 종류 코드와 지원자 번호로 면접 키를 찾는다(2026-12-18 사용자 결정. API 명세 12.2).
     * 글로벌인재채용이 두 값으로 바로가기 주소를 만든다. 지원자 한 명에게 같은 종류의 면접은 하나다(둘 이상이면 고르지 않고 409).
     * 일정이 없으면 404 EXP_INTERVIEW_NOT_READY(아직 가져오지 않았다), 짝이 맞은(MATCHED) 일정을 먼저 고르고 그래도 둘 이상이면 409 EXP_INTERVIEW_AMBIGUOUS, 내가 면접위원이 아니면 404 MY_INTERVIEW_NOT_FOUND.
     */
    public ObjectNode interviewKey(String interviewType, String applicantId, CurrentUser user) {
        String type = interviewType == null ? "" : interviewType.trim();
        String applicant = applicantId == null ? "" : applicantId.trim();
        if (type.isEmpty() || applicant.isEmpty()) {
            throw ApiException.validation("면접 종류 코드와 지원자 번호를 모두 주세요.");
        }
        List<ExpInterviewSchedule> found = scheduleRepository.findByApplicantNumberAndInterviewKindCodeAndDeletedFalse(applicant, type);
        if (found.isEmpty()) {
            throw ApiException.notFound("EXP_INTERVIEW_NOT_READY", "아직 준비되지 않은 면접입니다. 면접 일정을 가져온 뒤에 열 수 있습니다.");
        }
        // 같은 지원자 · 같은 면접 종류로 겹쳐 들어온 일정은 하나만 MATCHED 이고 나머지는 DUPLICATE 로 남는다(ExpInterviewSchedules).
        // 짝이 맞은 것을 먼저 고른다. 그래도 둘 이상일 때만 정할 수 없다고 답한다
        List<ExpInterviewSchedule> matched = new ArrayList<ExpInterviewSchedule>();
        for (ExpInterviewSchedule s : found) {
            if (ExpInterviewSchedule.MATCHED.equals(s.getMatchStatus())) {
                matched.add(s);
            }
        }
        if (!matched.isEmpty()) {
            found = matched;
        }
        if (found.size() > 1) {
            throw ApiException.conflict("EXP_INTERVIEW_AMBIGUOUS", "이 지원자의 같은 종류 면접 일정이 둘 이상입니다. 관리자에게 알려 주세요.");
        }
        String interviewId = found.get(0).getInterviewId();
        boolean mine = false;
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(interviewId)) {
            mine = mine || m.getUserId().equals(user.getEmployeeNo());
        }
        if (!mine) {
            throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
        }
        ObjectNode out = Json.object();
        out.put("interviewId", interviewId);
        return out;
    }

    /** 면접 하나: 일정 줄 + agent, brief, myPersona, defaultPersona, regen(늘 null), personas, personaId, personaStale, durationMinutes, followUp, regenLocked, questions, questionNote, report, myMail, transcript */
    public ObjectNode interview(String id, CurrentUser user) {
        return interview(id, null, user);
    }

    /** personaId(2026-12-15): 주면 그 페르소나의 질문. 없으면 404 PERSONA_NOT_FOUND, 쓰지 않으면 400 PERSONA_NOT_AVAILABLE. */
    public ObjectNode interview(String id, String personaId, CurrentUser user) {
        String pid = personaId == null || personaId.trim().isEmpty() ? null : personaId.trim();
        // 이 면접의 지원자 줄만 읽는다(2026-12-07. 전체 지원자의 정보를 읽지 않는다)
        ExpStore.Snapshot data = store.forInterview(id);
        ExperiencedScheduleService.One one = myOne(data, id);
        ExpSchedule.Row row = myRow(one, user);
        if (pid != null) {
            personaService.requireAvailable(pid);
        }
        ObjectNode out = view(data, one.ctx, row, user);
        putPersonas(out, data, one.ctx, row, pid);
        return out;
    }

    /**
     * 페르소나 칩(API 명세 12.2. 2026-12-15): 관리자 지원자 상세(11.2)와 같은 personas[] · personaId · personaStale 을 면접 하나에 붙이고,
     * personaId 를 주면 questions 를 그 페르소나의 질문으로 바꾼다(없으면 빈 배열, 까닭은 questionNote).
     */
    private void putPersonas(ObjectNode out, ExpStore.Snapshot data, ExpQuestions.Ctx ctx, ExpSchedule.Row row, String personaId) {
        String applicantId = s(row.source, "applicant_id");
        ObjectNode holder = Json.object();
        ObjectNode one = holder.putArray("interviews").addObject();
        one.put("interviewType", row.agent == null ? "" : row.agent.getInterviewType());
        one.set("questions", out.get("questions"));
        List<Persona> enabled = new ArrayList<Persona>();
        for (Persona p : personaService.list()) {
            if (p.isEnabled()) {
                enabled.add(p);
            }
        }
        questions.putPersonas(holder, applicantId, ctx.setsOf(data.applicant(applicantId)), enabled, personaId);
        out.set("personas", one.get("personas"));
        out.put("personaId", personaId);
        out.put("personaStale", one.path("personaStale").asBoolean());
        if (personaId != null) {
            ArrayNode qs = (ArrayNode) one.get("questions");
            decorate(qs);
            out.set("questions", qs);
            if (qs.size() == 0) {
                out.put("questionNote", one.path("note").asText(""));
            }
        }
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

    /** baseText · rewritten: 페르소나의 표현을 덧입히기 전의 문장과 덧입혔는지. Agent 가 만든 문장 그대로라 같은 글 · false 다. */
    private static void decorate(ArrayNode qs) {
        for (JsonNode q : qs) {
            ((ObjectNode) q).put("baseText", q.path("text").asText(""));
            ((ObjectNode) q).put("rewritten", false);
        }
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
        // 그 면접 종류의 면접 종류별 요약(2026-12-15. API 명세 12.2. 신입 12.1 과 같다): 관리자 지원자 상세와 같은 사전 리포트를 그린다
        if (mySet == null) {
            out.putNull("kindSummary");
        } else {
            out.set("kindSummary", questions.kindSummary(mySet));
        }

        // 기본 질문 묶음을 만들 때 쓴 페르소나(2026-12-15 부터 새로 만든 기본 질문은 페르소나 없이라 null). 면접위원의 다시 만들기가 없어 내 페르소나도 같다
        Persona base = mySet == null || mySet.current == null ? null : personaOf(mySet.current);
        out.set("myPersona", PersonaParts.brief(base));
        out.set("defaultPersona", PersonaParts.brief(base));
        out.put("defaultRenewed", false);
        long minutes = row.start == null || row.end == null ? 0 : Duration.between(row.start, row.end).toMinutes();
        out.put("durationMinutes", minutes);
        // 면접 방의 꼬리 질문 추천: pick = 한 번에 추천하는 수(에이전트의 꼬리 질문 추천 설정), max = 질문 하나에 자동으로 추천하는 횟수(app.experienced.follow-up-max)
        ObjectNode followUp = out.putObject("followUp");
        followUp.put("pick", row.agent == null ? 0 : row.agent.getFollowUpCount());
        followUp.put("max", props.getFollowUpMax());
        // 면접이 시작됐다(진행 중 · 완료). 면접위원의 다시 만들기를 없애(2026-12-15) 화면은 쓰지 않는다
        out.put("regenLocked", !"SCHEDULED".equals(row.status));
        // 날짜 규칙으로 지금 면접을 시작할 수 있는가(화면의 "면접 시작" 단추. 방을 시작할 때의 확인과 같은 규칙)
        out.put("startableToday", roomService.startableToday(row.start));

        // 늘 기본 질문: 지금 쓰는 기본 질문 묶음(면접 방이 읽는 질문과 같은 ID). 면접위원 묶음은 보이지 않는다(2026-12-15)
        out.putNull("regen");
        ArrayNode qs = mySet != null && mySet.current != null ? questions.questions(mySet.current.getId()) : Json.array();
        String note = "";
        if (qs.size() == 0) {
            note = mySet == null ? "맞는 면접 종류가 없어 질문을 만들지 않았습니다."
                    : mySet.inFlight() ? "질문을 만드는 중입니다." : mySet.reason;
        }
        decorate(qs);
        out.set("questions", qs);
        out.put("questionNote", note);
        // HR면접은 기술면접 뒤에 만든다(2026-12-21. API 명세 11.3 · 12.2): 기다리는 면접 종류("TECH" 또는 null)와 끝난 기술면접 AI 리포트의 요약(없으면 null)
        out.put("waitingFor", mySet == null ? null : mySet.waitingFor);
        if (mySet == null) {
            out.putNull("previousInterview");
        } else {
            out.set("previousInterview", questions.previousInterview(mySet));
        }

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
            // 대화 전체(2026-12-16. 면접 후 화면): 지금 쓰는 받아 적은 말
            out.set("transcript", roomService.transcriptOf(ExpSchedule.keyOf(row)));
        } else {
            out.putNull("report");
            out.putNull("myMail");
            out.putNull("transcript");
        }
        return out;
    }
}
