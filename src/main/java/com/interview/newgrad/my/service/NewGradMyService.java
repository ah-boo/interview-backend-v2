package com.interview.newgrad.my.service;

import static com.interview.newgrad.common.service.NewGradStore.n;
import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradQuestion;
import com.interview.newgrad.generation.repository.NewGradQuestionRepository;
import com.interview.newgrad.generation.service.NewGradAskedMarks;
import com.interview.newgrad.generation.service.NewGradBrief;
import com.interview.newgrad.generation.service.NewGradCandidates;
import com.interview.newgrad.generation.service.NewGradQuestions;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.repository.NewGradInterviewerGroupRepository;
import com.interview.newgrad.schedule.repository.NewGradInterviewerScheduleRepository;
import com.interview.newgrad.schedule.service.NewGradGroups;
import com.interview.newgrad.schedule.service.NewGradScheduleStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.persona.entity.Persona;
import com.interview.persona.service.PersonaService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 신입(API 명세의 "면접위원" 장. 제안): 내가 평가위원으로 들어 있는 조, 조의 지원자마다 사전 리포트와 질문.
 * - 마감하지 않은 채용 시즌의 조를 본다. 마감했어도 내 신입 면접위원 권한이 남아 있는 동안은 본다(2026-12-23). 목록은 그런 시즌을 모두 훑고, 조 하나는 시즌 · 면접 종류 · 조 코드로 가린다
 *   (인성 A1 과 직무 A1 은 다른 조다). 지웠거나, 권한이 끝난 뒤의 마감한 시즌이면 404 SEASON_NOT_OPEN.
 * - 조 면접에서는 그 조의 면접 종류의 질문만 준다(인성 조에서는 임원면접, 직무 조에서는 기술면접).
 * - 로그인한 사람의 사번이 그 조의 면접위원 줄에 있어야 한다. 아니면 404 GROUP_NOT_FOUND(관리자도 같다).
 * - 질문은 관리자 화면(신입 > 지원자 · 질문)의 생성 결과와 같은 것이다(기본 질문 묶음). personaId 를 주면 그 페르소나의 질문(페르소나 묶음)이다
 *   (2026-12-15 C-5. 12/14 설계 6-4). 화면은 칩으로 고르고, 고른 페르소나는 DB 에 두지 않는다(브라우저가 기억한다).
 * - 면접위원의 신입 질문 다시 만들기 · 처음 질문으로는 없앴다(2026-12-15 사용자 "없애기(설계대로)"). 앞에 만든 면접위원 묶음은 DB 에 남지만 보이지 않는다.
 * - 물었음 표시(2026-12-05): 늘 기본 질문에 나만의 표시를 한다({@link NewGradAskedMarks}). 페르소나 질문의 id 를 보내도 짝인 기본 질문에 붙는다(2026-12-15).
 * 시즌 없는 앞 판의 경로는 없앴다(2026-12-05. 프런트가 시즌별 경로로 옮겼다). seasonId · type 이 null 인 갈래는 부르는 곳이 없다.
 */
@Service
@RequiredArgsConstructor
public class NewGradMyService {

    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final NewGradQuestions questions;
    private final PersonaService personaService;
    private final NewGradQuestionRepository questionRepository;
    private final NewGradAskedMarks askedMarks;
    private final NewGradMyGroupList myGroupList;
    private final NewGradScheduleStore scheduleStore;
    private final NewGradInterviewerScheduleRepository memberRepository;
    private final NewGradInterviewerGroupRepository groupRepository;
    private final com.interview.user.service.PersonDirectory people;
    private final com.interview.common.Presence presence;
    private final com.interview.user.service.GrantService grants;

    /** 내가 들어가는 조: 볼 수 있는 시즌 모두에서(날짜 → 시즌 → 면접 종류 → 조 코드 순. 날짜 없는 조는 맨 뒤). 조회 매퍼로 내 조만 읽는다. */
    public ObjectNode groups(CurrentUser user) {
        return myGroupList.groups(user);
    }

    /** 조 하나(내가 들어가는 조만). */
    public ObjectNode group(String seasonId, String type, String code, CurrentUser user) {
        NewGradRecruitment season = season(seasonId, user);
        // 조의 지원자 이름 · 지원부문만 쓰므로 좁은 칸만 읽는다(2026-12-07)
        return groupView(season, myGroup(store.scheduleSnapshot(season), type, code, user), true);
    }

    /** 조 면접 화면에 들어왔다(2026-12-17. API 명세 12.1). 면접일이면 내 참석을 남기고, 아니면 아무것도 하지 않는다. */
    public void enter(String seasonId, String type, String code, CurrentUser user) {
        NewGradRecruitment season = season(seasonId, user);
        NewGradGroups.Group g = myGroup(store.scheduleSnapshot(season), type, code, user);
        if (Times.today().toString().equals(g.date)) { // 다른 날은 시즌을 잠그지 않는다. 날짜는 잠근 뒤에 다시 본다
            scheduleStore.attendToday(season.getId(), g.kind, g.code, user.getEmployeeNo());
        }
    }

    /**
     * 조 면접 화면에 "지금 있다"고 알리고, 그 조의 면접위원이 누가 참석했고 누가 접속 중인지 받는다(2026-12-18. API 명세 12.1).
     * 응답 { onlineSeconds, interviewers[{ employeeNo, name, attended, online, me }] }(녹스아이디 순). 조(시즌 × 면접 종류 × 조)마다 따로다:
     * 신입은 한 조가 지원자 여럿을 잇달아 보므로 지원자마다가 아니라 조마다 본다.
     * 볼 수 있는 사람은 조 면접 화면과 같다: 볼 수 없는 시즌은 404 SEASON_NOT_OPEN, 내가 들어가는 조가 아니면 404 GROUP_NOT_FOUND.
     * 면접일이면 내 참석을 남기고(enter 와 같다. 이미 참석이면 그대로) 내 줄의 마지막 참석 일시를 지금으로 바꾼다. 다른 날이면 읽기만 한다.
     * 화면이 20초쯤마다 부르므로 시즌 전체(지원자 · 일정)를 읽지 않는다(그 조의 면접위원 줄과 조의 면접 날짜만).
     */
    public ObjectNode presence(String seasonId, String type, String code, CurrentUser user) {
        NewGradRecruitment season = season(seasonId, user);
        List<NewGradInterviewerSchedule> members = type == null || code == null ? new ArrayList<NewGradInterviewerSchedule>()
                : memberRepository.findByRecruitmentIdAndInterviewKindCodeAndGroupCodeAndDeletedFalseOrderByUserIdAsc(season.getId(), type, code);
        String me = user.getEmployeeNo();
        NewGradInterviewerSchedule mine = null;
        for (NewGradInterviewerSchedule m : members) {
            if (m.getUserId().equals(me)) {
                mine = m;
            }
        }
        if (mine == null) {
            throw ApiException.notFound("GROUP_NOT_FOUND", "내가 들어가는 조가 아닙니다.");
        }
        java.time.LocalDateTime now = Times.now();
        java.time.LocalDateTime interviewAt = groupRepository.interviewAtOf(season.getId(), type, code).orElse(null);
        boolean seen = false;
        if (interviewAt != null && interviewAt.toLocalDate().equals(Times.today())) {
            if (!Boolean.TRUE.equals(mine.getAttended())) {
                // 아직 참석이 아니다: enter 와 같은 길로 남긴다(시즌을 잠그고 날짜를 다시 본다). 한 번뿐이다
                scheduleStore.attendToday(season.getId(), type, code, me);
            }
            seen = memberRepository.seen(season.getId(), type, code, me, Boolean.TRUE, now) == 1;
        }
        List<String> numbers = new ArrayList<String>();
        for (NewGradInterviewerSchedule m : members) {
            numbers.add(m.getUserId());
        }
        Map<String, com.interview.user.service.PersonDirectory.Person> persons = people.findAll(numbers);
        ObjectNode out = Json.object();
        out.put("onlineSeconds", presence.onlineSeconds());
        ArrayNode list = out.putArray("interviewers");
        for (NewGradInterviewerSchedule m : members) {
            boolean isMe = m.getUserId().equals(me);
            com.interview.user.service.PersonDirectory.Person p = persons.get(m.getUserId());
            // 방금 바꾼 내 줄은 다시 읽지 않고 지금으로 본다
            presence.add(list, m.getUserId(), p == null || p.getName() == null ? NewGradNames.UNKNOWN : p.getName(),
                    Boolean.TRUE.equals(m.getAttended()) || (isMe && seen), isMe && seen ? now : m.getLastAttendedAt(), isMe, now);
        }
        return out;
    }

    /** 그 시즌에서 지원자 한 명의 지원자 정보만 읽는다(면접 일정은 시즌 전체. 2026-12-07). */
    private NewGradStore.Snapshot one(NewGradRecruitment season, String applicantNo) {
        return store.snapshot(season, Collections.singletonList(applicantNo));
    }

    /** 면접위원이 볼 수 있는 시즌: 마감하지 않은 것(면접 준비 · 면접 진행. 2026-12-15)과, 내 신입 권한이 남아 있으면 마감한 것도(2026-12-23). 시즌 없는 앞 판의 경로(null)는 기본 시즌. */
    private NewGradRecruitment season(String seasonId, CurrentUser user) {
        if (seasonId == null) {
            return seasons.defaultSeason();
        }
        NewGradRecruitment season = seasons.find(seasonId);
        if (season == null || (season.isClosed() && !grants.hasNewGradGrant(user.getEmployeeNo()))) {
            throw ApiException.notFound("SEASON_NOT_OPEN", "진행 중인 채용 시즌의 조가 아닙니다. 신입 면접 목록으로 돌아가 주세요.");
        }
        return season;
    }

    /** type 이 null 이면(앞 판의 경로) 면접 종류를 가리지 않고 조 코드가 같은 첫 조. */
    private static NewGradGroups.Group myGroup(NewGradStore.Snapshot data, String type, String code, CurrentUser user) {
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            if ((type == null || type.equals(g.kind)) && g.code.equals(code) && g.hasMember(user.getEmployeeNo())) {
                return g;
            }
        }
        throw ApiException.notFound("GROUP_NOT_FOUND", "내가 들어가는 조가 아닙니다.");
    }

    /**
     * { seasonId, seasonName, interviewType, interviewTypeName, groupCode, date, (locked), interviewers[{ employeeNo, name, department }],
     * applicants[{ order, applicantNo, name, … }] }
     */
    static ObjectNode groupView(NewGradRecruitment season, NewGradGroups.Group g, boolean withLocked) {
        ObjectNode o = Json.object();
        o.put("seasonId", season.getId());
        o.put("seasonName", season.getName());
        o.put("interviewType", g.kind);
        o.put("interviewTypeName", NewGradKinds.kindName(g.kind));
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

    /**
     * 조 면접에서 지원자 한 명: { applicant, brief, interviews[{ interviewType, interviewTypeName, agent, questions, regen(늘 null), note, defaultPersona(늘 null),
     * kindSummary, personas[], personaId, personaStale }] }. personaId(2026-12-15): 그 페르소나의 질문. 없으면 404, 쓰지 않으면 400 PERSONA_NOT_AVAILABLE.
     */
    public ObjectNode applicant(String seasonId, String type, String code, String applicantNo, String personaId, CurrentUser user) {
        String pid = personaId == null || personaId.trim().isEmpty() ? null : personaId.trim();
        if (pid != null) {
            personaService.requireAvailable(pid);
        }
        // 이 지원자의 것만 읽는다(2026-12-07. 지원자 정보는 그 지원자의 줄만, 조를 찾는 면접 일정은 시즌 전체)
        NewGradStore.Snapshot data = one(season(seasonId, user), applicantNo);
        return view(data, questions.context(data, Collections.singletonList(applicantNo)), myGroup(data, type, code, user), type != null,
                applicantNo, pid);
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

    /** kindOnly: 그 조의 면접 종류의 질문만 준다(시즌 있는 경로). 아니면 그 유형의 면접 종류 모두(앞 판의 경로). */
    private ObjectNode view(NewGradStore.Snapshot data, NewGradQuestions.Ctx ctx, NewGradGroups.Group g, boolean kindOnly, String applicantNo,
            String personaId) {
        ObjectNode row = scheduleRow(g, applicantNo);
        ObjectNode info = infoRow(data, applicantNo);
        List<NewGradQuestions.QSet> sets = ctx.setsOf(info);

        ObjectNode out = Json.object();
        ObjectNode applicant = applicantRef(row);
        applicant.put("applicantType", NewGradCandidates.typeCode(info));
        applicant.put("finalEducation", s(info, "final_education"));
        out.set("applicant", applicant);
        out.set("brief", NewGradBrief.of(data, applicantNo, ctx.reportContent(applicantNo), ctx.blindedOf(applicantNo)));
        ArrayNode interviews = out.putArray("interviews");
        List<NewGradQuestions.QSet> shown = new ArrayList<NewGradQuestions.QSet>();
        for (NewGradQuestions.QSet set : sets) {
            if (kindOnly && !set.agent.getInterviewType().equals(g.kind)) {
                continue;
            }
            shown.add(set);
            ObjectNode o = interviews.addObject();
            o.put("interviewType", set.agent.getInterviewType());
            o.put("interviewTypeName", set.agent.getName());
            o.set("agent", NewGradQuestions.agentBrief(set.agent));
            // 2026-12-15: 기본 질문은 페르소나 없이 만든다(API 명세 12.1)
            o.putNull("defaultPersona");
            // 그 면접 종류의 리포트(요약 + 확인할 점. 2026-12-14. API 명세 12.1)
            o.set("kindSummary", questions.kindSummary(set));
            // 기본 질문: 지금 쓰는 묶음의 것(다시 만드는 동안에도 앞의 질문이 보인다). 면접위원의 다시 만들기는 없앴다(2026-12-15)
            ArrayNode qs = set.current == null ? Json.array() : questions.questions(set.current.getId());
            o.set("questions", qs);
            o.putNull("regen");
            // 질문이 없을 때의 까닭(만들기 전 · 실패 · 만드는 중)
            o.put("note", qs.size() > 0 ? "" : set.inFlight() ? "질문을 만드는 중입니다." : set.reason);
        }
        // 페르소나 칩과, personaId 를 주면 그 페르소나의 질문(관리자 질문 상세와 같은 규칙. API 명세 10.2 "페르소나 질문")
        List<Persona> enabled = new ArrayList<Persona>();
        for (Persona p : personaService.list()) {
            if (p.isEnabled()) {
                enabled.add(p);
            }
        }
        questions.putPersonas(out, data.recruitmentId(), applicantNo, shown, enabled, personaId);
        return out;
    }

    /** 그 조에서 내가 해 둔 표시: { items: { 접수번호: ["질문 id", "질문 id#꼬리 순번"] } }. 표시가 없는 지원자는 뺀다. */
    public ObjectNode asked(String seasonId, String type, String code, CurrentUser user) {
        // 지원자는 좁은 칸만 읽는다(2026-12-07. 유형 · 접수번호만 쓴다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(season(seasonId, user));
        return askedView(data, myGroup(data, type, code, user), user);
    }

    /**
     * 표시 하나를 켜고 끈다. body: { interviewType, questionId, followUp(예상 꼬리 질문이면 0부터의 순번, 질문이면 null), asked }.
     * 꼬리 질문을 켜면 위 질문도 켜고, 질문을 끄면 그 꼬리 질문도 끈다. 지금 내게 보이는 질문이 아니면 409 QUESTION_CHANGED.
     * 면접일이 지난 조에서도 된다(질문을 바꾸는 것만 막는다).
     */
    public ObjectNode markAsked(String seasonId, String type, String code, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = one(season(seasonId, user), applicantNo);
        NewGradGroups.Group g = myGroup(data, type, code, user);
        scheduleRow(g, applicantNo);
        String kind = body == null ? "" : body.path("interviewType").asText("");
        if (!kind.isEmpty() && !kind.equals(g.kind)) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류를 골라 주세요.");
        }
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        Map<String, List<String>> shown = shownQuestions(shownSetId(kindSet(ctx, data, g.kind, applicantNo)));
        String questionId = body == null ? "" : body.path("questionId").asText("");
        // 페르소나 질문의 id 면 짝인 기본 질문에 붙인다(2026-12-15. 칩을 바꿔도 표시가 그대로 보인다)
        if (!shown.containsKey(questionId) && !questionId.isEmpty()) {
            NewGradQuestion styled = questionRepository.findById(questionId).orElse(null);
            if (styled != null && styled.getDefaultQuestionId() != null && shown.containsKey(styled.getDefaultQuestionId())) {
                questionId = styled.getDefaultQuestionId();
            }
        }
        List<String> followUps = shown.get(questionId);
        JsonNode fu = body == null ? null : body.get("followUp");
        int index = fu == null || fu.isNull() ? -1 : fu.asInt(-2);
        if (followUps == null || index < -1 || index >= followUps.size()) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        boolean on = body.path("asked").asBoolean(false);
        List<String> turnOn = new ArrayList<String>();
        List<String> turnOff = new ArrayList<String>();
        if (index < 0) {
            if (on) {
                turnOn.add(questionId);
            } else {
                turnOff.add(questionId);
                turnOff.addAll(followUps);
            }
        } else if (on) {
            turnOn.add(questionId);
            turnOn.add(followUps.get(index));
        } else {
            turnOff.add(followUps.get(index));
        }
        askedMarks.change(user.getEmployeeNo(), turnOn, turnOff);
        return askedView(data, g, user);
    }

    private ObjectNode askedView(NewGradStore.Snapshot data, NewGradGroups.Group g, CurrentUser user) {
        List<String> applicantNos = new ArrayList<String>();
        for (ObjectNode r : g.applicants) {
            applicantNos.add(s(r, "applicant_no"));
        }
        NewGradQuestions.Ctx ctx = questions.context(data, applicantNos);
        ObjectNode out = Json.object();
        ObjectNode items = out.putObject("items");
        for (String applicantNo : applicantNos) {
            Map<String, List<String>> shown = shownQuestions(shownSetId(kindSet(ctx, data, g.kind, applicantNo)));
            List<String> ids = new ArrayList<String>();
            for (Map.Entry<String, List<String>> e : shown.entrySet()) {
                ids.add(e.getKey());
                ids.addAll(e.getValue());
            }
            Set<String> marked = askedMarks.marked(user.getEmployeeNo(), ids);
            if (marked.isEmpty()) {
                continue;
            }
            ArrayNode keys = items.putArray(applicantNo);
            for (Map.Entry<String, List<String>> e : shown.entrySet()) {
                if (marked.contains(e.getKey())) {
                    keys.add(e.getKey());
                }
                for (int i = 0; i < e.getValue().size(); i++) {
                    if (marked.contains(e.getValue().get(i))) {
                        keys.add(e.getKey() + "#" + i);
                    }
                }
            }
        }
        return out;
    }

    /** 그 지원자의 그 면접 종류의 묶음(그 유형에 그 면접 종류가 없으면 null). */
    private static NewGradQuestions.QSet kindSet(NewGradQuestions.Ctx ctx, NewGradStore.Snapshot data, String kind, String applicantNo) {
        for (NewGradQuestions.QSet set : ctx.setsOf(infoRow(data, applicantNo))) {
            if (set.agent.getInterviewType().equals(kind)) {
                return set;
            }
        }
        return null;
    }

    /** 물었음 표시를 붙이는 묶음: 기본 질문의 지금 묶음(2026-12-15 부터 면접위원 묶음은 보이지 않는다). 없으면 null. */
    private static String shownSetId(NewGradQuestions.QSet set) {
        return set == null || set.current == null ? null : set.current.getId();
    }

    /** 그 묶음의 준비된 질문 ID → 그 질문의 예상 꼬리 질문 ID(순서대로. 화면의 followUps[] 와 같은 순서). */
    private Map<String, List<String>> shownQuestions(String questionSetId) {
        Map<String, List<String>> out = new LinkedHashMap<String, List<String>>();
        if (questionSetId == null) {
            return out;
        }
        List<NewGradQuestion> all = new ArrayList<NewGradQuestion>(
                questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(questionSetId)));
        Collections.sort(all, new Comparator<NewGradQuestion>() {
            @Override
            public int compare(NewGradQuestion x, NewGradQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() == null) {
                out.put(q.getId(), new ArrayList<String>());
            }
        }
        for (NewGradQuestion q : all) {
            if (q.getParentQuestionId() != null && out.containsKey(q.getParentQuestionId())) {
                out.get(q.getParentQuestionId()).add(q.getId());
            }
        }
        return out;
    }
}
