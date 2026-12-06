package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.user.PersonDirectory;
import com.interview.user.UserAccount;
import com.interview.user.UserRole;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 면접 일정: 채용 시즌 · 면접 종류(인성 · 직무)마다 일정 파일 두 개(지원자 일정, 면접위원)를 올리고,
 * 평가위원조마다 지원자와 면접위원을 보고 고친다. 줄은 새 DB 구상의 표 셋에 둔다({@link NewGradScheduleStore}).
 * - 면접 종류는 파일 안의 열이 아니라 파일을 넣은 칸(요청의 interviewType)이 정한다. 주지 않으면 인성 면접이다(앞 판의 화면).
 * - 일정이 바뀌면 시즌의 마감일(마지막 면접일 + 3일)을 다시 넣는다.
 */
@Service
@RequiredArgsConstructor
public class NewGradScheduleService {

    /** 일정으로 들어온 면접위원을 사용자로 더할 때 "역할을 준 사람" 칸에 적는 글. */
    static final String ROLE_BY = "면접 일정";
    /** 조회에서 두 면접 종류를 함께 볼 때의 interviewType. */
    static final String ALL = "ALL";

    private final NewGradStore store;
    private final NewGradFileReader reader;
    private final NewGradProperties props;
    private final UserService userService;
    private final PersonDirectory people;
    private final NewGradSeasons seasons;
    private final NewGradNames names;

    /** 요청의 면접 종류. 비어 있으면 인성 면접, 모르는 값이면 400 INTERVIEW_TYPE_INVALID. */
    static String kindOf(String interviewType) {
        String type = interviewType == null ? "" : interviewType.trim();
        if (type.isEmpty()) {
            return NewGradKinds.DEFAULT_INTERVIEW_KIND;
        }
        if (NewGradKinds.kindName(type) == null) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류(인성 면접 · 직무 면접)를 골라 주세요.");
        }
        return type;
    }

    /** 조회의 면접 종류: ALL 이면 null(두 면접 종류 모두). */
    private static String kindOrAll(String interviewType) {
        return interviewType != null && ALL.equals(interviewType.trim()) ? null : kindOf(interviewType);
    }

    // ---- 파일 ----

    /** 일정 파일 네 칸(면접 종류 × 파일)의 올린 기록: 그 칸의 줄 수와 가장 늦게 넣은 줄의 때 · 사람. */
    @Transactional(readOnly = true)
    public ObjectNode files(String seasonId) {
        NewGradScheduleStore.Data data = store.snapshot(seasons.resolve(seasonId)).schedule();
        NewGradNames.Lookup who = names.lookup();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] k : NewGradKinds.INTERVIEW_KINDS) {
            for (String[] t : NewGradKinds.SCHEDULE_FILES) {
                ObjectNode item = items.addObject();
                item.put("interviewType", k[0]);
                item.put("interviewTypeName", k[1]);
                item.put("kind", t[0]);
                item.put("name", t[1]);
                item.set("upload", NewGradViews.uploadOrNull(card(data, k[0], NewGradKinds.SCHEDULE_APPLICANT.equals(t[2])), who));
            }
        }
        return out;
    }

    private static NewGradStore.Upload card(NewGradScheduleStore.Data data, String kind, boolean applicantFile) {
        LocalDateTime at = null;
        String by = null;
        List<? extends com.interview.agentconfig.AuditedRow> list = applicantFile ? data.applicants : data.members;
        for (com.interview.agentconfig.AuditedRow row : list) {
            String rowKind = applicantFile ? ((NewGradApplicantSchedule) row).getInterviewKindCode()
                    : ((NewGradInterviewerSchedule) row).getInterviewKindCode();
            if (!kind.equals(rowKind)) {
                continue;
            }
            if (at == null || row.getCreatedAt().isAfter(at)) {
                at = row.getCreatedAt();
                by = row.getCreatedBy();
            }
        }
        return at == null ? null : new NewGradStore.Upload(at, by);
    }

    /**
     * 일정 파일 하나를 올린다(그 시즌 · 그 면접 종류의 지원자 일정이나 면접위원 일정).
     * - 줄을 바꾸는 범위: applicantType(유형 코드)을 주면 그 유형의 줄만, 주지 않으면 파일에 든 유형의 줄만 바꾼다(세 유형이 모두 들었거나
     *   유형을 알 수 없으면 전체). 유형은 저장된 기본사항에서 읽는다(일정 파일에는 유형 칸이 없다): 지원자 일정은 지원자의 유형, 면접위원은 그 조에 든 지원자의 유형.
     * - 면접일이 지난 조의 줄은 그대로 둔다(파일에 그 조가 있어도 바꾸지 않는다).
     */
    @Transactional
    public ObjectNode upload(String seasonId, String fileKind, String interviewType, String applicantType, MultipartFile file,
            CurrentUser user) {
        String fileName = NewGradViews.excelName(file);
        String[] meta = NewGradKinds.scheduleFile(fileKind == null ? "" : fileKind.trim());
        if (meta == null) {
            throw NewGradViews.invalid("지원자 일정 파일인지 면접위원 파일인지 골라 주세요.");
        }
        String kind = kindOf(interviewType);
        String chosen = NewGradTypes.chosen(applicantType);
        NewGradFileReader.Result read;
        try {
            read = reader.read(meta[2], file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("FILE_UNREADABLE", "파일을 읽을 수 없습니다.");
        }
        boolean applicantFile = NewGradKinds.SCHEDULE_APPLICANT.equals(meta[2]);
        String recruitmentId = seasons.writable(seasonId).getId();
        // 조 고치기와 겹치면 한쪽이 사라지므로 시즌을 잠근 뒤에 읽고 쓴다
        store.schedule().lock(recruitmentId);
        NewGradStore.Snapshot data = store.snapshot(seasons.require(recruitmentId));
        NewGradScheduleStore.Kind state = NewGradScheduleStore.Kind.of(data.schedule(), recruitmentId, kind);
        Applied applied = applicantFile ? applySeats(data, state, read, chosen) : applyMembers(data, state, read, chosen);
        LocalDateTime now = Times.now();
        store.schedule().save(recruitmentId, kind, state, NewGradNames.who(user), now);
        if (!applicantFile) {
            ensureUsers(read.getRows());
        }
        ObjectNode out = Json.object();
        out.put("interviewType", kind);
        out.put("interviewTypeName", NewGradKinds.kindName(kind));
        out.put("kind", meta[0]);
        out.put("name", meta[1]);
        out.put("fileName", fileName);
        out.put("rows", applicantFile ? state.seats.size() : state.members.size());
        out.put("uploadedAt", NewGradViews.iso(now));
        out.put("uploadedBy", user.getName() == null || user.getName().isEmpty() ? NewGradNames.UNKNOWN : user.getName()); // 이름이 없으면 목록(GET)과 같이 "-"
        out.put("kept", 0);
        out.put("applicantType", chosen);
        ArrayNode types = out.putArray("applicantTypes");
        for (String code : NewGradTypes.codes()) {
            if (applied.types.contains(code)) {
                types.add(code);
            }
        }
        out.put("keptOtherRows", applied.keptOther);
        out.put("keptGroups", applied.keptGroups);
        return out;
    }

    /** 올리기가 한 일. */
    private static final class Applied {
        /** 줄을 바꾼 유형. */
        Set<String> types = new HashSet<String>();
        /** 바꾼 유형이 아니라서 그대로 둔 앞 줄 수. */
        int keptOther;
        /** 면접일이 지나 그대로 둔 조 수. */
        int keptGroups;
    }

    /** 접수번호 → 유형(저장된 기본사항). */
    private static Map<String, String> typeOf(NewGradStore.Snapshot data) {
        Map<String, String> typeOf = new HashMap<String, String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            typeOf.put(s(r, "applicant_no"), NewGradTypes.of(r));
        }
        return typeOf;
    }

    /** 면접일이 오늘보다 앞인 조(고칠 수 없다). */
    private static Set<String> lockedCodes(NewGradScheduleStore.Kind state) {
        LocalDate today = Times.today();
        Set<String> locked = new HashSet<String>();
        for (Map.Entry<String, LocalDate> e : state.groups.entrySet()) {
            if (e.getValue() != null && e.getValue().isBefore(today)) {
                locked.add(e.getKey());
            }
        }
        return locked;
    }

    private static int lineOf(List<Integer> lines, int i) {
        return lines != null && i < lines.size() ? lines.get(i).intValue() : i + 2;
    }

    private static ApiException tooLong(int line, String column, int max) {
        return ApiException.badRequest("VALUE_OUT_OF_RANGE", line + "행의 " + column + "이(가) 너무 깁니다(" + max + "자까지).");
    }

    /**
     * 지원자 일정 파일을 지금 일정에 넣는다.
     * - 고른 유형이 있는데 새 파일에 기본사항에서 다른 유형인 지원자가 있으면 400 APPLICANT_TYPE_MISMATCH(줄 번호와 접수번호).
     * - 시각이 "오전" · "오후"가 아니면 400 TIME_SLOT_INVALID, 한 조에 다른 면접일이 섞였으면 400 SCHEDULE_GROUP_DATE_MIXED.
     * - 조의 면접일은 파일의 면접일자다. 파일에 든 조에 앞 줄이 남아 순번이 겹치면 그 조의 순번을 1부터 다시 매긴다.
     */
    private Applied applySeats(NewGradStore.Snapshot data, NewGradScheduleStore.Kind state, NewGradFileReader.Result read, String chosen) {
        Map<String, String> typeOf = typeOf(data);
        List<ObjectNode> fresh = read.getRows();
        List<Integer> lines = read.getLines();
        List<String> badSlots = new ArrayList<String>();
        List<String> mismatched = new ArrayList<String>();
        Map<String, String> dateOf = new LinkedHashMap<String, String>();
        Set<String> mixed = new LinkedHashSet<String>();
        Set<String> types = new HashSet<String>();
        for (int i = 0; i < fresh.size(); i++) {
            ObjectNode r = fresh.get(i);
            int line = lineOf(lines, i);
            String no = s(r, "applicant_no");
            String code = s(r, "group_code");
            if (no.length() > 20) {
                throw tooLong(line, "접수번호", 20);
            }
            if (code.length() > 30) {
                throw tooLong(line, "평가위원조", 30);
            }
            String slot = s(r, "half");
            if (!slot.isEmpty() && !"오전".equals(slot) && !"오후".equals(slot)) {
                badSlots.add(line + "행 \"" + slot + "\"");
            }
            String date = s(r, "interview_date");
            if (!date.isEmpty()) {
                String before = dateOf.get(code);
                if (before != null && !before.equals(date)) {
                    mixed.add(code);
                }
                dateOf.put(code, before == null ? date : before);
            }
            String type = typeOf.get(no);
            if (type != null) {
                types.add(type);
                if (chosen != null && !chosen.equals(type)) {
                    mismatched.add(line + "행 " + no + "(" + NewGradTypes.label(type) + ")");
                }
            }
        }
        if (!badSlots.isEmpty()) {
            throw ApiException.badRequest("TIME_SLOT_INVALID",
                    "시간 칸에는 오전 · 오후만 적을 수 있습니다: " + NewGradTypes.listed(badSlots) + ". 파일을 확인해 주세요.");
        }
        if (!mixed.isEmpty()) {
            throw ApiException.badRequest("SCHEDULE_GROUP_DATE_MIXED", "한 조의 지원자는 면접일이 같아야 합니다. 면접일이 섞인 조: "
                    + NewGradTypes.listed(new ArrayList<String>(mixed)) + ". 파일을 확인해 주세요.");
        }
        if (!mismatched.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_MISMATCH", "고른 유형은 " + NewGradTypes.label(chosen)
                    + "인데 지원자 일정 파일에 다른 유형의 지원자가 있습니다: " + NewGradTypes.listed(mismatched) + ". 유형을 '전체'로 두고 올리거나 파일을 확인해 주세요.");
        }
        Applied out = new Applied();
        boolean full = chosen == null && (types.isEmpty() || types.containsAll(NewGradTypes.codes()));
        if (chosen != null) {
            types = new HashSet<String>(Collections.singleton(chosen));
        }
        out.types = full ? new HashSet<String>(NewGradTypes.codes()) : types;

        // 면접일이 지난 조: 앞 줄을 그대로 두고, 새 파일의 그 조 줄과 그 조에 든 지원자의 줄은 버린다
        Set<String> locked = lockedCodes(state);
        Set<String> keep = new HashSet<String>();
        Set<String> pastNos = new HashSet<String>();
        for (NewGradScheduleStore.Seat seat : state.seats) {
            if (locked.contains(seat.groupCode)) {
                keep.add(seat.groupCode);
                pastNos.add(seat.applicantNo);
            }
        }
        out.keptGroups = keep.size();
        Map<String, NewGradScheduleStore.Seat> coming = new LinkedHashMap<String, NewGradScheduleStore.Seat>();
        for (ObjectNode r : fresh) {
            String no = s(r, "applicant_no");
            String code = s(r, "group_code");
            if (keep.contains(code) || pastNos.contains(no)) {
                continue;
            }
            String name = s(r, "name");
            coming.put(no, new NewGradScheduleStore.Seat(no, code, n(r, "order_no"), s(r, "half"), name.length() > 50 ? name.substring(0, 50) : name));
        }
        Set<String> freshCodes = new LinkedHashSet<String>();
        for (NewGradScheduleStore.Seat seat : coming.values()) {
            freshCodes.add(seat.groupCode);
        }

        Set<String> lost = new HashSet<String>();
        for (Iterator<NewGradScheduleStore.Seat> it = state.seats.iterator(); it.hasNext();) {
            NewGradScheduleStore.Seat seat = it.next();
            if (keep.contains(seat.groupCode)) {
                continue;
            }
            if (coming.containsKey(seat.applicantNo) || full || out.types.contains(typeOf.get(seat.applicantNo))) {
                lost.add(seat.groupCode);
                it.remove();
            } else {
                out.keptOther++;
            }
        }
        List<NewGradScheduleStore.Seat> added = new ArrayList<NewGradScheduleStore.Seat>(coming.values());
        state.seats.addAll(added);
        for (String code : freshCodes) {
            String date = dateOf.get(code);
            state.groups.put(code, date == null ? null : LocalDate.parse(date));
            renumberIfNeeded(state, code, new HashSet<NewGradScheduleStore.Seat>(added));
        }
        // 지원자가 없어진 조: 면접위원도 없으면 조를 없애고, 면접위원만 남았으면 면접일을 비운다(면접일은 지원자 일정 파일에서 온다)
        Set<String> candidates = new HashSet<String>(lost);
        candidates.addAll(freshCodes);
        if (full) {
            candidates.addAll(state.groups.keySet());
        }
        for (String code : candidates) {
            if (keep.contains(code) || state.hasSeats(code)) {
                continue;
            }
            if (state.hasMembers(code)) {
                state.groups.put(code, null);
            } else {
                state.groups.remove(code);
            }
        }
        return out;
    }

    /** 그 조의 순번이 1 이상이고 서로 다르면 그대로 두고, 아니면 (순번 → 앞 줄 먼저 → 넣은 순서)로 1부터 다시 매긴다. */
    private static void renumberIfNeeded(NewGradScheduleStore.Kind state, String code, final Set<NewGradScheduleStore.Seat> added) {
        List<NewGradScheduleStore.Seat> seats = new ArrayList<NewGradScheduleStore.Seat>();
        Set<Integer> orders = new HashSet<Integer>();
        boolean ok = true;
        for (NewGradScheduleStore.Seat seat : state.seats) {
            if (seat.groupCode.equals(code)) {
                seats.add(seat);
                ok = ok && seat.order > 0 && seat.order <= 99999 && orders.add(Integer.valueOf(seat.order));
            }
        }
        if (ok) {
            return;
        }
        Collections.sort(seats, new Comparator<NewGradScheduleStore.Seat>() {
            @Override
            public int compare(NewGradScheduleStore.Seat x, NewGradScheduleStore.Seat y) {
                int c = Integer.compare(x.order > 0 ? x.order : Integer.MAX_VALUE, y.order > 0 ? y.order : Integer.MAX_VALUE);
                return c != 0 ? c : Boolean.compare(added.contains(x), added.contains(y));
            }
        });
        for (int i = 0; i < seats.size(); i++) {
            seats.get(i).order = i + 1;
        }
    }

    /**
     * 면접위원 파일을 지금 일정에 넣는다. 조의 유형은 저장된 지원자 일정과 기본사항에서 읽는다.
     * 고른 유형이 있는데 새 파일의 조에 지원자가 있고 고른 유형이 한 명도 없으면 400 APPLICANT_TYPE_MISMATCH.
     * 파일에만 있는 조는 면접일 없이 받는다(지원자 일정이 들어오면 채운다).
     */
    private Applied applyMembers(NewGradStore.Snapshot data, NewGradScheduleStore.Kind state, NewGradFileReader.Result read, String chosen) {
        Map<String, String> typeOf = typeOf(data);
        // 조 → 그 조에 든 지원자의 유형들(기본사항에 없는 지원자는 뺀다)
        Map<String, Set<String>> groupTypes = new HashMap<String, Set<String>>();
        for (NewGradScheduleStore.Seat seat : state.seats) {
            String type = typeOf.get(seat.applicantNo);
            if (type == null) {
                continue;
            }
            Set<String> set = groupTypes.get(seat.groupCode);
            if (set == null) {
                set = new HashSet<String>();
                groupTypes.put(seat.groupCode, set);
            }
            set.add(type);
        }
        List<ObjectNode> fresh = read.getRows();
        List<Integer> lines = read.getLines();
        Set<String> allFreshCodes = new LinkedHashSet<String>();
        Set<String> types = new HashSet<String>();
        for (int i = 0; i < fresh.size(); i++) {
            ObjectNode r = fresh.get(i);
            if (s(r, "group_code").length() > 30) {
                throw tooLong(lineOf(lines, i), "평가위원조", 30);
            }
            if (s(r, "employee_no").length() > 30) {
                throw tooLong(lineOf(lines, i), "사번", 30);
            }
            allFreshCodes.add(s(r, "group_code"));
        }
        List<String> mismatched = new ArrayList<String>();
        for (String code : allFreshCodes) {
            Set<String> of = groupTypes.get(code);
            if (of == null) {
                continue;
            }
            types.addAll(of);
            if (chosen != null && !of.contains(chosen)) {
                List<String> labels = new ArrayList<String>();
                for (String t : of) {
                    labels.add(NewGradTypes.label(t));
                }
                Collections.sort(labels);
                mismatched.add(code + " 조(" + String.join(" · ", labels) + ")");
            }
        }
        if (!mismatched.isEmpty()) {
            throw ApiException.badRequest("APPLICANT_TYPE_MISMATCH", "고른 유형은 " + NewGradTypes.label(chosen)
                    + "인데 면접위원 파일에 다른 유형 지원자의 조가 있습니다: " + NewGradTypes.listed(mismatched) + ". 유형을 '전체'로 두고 올리거나 파일을 확인해 주세요.");
        }
        Applied out = new Applied();
        boolean full = chosen == null && (types.isEmpty() || types.containsAll(NewGradTypes.codes()));
        if (chosen != null) {
            types = new HashSet<String>(Collections.singleton(chosen));
        }
        out.types = full ? new HashSet<String>(NewGradTypes.codes()) : types;

        Set<String> locked = lockedCodes(state);
        Set<String> keep = new HashSet<String>();
        for (NewGradScheduleStore.Member m : state.members) {
            if (locked.contains(m.groupCode)) {
                keep.add(m.groupCode);
            }
        }
        out.keptGroups = keep.size();
        Map<String, NewGradScheduleStore.Member> coming = new LinkedHashMap<String, NewGradScheduleStore.Member>();
        Set<String> freshCodes = new LinkedHashSet<String>();
        for (ObjectNode r : fresh) {
            String code = s(r, "group_code");
            if (keep.contains(code)) {
                continue;
            }
            String knox = s(r, "knox_id");
            freshCodes.add(code);
            // 같은 조에 같은 사번이 두 번이면 첫 줄만
            if (!coming.containsKey(code + "\n" + s(r, "employee_no"))) {
                coming.put(code + "\n" + s(r, "employee_no"),
                        new NewGradScheduleStore.Member(code, s(r, "employee_no"), knox.length() > 50 ? knox.substring(0, 50) : knox));
            }
        }
        Set<String> lost = new HashSet<String>();
        for (Iterator<NewGradScheduleStore.Member> it = state.members.iterator(); it.hasNext();) {
            NewGradScheduleStore.Member m = it.next();
            if (keep.contains(m.groupCode)) {
                continue;
            }
            Set<String> of = groupTypes.get(m.groupCode);
            boolean mine = false;
            if (of != null) {
                for (String t : of) {
                    mine = mine || out.types.contains(t);
                }
            }
            if (freshCodes.contains(m.groupCode) || full || mine) {
                lost.add(m.groupCode);
                it.remove();
            } else {
                out.keptOther++;
            }
        }
        state.members.addAll(coming.values());
        for (String code : freshCodes) {
            if (!state.groups.containsKey(code)) {
                state.groups.put(code, null);
            }
        }
        // 면접위원이 없어진 조: 지원자도 면접일도 없으면 조를 없앤다
        for (String code : lost) {
            if (!keep.contains(code) && !state.hasMembers(code) && !state.hasSeats(code) && state.groups.get(code) == null) {
                state.groups.remove(code);
            }
        }
        return out;
    }

    /** 일정에 든 면접위원이 사용자로 없으면 더한다(로그인과 권한 계산은 사용자를 기준으로 한다. 이름 · 부서도 사용자 표에서 읽는다). */
    void ensureUsers(List<ObjectNode> memberRows) {
        Set<String> done = new HashSet<String>();
        for (ObjectNode r : memberRows) {
            String employeeNo = s(r, "employee_no");
            if (employeeNo.isEmpty() || !done.add(employeeNo)) {
                continue;
            }
            userService.ensureInterviewer(employeeNo, s(r, "name"), s(r, "department"), ROLE_BY);
        }
    }

    /**
     * 올린 파일의 줄 모양으로 받은 일정을 그 시즌 · 그 면접 종류의 일정으로 통째로 넣는다(견본 넣기, 앞 판의 줄 옮기기, 테스트).
     * 검사 없이 받을 수 있는 것만 받는다: 조의 면접일은 그 조 첫 줄의 면접일자(읽을 수 없으면 비움), 오전 · 오후가 아닌 시간은 비운다.
     *
     * @param emptyGroupDates 지원자가 없는 조의 면접일(조 코드 → 날짜). 없으면 null
     */
    @Transactional
    public void replaceKind(String recruitmentId, String kind, List<ObjectNode> seatRows, List<ObjectNode> memberRows,
            Map<String, LocalDate> emptyGroupDates, String who, LocalDateTime now) {
        NewGradScheduleStore.Kind state = new NewGradScheduleStore.Kind();
        if (emptyGroupDates != null) {
            state.groups.putAll(emptyGroupDates);
        }
        Map<String, NewGradScheduleStore.Seat> seats = new LinkedHashMap<String, NewGradScheduleStore.Seat>();
        Set<String> dated = new HashSet<String>();
        for (ObjectNode r : seatRows) {
            String no = s(r, "applicant_no");
            String code = s(r, "group_code");
            if (no.isEmpty() || code.isEmpty() || no.length() > 20 || code.length() > 30) {
                continue;
            }
            String slot = s(r, "half");
            String name = s(r, "name");
            seats.put(no, new NewGradScheduleStore.Seat(no, code, n(r, "order_no"), "오전".equals(slot) || "오후".equals(slot) ? slot : null,
                    name.length() > 50 ? name.substring(0, 50) : name));
            if (dated.add(code)) {
                state.groups.put(code, parseDate(s(r, "interview_date")));
            }
        }
        state.seats.addAll(seats.values());
        Set<String> seen = new HashSet<String>();
        for (ObjectNode r : memberRows) {
            String code = s(r, "group_code");
            String no = s(r, "employee_no");
            if (code.isEmpty() || no.isEmpty() || code.length() > 30 || no.length() > 30 || !seen.add(code + "\n" + no)) {
                continue;
            }
            String knox = s(r, "knox_id");
            state.members.add(new NewGradScheduleStore.Member(code, no, knox.length() > 50 ? knox.substring(0, 50) : knox));
            if (!state.groups.containsKey(code)) {
                state.groups.put(code, null);
            }
        }
        Set<NewGradScheduleStore.Seat> none = new HashSet<NewGradScheduleStore.Seat>();
        for (String code : new ArrayList<String>(state.groups.keySet())) {
            renumberIfNeeded(state, code, none);
        }
        store.schedule().save(recruitmentId, kind, state, who, now);
    }

    // ---- 조 ----

    /** interviewType: 볼 면접 종류(PERSONALITY · JOB · ALL. 없으면 인성). ALL 이면 두 면접 종류의 조를 함께 준다. */
    @Transactional(readOnly = true)
    public ObjectNode schedule(String seasonId, String interviewType) {
        String kind = kindOrAll(interviewType);
        NewGradStore.Snapshot data = store.snapshot(seasons.resolve(seasonId));
        List<NewGradGroups.Group> all = NewGradGroups.of(data);
        Set<String> known = NewGradGroups.knownApplicants(data);
        ObjectNode out = Json.object();
        out.put("interviewType", kind == null ? ALL : kind);
        // 면접 종류마다 조의 수
        ArrayNode kinds = out.putArray("kinds");
        Set<String> granted = new HashSet<String>();
        Map<String, Set<String>> inGroup = new LinkedHashMap<String, Set<String>>();
        for (String[] k : NewGradKinds.INTERVIEW_KINDS) {
            int count = 0;
            Set<String> nos = new HashSet<String>();
            for (NewGradGroups.Group g : all) {
                if (g.kind.equals(k[0])) {
                    count++;
                    for (ObjectNode r : g.applicants) {
                        nos.add(s(r, "applicant_no"));
                    }
                }
            }
            ObjectNode item = kinds.addObject();
            item.put("interviewType", k[0]);
            item.put("name", k[1]);
            item.put("groups", count);
            // 조가 없는 지원자를 볼 면접 종류: 하나만 볼 때는 그 면접 종류, 전체 보기에서는 조가 하나라도 있는 면접 종류
            if (kind == null ? count > 0 : kind.equals(k[0])) {
                inGroup.put(k[0], nos);
            }
        }
        for (NewGradGroups.Group g : all) {
            for (ObjectNode r : g.members) {
                granted.add(s(r, "employee_no"));
            }
        }
        // 면접위원 권한의 근거가 되는 사람 수: 두 면접 종류를 합쳐 사번마다 한 번
        out.put("grantedInterviewers", granted.size());

        ArrayNode items = out.putArray("items");
        Set<String> days = new HashSet<String>();
        Set<String> members = new HashSet<String>();
        Set<String> applicants = new HashSet<String>();
        Set<String> unknown = new HashSet<String>();
        int groups = 0;
        int lockedGroups = 0;
        NewGradNames.Lookup who = names.lookup();
        for (NewGradGroups.Group g : all) {
            if (kind != null && !kind.equals(g.kind)) {
                continue;
            }
            items.add(g.view(known, who));
            groups++;
            if (g.date != null) {
                days.add(g.date);
            }
            if (g.locked) {
                lockedGroups++;
            }
            for (ObjectNode r : g.applicants) {
                applicants.add(s(r, "applicant_no"));
                if (!known.contains(s(r, "applicant_no"))) {
                    unknown.add(s(r, "applicant_no"));
                }
            }
            for (ObjectNode r : g.members) {
                members.add(s(r, "employee_no"));
            }
        }
        // 조가 없는 지원자: 지원자 목록(기본사항)에는 있는데 그 면접 종류의 어느 조에도 들어 있지 않다
        ArrayNode unassigned = out.putArray("unassigned");
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            List<String> missing = new ArrayList<String>();
            for (Map.Entry<String, Set<String>> e : inGroup.entrySet()) {
                if (!e.getValue().contains(s(r, "applicant_no"))) {
                    missing.add(e.getKey());
                }
            }
            if (missing.isEmpty()) {
                continue;
            }
            ObjectNode a = unassigned.addObject();
            a.put("applicantNo", s(r, "applicant_no"));
            a.put("name", s(r, "name"));
            a.put("applyDivision", s(r, "apply_division"));
            a.put("jobCategory", s(r, "job_category"));
            a.put("majorField", s(r, "major_field"));
            ArrayNode missingKinds = a.putArray("missingKinds");
            for (String k : missing) {
                ObjectNode m = missingKinds.addObject();
                m.put("interviewType", k);
                m.put("name", NewGradKinds.kindName(k));
            }
        }
        ObjectNode summary = out.putObject("summary");
        summary.put("days", days.size());
        summary.put("groups", groups);
        summary.put("applicants", applicants.size());
        summary.put("interviewers", members.size());
        summary.put("unknownApplicants", unknown.size());
        summary.put("unassignedApplicants", unassigned.size());
        summary.put("lockedGroups", lockedGroups);
        // 조 고치기에 실어 보내는 값: 그 사이에 다른 사람이 일정을 고쳤으면 저장을 받지 않는다
        return out;
    }

    /** 조에 넣을 수 있는 면접위원 한 명. */
    private static final class Member {
        final String employeeNo;
        final String name;
        final String department;
        final String company;
        final String knoxId;

        Member(String employeeNo, String name, String department, String company, String knoxId) {
            this.employeeNo = employeeNo;
            this.name = name;
            this.department = department == null ? "" : department;
            this.company = company == null ? "" : company;
            this.knoxId = knoxId == null ? "" : knoxId;
        }
    }

    /**
     * 면접위원으로 넣을 수 있는 사람: 그 시즌 일정의 면접위원(사번마다 한 번) + 면접위원인 사용자.
     * 사내 사람 정보({@link PersonDirectory})는 사번으로만 찾을 수 있어 여기에 미리 넣지 못한다. 찾기와 저장에서 사번이 정확히 맞을 때 더한다.
     */
    private Map<String, Member> memberPool(NewGradStore.Snapshot data) {
        Map<String, Member> pool = new LinkedHashMap<String, Member>();
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_INTERVIEWER)) {
            String no = s(r, "employee_no");
            if (!pool.containsKey(no)) {
                pool.put(no, new Member(no, s(r, "name"), s(r, "department"), s(r, "company"), s(r, "knox_id")));
            }
        }
        for (UserAccount u : userService.listActive()) {
            if (u.getRole() == UserRole.INTERVIEWER && !pool.containsKey(u.getEmployeeNo())) {
                pool.put(u.getEmployeeNo(), new Member(u.getEmployeeNo(), u.getName(), u.getDepartment(), props.getDefaultCompany(), ""));
            }
        }
        return pool;
    }

    /** 사번이 정확히 맞는 사람을 인사 정보에서 찾아 풀에 더한다. 찾았으면 그 사람. */
    private Member fromHr(Map<String, Member> pool, String employeeNo) {
        String key = employeeNo == null ? "" : employeeNo.trim().toUpperCase();
        if (key.isEmpty() || pool.containsKey(key)) {
            return pool.get(key);
        }
        PersonDirectory.Person p = people.find(key).orElse(null);
        if (p == null) {
            return null;
        }
        Member m = new Member(p.getEmployeeNo(), p.getName(), p.getDepartmentName(), props.getDefaultCompany(), p.getKnoxId());
        pool.put(m.employeeNo, m);
        return m;
    }

    /** 조에 넣을 면접위원 찾기(이름 · 사번). 같은 날 다른 조에 있으면 sameDay 에 그 조들이 온다(다른 면접 종류의 조 포함). */
    @Transactional(readOnly = true)
    public ObjectNode members(String seasonId, String q, String groupCode, String interviewType) {
        String kind = kindOf(interviewType);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        String k = q == null ? "" : q.trim().toLowerCase();
        if (k.isEmpty()) {
            return out;
        }
        NewGradStore.Snapshot data = store.snapshot(seasons.resolve(seasonId));
        List<NewGradGroups.Group> groups = NewGradGroups.of(data);
        String date = null;
        for (NewGradGroups.Group g : groups) {
            if (g.kind.equals(kind) && g.code.equals(groupCode)) {
                date = g.date;
            }
        }
        Map<String, Member> pool = memberPool(data);
        fromHr(pool, q);
        for (Member p : pool.values()) {
            if (items.size() >= props.getSearchLimit()) {
                break;
            }
            if (!p.name.toLowerCase().contains(k) && !p.employeeNo.toLowerCase().contains(k)) {
                continue;
            }
            ObjectNode item = items.addObject();
            item.put("employeeNo", p.employeeNo);
            item.put("name", p.name);
            item.put("department", p.department);
            item.put("company", p.company);
            item.put("knoxId", p.knoxId);
            ArrayNode sameDay = item.putArray("sameDay");
            Set<String> listed = new HashSet<String>();
            if (date != null) {
                for (NewGradGroups.Group g : groups) {
                    boolean self = g.kind.equals(kind) && g.code.equals(groupCode);
                    if (date.equals(g.date) && !self && g.hasMember(p.employeeNo) && listed.add(g.code)) {
                        sameDay.add(g.code);
                    }
                }
            }
        }
        return out;
    }

    /** 조에 넣을 수 있는 지원자: 지원자 목록(기본사항) + 일정에만 있는 지원자. 접수번호 → [이름, 지원부문, 지원직군, 전공계열] */
    private Map<String, String[]> applicantPool(NewGradStore.Snapshot data) {
        Map<String, String[]> pool = new LinkedHashMap<String, String[]>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            pool.put(s(r, "applicant_no"), new String[] { s(r, "name"), s(r, "apply_division"), s(r, "job_category"), s(r, "major_field") });
        }
        for (ObjectNode r : data.rows(NewGradKinds.SCHEDULE_APPLICANT)) {
            if (!pool.containsKey(s(r, "applicant_no"))) {
                pool.put(s(r, "applicant_no"), new String[] { s(r, "name"), s(r, "division"), s(r, "job_category"), s(r, "major_field") });
            }
        }
        return pool;
    }

    /** 조에 넣을 지원자 찾기(이름 · 접수번호). 그 면접 종류에서 지금 들어 있는 조와 순번을 함께 준다. 지난 조의 지원자는 옮길 수 없다(locked). */
    @Transactional(readOnly = true)
    public ObjectNode applicants(String seasonId, String q, String interviewType) {
        String kind = kindOf(interviewType);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        String k = q == null ? "" : q.trim().toLowerCase();
        if (k.isEmpty()) {
            return out;
        }
        NewGradStore.Snapshot data = store.snapshot(seasons.resolve(seasonId));
        Map<String, NewGradGroups.Group> where = new HashMap<String, NewGradGroups.Group>();
        Map<String, Integer> orders = new HashMap<String, Integer>();
        for (NewGradGroups.Group g : NewGradGroups.of(data, kind)) {
            for (ObjectNode r : g.applicants) {
                where.put(s(r, "applicant_no"), g);
                orders.put(s(r, "applicant_no"), Integer.valueOf(n(r, "order_no")));
            }
        }
        for (Map.Entry<String, String[]> e : applicantPool(data).entrySet()) {
            if (items.size() >= props.getSearchLimit()) {
                break;
            }
            String no = e.getKey();
            String[] p = e.getValue();
            if (!p[0].toLowerCase().contains(k) && !no.toLowerCase().contains(k)) {
                continue;
            }
            ObjectNode item = items.addObject();
            item.put("applicantNo", no);
            item.put("name", p[0]);
            item.put("applyDivision", p[1]);
            item.put("jobCategory", p[2]);
            item.put("majorField", p[3]);
            NewGradGroups.Group g = where.get(no);
            if (g == null) {
                item.putNull("groupCode");
                item.putNull("order");
                item.put("locked", false);
            } else {
                item.put("groupCode", g.code);
                item.put("order", orders.get(no).intValue());
                item.put("locked", g.locked);
            }
        }
        return out;
    }

    /**
     * 조 하나(면접 종류 + 조 코드)의 면접위원과 지원자를 통째로 바꾼다.
     * body: { updatedAt, sourceUpdatedAt: { 조 코드: 수정일 }, interviewers: [{ employeeNo }], applicants: [접수번호](순번대로) }
     * - 면접일이 지난 조는 고칠 수 없다(오늘의 조는 된다). 지난 조에 있는 지원자를 데려올 수도 없다.
     * - 같은 면접 종류의 다른 조에 있던 지원자를 넣으면 그 조에서 빠지고, 그 조의 순번을 다시 매긴다.
     * - updatedAt(선택): 화면이 읽은 그 조의 수정일. 주면 지금 그 조의 수정일과 견주고, 지원자를 데려오는 다른 조마다 sourceUpdatedAt 의 값과도 견준다.
     *   하나라도 다르면(그 사이에 다른 사람이 고쳤거나 일정 파일을 올렸다) 409 SCHEDULE_CHANGED. 저장하면 이 조와 데려온 조의 수정일이 바뀐다.
     *   시즌을 잠근 뒤에 견주므로, 두 사람이 동시에 저장해도 뒤 사람은 앞 사람이 저장한 뒤의 값과 견주어져 거절된다.
     * - 지원자의 시간(오전 · 오후)은 그 지원자의 값을 그대로 둔다.
     */
    @Transactional
    public ObjectNode saveGroup(String seasonId, String interviewType, String code, JsonNode body, CurrentUser user) {
        String kind = kindOf(interviewType);
        String recruitmentId = seasons.writable(seasonId).getId();
        store.schedule().lock(recruitmentId);
        NewGradStore.Snapshot data = store.snapshot(seasons.require(recruitmentId));
        List<NewGradGroups.Group> groups = NewGradGroups.of(data, kind);
        NewGradGroups.Group g = null;
        for (NewGradGroups.Group x : groups) {
            if (x.code.equals(code)) {
                g = x;
            }
        }
        if (g == null) {
            throw ApiException.notFound("GROUP_NOT_FOUND", "조를 찾을 수 없습니다.");
        }
        if (g.locked) {
            throw ApiException.conflict("SCHEDULE_LOCKED", "면접일이 지난 조는 고칠 수 없습니다.");
        }
        boolean checkChanged = body != null && body.has("updatedAt");
        if (checkChanged && !sameTime(body.get("updatedAt"), g.updatedAt)) {
            throw scheduleChanged();
        }
        List<String> memberNos = new ArrayList<String>();
        JsonNode ms = body == null ? null : body.get("interviewers");
        if (ms != null && ms.isArray()) {
            for (JsonNode m : ms) {
                memberNos.add(m.path("employeeNo").asText("").trim());
            }
        }
        List<String> applicantNos = new ArrayList<String>();
        JsonNode as = body == null ? null : body.get("applicants");
        if (as != null && as.isArray()) {
            for (JsonNode a : as) {
                applicantNos.add(a.asText("").trim());
            }
        }
        if (new HashSet<String>(memberNos).size() != memberNos.size()) {
            throw NewGradViews.invalid("같은 면접위원이 두 번 들어 있습니다.");
        }
        if (new HashSet<String>(applicantNos).size() != applicantNos.size()) {
            throw NewGradViews.invalid("같은 지원자가 두 번 들어 있습니다.");
        }
        Map<String, Member> memberPool = memberPool(data);
        List<Member> members = new ArrayList<Member>();
        for (String no : memberNos) {
            Member m = memberPool.containsKey(no) ? memberPool.get(no) : fromHr(memberPool, no);
            if (m == null) {
                throw ApiException.badRequest("MEMBER_NOT_FOUND", "찾을 수 없는 면접위원이 있습니다.");
            }
            members.add(m);
        }
        Map<String, String[]> applicantPool = applicantPool(data);
        for (String no : applicantNos) {
            if (!applicantPool.containsKey(no)) {
                throw ApiException.badRequest("APPLICANT_NOT_FOUND", "찾을 수 없는 지원자가 있습니다.");
            }
        }
        Map<String, NewGradGroups.Group> where = new HashMap<String, NewGradGroups.Group>();
        for (NewGradGroups.Group x : groups) {
            for (ObjectNode r : x.applicants) {
                where.put(s(r, "applicant_no"), x);
            }
        }
        for (String no : applicantNos) {
            NewGradGroups.Group from = where.get(no);
            if (from != null && !from.code.equals(code) && from.locked) {
                throw ApiException.conflict("SCHEDULE_LOCKED", "면접일이 지난 조의 지원자는 옮길 수 없습니다.");
            }
            // 지원자를 데려오는 조: 화면이 보낸 그 조의 수정일(sourceUpdatedAt)과 지금이 다르면 받지 않는다
            if (checkChanged && from != null && !from.code.equals(code) && !sameTime(body.path("sourceUpdatedAt").get(from.code), from.updatedAt)) {
                throw scheduleChanged();
            }
        }

        NewGradScheduleStore.Kind state = NewGradScheduleStore.Kind.of(data.schedule(), recruitmentId, kind);
        state.touched.add(code);

        // 면접위원: 이 조의 줄을 새로 쓴다(남는 사람의 녹스아이디는 그대로)
        Map<String, String> knoxOf = new HashMap<String, String>();
        for (Iterator<NewGradScheduleStore.Member> it = state.members.iterator(); it.hasNext();) {
            NewGradScheduleStore.Member m = it.next();
            if (m.groupCode.equals(code)) {
                knoxOf.put(m.employeeNo, m.knoxId);
                it.remove();
            }
        }
        for (Member p : members) {
            state.members.add(new NewGradScheduleStore.Member(code, p.employeeNo, knoxOf.containsKey(p.employeeNo) ? knoxOf.get(p.employeeNo) : p.knoxId));
        }

        // 지원자: 이 조의 줄을 새로 쓰고, 다른 조에서 데려온 지원자는 그 조에서 뺀 뒤 그 조의 순번을 다시 매긴다
        Set<String> moved = new HashSet<String>(applicantNos);
        Map<String, NewGradScheduleStore.Seat> oldSeats = new HashMap<String, NewGradScheduleStore.Seat>();
        Set<String> sources = new HashSet<String>();
        for (Iterator<NewGradScheduleStore.Seat> it = state.seats.iterator(); it.hasNext();) {
            NewGradScheduleStore.Seat seat = it.next();
            oldSeats.put(seat.applicantNo, seat);
            if (seat.groupCode.equals(code)) {
                it.remove();
            } else if (moved.contains(seat.applicantNo)) {
                sources.add(seat.groupCode);
                it.remove();
            }
        }
        for (final String source : sources) {
            List<NewGradScheduleStore.Seat> rest = new ArrayList<NewGradScheduleStore.Seat>();
            for (NewGradScheduleStore.Seat seat : state.seats) {
                if (seat.groupCode.equals(source)) {
                    rest.add(seat);
                }
            }
            Collections.sort(rest, new Comparator<NewGradScheduleStore.Seat>() {
                @Override
                public int compare(NewGradScheduleStore.Seat x, NewGradScheduleStore.Seat y) {
                    return Integer.compare(x.order, y.order);
                }
            });
            for (int i = 0; i < rest.size(); i++) {
                rest.get(i).order = i + 1;
            }
            state.touched.add(source);
        }
        for (int i = 0; i < applicantNos.size(); i++) {
            String no = applicantNos.get(i);
            NewGradScheduleStore.Seat old = oldSeats.get(no);
            state.seats.add(new NewGradScheduleStore.Seat(no, code, i + 1, old == null ? null : old.timeSlot, old == null ? null : old.fileName));
        }
        store.schedule().save(recruitmentId, kind, state, NewGradNames.who(user), Times.now());
        for (Member p : members) {
            userService.ensureInterviewer(p.employeeNo, p.name, p.department, ROLE_BY);
        }

        // 고친 조를 새로 읽어 돌려준다
        NewGradStore.Snapshot after = store.snapshot(seasons.require(recruitmentId));
        Set<String> known = NewGradGroups.knownApplicants(after);
        for (NewGradGroups.Group x : NewGradGroups.of(after, kind)) {
            if (x.code.equals(code)) {
                return x.view(known, names.lookup());
            }
        }
        throw ApiException.notFound("GROUP_NOT_FOUND", "조를 찾을 수 없습니다.");
    }

    /** 화면이 보낸 수정일(조 응답의 updatedAt 그대로)이 지금의 수정일과 같은가. 보내지 않았거나 null 이면 지금도 없어야 같다. */
    private static boolean sameTime(JsonNode sent, LocalDateTime now) {
        String text = sent == null || sent.isNull() ? null : sent.asText("");
        String current = NewGradViews.isoExact(now);
        return text == null || text.isEmpty() ? current == null : text.equals(current);
    }

    private static ApiException scheduleChanged() {
        return ApiException.conflict("SCHEDULE_CHANGED", "다른 사람이 먼저 고쳤습니다. 다시 읽어 주세요.");
    }

    /** YYYY-MM-DD 가 아니면 null. */
    private static LocalDate parseDate(String date) {
        try {
            return date == null || date.isEmpty() ? null : LocalDate.parse(date);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 엑셀 내려받기에 쓸 줄: 올리는 양식과 같은 열로 준다. date 를 주면 그 면접일의 조만.
     * interviewType: 받을 면접 종류(없으면 인성). 그 면접 종류의 두 파일을 준다. ALL 이면 두 면접 종류의 네 파일.
     * 화면이 이 줄로 엑셀 파일을 만든다. 번호는 받는 파일 안에서 1부터 다시 매긴다. 저장하지 않는 열(면접위원 파일의 평가위원아이디 · 구분 등)은 빈칸이다.
     */
    @Transactional(readOnly = true)
    public ObjectNode export(String seasonId, String dateParam, String interviewType) {
        String only = kindOrAll(interviewType);
        NewGradStore.Snapshot data = store.snapshot(seasons.resolve(seasonId));
        String date = dateParam == null ? "" : dateParam.trim();
        Set<String> codes = new HashSet<String>();
        for (NewGradGroups.Group g : NewGradGroups.of(data, only)) {
            if (date.isEmpty() || date.equals(g.date)) {
                codes.add(g.kind + ":" + g.code);
            }
        }
        if (!date.isEmpty() && codes.isEmpty()) {
            throw ApiException.notFound("SCHEDULE_DAY_NOT_FOUND", "그 날의 면접 일정이 없습니다.");
        }
        String tag = date.isEmpty() ? "전체" : date.replace("-", "");
        ObjectNode out = Json.object();
        if (date.isEmpty()) {
            out.putNull("date");
        } else {
            out.put("date", date);
        }
        ArrayNode files = out.putArray("files");
        for (String[] k : NewGradKinds.INTERVIEW_KINDS) {
            if (only != null && !only.equals(k[0])) {
                continue;
            }
            for (String[] t : NewGradKinds.SCHEDULE_FILES) {
                boolean applicant = "APPLICANT".equals(t[0]);
                String[][] cols = applicant ? NewGradKinds.SCHEDULE_APPLICANT_COLUMNS : NewGradKinds.SCHEDULE_INTERVIEWER_COLUMNS;
                List<ObjectNode> rows = new ArrayList<ObjectNode>();
                for (ObjectNode r : data.rows(t[2])) {
                    if (k[0].equals(s(r, "interview_kind")) && codes.contains(k[0] + ":" + s(r, "group_code"))) {
                        rows.add(r);
                    }
                }
                ObjectNode f = files.addObject();
                f.put("interviewType", k[0]);
                f.put("kind", t[0]);
                f.put("name", t[1]);
                f.put("fileName", "면접일정_" + k[1].replace(" 면접", "") + "_" + (applicant ? "지원자" : "면접위원") + "_" + tag + ".xlsx");
                ArrayNode columns = f.putArray("columns");
                for (String[] c : cols) {
                    columns.add(c[0]);
                }
                ArrayNode outRows = f.putArray("rows");
                for (int i = 0; i < rows.size(); i++) {
                    ArrayNode line = outRows.addArray();
                    for (String[] c : cols) {
                        if ("no".equals(c[1])) {
                            line.add(i + 1);
                        } else if (c[1].isEmpty()) {
                            line.add("");
                        } else {
                            JsonNode v = rows.get(i).get(c[1]);
                            if (v == null || v.isNull()) {
                                line.add("");
                            } else {
                                line.add(v);
                            }
                        }
                    }
                }
            }
        }
        return out;
    }
}
