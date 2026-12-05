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
 * 코드 관리(API 명세 16장. 새 DB 설계 3.59 · 3.60).
 *
 * 규칙:
 * - 그룹은 더하기만 한다(고치거나 지우지 않는다). 그룹 코드와 코드 값은 관리자가 적고, 정한 뒤에는 바꾸지 못한다.
 * - 코드는 어느 그룹에나 더한다. 지우지 않고 사용을 끈다. 배지의 점 색(tone)은 화면에서 고치지 않는다.
 * - 다른 기능은 {@link #enabledCodes(String)} · {@link #codes(String)} 로 읽는다(예: 페르소나의 배지 색).
 */
@Service
@RequiredArgsConstructor
public class CodeService {

    /** 페르소나 이름 배지의 색. 추가 내용 1 = 밝은 화면의 RGB, 2 = 어두운 화면의 RGB. */
    public static final String BADGE_COLOR = "BADGE_COLOR";
    /** 지원자 유형. 추가 내용 1 = 구분(NEW_GRAD · EXPERIENCED). 에이전트 관리가 읽는다. */
    public static final String APPLICANT_TYPE = "APPLICANT_TYPE";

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
            List<CommonCode> list = byGroup.get(c.getGroupCode());
            if (list == null) {
                list = new ArrayList<CommonCode>();
                byGroup.put(c.getGroupCode(), list);
            }
            list.add(c);
        }
        List<CodeDtos.CodeGroupDto> result = new ArrayList<CodeDtos.CodeGroupDto>();
        for (CodeGroup g : groupRepository.findAllByOrderBySortOrderAscGroupCodeAsc()) {
            List<CommonCode> codes = byGroup.get(g.getGroupCode());
            result.add(new CodeDtos.CodeGroupDto(g, codes == null ? new ArrayList<CommonCode>() : codes));
        }
        return result;
    }

    /** 그 그룹의 코드(쓰지 않는 것 포함), 순서대로. 없는 그룹이면 404. */
    @Transactional(readOnly = true)
    public List<CommonCode> codes(String groupCode) {
        requireGroup(groupCode);
        return codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode);
    }

    /** 그 그룹의 코드(쓰지 않는 것 포함), 순서대로. 그룹이 없으면 빈 목록. */
    @Transactional(readOnly = true)
    public List<CommonCode> codesOrEmpty(String groupCode) {
        return codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode);
    }

    /** 그 그룹에서 새로 고를 수 있는(사용 중인) 코드, 순서대로. 그룹이 없으면 빈 목록. */
    @Transactional(readOnly = true)
    public List<CommonCode> enabledCodes(String groupCode) {
        List<CommonCode> result = new ArrayList<CommonCode>();
        for (CommonCode c : codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode)) {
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
        if (groupRepository.existsByName(name)) {
            throw ApiException.conflict("CODE_GROUP_NAME_TAKEN", "같은 이름의 코드 그룹이 이미 있습니다.");
        }
        CodeGroup g = new CodeGroup();
        g.setGroupCode(groupCode);
        g.setName(name);
        g.setDescription(description);
        g.setSortOrder((int) groupRepository.count() + 1);
        g.setCreatedAt(Times.now());
        g.setCreatedBy(employeeNo(user));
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
        List<CommonCode> codes = codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode);
        for (CommonCode other : codes) {
            if (other.getCode().equals(code)) {
                throw ApiException.conflict("CODE_TAKEN", "같은 코드 값이 이 그룹에 이미 있습니다.");
            }
        }
        CommonCode c = new CommonCode();
        c.setGroupCode(groupCode);
        c.setCode(code);
        c.setName(codeName(codes, request.getName(), null));
        c.setDescription(description(request.getDescription()));
        applyExtras(c, request.getExtras());
        c.setSortOrder(codes.size() + 1);
        c.setEnabled(true);
        c.setCreatedAt(Times.now());
        c.setCreatedBy(employeeNo(user));
        c.setUpdatedAt(c.getCreatedAt());
        c.setUpdatedBy(c.getCreatedBy());
        save(c);
        codes.add(c);
        return new CodeDtos.CodeGroupDto(group, codes);
    }

    /** 보낸(null 이 아닌) 것만 바꾼다: 이름 · 설명 · 추가 내용 · 사용 여부. 코드 값과 그룹, 배지의 점 색은 바꾸지 못한다. */
    @Transactional
    public CodeDtos.CodeGroupDto patchCode(String groupCode, String code, CodeDtos.CodeRequest request, CurrentUser user) {
        CodeGroup group = requireGroup(groupCode);
        List<CommonCode> codes = codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode);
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
        c.setUpdatedAt(Times.now());
        c.setUpdatedBy(employeeNo(user));
        save(c);
        return new CodeDtos.CodeGroupDto(group, codes);
    }

    /** 그 그룹의 코드 값을 새 순서대로 모두 받아 1부터 다시 매긴다. */
    @Transactional
    public CodeDtos.CodeGroupDto orderCodes(String groupCode, CodeDtos.OrderRequest request) {
        CodeGroup group = requireGroup(groupCode);
        List<CommonCode> codes = codeRepository.findByGroupCodeOrderBySortOrderAscCodeAsc(groupCode);
        List<String> order = request.getCodes() == null ? new ArrayList<String>() : request.getCodes();
        Map<String, CommonCode> byCode = new HashMap<String, CommonCode>();
        for (CommonCode c : codes) {
            byCode.put(c.getCode(), c);
        }
        if (order.size() != codes.size() || new HashSet<String>(order).size() != order.size() || !byCode.keySet().containsAll(order)) {
            throw ApiException.badRequest("CODE_ORDER_INVALID", "코드 순서가 맞지 않습니다. 다시 읽어 주세요.");
        }
        List<CommonCode> sorted = new ArrayList<CommonCode>();
        for (String code : order) {
            CommonCode c = byCode.get(code);
            c.setSortOrder(sorted.size() + 1);
            sorted.add(c);
        }
        codeRepository.saveAll(sorted);
        return new CodeDtos.CodeGroupDto(group, sorted);
    }

    /** "배지 색" · "유형" 그룹 가운데 없는 것을 그 코드와 함께 넣는다. 하나라도 넣었으면 true. */
    @Transactional
    public boolean insertDefaultsIfMissing() {
        boolean added = false;
        if (!groupRepository.existsById(BADGE_COLOR)) {
            insert(CodeDefaults.badgeColorGroup(), CodeDefaults.badgeColors());
            added = true;
        }
        if (!groupRepository.existsById(APPLICANT_TYPE)) {
            insert(CodeDefaults.applicantTypeGroup(), CodeDefaults.applicantTypes());
            added = true;
        }
        return added;
    }

    private void insert(CodeGroup group, List<CommonCode> codes) {
        group.setSortOrder((int) groupRepository.count() + 1);
        groupRepository.saveAndFlush(group);
        codeRepository.saveAll(codes);
    }

    private CodeGroup requireGroup(String groupCode) {
        return groupRepository.findById(groupCode)
                .orElseThrow(() -> ApiException.notFound("CODE_GROUP_NOT_FOUND", "코드 그룹을 찾을 수 없습니다."));
    }

    /** 이름 유니크 제약(그룹 안)에 걸리면 미리 검사했을 때와 같은 409 로 답한다. */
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
            if (!other.getCode().equals(selfCode) && name.equals(other.getName())) {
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
