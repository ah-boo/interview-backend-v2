package com.interview.experienced.schedule.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.experienced.sync.service.ExpImporter;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 경력 면접 일정의 저장(표 둘: `ITV_EXP_INTV_SCHD`, `ITV_EXP_INTV_SCHD_INTVR`).
 * 규칙은 `docs/db-v2/20261204/experienced-db.md` 2절 6번 · 3.11 · 3.12절(2026-12-05):
 * - 불러올 때마다 갱신한다. 면접ID로 견주어 바뀐 줄은 고치고, 새 줄은 넣고, 오지 않은 줄은 지움 표시한다.
 * - 면접일이 지났거나 면접 방을 시작한 일정은 바꾸지 않는다(오지 않아도 지우지 않는다).
 *   다만 진행하지 않은(면접 방을 시작하지 않은) 일정은 다시 등록되면 바꾼다(2026-12-18 사용자 결정. {@link #refresh} 0단계):
 *   같은 면접ID 로 면접 날짜가 바뀌어 오면 그 날짜로 고치고, 면접 시각이 지난 뒤 같은 지원자 · 같은 면접 종류의 뒤 일정이 다른 면접ID 로 오면 옛 일정을 지움 표시한다.
 *   진행한 면접(면접 방을 시작했거나 면접위원이 한 명이라도 참석했다)이 있으면 같은 지원자 · 같은 면접 종류로 새로 온 일정은 저장하지 않는다.
 * - 면접위원은 달라진 사람의 줄만 지우고 · 넣고 · 고친다(이름 · 부서는 저장하지 않는다).
 * - 지원자의 유형 + 면접 종류 코드로 경력 에이전트를 찾아 맞춘 결과를 남긴다. 같은 지원자의 같은 면접 종류는 하나만 맞춘다(빠른 일정이 먼저).
 * 읽는 쪽에는 앞 판과 같은 칸 이름의 줄로 돌려준다({@link #rows}).
 * 트랜잭션은 부르는 쪽의 것을 쓴다({@link ExpImporter}).
 */
@Component
@RequiredArgsConstructor
public class ExpInterviewSchedules {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewScheduleInterviewerRepository interviewerRepository;
    private final ExpApplicantRepository applicantRepository;
    private final AgentConfigService agentConfigService;
    private final PersonDirectory people;

    /** 갱신한 결과. */
    public static final class Result {
        /** 받은 면접 일정 수(필수 칸이 빈 줄 · 면접ID가 겹친 줄 · 다시 등록된 면접의 규칙으로 받지 않은 줄은 뺀다) */
    public     int received;
        /** 필수 칸(면접ID · 지원자ID · 면접 종류 · 면접일 · 시작 시각)이 비었거나 면접ID가 겹쳐, 또는 다시 등록된 면접의 규칙(0단계)으로 받지 않은 줄 수. 저장하지 않는 값이다 */
    public     int skipped;
        /** 맞춘 결과가 MATCHED 가 아닌 일정 수(지우지 않은 일정 전체에서) */
    public     int alerts;
    }

    long count() {
        return scheduleRepository.count();
    }

    /**
     * 정보를 바꾸지 않는 지원자: 면접일이 지났거나 면접 방을 시작한(started: 면접 키) 면접 일정이 하나라도 있다(2026-12-17).
     * 수정된 지원자 정보가 와도 받지 않는다(보던 사전 리포트 · 질문이 바뀌지 않게. 질문 잠금과 같은 기준).
     */
    public Set<String> frozenApplicants(Set<String> started) {
        LocalDate today = Times.today();
        Set<String> out = new HashSet<String>();
        for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
            if (!e.isDeleted() && (e.getStartAt().toLocalDate().isBefore(today) || started.contains(e.getInterviewId()))) {
                out.add(e.getApplicantNumber());
            }
        }
        return out;
    }

    /**
     * 받은 면접 일정 줄로 갱신한다. rows: 받은 줄(칸 이름은 가져오는 곳의 것: interview_id, applicant_id, interview_type, interview_date,
     * start_time, end_time, room_name, interviewers[]{employee_no, knox_id}). started: 면접 방을 시작한(진행 중이거나 끝난) 면접의 면접 키(EIV…).
     * 지원자 정보를 넣은 뒤에 부른다(지원자의 유형으로 맞춘다).
     */
    public Result refresh(List<ObjectNode> rows, Set<String> started, String who, LocalDateTime now) {
        LocalDate today = Times.today();
        Map<String, ExpInterviewSchedule> all = new LinkedHashMap<String, ExpInterviewSchedule>();
        // 바꾸지 않는 일정: 면접일이 지났거나 면접 방을 시작했다(진행하지 않은 일정이 다시 등록된 경우는 아래 0에서 푼다)
        Set<String> locked = new HashSet<String>();
        for (ExpInterviewSchedule e : scheduleRepository.findAll()) {
            all.put(e.getScheduleNumber(), e);
            if (!e.isDeleted() && (e.getStartAt().toLocalDate().isBefore(today) || started.contains(e.getInterviewId()))) {
                locked.add(e.getScheduleNumber());
            }
        }

        Result result = new Result();
        Map<String, ObjectNode> incoming = new LinkedHashMap<String, ObjectNode>();
        if (rows != null) {
            for (ObjectNode r : rows) {
                String id = s(r, "interview_id");
                // 키 · 면접 종류가 우리 칸보다 길면 조용히 빼지 않고 알리고 멈춘다(2026-12-17). 비어 있는 줄만 받지 않는다
                ExpRows.fit(r, "interview_id", 30);
                ExpRows.fit(r, "applicant_id", 20);
                ExpRows.fit(r, "interview_type", 30);
                boolean bad = id.isEmpty() || s(r, "applicant_id").isEmpty() || s(r, "interview_type").isEmpty()
                        || ExpViews.at(s(r, "interview_date"), s(r, "start_time")) == null;
                if (bad || incoming.containsKey(id)) {
                    result.skipped++;
                    continue;
                }
                incoming.put(id, r);
            }
        }
        // 받은 일정이 하나도 없는데 지울 일정이 있으면 채용 쪽의 문제로 보고 멈춘다(2026-12-23): 그대로 가면 앞으로의 면접 일정이 모두 지워진다
        if (incoming.isEmpty()) {
            for (ExpInterviewSchedule e : all.values()) {
                if (!e.isDeleted() && !locked.contains(e.getScheduleNumber())) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY, "EXP_SOURCE_FAILED",
                            "채용 시스템에서 받은 면접 일정이 0건이라 있던 일정을 지우지 않고 그대로 두었습니다. 채용 시스템의 면접 일정을 확인해 주세요.");
                }
            }
        }

        // 0. 다시 등록된 면접(2026-12-18 사용자 결정)
        //    - 같은 면접ID 로 면접 날짜만 바뀌어 왔다: 진행하지 않은 일정이면 면접일이 지났어도 그 날짜로 고친다(잠금을 푼다)
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            ExpInterviewSchedule mine = all.get(entry.getKey());
            if (mine != null && locked.contains(entry.getKey()) && !started.contains(mine.getInterviewId())
                    && !mine.getStartAt().toLocalDate().equals(startOf(entry.getValue()).toLocalDate())) {
                locked.remove(entry.getKey());
            }
        }
        //    진행한 면접: 면접 방을 시작했거나, 면접위원이 한 명이라도 참석한(면접일에 면접 방에 들어온) 일정이다.
        //    "면접 시작"을 누르지 않고 면접을 본 경우에 그 일정과 참석 기록이 지워지지 않게 한다(2026-12-18 사용자 결정).
        //    참석만 있는 일정은 이번 받기 뒤에도 남는 것만 센다(받은 줄에 날짜가 그대로 왔거나 잠긴 일정. 날짜가 바뀌면 참석을 비우므로 세지 않는다)
        Set<String> attended = new HashSet<String>();
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findAll()) {
            if (!m.isDeleted() && Boolean.TRUE.equals(m.getAttended())) {
                attended.add(m.getInterviewId());
            }
        }
        Set<String> done = new HashSet<String>(); // 진행한 면접의 면접ID
        for (ExpInterviewSchedule e : all.values()) {
            String id = e.getScheduleNumber();
            if (e.isDeleted()) {
                continue;
            }
            boolean stays = locked.contains(id) || (incoming.containsKey(id)
                    && e.getStartAt().toLocalDate().equals(startOf(incoming.get(id)).toLocalDate()));
            if (started.contains(e.getInterviewId()) || (attended.contains(e.getInterviewId()) && stays)) {
                done.add(id);
            }
        }
        //    같은 지원자 · 같은 면접 종류 코드로 다른 면접ID 의 일정이 왔을 때
        //    - 진행한 면접이 있으면 새로 온 일정은 받지 않는다(저장하지 않는다. 앞에 저장해 둔 것이 있으면 아래 2에서 지운다)
        //    - 면접 시각이 지났지만(끝 시각, 없으면 시작 시각이 받는 때보다 앞이다. 날짜가 아니라 시각으로 본다: 받기가 하루 한 번이라
        //      날짜로 보면 다음 날로 다시 잡힌 면접이 그날 낮에 열리지 않는다) 진행하지 않은 일정은 뒤에 잡힌 일정으로 바꾼다
        //      (옛 일정은 아래 2에서 지움 표시한다. 채용 쪽에 남아 다시 와도 받지 않는다)
        Map<String, String> conducted = new HashMap<String, String>(); // 지원자|면접 종류 → 진행한 면접의 면접ID
        for (ExpInterviewSchedule e : all.values()) {
            if (done.contains(e.getScheduleNumber())) {
                conducted.put(e.getApplicantNumber() + "|" + e.getInterviewKindCode(), e.getScheduleNumber());
            }
        }
        for (String id : new ArrayList<String>(incoming.keySet())) {
            String taken = conducted.get(pairOf(incoming.get(id)));
            if (taken != null && !taken.equals(id) && !done.contains(id)) {
                incoming.remove(id);
                locked.remove(id);
                result.skipped++;
            }
        }
        // 지난 날짜의 진행하지 않은 일정(받은 줄 + 받은 줄에 없는 저장된 줄) 가운데, 같은 지원자 · 같은 면접 종류의 더 뒤 일정이 받은 줄에 있는 것
        Map<String, Object[]> old = new LinkedHashMap<String, Object[]>(); // 면접ID → { 지원자|면접 종류, 시작 시각 }
        for (ExpInterviewSchedule e : all.values()) {
            if (!e.isDeleted() && !incoming.containsKey(e.getScheduleNumber())) {
                old.put(e.getScheduleNumber(), new Object[] { e.getApplicantNumber() + "|" + e.getInterviewKindCode(), e.getStartAt(),
                        e.getEndAt() != null ? e.getEndAt() : e.getStartAt() });
            }
        }
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            old.put(entry.getKey(), new Object[] { pairOf(entry.getValue()), startOf(entry.getValue()), endOf(entry.getValue()) });
        }
        for (Map.Entry<String, Object[]> entry : old.entrySet()) {
            String id = entry.getKey();
            LocalDateTime at = (LocalDateTime) entry.getValue()[1];
            if (!((LocalDateTime) entry.getValue()[2]).isBefore(now) || done.contains(id)) {
                continue; // 아직 면접 시각이 지나지 않았거나 진행한 면접: 그대로 둔다
            }
            boolean newer = false;
            for (Map.Entry<String, ObjectNode> other : incoming.entrySet()) {
                newer = newer || (!other.getKey().equals(id) && pairOf(other.getValue()).equals(entry.getValue()[0]) && startOf(other.getValue()).isAfter(at));
            }
            if (newer) {
                locked.remove(id);
                entry.setValue(null); // 아래에서 받은 줄에서 뺀다
            }
        }
        for (Map.Entry<String, Object[]> entry : old.entrySet()) {
            if (entry.getValue() == null && incoming.remove(entry.getKey()) != null) {
                result.skipped++;
            }
        }
        result.received = incoming.size();

        // 1. 일정: 바뀐 줄은 고치고 새 줄은 넣는다(지움 표시했던 면접ID가 다시 오면 되살린다)
        List<ExpInterviewSchedule> added = new ArrayList<ExpInterviewSchedule>();
        Set<String> replaced = new LinkedHashSet<String>();
        Set<String> dayMoved = new HashSet<String>(); // 면접 날짜가 바뀐 일정: 참석을 비운다
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            String id = entry.getKey();
            if (locked.contains(id)) {
                continue;
            }
            ObjectNode r = entry.getValue();
            LocalDateTime start = ExpViews.at(s(r, "interview_date"), s(r, "start_time"));
            LocalDateTime end = ExpViews.at(s(r, "interview_date"), s(r, "end_time"));
            if (end != null && !end.isAfter(start)) {
                end = null;
            }
            String place = ExpRows.fit(r, "room_name", 100);
            ExpInterviewSchedule e = all.get(id);
            boolean fresh = e == null;
            if (fresh) {
                e = new ExpInterviewSchedule();
                e.setScheduleNumber(id);
                all.put(id, e);
                added.add(e);
            }
            boolean changed = fresh || e.isDeleted() || !same(e.getApplicantNumber(), s(r, "applicant_id"))
                    || !same(e.getInterviewKindCode(), s(r, "interview_type")) || !same(e.getStartAt(), start) || !same(e.getEndAt(), end)
                    || !same(e.getPlaceName(), place);
            if (!fresh && !e.getStartAt().toLocalDate().equals(start.toLocalDate())) {
                dayMoved.add(id);
            }
            if (changed) {
                e.setApplicantNumber(s(r, "applicant_id"));
                e.setInterviewKindCode(s(r, "interview_type"));
                e.setStartAt(start);
                e.setEndAt(end);
                e.setPlaceName(place);
                e.setDeleted(Boolean.FALSE);
                if (fresh) {
                    e.stamp(who, now);
                } else {
                    e.touch(who, now);
                }
            }
            replaced.add(id);
        }
        // 2. 오지 않은 줄은 지움 표시한다
        for (ExpInterviewSchedule e : all.values()) {
            String id = e.getScheduleNumber();
            if (!e.isDeleted() && !incoming.containsKey(id) && !locked.contains(id)) {
                e.remove(who, now);
                replaced.add(id);
            }
        }
        // 3. 맞추기
        match(all, locked, who, now);
        scheduleRepository.saveAll(added);

        // 4. 면접위원: 빠진 사람은 지우고, 새 사람은 넣고, 남는 사람의 줄은 그대로 둔다(2026-12-17).
        // 모두 지우고 다시 넣으면 그 사이에 면접 방에 들어온 사람의 참석이 지워지고, 방 열기가 불러오기가 끝날 때까지 기다린다.
        // 면접위원 줄은 면접 키(일정을 저장하면서 매겨진다)로 일정을 가리킨다
        Map<String, Map<String, ExpInterviewScheduleInterviewer>> stored = new HashMap<String, Map<String, ExpInterviewScheduleInterviewer>>();
        for (String number : replaced) {
            stored.put(all.get(number).getInterviewId(), new LinkedHashMap<String, ExpInterviewScheduleInterviewer>());
        }
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findAll()) {
            Map<String, ExpInterviewScheduleInterviewer> of = stored.get(m.getInterviewId());
            if (of != null) {
                of.put(m.getUserId(), m);
            }
        }
        List<ExpInterviewScheduleInterviewer> joined = new ArrayList<ExpInterviewScheduleInterviewer>();
        Map<String, PersonDirectory.Person> known = knownInterviewers(incoming, locked);
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            if (locked.contains(entry.getKey())) {
                continue;
            }
            String interviewId = all.get(entry.getKey()).getInterviewId();
            Map<String, ExpInterviewScheduleInterviewer> of = stored.get(interviewId);
            Set<String> seen = new HashSet<String>();
            for (JsonNode v : entry.getValue().path("interviewers")) {
                // 면접위원은 녹스아이디로 가리킨다(2026-12-18 사용자: 사내 시스템이 계정을 녹스아이디로 넘긴다). 사번 칸(USR_ID)에도 녹스아이디를 넣고
                // 사내 USERS.KNOX_ID 로 찾는다. 뷰의 employee_no 는 읽지 않는다. 자르거나 조용히 빼지 않는다: 길면 · 비었으면 알리고 멈춘다
                String raw = ExpRows.fit(v, "knox_id", 75);
                if (raw == null) {
                    throw new ApiException(HttpStatus.CONFLICT, "EXP_VALUE_MISSING", "채용 시스템의 면접 " + interviewId
                            + " 에 Knox ID 가 빈 면접위원이 있습니다. 빼지 않고 멈췄습니다. 채용 시스템에서 Knox ID 를 채운 뒤 다시 가져와 주세요.");
                }
                // 저장하는 값은 받은 글자가 아니라 USERS 의 녹스아이디다(2026-12-19 사용자 규칙). 없는 사람은 위 knownInterviewers 가 이미 막았다
                String no = known.get(raw).getEmployeeNo();
                if (!seen.add(no)) {
                    continue;
                }
                ExpInterviewScheduleInterviewer m = of.remove(no); // 남는 사람. 아래에서 지우지 않게 뺀다
                if (m == null) {
                    m = new ExpInterviewScheduleInterviewer();
                    m.setInterviewId(interviewId);
                    m.setUserId(no);
                    m.setFresh(true);
                    m.stamp(who, now);
                    joined.add(m);
                }
            }
        }
        List<ExpInterviewScheduleInterviewer> left = new ArrayList<ExpInterviewScheduleInterviewer>();
        for (Map<String, ExpInterviewScheduleInterviewer> of : stored.values()) {
            left.addAll(of.values());
        }
        interviewerRepository.deleteAll(left);
        interviewerRepository.saveAll(joined);
        // 면접 날짜가 바뀐 일정의 참석은 비운다. 일정 줄을 먼저 DB 에 보내(잠긴다) 방 열기가 바뀐 날짜를 보게 한 뒤에 비운다
        for (String number : dayMoved) {
            interviewerRepository.clearAttendance(all.get(number).getInterviewId(), who, now);
        }

        for (ExpInterviewSchedule e : all.values()) {
            if (!e.isDeleted() && !ExpInterviewSchedule.MATCHED.equals(e.getMatchStatus())) {
                result.alerts++;
            }
        }
        return result;
    }

    /**
     * 받은 일정(잠긴 면접 제외)의 면접위원 Knox ID 를 사내 USERS 에서 한 번에 찾는다(2026-12-19 사용자 규칙: 계정은 USERS 에서 찾은 녹스아이디만 넣는다).
     * 재직 · 휴직자 가운데 없는 ID 가 하나라도 있으면 아무것도 저장하지 않고 멈춘다(409 EXP_INTERVIEWER_NOT_FOUND). 열쇠는 받은 글자.
     */
    private Map<String, PersonDirectory.Person> knownInterviewers(Map<String, ObjectNode> incoming, Set<String> locked) {
        Set<String> asked = new java.util.LinkedHashSet<String>();
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            if (locked.contains(entry.getKey())) {
                continue;
            }
            for (JsonNode v : entry.getValue().path("interviewers")) {
                String raw = ExpRows.fit(v, "knox_id", 75);
                if (raw != null) {
                    asked.add(raw);
                }
            }
        }
        Map<String, PersonDirectory.Person> found = people.resolveAll(asked);
        List<String> missing = new ArrayList<String>();
        for (Map.Entry<String, ObjectNode> entry : incoming.entrySet()) {
            if (locked.contains(entry.getKey())) {
                continue;
            }
            for (JsonNode v : entry.getValue().path("interviewers")) {
                String raw = ExpRows.fit(v, "knox_id", 75);
                if (raw != null && !found.containsKey(raw)) {
                    missing.add("지원자 " + s(entry.getValue(), "applicant_id") + "(" + s(entry.getValue(), "interview_type") + ") " + raw);
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "EXP_INTERVIEWER_NOT_FOUND", "채용 시스템의 면접 일정에 사내 인사 정보(재직 · 휴직)에서 찾을 수 없는 면접위원 Knox ID 가 "
                    + missing.size() + "건 있습니다: " + ExpRows.some(missing) + ". 저장하지 않고 멈췄습니다. 채용 시스템에서 Knox ID 를 고친 뒤 다시 가져와 주세요.");
        }
        return found;
    }

    private static String pairOf(ObjectNode r) {
        return s(r, "applicant_id") + "|" + s(r, "interview_type");
    }

    private static LocalDateTime startOf(ObjectNode r) {
        return ExpViews.at(s(r, "interview_date"), s(r, "start_time"));
    }

    /** 끝 시각. 없거나 시작보다 앞이면 시작 시각 */
    private static LocalDateTime endOf(ObjectNode r) {
        LocalDateTime start = startOf(r);
        LocalDateTime end = ExpViews.at(s(r, "interview_date"), s(r, "end_time"));
        return end != null && end.isAfter(start) ? end : start;
    }

    /** 바꿀 수 있는 일정(locked 가 아닌 것)의 맞춘 결과를 다시 정한다. 같은 지원자의 같은 면접 종류는 빠른 일정 하나만 맞춘다. */
    private void match(Map<String, ExpInterviewSchedule> all, Set<String> locked, String who, LocalDateTime now) {
        Set<String> present = new HashSet<String>();
        Map<String, String> types = new HashMap<String, String>();
        for (ExpApplicant a : applicantRepository.findByDeletedFalseOrderByApplicantNumberAsc()) {
            present.add(a.getApplicantNumber());
            types.put(a.getApplicantNumber(), a.getApplicantType());
        }
        List<AgentConfigDtos.AgentDto> agents = new ArrayList<AgentConfigDtos.AgentDto>();
        for (AgentConfigDtos.AgentDto a : agentConfigService.list()) {
            if (a.getTrack() == Track.EXPERIENCED) {
                agents.add(a);
            }
        }
        List<ExpInterviewSchedule> live = new ArrayList<ExpInterviewSchedule>();
        Set<String> taken = new HashSet<String>();
        for (ExpInterviewSchedule e : all.values()) {
            if (e.isDeleted()) {
                continue;
            }
            live.add(e);
            if (locked.contains(e.getScheduleNumber()) && ExpInterviewSchedule.MATCHED.equals(e.getMatchStatus())) {
                taken.add(e.getApplicantNumber() + "|" + e.getInterviewKindCode());
            }
        }
        Collections.sort(live, new Comparator<ExpInterviewSchedule>() {
            @Override
            public int compare(ExpInterviewSchedule x, ExpInterviewSchedule y) {
                int c = x.getStartAt().compareTo(y.getStartAt());
                return c != 0 ? c : x.getScheduleNumber().compareTo(y.getScheduleNumber());
            }
        });
        for (ExpInterviewSchedule e : live) {
            if (locked.contains(e.getScheduleNumber())) {
                continue;
            }
            String status;
            String agentId = null;
            // 유형이 없는 지원자도 신입박사(석사) 에이전트로 맞춘다(2026-12-29. 앞에는 NO_TYPE 으로 남겼다)
            String type = ExpTypes.agentType(types.get(e.getApplicantNumber()));
            if (!present.contains(e.getApplicantNumber())) {
                status = ExpInterviewSchedule.NO_APPLICANT;
            } else {
                AgentConfigDtos.AgentDto agent = null;
                for (AgentConfigDtos.AgentDto a : agents) {
                    if (type.equals(a.getApplicantType()) && e.getInterviewKindCode().equals(a.getInterviewType())) {
                        agent = a;
                        break;
                    }
                }
                if (agent == null) {
                    status = ExpInterviewSchedule.UNKNOWN_KIND;
                } else if (!taken.add(e.getApplicantNumber() + "|" + e.getInterviewKindCode())) {
                    status = ExpInterviewSchedule.DUPLICATE;
                } else {
                    status = ExpInterviewSchedule.MATCHED;
                    agentId = agent.getId();
                }
            }
            if (!same(status, e.getMatchStatus()) || !same(agentId, e.getAgentId())) {
                e.setMatchStatus(status);
                e.setAgentId(agentId);
                e.touch(who, now);
            }
        }
    }

    /**
     * 지우지 않은 면접 일정의 줄(면접ID 순). 칸 이름은 앞 판과 같다: interview_id, applicant_id, interview_type, interview_date, start_time,
     * end_time(없으면 빈 글자), room_name, interviewers[]{employee_no, name, dept_name, knox_id}. 더한 칸: match_status, agent_id,
     * interview_key(우리가 만든 면접 키 EIV…. interview_id 는 채용 면접 시스템의 면접ID 다).
     * 면접위원의 이름 · 부서는 사내 사람 정보에서 찾는다(사내 사람 정보에 없으면 이름은 `-`, 부서는 빈 글자).
     */
    public List<ObjectNode> rows() {
        List<ExpInterviewSchedule> schedules = scheduleRepository.findByDeletedFalseOrderByScheduleNumberAsc();
        return rows(schedules, schedules.isEmpty() ? new ArrayList<ExpInterviewScheduleInterviewer>()
                : interviewerRepository.findByDeletedFalseOrderByInterviewIdAscUserIdAsc());
    }

    /** 그 면접(면접 키 EIV…)의 지원자 ID. 없거나 지운 면접이면 null. */
    public String applicantOf(String interviewId) {
        if (interviewId == null || interviewId.isEmpty()) {
            return null;
        }
        ExpInterviewSchedule found = scheduleRepository.findById(interviewId).orElse(null);
        return found == null || found.isDeleted() ? null : found.getApplicantNumber();
    }

    /** 그 지원자들의 면접 일정의 줄만({@link #rows()} 와 같은 모양 · 같은 순서). 목록의 한 쪽처럼 몇 명만 볼 때 쓴다. */
    public List<ObjectNode> rows(java.util.Collection<String> applicantIds) {
        List<ExpInterviewSchedule> schedules = new ArrayList<ExpInterviewSchedule>();
        for (List<String> chunk : com.interview.common.Chunks.of(applicantIds)) {
            schedules.addAll(scheduleRepository.findByApplicantNumberInAndDeletedFalse(chunk));
        }
        Collections.sort(schedules, new Comparator<ExpInterviewSchedule>() {
            @Override
            public int compare(ExpInterviewSchedule x, ExpInterviewSchedule y) {
                return x.getScheduleNumber().compareTo(y.getScheduleNumber());
            }
        });
        List<String> keys = new ArrayList<String>();
        for (ExpInterviewSchedule e : schedules) {
            keys.add(e.getInterviewId());
        }
        List<ExpInterviewScheduleInterviewer> members = new ArrayList<ExpInterviewScheduleInterviewer>();
        for (List<String> chunk : com.interview.common.Chunks.of(keys)) {
            members.addAll(interviewerRepository.findByInterviewIdInAndDeletedFalse(chunk));
        }
        Collections.sort(members, new Comparator<ExpInterviewScheduleInterviewer>() {
            @Override
            public int compare(ExpInterviewScheduleInterviewer x, ExpInterviewScheduleInterviewer y) {
                int c = x.getInterviewId().compareTo(y.getInterviewId());
                return c != 0 ? c : x.getUserId().compareTo(y.getUserId());
            }
        });
        return rows(schedules, members);
    }

    /** schedules: 일정 번호 순. interviewers: 면접 키 · 사번 순. */
    private List<ObjectNode> rows(List<ExpInterviewSchedule> schedules, List<ExpInterviewScheduleInterviewer> interviewers) {
        Map<String, List<ExpInterviewScheduleInterviewer>> members = new HashMap<String, List<ExpInterviewScheduleInterviewer>>();
        Set<String> numbers = new HashSet<String>();
        if (!schedules.isEmpty()) {
            for (ExpInterviewScheduleInterviewer m : interviewers) {
                List<ExpInterviewScheduleInterviewer> list = members.get(m.getInterviewId());
                if (list == null) {
                    list = new ArrayList<ExpInterviewScheduleInterviewer>();
                    members.put(m.getInterviewId(), list);
                }
                list.add(m);
                numbers.add(m.getUserId());
            }
        }
        Map<String, PersonDirectory.Person> users = people.findAll(numbers);
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        for (ExpInterviewSchedule e : schedules) {
            ObjectNode r = Json.object();
            r.put("interview_id", e.getScheduleNumber());
            r.put("interview_key", e.getInterviewId());
            r.put("applicant_id", e.getApplicantNumber());
            r.put("interview_type", e.getInterviewKindCode());
            r.put("interview_date", e.getStartAt().toLocalDate().toString());
            r.put("start_time", e.getStartAt().format(HM));
            r.put("end_time", e.getEndAt() == null ? "" : e.getEndAt().format(HM));
            r.put("room_name", e.getPlaceName() == null ? "" : e.getPlaceName());
            r.put("match_status", e.getMatchStatus());
            r.put("agent_id", e.getAgentId());
            ArrayNode array = r.putArray("interviewers");
            List<ExpInterviewScheduleInterviewer> list = members.get(e.getInterviewId());
            if (list != null) {
                for (ExpInterviewScheduleInterviewer m : list) {
                    PersonDirectory.Person u = users.get(m.getUserId());
                    ObjectNode o = array.addObject();
                    o.put("employee_no", m.getUserId());
                    o.put("name", u == null || u.getName() == null || u.getName().isEmpty() ? "-" : u.getName());
                    o.put("dept_name", u == null || u.getDepartmentName() == null ? "" : u.getDepartmentName());
                    o.put("knox_id", m.getUserId() == null ? "" : m.getUserId()); // 사용자 ID 가 녹스아이디다(2026-12-19)
                    o.put("attended", Boolean.TRUE.equals(m.getAttended()));
                }
            }
            out.add(r);
        }
        return out;
    }

    private static boolean same(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }
}
