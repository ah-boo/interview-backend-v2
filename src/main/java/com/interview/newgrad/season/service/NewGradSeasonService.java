package com.interview.newgrad.season.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.common.service.NewGradTypes;
import com.interview.newgrad.common.service.NewGradViews;
import com.interview.newgrad.generation.entity.NewGradRegenPlan;
import com.interview.newgrad.generation.repository.NewGradRegenPlanRepository;
import com.interview.newgrad.schedule.service.NewGradGroups;
import com.interview.newgrad.schedule.service.NewGradScheduleStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 채용 시즌(API 명세 10.4): 목록 · 만들기 · 하나 보기 · 마감 · 지우기.
 * - 마감한 시즌은 보기만 된다. 다시 열기는 없다(`docs/db-v2/20261204/new-grad-db.md` 3.1절).
 * - 지우기는 시즌에 지움 표시만 한다. 그 아래의 지원자 · 일정 · 질문 줄은 그대로 두고, 지운 시즌은 어느 경로로도 열리지 않는다.
 * - 상태는 면접 날짜로 바뀐다(2026-12-15 사용자 결정): 면접 준비(READY) → 면접 진행(OPEN. 오늘이 면접 시작일 ~ 종료일) → 마감(CLOSED. 종료일 다음 날).
 *   면접 시작일 · 종료일은 면접 일정이 바뀔 때마다 다시 넣는다({@link NewGradScheduleStore#refreshInterviewDates}). 관리자가 직접 마감하면 상태만 마감으로 바꾸고 날짜는 그대로 둔다(2026-12-15 사용자 결정).
 *   날짜가 바뀌면 하루 한 번 상태를 맞추고({@link #autoClose}), 종료일 + 30일이 지나면 저절로 지워진다
 *   ({@link #autoDelete}. 시즌 줄의 지움 표시만. 둘 다 수정아이디 SYSTEM).
 */
@Service
@RequiredArgsConstructor
public class NewGradSeasonService {

    static final int NAME_MAX = 60;
    /** 마감한 시즌이 보이는 날 수: 면접 종료일 + 이 날 수까지 보이고, 그 다음 날 저절로 지운다(2026-12-15). */
    static final int LIST_DAYS_AFTER_CLOSE = 30;

    private final NewGradRecruitmentRepository repository;
    private final NewGradSeasons seasons;
    private final NewGradRegenPlanRepository planRepository;
    private final NewGradStore store;
    private final NewGradNames names;

    /** 지우지 않은 시즌, 최근에 만든 것부터. 면접 종료일 + 30일이 지난 마감 시즌은 빠진다(자동 삭제가 돌기 전이라도). */
    @Transactional(readOnly = true)
    public ObjectNode list() {
        List<NewGradRecruitment> all = new ArrayList<NewGradRecruitment>(repository.findByDeletedFalse());
        Collections.sort(all, new Comparator<NewGradRecruitment>() {
            @Override
            public int compare(NewGradRecruitment a, NewGradRecruitment b) {
                int c = b.getCreatedAt().compareTo(a.getCreatedAt());
                return c != 0 ? c : b.getId().compareTo(a.getId());
            }
        });
        NewGradNames.Lookup who = names.lookup();
        LocalDate today = Times.today();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (NewGradRecruitment season : all) {
            LocalDate until = listUntil(season);
            if (until == null || !today.isAfter(until)) {
                items.add(view(season, who));
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public ObjectNode get(String id) {
        return view(seasons.require(id), names.lookup());
    }

    /** body { name } → 준비 중인 새 시즌(연도 · 반기는 2026-12-15, 유형은 2026-12-21 에 없앴다. 유형은 지원자마다 채용차수로 정한다. applicantType 을 보내도 읽지 않는다). */
    @Transactional
    public ObjectNode create(JsonNode body, CurrentUser user) {
        String name = body == null ? "" : body.path("name").asText("").trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("SEASON_NAME_REQUIRED", "채용 시즌 이름을 적어 주세요.");
        }
        if (name.length() > NAME_MAX) {
            throw ApiException.badRequest("SEASON_NAME_TOO_LONG", "채용 시즌 이름은 " + NAME_MAX + "자까지 적을 수 있습니다.");
        }
        if (seasons.nameTaken(name)) {
            throw ApiException.conflict("SEASON_NAME_TAKEN", "\"" + name + "\"은 이미 있는 채용 시즌 이름입니다. 다른 이름을 적어 주세요.");
        }
        NewGradRecruitment season = new NewGradRecruitment();
        season.setName(name);
        season.stamp(NewGradNames.who(user), Times.now());
        return view(repository.save(season), names.lookup());
    }

    /** 마감: 그 시즌의 올리기 · 고치기 · 질문 다시 만들기를 막는다. 예약해 둔 "모두 다시 만들기"는 없앤다.
     * 면접 시작일 · 종료일은 바꾸지 않고 상태만 바꾼다(2026-12-15 사용자 결정). 마감한 시즌은 자동 작업이 상태를 건드리지 않는다. */
    @Transactional
    public ObjectNode close(String id, CurrentUser user) {
        NewGradRecruitment season = seasons.require(id);
        if (season.isClosed()) {
            throw ApiException.conflict("SEASON_ALREADY_CLOSED", "이미 마감한 채용 시즌입니다. 화면을 새로 읽어 주세요.");
        }
        season.setStatus(NewGradRecruitment.CLOSED);
        season.touch(NewGradNames.who(user), Times.now());
        clearPlan(season);
        return view(repository.save(season), names.lookup());
    }

    /**
     * 날짜로 정하는 상태(마감하지 않은 시즌. 2026-12-15 사용자 결정): 면접 종료일이 지났으면 마감, 오늘이 면접 시작일과 같거나 뒤면 면접 진행,
     * 면접 시작일 전이거나 일정이 없으면 면접 준비.
     */
    public static String statusByDate(NewGradRecruitment season, LocalDate today) {
        if (season.getInterviewEndDate() != null && season.getInterviewEndDate().isBefore(today)) {
            return NewGradRecruitment.CLOSED;
        }
        if (season.getInterviewStartDate() != null && !season.getInterviewStartDate().isAfter(today)) {
            return NewGradRecruitment.OPEN;
        }
        return NewGradRecruitment.READY;
    }

    /**
     * 자동 상태 바꾸기(하루 한 번 00:10): 마감하지 않은 시즌의 상태를 날짜로 맞춘다. 면접 시작일이 되면 면접 진행, 면접 종료일 다음 날이면 마감
     * (마감할 때는 예약해 둔 "모두 다시 만들기"를 없앤다). 수정아이디는 SYSTEM. 돌려주는 값: 상태를 바꾼 시즌 수.
     */
    @Transactional
    public int autoClose() {
        LocalDate today = Times.today();
        int changed = 0;
        for (NewGradRecruitment season : repository.findByDeletedFalse()) {
            if (season.isClosed()) {
                continue;
            }
            String next = statusByDate(season, today);
            if (next.equals(season.getStatus())) {
                continue;
            }
            season.setStatus(next);
            season.touch(AuditedRow.SYSTEM, Times.now());
            if (season.isClosed()) {
                clearPlan(season);
            }
            repository.save(season);
            changed++;
        }
        return changed;
    }

    /**
     * 자동 삭제(2026-12-15 사용자 결정): 마감한 시즌 가운데 면접 종료일 + 30일이 지난 것을 지운다(시즌 줄의 지움 표시만. 관리자의 지우기와 같다).
     * 그 아래의 지원자 · 일정 · 질문 줄은 그대로 두고, 지운 시즌을 거쳐 읽지 않으므로 함께 보이지 않는다. 수정아이디는 SYSTEM. 돌려주는 값: 지운 시즌 수.
     */
    @Transactional
    public int autoDelete() {
        LocalDate today = Times.today();
        int deleted = 0;
        for (NewGradRecruitment season : repository.findByDeletedFalse()) {
            LocalDate until = listUntil(season);
            if (until == null || !until.isBefore(today)) {
                continue;
            }
            season.remove(AuditedRow.SYSTEM, Times.now());
            clearPlan(season);
            repository.save(season);
            deleted++;
        }
        return deleted;
    }

    /** 예약해 둔 "모두 다시 만들기"를 없앤다(마감 · 지우기). */
    private void clearPlan(NewGradRecruitment season) {
        List<NewGradRegenPlan> plans = planRepository.findByRecruitmentIdAndDeletedFalse(season.getId());
        if (!plans.isEmpty()) {
            planRepository.deleteAll(plans);
        }
    }

    /** 지우기(지움 표시). 준비 중 · 진행 중 · 마감 어느 쪽이든 지울 수 있다. */
    @Transactional
    public ObjectNode delete(String id, CurrentUser user) {
        NewGradRecruitment season = seasons.require(id);
        season.remove(NewGradNames.who(user), Times.now());
        clearPlan(season);
        repository.save(season);
        ObjectNode out = Json.object();
        out.put("id", season.getId());
        return out;
    }

    /**
     * 마감한 시즌이 보이는 마지막 날 = 면접 종료일 + 30일(2026-12-15 사용자 결정. 그전에는 마감한 때 + 30일). 그 다음 날 저절로 지운다.
     * 마감하지 않았으면 null. 종료일이 없는 마감 시즌은 마감한 때(수정일)부터 센다.
     */
    private static LocalDate listUntil(NewGradRecruitment season) {
        if (!season.isClosed()) {
            return null;
        }
        LocalDate from = season.getInterviewEndDate() != null ? season.getInterviewEndDate() : season.getUpdatedAt().toLocalDate();
        return from.plusDays(LIST_DAYS_AFTER_CLOSE);
    }

    static String statusName(String status) {
        return NewGradRecruitment.READY.equals(status) ? "면접 준비" : NewGradRecruitment.OPEN.equals(status) ? "면접 진행" : "마감";
    }

    /** 시즌 한 줄: 시즌의 칸 + 지원자 수 · 지원자에 든 유형들(지원자마다 채용차수로 정한다. 2026-12-21) + 면접 일정에서 센 것(조 · 면접위원 수, 면접 기간, 면접이 남은 지원자 수). */
    private ObjectNode view(NewGradRecruitment season, NewGradNames.Lookup who) {
        ObjectNode o = Json.object();
        o.put("id", season.getId());
        o.put("name", season.getName());
        o.put("status", season.getStatus());
        o.put("statusName", statusName(season.getStatus()));
        o.put("interviewStartDate", season.getInterviewStartDate() == null ? null : season.getInterviewStartDate().toString());
        o.put("interviewEndDate", season.getInterviewEndDate() == null ? null : season.getInterviewEndDate().toString());
        o.put("autoClosed", season.isClosed() && AuditedRow.SYSTEM.equals(season.getUpdatedBy()));
        LocalDate until = listUntil(season);
        o.put("listUntil", until == null ? null : until.toString());
        o.put("createdAt", NewGradViews.iso(season.getCreatedAt()));
        o.put("createdBy", who.of(season.getCreatedBy()));
        o.put("updatedAt", NewGradViews.iso(season.getUpdatedAt()));
        o.put("updatedBy", who.of(season.getUpdatedBy()));

        // 지원자는 좁은 칸만 읽는다(2026-12-07. 수 · 유형 · 조의 이름만 쓴다. 기본사항 80여 칸을 시즌 전체로 읽지 않는다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(season);
        List<ObjectNode> applicants = data.rows(NewGradKinds.APPLICANT);
        o.put("applicants", applicants.size());
        Set<String> types = new HashSet<String>();
        for (ObjectNode r : applicants) {
            types.add(NewGradTypes.of(r));
        }
        ArrayNode typeCodes = o.putArray("applicantTypes");
        for (String code : NewGradTypes.codes()) {
            if (types.contains(code)) {
                typeCodes.add(code);
            }
        }
        // 면접 일정: 두 면접 종류의 조를 합쳐 센다(면접위원 · 지원자는 한 번씩)
        List<NewGradGroups.Group> groups = NewGradGroups.of(data);
        Set<String> interviewers = new HashSet<String>();
        Set<String> upcoming = new HashSet<String>();
        String first = null;
        String last = null;
        String today = Times.today().toString();
        for (NewGradGroups.Group g : groups) {
            for (ObjectNode m : g.members) {
                interviewers.add(s(m, "employee_no"));
            }
            if (g.date == null || g.date.isEmpty()) {
                continue;
            }
            first = first == null || g.date.compareTo(first) < 0 ? g.date : first;
            last = last == null || g.date.compareTo(last) > 0 ? g.date : last;
            if (g.date.compareTo(today) >= 0) {
                for (ObjectNode a : g.applicants) {
                    upcoming.add(s(a, "applicant_no"));
                }
            }
        }
        o.put("groups", groups.size());
        o.put("interviewers", interviewers.size());
        o.put("firstDate", first);
        o.put("lastDate", last);
        o.put("upcomingApplicants", upcoming.size());
        return o;
    }
}
