package com.interview.newgrad.schedule.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.newgrad.schedule.entity.NewGradApplicantSchedule;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.repository.NewGradApplicantScheduleRepository;
import com.interview.newgrad.schedule.repository.NewGradInterviewerGroupRepository;
import com.interview.newgrad.schedule.repository.NewGradInterviewerScheduleRepository;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasonService;

import lombok.RequiredArgsConstructor;

/**
 * 신입 면접 일정의 표 셋(평가위원조 · 지원자 일정 · 면접위원 일정)을 읽고 쓴다(`docs/db-v2/20261204/new-grad-schedule-db.md`).
 * 일정은 채용 시즌 · 면접 종류마다 따로다. 쓰기는 "그 시즌 · 그 면접 종류의 일정이 이렇게 되어야 한다"({@link Kind})를 받아
 * 지금 줄과 견주어 달라진 줄만 실제로 지우고 새로 넣는다. 그대로인 줄은 건드리지 않아 등록아이디 · 등록일이 남는다
 * (화면의 "누가 언제 올렸나"는 등록일이 가장 늦은 줄로 보인다).
 */
@Component
@RequiredArgsConstructor
public class NewGradScheduleStore {

    private final NewGradInterviewerGroupRepository groupRepository;
    private final NewGradApplicantScheduleRepository applicantRepository;
    private final NewGradInterviewerScheduleRepository memberRepository;
    private final NewGradRecruitmentRepository seasonRepository;


    /** 읽은 줄(지우지 않은 것). 시즌 하나나 여럿의 것. */
    public static final class Data {
    public     final List<NewGradInterviewerGroup> groups;
    public     final List<NewGradApplicantSchedule> applicants;
    public     final List<NewGradInterviewerSchedule> members;

        Data(List<NewGradInterviewerGroup> groups, List<NewGradApplicantSchedule> applicants, List<NewGradInterviewerSchedule> members) {
            this.groups = groups;
            this.applicants = applicants;
            this.members = members;
        }

        static Data empty() {
            return new Data(new ArrayList<NewGradInterviewerGroup>(), new ArrayList<NewGradApplicantSchedule>(),
                    new ArrayList<NewGradInterviewerSchedule>());
        }

        boolean isEmpty() {
            return groups.isEmpty() && applicants.isEmpty() && members.isEmpty();
        }
    }

    /** 지원자 일정 한 줄(되어야 할 모습). */
    static final class Seat {
        final String applicantNo;
        final String groupCode;
        int order;
        final String timeSlot;
        final String fileName;

        Seat(String applicantNo, String groupCode, int order, String timeSlot, String fileName) {
            this.applicantNo = applicantNo;
            this.groupCode = groupCode;
            this.order = order;
            this.timeSlot = empty(timeSlot) ? null : timeSlot;
            this.fileName = empty(fileName) ? null : fileName;
        }
    }

    /** 면접위원 일정 한 줄(되어야 할 모습). */
    static final class Member {
        final String groupCode;
        /** 사용자 ID(녹스아이디) */
        final String employeeNo;

        Member(String groupCode, String employeeNo) {
            this.groupCode = groupCode;
            this.employeeNo = employeeNo;
        }
    }

    /** 면접 종류 하나의 일정(되어야 할 모습). 지금 것을 {@link #of} 로 읽어 고친 뒤 {@link NewGradScheduleStore#save} 에 준다. */
    public static final class Kind {
        /** 조 코드 → 면접일(모르면 null). 여기에 없는 조는 지워진다. */
        final Map<String, LocalDate> groups = new LinkedHashMap<String, LocalDate>();
        final List<Seat> seats = new ArrayList<Seat>();
        final List<Member> members = new ArrayList<Member>();
        /** 내용이 그대로여도 수정일을 바꿀 조(조 고치기를 눌렀다). */
        final Set<String> touched = new HashSet<String>();

        public static Kind of(Data data, String recruitmentId, String kind) {
            Kind k = new Kind();
            for (NewGradInterviewerGroup g : data.groups) {
                if (g.getRecruitmentId().equals(recruitmentId) && g.getInterviewKindCode().equals(kind)) {
                    k.groups.put(g.getGroupCode(), g.getInterviewAt() == null ? null : g.getInterviewAt().toLocalDate());
                }
            }
            for (NewGradApplicantSchedule a : data.applicants) {
                if (a.getRecruitmentId().equals(recruitmentId) && a.getInterviewKindCode().equals(kind)) {
                    k.seats.add(new Seat(a.getApplicantNumber(), a.getGroupCode(), a.getInterviewOrder().intValue(), a.getTimeSlot(),
                            a.getFileApplicantName()));
                }
            }
            for (NewGradInterviewerSchedule m : data.members) {
                if (m.getRecruitmentId().equals(recruitmentId) && m.getInterviewKindCode().equals(kind)) {
                    k.members.add(new Member(m.getGroupCode(), m.getUserId()));
                }
            }
            return k;
        }

        boolean hasSeats(String groupCode) {
            for (Seat s : seats) {
                if (s.groupCode.equals(groupCode)) {
                    return true;
                }
            }
            return false;
        }

        boolean hasMembers(String groupCode) {
            for (Member m : members) {
                if (m.groupCode.equals(groupCode)) {
                    return true;
                }
            }
            return false;
        }
    }

    public Data read(String recruitmentId) {
        if (recruitmentId == null) {
            return Data.empty();
        }
        return new Data(groupRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId),
                applicantRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId),
                memberRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId));
    }

    /** 여러 시즌의 일정(권한의 근거, 면접위원 화면). */
    public Data read(Collection<String> recruitmentIds) {
        if (recruitmentIds == null || recruitmentIds.isEmpty()) {
            return Data.empty();
        }
        return new Data(groupRepository.findByRecruitmentIdInAndDeletedFalse(recruitmentIds),
                applicantRepository.findByRecruitmentIdInAndDeletedFalse(recruitmentIds),
                memberRepository.findByRecruitmentIdInAndDeletedFalse(recruitmentIds));
    }

    /**
     * 그 시즌의 일정을 고치는 요청(일정 파일 올리기 · 조 고치기)은 맨 먼저 이것을 부른다: 시즌 줄을 잠가, 겹친 요청이 앞 요청이 끝난 뒤의 내용을 읽게 한다.
     * 반드시 일정을 읽기 전에 부른다(먼저 읽으면 기다린 뒤에도 옛 내용을 들고 있게 된다).
     */
    public void lock(String recruitmentId) {
        seasonRepository.lockById(recruitmentId);
    }

    /**
     * 오늘이 면접일이면 그 조의 그 면접위원을 참석으로 남긴다(이미 참석이면 그대로). 조를 고치는 요청과 겹쳐도 지워지지 않게 시즌을 잠그고,
     * 기다리는 사이에 시즌을 지웠거나 면접 날짜를 바꿨을 수 있어 잠근 뒤에 다시 본다. 마감한 시즌도 볼 수 있으면 남긴다(2026-12-23).
     */
    @Transactional
    public void attendToday(String recruitmentId, String kind, String groupCode, String employeeNo) {
        NewGradRecruitment season = seasonRepository.lockById(recruitmentId).orElse(null);
        if (season == null || season.isDeleted()) {
            return;
        }
        LocalDateTime interviewAt = groupRepository.interviewAtOf(recruitmentId, kind, groupCode).orElse(null);
        if (interviewAt != null && interviewAt.toLocalDate().equals(Times.today())) {
            memberRepository.attend(recruitmentId, kind, groupCode, employeeNo, Boolean.TRUE, Times.now());
        }
    }

    /**
     * 그 시즌 · 그 면접 종류의 일정을 want 대로 맞춘다(부르는 쪽의 트랜잭션 안에서). 달라진 줄만 지우고 새로 넣는다.
     * 줄이 달라진 조와 want.touched 의 조는 수정아이디 · 수정일을 바꾼다. 끝나면 시즌의 마감일을 다시 계산한다.
     * 줄을 지우면서 영속성 컨텍스트가 비워지므로, 앞에서 읽어 둔 엔티티는 다시 읽어 쓴다.
     */
    public void save(String recruitmentId, String kind, Kind want, String who, LocalDateTime now) {
        Data before = read(recruitmentId);
        Set<String> changedGroups = new HashSet<String>(want.touched);

        // 지원자 일정
        Map<String, NewGradApplicantSchedule> oldSeats = new HashMap<String, NewGradApplicantSchedule>();
        for (NewGradApplicantSchedule a : before.applicants) {
            if (a.getInterviewKindCode().equals(kind)) {
                oldSeats.put(a.getApplicantNumber(), a);
            }
        }
        List<String> seatsGone = new ArrayList<String>();
        List<NewGradApplicantSchedule> seatsNew = new ArrayList<NewGradApplicantSchedule>();
        Set<String> wantedSeats = new HashSet<String>();
        for (Seat s : want.seats) {
            wantedSeats.add(s.applicantNo);
            NewGradApplicantSchedule old = oldSeats.get(s.applicantNo);
            if (old != null && old.getGroupCode().equals(s.groupCode) && old.getInterviewOrder().intValue() == s.order
                    && same(old.getTimeSlot(), s.timeSlot) && same(old.getFileApplicantName(), s.fileName)) {
                continue;
            }
            NewGradApplicantSchedule row = new NewGradApplicantSchedule();
            row.setRecruitmentId(recruitmentId);
            row.setInterviewKindCode(kind);
            row.setApplicantNumber(s.applicantNo);
            row.setGroupCode(s.groupCode);
            row.setInterviewOrder(Integer.valueOf(s.order));
            row.setTimeSlot(s.timeSlot);
            row.setFileApplicantName(s.fileName);
            row.stamp(who, now);
            row.setFresh(true);
            seatsNew.add(row);
            changedGroups.add(s.groupCode);
            if (old != null) {
                seatsGone.add(s.applicantNo);
                changedGroups.add(old.getGroupCode());
            }
        }
        for (NewGradApplicantSchedule old : oldSeats.values()) {
            if (!wantedSeats.contains(old.getApplicantNumber())) {
                seatsGone.add(old.getApplicantNumber());
                changedGroups.add(old.getGroupCode());
            }
        }

        // 면접위원 일정: 조마다 통째로 견준다(달라진 조의 줄만 지우고 넣는다)
        Map<String, Map<String, NewGradInterviewerSchedule>> oldMembers = new HashMap<String, Map<String, NewGradInterviewerSchedule>>();
        for (NewGradInterviewerSchedule m : before.members) {
            if (m.getInterviewKindCode().equals(kind)) {
                Map<String, NewGradInterviewerSchedule> of = oldMembers.get(m.getGroupCode());
                if (of == null) {
                    of = new HashMap<String, NewGradInterviewerSchedule>();
                    oldMembers.put(m.getGroupCode(), of);
                }
                of.put(m.getUserId(), m);
            }
        }
        Map<String, Map<String, Member>> wantMembers = new LinkedHashMap<String, Map<String, Member>>();
        for (Member m : want.members) {
            Map<String, Member> of = wantMembers.get(m.groupCode);
            if (of == null) {
                of = new LinkedHashMap<String, Member>();
                wantMembers.put(m.groupCode, of);
            }
            of.put(m.employeeNo, m);
        }
        // 면접 날짜가 바뀐 조: 앞 날짜의 참석을 비운다(2026-12-17)
        Set<String> dayMoved = new HashSet<String>();
        for (NewGradInterviewerGroup g : before.groups) {
            if (g.getInterviewKindCode().equals(kind) && g.getInterviewAt() != null
                    && !g.getInterviewAt().toLocalDate().equals(want.groups.get(g.getGroupCode()))) {
                dayMoved.add(g.getGroupCode());
            }
        }
        Set<String> memberGroupsGone = new HashSet<String>();
        List<NewGradInterviewerSchedule> membersNew = new ArrayList<NewGradInterviewerSchedule>();
        Set<String> memberGroups = new HashSet<String>(oldMembers.keySet());
        memberGroups.addAll(wantMembers.keySet());
        for (String code : memberGroups) {
            Map<String, NewGradInterviewerSchedule> old = oldMembers.containsKey(code) ? oldMembers.get(code)
                    : new HashMap<String, NewGradInterviewerSchedule>();
            Map<String, Member> wanted = wantMembers.containsKey(code) ? wantMembers.get(code) : new HashMap<String, Member>();
            boolean equal = old.keySet().equals(wanted.keySet());
            if (equal) {
                for (Member m : wanted.values()) {
                    equal = equal && !(dayMoved.contains(code) && Boolean.TRUE.equals(old.get(m.employeeNo).getAttended()));
                }
            }
            if (equal) {
                continue;
            }
            changedGroups.add(code);
            if (!old.isEmpty()) {
                memberGroupsGone.add(code);
            }
            for (Member m : wanted.values()) {
                NewGradInterviewerSchedule row = new NewGradInterviewerSchedule();
                row.setRecruitmentId(recruitmentId);
                row.setInterviewKindCode(kind);
                row.setGroupCode(code);
                row.setUserId(m.employeeNo);
                NewGradInterviewerSchedule was = old.get(m.employeeNo);
                if (was != null) {
                    // 그대로 남는 사람: 등록 칸을 그대로 둔다
                    row.setCreatedBy(was.getCreatedBy());
                    row.setCreatedAt(was.getCreatedAt());
                    row.setUpdatedBy(was.getUpdatedBy());
                    row.setUpdatedAt(was.getUpdatedAt());
                } else {
                    row.stamp(who, now);
                }
                if (was != null && was.getAttended() != null) {
                    if (dayMoved.contains(code)) {
                        row.touch(who, now); // 참석을 비웠다: 수정 칸은 비운 사람
                    } else {
                        row.setAttended(was.getAttended()); // 남는 사람의 참석은 그대로
                        row.setLastAttendedAt(was.getLastAttendedAt()); // 마지막 참석 일시도(접속 중 표시. 2026-12-18)
                    }
                }
                row.setFresh(true);
                membersNew.add(row);
            }
        }

        // 평가위원조
        Map<String, NewGradInterviewerGroup> oldGroups = new HashMap<String, NewGradInterviewerGroup>();
        for (NewGradInterviewerGroup g : before.groups) {
            if (g.getInterviewKindCode().equals(kind)) {
                oldGroups.put(g.getGroupCode(), g);
            }
        }
        Set<String> groupsGone = new HashSet<String>();
        List<NewGradInterviewerGroup> groupsNew = new ArrayList<NewGradInterviewerGroup>();
        for (Map.Entry<String, LocalDate> e : want.groups.entrySet()) {
            NewGradInterviewerGroup old = oldGroups.get(e.getKey());
            LocalDateTime at = e.getValue() == null ? null : e.getValue().atStartOfDay();
            if (old != null && same(old.getInterviewAt(), at) && !changedGroups.contains(e.getKey())) {
                continue;
            }
            NewGradInterviewerGroup row = new NewGradInterviewerGroup();
            row.setRecruitmentId(recruitmentId);
            row.setInterviewKindCode(kind);
            row.setGroupCode(e.getKey());
            row.setInterviewAt(at);
            if (old == null) {
                row.stamp(who, now);
            } else {
                row.setCreatedBy(old.getCreatedBy());
                row.setCreatedAt(old.getCreatedAt());
                row.touch(who, now);
                groupsGone.add(e.getKey());
            }
            row.setFresh(true);
            groupsNew.add(row);
        }
        for (String code : oldGroups.keySet()) {
            if (!want.groups.containsKey(code)) {
                groupsGone.add(code);
            }
        }

        for (List<String> chunk : Chunks.of(seatsGone)) {
            applicantRepository.deleteApplicants(recruitmentId, kind, chunk);
        }
        for (List<String> chunk : Chunks.of(new ArrayList<String>(memberGroupsGone))) {
            memberRepository.deleteGroups(recruitmentId, kind, chunk);
        }
        for (List<String> chunk : Chunks.of(new ArrayList<String>(groupsGone))) {
            groupRepository.deleteGroups(recruitmentId, kind, chunk);
        }
        applicantRepository.saveAll(seatsNew);
        applicantRepository.flush();
        memberRepository.saveAll(membersNew);
        memberRepository.flush();
        groupRepository.saveAll(groupsNew);
        groupRepository.flush();
        refreshInterviewDates(recruitmentId, who, now);
    }

    /**
     * 시즌의 면접 시작일 · 종료일을 다시 넣는다: 그 시즌 조 가운데 가장 이른 · 늦은 면접일(2026-12-15 사용자 결정). 면접일이 있는 조가 없으면 비운다.
     * 마감하지 않은 시즌이면 상태도 새 날짜로 맞춘다(면접 시작일 전이거나 일정이 없으면 면접 준비, 아니면 면접 진행. 종료일이 지났으면 다음 자동 마감이 마감한다).
     * 일정을 고친 사람 · 때를 시즌의 수정 칸에도 남긴다.
     */
    void refreshInterviewDates(String recruitmentId, String who, LocalDateTime now) {
        NewGradRecruitment season = seasonRepository.findById(recruitmentId).orElse(null);
        if (season == null) {
            return;
        }
        LocalDateTime first = null;
        LocalDateTime last = null;
        for (NewGradInterviewerGroup g : groupRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId)) {
            if (g.getInterviewAt() != null && (last == null || g.getInterviewAt().isAfter(last))) {
                last = g.getInterviewAt();
            }
            if (g.getInterviewAt() != null && (first == null || g.getInterviewAt().isBefore(first))) {
                first = g.getInterviewAt();
            }
        }
        season.setInterviewStartDate(first == null ? null : first.toLocalDate());
        season.setInterviewEndDate(last == null ? null : last.toLocalDate());
        if (!season.isClosed()) {
            // 종료일이 이미 지났어도 여기서는 마감하지 않는다(마감은 자동 작업 · 관리자만. 예약 정리도 거기서 한다)
            String next = NewGradSeasonService.statusByDate(season, Times.today());
            season.setStatus(NewGradRecruitment.CLOSED.equals(next) ? NewGradRecruitment.OPEN : next);
        }
        season.touch(who, now);
        seasonRepository.save(season);
    }

    /** 그 시즌의 일정 줄을 모두 실제로 지운다(테스트가 치워 둘 때). */
    void clear(String recruitmentId) {
        applicantRepository.deleteAllOf(recruitmentId);
        memberRepository.deleteAllOf(recruitmentId);
        groupRepository.deleteAllOf(recruitmentId);
    }

    /** 그 시즌의 면접 종류들(줄이 하나라도 있는 것). */
    static Set<String> kindsOf(Data data) {
        Set<String> kinds = new HashSet<String>();
        for (NewGradInterviewerGroup g : data.groups) {
            kinds.add(g.getInterviewKindCode());
        }
        return kinds;
    }

    static List<String> sorted(Collection<String> codes) {
        List<String> list = new ArrayList<String>(codes);
        Collections.sort(list);
        return list;
    }

    private static boolean same(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean empty(String s) {
        return s == null || s.trim().isEmpty();
    }
}
