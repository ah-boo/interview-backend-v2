package com.interview.code;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 코드 관리(API 명세 16장. 새 DB 구상 `docs/db-v2/20261204/system-db.md` 3.4 · 3.5).
 *
 * 규칙:
 * - 그룹은 더하기만 한다(고치거나 지우지 않는다). 그룹 코드와 코드 값은 관리자가 적고, 정한 뒤에는 바꾸지 못한다.
 * - 코드는 어느 그룹에나 더한다. 지우지 않고 사용을 끈다.
 * - 그룹 이름 · 그룹 안의 코드 이름은 지우지 않은 줄끼리만 겹치지 않으면 된다(설계의 함수 유니크 인덱스와 같다). 지운 줄의 이름은 다시 쓸 수 있다.
 * - 지움 표시가 된 그룹 · 코드(DB 에서만 표시한다)는 모든 응답 · 읽기 · 고치기에서 없는 것으로 본다. 그룹 코드 · 코드 값은 기본 키라 지운 뒤에도 다시 쓰지 못한다.
 * - 배지의 점 색(tone)은 상태 배지 색(STATUS_COLOR) 그룹의 사용 중인 코드나 없음이다(2026-12-06). 상태 배지 색 · 배지 색 그룹의 코드에는 두지 않는다.
 * - 화면은 {@link #screenCodes()}(GET /codes)로 코드 전체를 한 번에 읽어 이름 · 순서 · 배지 색을 쓴다.
 * - 다른 기능은 {@link #enabledCodes(String)} · {@link #codes(String)} 로 읽는다(예: 페르소나의 배지 색).
 */
@Service
@RequiredArgsConstructor
public class CodeService {

    /** 페르소나 이름 배지의 색. 추가 내용 1 = 밝은 화면의 RGB, 2 = 어두운 화면의 RGB. */
    public static final String BADGE_COLOR = "BADGE_COLOR";
    /** 지원자 유형. 추가 내용 1 = 구분(NEW_GRAD · EXPERIENCED). 에이전트 관리가 읽는다. */
    public static final String APPLICANT_TYPE = "APPLICANT_TYPE";
    /** 상태 배지의 점 색. 추가 내용 1 · 2 = 밝은 · 어두운 화면의 RGB, 3 = 화면 클래스. 다른 코드의 tone 이 이 그룹의 코드를 가리킨다. */
    public static final String STATUS_COLOR = "STATUS_COLOR";
    /** 프로그램이 값을 보지 않는 처음 그룹(새 DB 구상 codes.md 1절의 "프로그램이 봄" N). 관리자가 더한 그룹도 보지 않는다. */
    private static final java.util.Set<String> NOT_PROGRAM_USED = new HashSet<String>(
            java.util.Arrays.asList("RECRUITMENT_HALF", BADGE_COLOR, "QUESTION_BANK_FIELD", STATUS_COLOR));
    private static volatile java.util.Set<String> seedGroups;

    /** 프로그램이 값을 보고 동작하는 그룹인가: 처음 값(시드)의 그룹 가운데 네 그룹을 뺀 것. */
    static boolean programUsed(String groupCode) {
        java.util.Set<String> seeds = seedGroups;
        if (seeds == null) {
            seeds = new HashSet<String>();
            for (CodeDefaults.Seed seed : CodeDefaults.load()) {
                seeds.add(seed.group.getGroupCode());
            }
            seedGroups = seeds;
        }
        return seeds.contains(groupCode) && !NOT_PROGRAM_USED.contains(groupCode);
    }

    private static final Pattern GROUP_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,29}");
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_]{0,29}");
    private static final Pattern RGB_PART = Pattern.compile("\\d{1,3}");
    private static final int NAME_MAX = 100;
    private static final int TEXT_MAX = 1000;

    private final CodeGroupRepository groupRepository;
    private final CommonCodeRepository codeRepository;

    @Transactional(readOnly = true)
    public List<CodeDtos.CodeGroupDto> groups() {
        Map<String, List<CommonCode>> byGroup = new HashMap<String, List<CommonCode>>();
        for (CommonCode c : codeRepository.findAllByOrderByGroupCodeAscSortOrderAscCodeAsc()) {
            if (c.isDeleted()) {
                continue;
            }
            List<CommonCode> list = byGroup.get(c.getGroupCode());
            if (list == null) {
                list = new ArrayList<CommonCode>();
                byGroup.put(c.getGroupCode(), list);
            }
            list.add(c);
        }
        List<CodeDtos.CodeGroupDto> result = new ArrayList<CodeDtos.CodeGroupDto>();
        for (CodeGroup g : groupRepository.findAllByOrderBySortOrderAscGroupCodeAsc()) {
            if (g.isDeleted()) {
                continue;
            }
            List<CommonCode> codes = byGroup.get(g.getGroupCode());
            result.add(new CodeDtos.CodeGroupDto(g, codes == null ? new ArrayList<CommonCode>() : codes));
        }
        return result;
    }

    /** 화면이 읽는 코드 전체(GET /codes): 모든 그룹, 쓰지 않는 코드 포함, 순서대로. 추가 내용은 상태 배지 색 그룹만 준다. 지움 표시가 된 것은 뺀다. */
    @Transactional(readOnly = true)
    public List<CodeDtos.ScreenGroupDto> screenCodes() {
        Map<String, CodeDtos.ScreenGroupDto> byGroup = new java.util.LinkedHashMap<String, CodeDtos.ScreenGroupDto>();
        for (CodeGroup g : groupRepository.findAllByOrderBySortOrderAscGroupCodeAsc()) {
            if (!g.isDeleted()) { // 지움 표시가 된 그룹 · 코드는 주지 않는다(화면에는 지우기가 없고 DB 에서만 표시할 수 있다)
                byGroup.put(g.getGroupCode(), new CodeDtos.ScreenGroupDto(g.getGroupCode()));
            }
        }
        for (CommonCode c : codeRepository.findAllByOrderByGroupCodeAscSortOrderAscCodeAsc()) {
            CodeDtos.ScreenGroupDto g = byGroup.get(c.getGroupCode());
            if (g != null && !c.isDeleted()) {
                g.getCodes().add(new CodeDtos.ScreenCodeDto(c, STATUS_COLOR.equals(c.getGroupCode())));
            }
        }
        return new ArrayList<CodeDtos.ScreenGroupDto>(byGroup.values());
    }

    /** 그 그룹의 코드(쓰지 않는 것 포함, 지운 것은 뺀다), 순서대로. 없는(지운) 그룹이면 404. */
    @Transactional(readOnly = true)
    public List<CommonCode> codes(String groupCode) {
        requireGroup(groupCode);
        return liveCodes(groupCode);
    }

    /** 그 그룹의 코드(쓰지 않는 것 포함, 지운 것은 뺀다), 순서대로. 그룹이 없거나 지웠으면 빈 목록. */
    @Transactional(readOnly = true)
    public List<CommonCode> codesOrEmpty(String groupCode) {
        return liveGroup(groupCode) ? liveCodes(groupCode) : new ArrayList<CommonCode>();
    }

    /** 그 그룹에서 새로 고를 수 있는(사용 중인) 코드, 순서대로. 그룹이 없거나 지웠으면 빈 목록. */
    @Transactional(readOnly = true)
    public List<CommonCode> enabledCodes(String groupCode) {
        List<CommonCode> result = new ArrayList<CommonCode>();
        for (CommonCode c : codesOrEmpty(groupCode)) {
            if (c.isEnabled()) {
                result.add(c);
            }
        }
        return result;
    }

    @Transactional
    public CodeDtos.CodeGroupDto addGroup(CodeDtos.GroupRequest request, CurrentUser user) {
        String groupCode = trim(request.getGroupCode());
        if (groupCode == null) {
            throw ApiException.badRequest("CODE_GROUP_CODE_REQUIRED", "그룹 코드를 적어 주세요.");
        }
        if (!GROUP_CODE.matcher(groupCode).matches()) {
            throw ApiException.badRequest("CODE_GROUP_CODE_INVALID", "그룹 코드는 영문 대문자로 시작하고 영문 대문자 · 숫자 · 밑줄(_)만 쓸 수 있습니다.");
        }
        String name = trim(request.getName());
        if (name == null) {
            throw ApiException.badRequest("CODE_GROUP_NAME_REQUIRED", "그룹 이름을 적어 주세요.");
        }
        maxLength(name, NAME_MAX, "그룹 이름은");
        String description = trim(request.getDescription());
        maxLength(description, TEXT_MAX, "설명은");
        if (groupRepository.existsById(groupCode)) {
            throw ApiException.conflict("CODE_GROUP_CODE_TAKEN", "이미 있는 그룹 코드입니다.");
        }
        if (groupRepository.existsByNameAndDeletedFalse(name)) {
            throw ApiException.conflict("CODE_GROUP_NAME_TAKEN", "같은 이름의 코드 그룹이 이미 있습니다.");
        }
        CodeGroup g = new CodeGroup();
        g.setGroupCode(groupCode);
        g.setName(name);
        g.setDescription(description);
        g.setSortOrder((int) groupRepository.count() + 1);
        g.stamp(employeeNo(user), Times.now());
        try {
            groupRepository.saveAndFlush(g);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("CODE_GROUP_NAME_TAKEN", "같은 이름의 코드 그룹이 이미 있습니다.");
        }
        return new CodeDtos.CodeGroupDto(g, new ArrayList<CommonCode>());
    }

    @Transactional
    public CodeDtos.CodeGroupDto addCode(String groupCode, CodeDtos.CodeRequest request, CurrentUser user) {
        CodeGroup group = requireGroup(groupCode);
        String code = trim(request.getCode());
        if (code == null) {
            throw ApiException.badRequest("CODE_REQUIRED", "코드 값을 적어 주세요.");
        }
        if (!CODE.matcher(code).matches()) {
            throw ApiException.badRequest("CODE_INVALID", "코드 값은 영문 대문자나 숫자로 시작하고 영문 대문자 · 숫자 · 밑줄(_)만 쓸 수 있습니다.");
        }
        for (CommonCode other : codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode)) {
            if (other.getCode().equals(code)) { // 기본 키라 지운 코드의 값도 다시 쓰지 못한다
                throw ApiException.conflict("CODE_TAKEN", "같은 코드 값이 이 그룹에 이미 있습니다.");
            }
        }
        List<CommonCode> codes = liveCodes(groupCode);
        CommonCode c = new CommonCode();
        c.setGroupCode(groupCode);
        c.setCode(code);
        c.setName(codeName(codes, request.getName(), null));
        c.setDescription(description(request.getDescription()));
        applyExtras(c, request.getExtras());
        c.setTone(tone(groupCode, request.getTone()));
        c.setSortOrder(codes.size() + 1);
        c.setEnabled(true);
        c.stamp(employeeNo(user), Times.now());
        save(c);
        codes.add(c);
        return new CodeDtos.CodeGroupDto(group, codes);
    }

    /** 보낸 것만 바꾼다: 이름 · 설명 · 추가 내용 · 사용 여부 · 배지 색. 코드 값과 그룹은 바꾸지 못한다. 배지 색은 지금 값과 다를 때만 확인한다. */
    @Transactional
    public CodeDtos.CodeGroupDto patchCode(String groupCode, String code, CodeDtos.CodeRequest request, CurrentUser user) {
        CodeGroup group = requireGroup(groupCode);
        List<CommonCode> codes = liveCodes(groupCode);
        CommonCode c = null;
        for (CommonCode each : codes) {
            if (each.getCode().equals(code)) {
                c = each;
            }
        }
        if (c == null) {
            throw ApiException.notFound("CODE_NOT_FOUND", "코드를 찾을 수 없습니다.");
        }
        if (request.getName() != null) {
            c.setName(codeName(codes, request.getName(), code));
        }
        if (request.getDescription() != null) {
            c.setDescription(description(request.getDescription()));
        }
        if (request.getExtras() != null) {
            applyExtras(c, request.getExtras());
        }
        if (request.getEnabled() != null) {
            c.setEnabled(request.getEnabled());
        }
        if (request.isToneSent() && !java.util.Objects.equals(trim(request.getTone()), c.getTone())) {
            c.setTone(tone(groupCode, request.getTone())); // 이미 꺼진 색인 코드의 다른 칸은 그대로 고칠 수 있다
        }
        c.touch(employeeNo(user), Times.now());
        save(c);
        return new CodeDtos.CodeGroupDto(group, codes);
    }

    /** 그 그룹의 코드 값을 새 순서대로 모두 받아 1부터 다시 매긴다. 순서가 바뀐 코드만 수정아이디 · 수정일을 남긴다. */
    @Transactional
    public CodeDtos.CodeGroupDto orderCodes(String groupCode, CodeDtos.OrderRequest request, CurrentUser user) {
        CodeGroup group = requireGroup(groupCode);
        List<CommonCode> codes = liveCodes(groupCode);
        List<String> order = request.getCodes() == null ? new ArrayList<String>() : request.getCodes();
        Map<String, CommonCode> byCode = new HashMap<String, CommonCode>();
        for (CommonCode c : codes) {
            byCode.put(c.getCode(), c);
        }
        if (order.size() != codes.size() || new HashSet<String>(order).size() != order.size() || !byCode.keySet().containsAll(order)) {
            throw ApiException.badRequest("CODE_ORDER_INVALID", "코드 순서가 맞지 않습니다. 다시 읽어 주세요.");
        }
        List<CommonCode> sorted = new ArrayList<CommonCode>();
        String who = employeeNo(user);
        java.time.LocalDateTime now = Times.now();
        for (String code : order) {
            CommonCode c = byCode.get(code);
            int next = sorted.size() + 1;
            if (c.getSortOrder() != next) {
                c.setSortOrder(next);
                c.touch(who, now);
            }
            sorted.add(c);
        }
        codeRepository.saveAll(sorted);
        return new CodeDtos.CodeGroupDto(group, sorted);
    }

    /**
     * 기본 코드 그룹(새 DB 구상의 시드. {@link CodeDefaults}) 가운데 없는 것을 그 코드와 함께 넣는다. 하나라도 넣었거나 채웠으면 true.
     * 이미 있는 그룹에는 시드에 새로 생긴 코드(그 그룹에 줄이 없는 코드)만 끝에 더한다(2026-12-07). 있는 코드는 건드리지 않고,
     * 지움 표시한 그룹 · 지움 표시한 코드(줄이 남아 있다)는 되살리지 않는다. 이름이 같은 코드가 이미 있으면 더하지 않는다. 배지 색은 2026-12-06 에 시드에 생겼으므로, 앞 판의 시드로 들어가 아무도 고치지 않은 코드
     * (수정아이디 SYSTEM)의 빈 배지 색은 시드의 값으로 채운다. 사람이 고친 코드는 그대로 둔다(일부러 점을 없앤 것일 수 있다).
     */
    @Transactional
    public boolean insertDefaultsIfMissing() {
        boolean changed = false;
        for (CodeDefaults.Seed seed : CodeDefaults.load()) {
            if (!groupRepository.existsById(seed.group.getGroupCode())) {
                insert(seed.group, seed.codes);
                changed = true;
                continue;
            }
            if (liveGroup(seed.group.getGroupCode()) && addMissingCodes(seed)) {
                changed = true;
            }
            Map<String, String> tones = new HashMap<String, String>();
            for (CommonCode c : seed.codes) {
                if (c.getTone() != null) {
                    tones.put(c.getCode(), c.getTone());
                }
            }
            if (tones.isEmpty()) {
                continue;
            }
            for (CommonCode c : codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(seed.group.getGroupCode())) {
                if (c.getTone() == null && c.isUntouched() && tones.containsKey(c.getCode())) {
                    c.setTone(tones.get(c.getCode())); // 수정아이디 · 수정일은 그대로 둔다(아직 사람이 고치지 않은 줄)
                    codeRepository.save(c);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** 시드의 코드 가운데 그 그룹에 줄이 없는 것을 끝 순서로 넣는다. 하나라도 넣었으면 true. */
    private boolean addMissingCodes(CodeDefaults.Seed seed) {
        java.util.Set<String> codes = new java.util.HashSet<String>();
        java.util.Set<String> names = new java.util.HashSet<String>();
        int last = 0;
        for (CommonCode c : codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(seed.group.getGroupCode())) {
            codes.add(c.getCode());
            if (!c.isDeleted()) {
                names.add(c.getName());
            }
            last = Math.max(last, c.getSortOrder());
        }
        boolean added = false;
        for (CommonCode c : seed.codes) {
            if (codes.contains(c.getCode()) || names.contains(c.getName())) {
                continue;
            }
            c.setSortOrder(++last);
            codeRepository.save(c);
            names.add(c.getName());
            added = true;
        }
        return added;
    }

    /**
     * 배지 색: 비었으면 null(점 없음), 아니면 상태 배지 색 그룹의 사용 중인 코드여야 한다(400 CODE_TONE_INVALID).
     * 상태 배지 색 · 배지 색 그룹의 코드에는 두지 않는다(400 CODE_TONE_NOT_ALLOWED).
     */
    private String tone(String groupCode, String raw) {
        String tone = trim(raw);
        if (tone == null) {
            return null;
        }
        if (STATUS_COLOR.equals(groupCode) || BADGE_COLOR.equals(groupCode)) {
            throw ApiException.badRequest("CODE_TONE_NOT_ALLOWED", "이 그룹의 코드에는 배지 색을 두지 않습니다.");
        }
        for (CommonCode color : codesOrEmpty(STATUS_COLOR)) {
            if (color.getCode().equals(tone) && color.isEnabled()) {
                return tone;
            }
        }
        throw ApiException.badRequest("CODE_TONE_INVALID", "쓸 수 없는 배지 색입니다.");
    }

    private void insert(CodeGroup group, List<CommonCode> codes) {
        group.setSortOrder((int) groupRepository.count() + 1);
        groupRepository.saveAndFlush(group);
        codeRepository.saveAll(codes);
    }

    /** 지우지 않은 그룹. 없거나 지웠으면 404. */
    private CodeGroup requireGroup(String groupCode) {
        CodeGroup g = groupRepository.findById(groupCode).orElse(null);
        if (g == null || g.isDeleted()) {
            throw ApiException.notFound("CODE_GROUP_NOT_FOUND", "코드 그룹을 찾을 수 없습니다.");
        }
        return g;
    }

    private boolean liveGroup(String groupCode) {
        CodeGroup g = groupRepository.findById(groupCode).orElse(null);
        return g != null && !g.isDeleted();
    }

    /** 그 그룹의 지우지 않은 코드, 순서대로. */
    private List<CommonCode> liveCodes(String groupCode) {
        List<CommonCode> result = new ArrayList<CommonCode>();
        for (CommonCode c : codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode)) {
            if (!c.isDeleted()) {
                result.add(c);
            }
        }
        return result;
    }

    /** 이름 유니크 인덱스(그룹 안, 지우지 않은 코드끼리)에 걸리면 미리 검사했을 때와 같은 409 로 답한다. */
    private void save(CommonCode c) {
        try {
            codeRepository.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("CODE_NAME_TAKEN", "같은 이름의 코드가 이 그룹에 이미 있습니다.");
        }
    }

    private static String codeName(List<CommonCode> codes, String raw, String selfCode) {
        String name = trim(raw);
        if (name == null) {
            throw ApiException.badRequest("CODE_NAME_REQUIRED", "이름을 적어 주세요.");
        }
        maxLength(name, NAME_MAX, "이름은");
        for (CommonCode other : codes) {
            if (!other.isDeleted() && !other.getCode().equals(selfCode) && name.equals(other.getName())) {
                throw ApiException.conflict("CODE_NAME_TAKEN", "같은 이름의 코드가 이 그룹에 이미 있습니다.");
            }
        }
        return name;
    }

    private static String description(String raw) {
        String description = trim(raw);
        maxLength(description, TEXT_MAX, "설명은");
        return description;
    }

    /** 추가 내용 세 칸. 받은 목록이 짧으면 나머지는 비운다. "배지 색" 그룹은 1 · 2 칸이 RGB 여야 한다. */
    private static void applyExtras(CommonCode c, List<String> raw) {
        String[] extras = new String[3];
        for (int n = 0; n < 3; n++) {
            extras[n] = raw != null && n < raw.size() ? trim(raw.get(n)) : null;
            maxLength(extras[n], TEXT_MAX, "추가 내용은");
        }
        if (BADGE_COLOR.equals(c.getGroupCode()) && !(rgbOrEmpty(extras[0]) && rgbOrEmpty(extras[1]))) {
            throw ApiException.badRequest("CODE_EXTRA_INVALID", "색은 0~255 의 수 셋을 빈칸으로 띄워 적어 주세요(예: 20 40 160).");
        }
        if (APPLICANT_TYPE.equals(c.getGroupCode()) && !("NEW_GRAD".equals(extras[0]) || "EXPERIENCED".equals(extras[0]))) {
            throw ApiException.badRequest("CODE_EXTRA_INVALID", "유형의 추가 내용 1에는 구분을 NEW_GRAD(신입)나 EXPERIENCED(경력)로 적어 주세요.");
        }
        c.setExtra1(extras[0]);
        c.setExtra2(extras[1]);
        c.setExtra3(extras[2]);
    }

    private static boolean rgbOrEmpty(String value) {
        if (value == null) {
            return true;
        }
        String[] parts = value.split(" +");
        if (parts.length != 3) {
            return false;
        }
        for (String part : parts) {
            if (!RGB_PART.matcher(part).matches() || Integer.parseInt(part) > 255) {
                return false;
            }
        }
        return true;
    }

    private static String employeeNo(CurrentUser user) {
        return user == null ? null : user.getEmployeeNo();
    }

    /** 앞뒤 공백을 떼고, 비어 있으면 null(Oracle 에서 빈 문자열은 NULL 이다). */
    private static String trim(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private static void maxLength(String value, int max, String subject) {
        if (value != null && value.length() > max) {
            throw ApiException.badRequest("TEXT_TOO_LONG", subject + " " + max + "자까지 적을 수 있습니다.");
        }
    }
}
