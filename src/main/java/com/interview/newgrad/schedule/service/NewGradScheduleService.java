package com.interview.newgrad.schedule.service;

import static com.interview.newgrad.common.service.NewGradStore.n;
import static com.interview.newgrad.common.service.NewGradStore.s;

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
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.service.NewGradFileReader;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradProperties;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.common.service.NewGradTypes;
import com.interview.newgrad.common.service.NewGradViews;
import com.interview.newgrad.schedule.entity.NewGradApplicantSchedule;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.user.entity.Permission;
import com.interview.user.service.PermissionService;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 면접 일정: 채용 시즌 · 면접 종류(인성 · 직무)마다 일정 파일 두 개(지원자 일정, 면접위원)를 올리고,
 * 평가위원조마다 지원자와 면접위원을 보고 고친다. 줄은 새 DB 구상의 표 셋에 둔다({@link NewGradScheduleStore}).
 * - 면접 종류는 파일 안의 열이 아니라 파일을 넣은 칸(요청의 interviewType)이 정한다. 주지 않으면 임원면접이다(앞 판의 화면).
 * - 일정이 바뀌면 시즌의 마감일(마지막 면접일. 2026-12-15)을 다시 넣는다.
 */
@Service
@RequiredArgsConstructor
public class NewGradScheduleService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(NewGradScheduleService.class);

    /** 조회에서 두 면접 종류를 함께 볼 때의 interviewType. */
    static final String ALL = "ALL";

    private final NewGradStore store;
    private final NewGradFileReader reader;
    private final NewGradProperties props;
    private final PermissionService permissions;
    private final PersonDirectory people;
    private final NewGradSeasons seasons;
    private final NewGradNames names;

    /** 요청의 면접 종류. 비어 있으면 임원면접, 모르는 값이면 400 INTERVIEW_TYPE_INVALID. */
    static String kindOf(String interviewType) {
        String type = interviewType == null ? "" : interviewType.trim();
        if (type.isEmpty()) {
            return NewGradKinds.DEFAULT_INTERVIEW_KIND;
        }
        if (NewGradKinds.kindName(type) == null) {
            throw ApiException.badRequest("INTERVIEW_TYPE_INVALID", "면접 종류(임원면접 · 기술면접)를 골라 주세요.");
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
        List<? extends com.interview.agentconfig.entity.AuditedRow> list = applicantFile ? data.applicants : data.members;
        for (com.interview.agentconfig.entity.AuditedRow row : list) {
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
     * 일정 파일을 올린다(그 시즌 · 그 면접 종류의 지원자 일정이나 면접위원 일정). 파일은 여러 개를 한 번에 받는다(2026-12-21 사용자 결정).
     * - 글린포에서 일정 파일이 면접 차수마다 따로 온다(65 인성 · 65 직무 · 66 인성 ...). 같은 면접 종류로 고른 파일들의 줄을 모두 합쳐 넣는다.
     * - 새 파일들에 든 조만 새 내용으로 바꾸고, 파일에 없는 조는 그대로 둔다(2026-12-21 사용자 결정 "나눠 올려도 다 남는다").
     *   그 전(2026-12-14 ~ 12-21)에는 그 면접 종류 · 그 파일의 줄 전체를 바꿨다. 다른 차수에 같은 조 이름이 있으면 같은 조로 합친다(같은 날 사용자 결정).
     * - 면접일이 지난 조의 줄은 그대로 둔다(파일에 그 조가 있어도 바꾸지 않는다).
     * - 일정 파일은 유형을 가리지 않는다. 지원자의 유형은 채용차수로 정한다(2026-12-21).
     */
    @Transactional
    public ObjectNode upload(String seasonId, String fileKind, String interviewType, List<MultipartFile> files, CurrentUser user) {
        List<MultipartFile> list = new ArrayList<MultipartFile>();
        if (files != null) {
            for (MultipartFile f : files) {
                if (f != null) {
                    list.add(f);
                }
            }
        }
        if (list.isEmpty()) {
            NewGradViews.excelName(null); // 파일이 없으면 하나일 때와 같은 오류(NOT_EXCEL)
        }
        List<String> fileNames = new ArrayList<String>();
        for (MultipartFile f : list) {
            fileNames.add(NewGradViews.excelName(f));
        }
        String[] meta = NewGradKinds.scheduleFile(fileKind == null ? "" : fileKind.trim());
        if (meta == null) {
            throw NewGradViews.invalid("지원자 일정 파일인지 면접위원 파일인지 골라 주세요.");
        }
        String kind = kindOf(interviewType);
        // 파일마다 읽어 줄을 차례로 합친다. 파일이 둘 이상이면 오류에 "파일 이름 n행"으로 적어 어느 파일인지 알게 한다
        boolean many = list.size() > 1;
        Rows read = new Rows();
        for (int k = 0; k < list.size(); k++) {
            String label = many ? fileNames.get(k) + " " : "";
            NewGradFileReader.Result one;
            try {
                one = reader.read(meta[2], list.get(k).getInputStream());
            } catch (IOException e) {
                throw ApiException.badRequest("FILE_UNREADABLE", (many ? fileNames.get(k) + ": " : "") + "파일을 읽을 수 없습니다.");
            } catch (ApiException e) {
                ApiException wrong = wrongKind(meta, list.get(k), fileNames.get(k), e);
                if (wrong != null) {
                    throw wrong;
                }
                throw many ? new ApiException(e.getStatus(), e.getCode(), fileNames.get(k) + ": " + e.getMessage(), e.getDetails()) : e;
            }
            for (int i = 0; i < one.getRows().size(); i++) {
                read.rows.add(one.getRows().get(i));
                read.places.add(label + lineOf(one.getLines(), i) + "행");
            }
        }
        boolean applicantFile = NewGradKinds.SCHEDULE_APPLICANT.equals(meta[2]);
        String recruitmentId = seasons.writable(seasonId).getId();
        // 조 고치기와 겹치면 한쪽이 사라지므로 시즌을 잠근 뒤에 읽고 쓴다
        store.schedule().lock(recruitmentId);
        NewGradStore.Snapshot data = store.snapshot(seasons.require(recruitmentId));
        NewGradScheduleStore.Kind state = NewGradScheduleStore.Kind.of(data.schedule(), recruitmentId, kind);
        int keptGroups = applicantFile ? applySeats(state, read) : applyMembers(state, read);
        LocalDateTime now = Times.now();
        store.schedule().save(recruitmentId, kind, state, NewGradNames.who(user), now);
        ObjectNode out = Json.object();
        out.put("interviewType", kind);
        out.put("interviewTypeName", NewGradKinds.kindName(kind));
        out.put("kind", meta[0]);
        out.put("name", meta[1]);
        out.put("fileName", String.join(" · ", fileNames));
        ArrayNode names = out.putArray("fileNames");
        for (String name : fileNames) {
            names.add(name);
        }
        out.put("rows", read.rows.size()); // 올린 파일들의 줄 수(2026-12-21 부터. 파일에 없는 조는 그대로 두므로 저장된 줄 전체 수가 아니다)
        out.put("uploadedAt", NewGradViews.iso(now));
        out.put("uploadedBy", user.getName() == null || user.getName().isEmpty() ? NewGradNames.UNKNOWN : user.getName()); // 이름이 없으면 목록(GET)과 같이 "-"
        out.put("kept", 0);
        out.put("keptGroups", keptGroups);
        return out;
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

    /**
     * 꼭 있어야 하는 열이 없을 때(HEADER_MISSING), 그 파일이 다른 쪽(지원자 일정 ↔ 면접위원) 양식이면 알기 쉬운 오류를 만든다(2026-12-21 사용자 결정:
     * 창에서 파일 이름으로 미리 경고하지 않고, 올릴 때 서버가 첫 줄의 열 이름을 보고 알린다). 다른 쪽 양식의 열이 다 있으면(그 뒤 줄 검사에서 걸려도) 다른 쪽 파일로 본다.
     * 아니면 null(본래 오류를 그대로 낸다).
     */
    private ApiException wrongKind(String[] meta, MultipartFile file, String fileName, ApiException original) {
        if (!"HEADER_MISSING".equals(original.getCode())) {
            return null;
        }
        boolean applicantFile = NewGradKinds.SCHEDULE_APPLICANT.equals(meta[2]);
        String other = applicantFile ? NewGradKinds.SCHEDULE_INTERVIEWER : NewGradKinds.SCHEDULE_APPLICANT;
        try {
            reader.read(other, file.getInputStream());
        } catch (IOException e) {
            return null;
        } catch (ApiException e) {
            if ("HEADER_MISSING".equals(e.getCode())) {
                return null;
            }
        }
        String otherName = applicantFile ? "면접위원" : "지원자 일정";
        return ApiException.badRequest("SCHEDULE_FILE_WRONG_KIND", fileName + ": " + meta[1] + " 파일이 아니라 " + otherName + " 파일로 보입니다(열 이름이 "
                + otherName + " 양식입니다). " + otherName + " 부분에 넣어 주세요.");
    }

    private static int lineOf(List<Integer> lines, int i) {
        return lines != null && i < lines.size() ? lines.get(i).intValue() : i + 2;
    }

    /** 한 번에 올린 파일들의 줄을 합친 것. places 는 줄마다 오류에 적을 자리("3행", 파일이 둘 이상이면 "65_인성_면접위원.xlsx 3행"). */
    private static final class Rows {
        final List<ObjectNode> rows = new ArrayList<ObjectNode>();
        final List<String> places = new ArrayList<String>();
    }

    private static ApiException tooLong(String place, String column, int max) {
        return ApiException.badRequest("VALUE_OUT_OF_RANGE", place + "의 " + column + "이(가) 너무 깁니다(" + max + "자까지).");
    }

    /**
     * 지원자 일정 파일(들)에 든 조의 지원자 일정을 새 줄로 바꾼다(2026-12-21: 파일에 없는 조는 그대로. 면접일이 지난 조도 그대로).
     * 파일에 든 지원자가 다른 조에 있었으면 그 줄도 지운다(지원자는 면접 종류마다 한 조). 돌려주는 값은 파일에 들었지만 면접일이 지나 바꾸지 않은 조 수.
     * - 시각이 "오전" · "오후"가 아니면 400 TIME_SLOT_INVALID, 한 조에 다른 면접일이 섞였으면 400 SCHEDULE_GROUP_DATE_MIXED.
     * - 조의 면접일은 파일의 면접일자다. 파일에 든 조에 앞 줄이 남아 순번이 겹치면 그 조의 순번을 1부터 다시 매긴다.
     */
    private int applySeats(NewGradScheduleStore.Kind state, Rows read) {
        List<ObjectNode> fresh = read.rows;
        // 같은 접수번호가 여러 파일에 나오면 받지 않는다(2026-12-22 PR 검토 뒤 사용자 결정). 한 파일 안의 겹침은 파일을 읽을 때 본다(DUPLICATE_IN_FILE).
        // 받으면 뒤 파일의 조로 조용히 들어가고, 앞 파일의 조는 그 지원자가 빠져 비거나 없어질 수 있다
        Map<String, List<String>> placesOfNo = new LinkedHashMap<String, List<String>>();
        for (int i = 0; i < fresh.size(); i++) {
            String no = s(fresh.get(i), "applicant_no");
            if (!placesOfNo.containsKey(no)) {
                placesOfNo.put(no, new ArrayList<String>());
            }
            placesOfNo.get(no).add(read.places.get(i));
        }
        List<String> twice = new ArrayList<String>(); // "SY-1001(65_인성_지원자.xlsx 2행, 66_인성_지원자.xlsx 3행)"
        for (Map.Entry<String, List<String>> e : placesOfNo.entrySet()) {
            if (e.getValue().size() > 1) {
                twice.add(e.getKey() + "(" + String.join(", ", e.getValue()) + ")");
            }
        }
        if (!twice.isEmpty()) {
            throw ApiException.badRequest("DUPLICATE_IN_FILE", "지원자 일정 파일들에 같은 접수번호가 두 번 이상 나옵니다: " + NewGradTypes.listed(twice)
                    + ". 지원자 한 명이 한 줄이 되게 고친 뒤 다시 올려 주세요.");
        }
        List<String> badSlots = new ArrayList<String>();
        Map<String, String> dateOf = new LinkedHashMap<String, String>();
        Map<String, String> firstPlaceOf = new HashMap<String, String>(); // 조마다 처음 면접일을 적은 자리
        Map<String, String> mixed = new LinkedHashMap<String, String>(); // 면접일이 섞인 조 → "A1(3행 2026-12-28, 66_인성_지원자.xlsx 2행 2026-12-29)"
        for (int i = 0; i < fresh.size(); i++) {
            ObjectNode r = fresh.get(i);
            String line = read.places.get(i);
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
                badSlots.add(line + " \"" + slot + "\"");
            }
            String date = s(r, "interview_date");
            if (!date.isEmpty()) {
                String before = dateOf.get(code);
                if (before == null) {
                    firstPlaceOf.put(code, line);
                } else if (!before.equals(date) && !mixed.containsKey(code)) {
                    // 어느 파일 · 어느 줄끼리 다른지 적는다(파일이 여럿이면 자리에 파일 이름이 붙는다. 2026-12-21)
                    mixed.put(code, code + "(" + firstPlaceOf.get(code) + " " + before + ", " + line + " " + date + ")");
                }
                dateOf.put(code, before == null ? date : before);
            }
        }
        if (!badSlots.isEmpty()) {
            throw ApiException.badRequest("TIME_SLOT_INVALID",
                    "시간 칸에는 오전 · 오후만 적을 수 있습니다: " + NewGradTypes.listed(badSlots) + ". 파일을 확인해 주세요.");
        }
        if (!mixed.isEmpty()) {
            throw ApiException.badRequest("SCHEDULE_GROUP_DATE_MIXED", "한 조의 지원자는 면접일이 같아야 합니다. 면접일이 섞인 조: "
                    + NewGradTypes.listed(new ArrayList<String>(mixed.values())) + ". 파일을 확인해 주세요.");
        }
        // 면접일이 지난 조: 앞 줄을 그대로 두고, 새 파일의 그 조 줄과 그 조에 든 지원자의 줄은 버린다
        // 면접일이 지난 조는 늘 그대로 둔다(그 조에 앞 줄이 있든 없든. 2026-12-22 PR 검토 뒤 사용자 결정)
        Set<String> keep = lockedCodes(state);
        Map<String, String> pastGroupOf = new HashMap<String, String>();
        for (NewGradScheduleStore.Seat seat : state.seats) {
            if (keep.contains(seat.groupCode)) {
                pastGroupOf.put(seat.applicantNo, seat.groupCode);
            }
        }
        Map<String, NewGradScheduleStore.Seat> coming = new LinkedHashMap<String, NewGradScheduleStore.Seat>();
        Set<String> fileCodes = new LinkedHashSet<String>(); // 파일에 든 조(면접일이 지나 그대로 두는 조는 빼고): 이 조의 앞 줄을 지운다
        Set<String> untouched = new HashSet<String>(); // 파일에 들었지만 면접일이 지나 바꾸지 않은 조
        for (ObjectNode r : fresh) {
            String no = s(r, "applicant_no");
            String code = s(r, "group_code");
            if (keep.contains(code)) {
                untouched.add(code);
                continue;
            }
            fileCodes.add(code);
            if (pastGroupOf.containsKey(no)) {
                untouched.add(pastGroupOf.get(no));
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
            if (keep.contains(seat.groupCode) || !(fileCodes.contains(seat.groupCode) || coming.containsKey(seat.applicantNo))) {
                continue;
            }
            lost.add(seat.groupCode);
            it.remove();
        }
        List<NewGradScheduleStore.Seat> added = new ArrayList<NewGradScheduleStore.Seat>(coming.values());
        state.seats.addAll(added);
        for (String code : freshCodes) {
            String date = dateOf.get(code);
            state.groups.put(code, date == null ? null : LocalDate.parse(date));
            renumberIfNeeded(state, code, new HashSet<NewGradScheduleStore.Seat>(added));
        }
        // 지원자가 없어진 조: 면접위원도 없으면 조를 없애고, 면접위원만 남았으면 면접일을 비운다(면접일은 지원자 일정 파일에서 온다).
        // 이번 파일이 건드린 조만 본다(2026-12-21: 파일에 없는 조는 그대로 둔다)
        Set<String> candidates = new HashSet<String>(lost);
        candidates.addAll(freshCodes);
        candidates.addAll(fileCodes);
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
        return untouched.size();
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
     * 면접위원 파일(들)에 든 조의 면접위원을 새 줄로 바꾼다(2026-12-21: 파일에 없는 조는 그대로. 면접일이 지난 조도 그대로).
     * 돌려주는 값은 파일에 들었지만 면접일이 지나 바꾸지 않은 조 수.
     * 파일에만 있는 조는 면접일 없이 받는다(지원자 일정이 들어오면 채운다).
     */
    private int applyMembers(NewGradScheduleStore.Kind state, Rows read) {
        List<ObjectNode> fresh = read.rows;
        for (int i = 0; i < fresh.size(); i++) {
            ObjectNode r = fresh.get(i);
            if (s(r, "group_code").length() > 30) {
                throw tooLong(read.places.get(i), "평가위원조", 30);
            }
            // 면접위원은 녹스아이디로 가리킨다(2026-12-18 사용자). "녹스아이디" 열은 필수이고(newgrad-columns.yml) 자르지 않는다. "사번" 열은 읽지 않는다
            if (s(r, "knox_id").length() > 75) {
                throw tooLong(read.places.get(i), "녹스아이디", 75);
            }
        }
        // 면접일이 지난 조는 늘 그대로 둔다(2026-12-22 PR 검토 뒤 사용자 결정). 앞에는 면접위원이 이미 있는 지난 조만 그대로 둬서,
        // 지원자 일정만 올린 채 면접일이 지난 조에 나중에 올린 면접위원 파일의 사람이 더해졌다
        Set<String> keep = lockedCodes(state);
        // 계정은 사내 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19 사용자 규칙). 저장할 줄(면접일이 지나 그대로 두는 조 제외)의 녹스아이디를
        // 한 번에 찾고, 재직 · 휴직자 가운데 없는 것이 있으면 파일을 받지 않는다. 저장하는 값은 파일의 글자가 아니라 USERS 의 값이다
        Set<String> asked = new LinkedHashSet<String>();
        for (ObjectNode r : fresh) {
            if (!keep.contains(s(r, "group_code"))) {
                asked.add(s(r, "knox_id"));
            }
        }
        Map<String, PersonDirectory.Person> known = people.resolveAll(asked);
        List<String> missing = new ArrayList<String>();
        for (int i = 0; i < fresh.size(); i++) {
            ObjectNode r = fresh.get(i);
            if (!keep.contains(s(r, "group_code")) && !known.containsKey(s(r, "knox_id"))) {
                missing.add(read.places.get(i) + " " + s(r, "knox_id"));
            }
        }
        if (!missing.isEmpty()) {
            int shown = Math.min(10, missing.size());
            throw ApiException.badRequest("KNOX_ID_NOT_FOUND", "면접위원 파일에 사내 인사 정보(재직 · 휴직)에서 찾을 수 없는 녹스아이디가 " + missing.size() + "건 있습니다: "
                    + String.join(", ", missing.subList(0, shown)) + (missing.size() > shown ? " 외 " + (missing.size() - shown) + "건" : "")
                    + ". 녹스아이디를 고친 뒤 다시 올려 주세요.");
        }
        Map<String, NewGradScheduleStore.Member> coming = new LinkedHashMap<String, NewGradScheduleStore.Member>();
        Set<String> freshCodes = new LinkedHashSet<String>(); // 파일에 든 조(면접일이 지나 그대로 두는 조는 빼고): 이 조의 앞 면접위원을 지운다
        Set<String> untouched = new HashSet<String>(); // 파일에 들었지만 면접일이 지나 바꾸지 않은 조
        for (ObjectNode r : fresh) {
            String code = s(r, "group_code");
            if (keep.contains(code)) {
                untouched.add(code);
                continue;
            }
            String knox = known.get(s(r, "knox_id")).getEmployeeNo();
            freshCodes.add(code);
            // 같은 조에 같은 녹스아이디가 두 번이면 첫 줄만. 사용자 ID(USR_ID)에 녹스아이디를 넣는다
            if (!coming.containsKey(code + "\n" + knox)) {
                coming.put(code + "\n" + knox, new NewGradScheduleStore.Member(code, knox));
            }
        }
        Set<String> lost = new HashSet<String>();
        for (Iterator<NewGradScheduleStore.Member> it = state.members.iterator(); it.hasNext();) {
            NewGradScheduleStore.Member m = it.next();
            if (keep.contains(m.groupCode) || !freshCodes.contains(m.groupCode)) {
                continue;
            }
            lost.add(m.groupCode);
            it.remove();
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
        return untouched.size();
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
        // 사람 ID 는 녹스아이디이고(2026-12-18. 올리는 파일과 같다), 사내 USERS 에서 찾은 값만 넣는다(2026-12-19). 못 찾은 줄은 받지 않고 로그에 남긴다
        Set<String> asked = new LinkedHashSet<String>();
        for (ObjectNode r : memberRows) {
            asked.add(s(r, "knox_id"));
        }
        Map<String, PersonDirectory.Person> known = people.resolveAll(asked);
        for (ObjectNode r : memberRows) {
            String code = s(r, "group_code");
            String raw = s(r, "knox_id");
            if (code.isEmpty() || raw.isEmpty() || code.length() > 30 || raw.length() > 75) {
                continue;
            }
            PersonDirectory.Person person = known.get(raw);
            if (person == null) {
                log.warn("사내 인사 정보에 없는 녹스아이디라 면접위원 일정에 넣지 않았습니다: 조 {} {}", code, raw);
                continue;
            }
            String no = person.getEmployeeNo();
            if (!seen.add(code + "\n" + no)) {
                continue;
            }
            state.members.add(new NewGradScheduleStore.Member(code, no));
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
        // 지원자는 일정 화면이 쓰는 칸만 조회 매퍼로 읽는다(2026-12-06)
        return schedule(interviewType, store.scheduleSnapshot(seasons.resolve(seasonId)));
    }

    private ObjectNode schedule(String interviewType, NewGradStore.Snapshot data) {
        String kind = kindOrAll(interviewType);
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
     * 면접위원으로 넣을 수 있는 사람: 그 시즌 일정의 면접위원(사번마다 한 번) + 지금 면접위원 권한 줄이 있는 사람(이름 · 부서는 사내 사람 정보).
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
        for (String no : new java.util.TreeSet<String>(permissions.holdersOf(Permission.INTERVIEWER))) {
            PersonDirectory.Person p = pool.containsKey(no) ? null : people.find(no).orElse(null);
            if (p != null) {
                pool.put(no, new Member(no, p.getName(), p.getDepartmentName(), props.getDefaultCompany(), p.getKnoxId()));
            }
        }
        return pool;
    }

    /** 사번이 정확히 맞는 사람을 인사 정보에서 찾아 풀에 더한다. 찾았으면 그 사람. */
    private Member fromHr(Map<String, Member> pool, String employeeNo) {
        // 대문자로 바꾸지 않는다(2026-12-19). 사람 정보가 대소문자를 가리지 않고 찾고, 풀에는 USERS 의 값으로 넣는다
        String key = employeeNo == null ? "" : employeeNo.trim();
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
        // 지원자는 좁은 칸만 읽는다(2026-12-07)
        NewGradStore.Snapshot data = store.scheduleSnapshot(seasons.resolve(seasonId));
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
        // 지원자는 좁은 칸만 읽는다(2026-12-07)
        NewGradStore.Snapshot data = store.scheduleSnapshot(seasons.resolve(seasonId));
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
        for (Iterator<NewGradScheduleStore.Member> it = state.members.iterator(); it.hasNext();) {
            NewGradScheduleStore.Member m = it.next();
            if (m.groupCode.equals(code)) {
                it.remove();
            }
        }
        for (Member p : members) {
            state.members.add(new NewGradScheduleStore.Member(code, p.employeeNo));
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
        // 지원자는 좁은 칸만 읽는다(2026-12-07. 내려받는 칸은 이름 · 지원부문 · 직무 · 전공뿐이다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(seasons.resolve(seasonId));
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
                f.put("fileName", "면접일정_" + k[1].replaceAll("\\s*면접$", "") + "_" + (applicant ? "지원자" : "면접위원") + "_" + tag + ".xlsx");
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
