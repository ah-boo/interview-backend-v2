package com.interview.user;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 관리 > 사용자와 권한(관리자 전용). 검사 순서와 오류 문장은 화면의 가짜 서버와 같다.
 * 면접위원은 여기서 추가하지 않는다(면접 일정에 들어오면 생긴다). 여기서는 관리자만 추가한다.
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserAccountRepository userRepository;
    private final HrDirectory hrDirectory;
    private final GrantService grantService;

    /** 관리자 먼저, 그 안에서는 이름 순(한글). 읽기 전에 면접위원 권한을 다시 맞춘다. */
    public List<UserView> list(CurrentUser current) {
        grantService.sync();
        List<UserAccount> users = new ArrayList<UserAccount>(userRepository.findAll());
        final Collator korean = Collator.getInstance(Locale.KOREAN);
        Collections.sort(users, new Comparator<UserAccount>() {
            @Override
            public int compare(UserAccount a, UserAccount b) {
                int byRole = Integer.compare(order(a), order(b));
                return byRole != 0 ? byRole : korean.compare(a.getName(), b.getName());
            }
        });
        List<UserView> items = new ArrayList<UserView>();
        for (UserAccount u : users) {
            items.add(grantService.view(u, current.getId()));
        }
        return items;
    }

    /** 인사 정보에서 찾은 한 사람. 이미 사용자이면 409, 인사 정보에 없으면 404. */
    @Transactional(readOnly = true)
    public HrDirectory.Person lookup(String employeeNo) {
        return findNew(normalize(employeeNo));
    }

    @Transactional
    public UserView add(JsonNode body, CurrentUser current) {
        HrDirectory.Person person = findNew(normalize(text(body, "employeeNo")));
        if (!UserRole.ADMIN.name().equals(text(body, "role"))) {
            throw ApiException.badRequest("ROLE_INVALID", "면접위원은 면접 일정이 들어오면 저절로 추가됩니다. 여기서는 관리자만 추가합니다.");
        }
        UserAccount u = new UserAccount();
        u.setEmployeeNo(person.getEmployeeNo());
        u.setName(person.getName());
        u.setDepartment(person.getDepartment());
        u.setRole(UserRole.ADMIN);
        u.setRoleAt(Times.now());
        u.setRoleBy(current.getName());
        return grantService.view(userRepository.save(u), current.getId());
    }

    @Transactional
    public UserView changeRole(Long id, JsonNode body, CurrentUser current) {
        UserAccount u = userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없습니다."));
        UserRole role = role(text(body, "role"));
        if (role == null) {
            throw ApiException.badRequest("ROLE_INVALID", "역할을 골라 주세요.");
        }
        if (u.getId().equals(current.getId())) {
            throw ApiException.conflict("SELF_ROLE", "내 역할은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        }
        if (u.getRole() == UserRole.ADMIN && role != UserRole.ADMIN && userRepository.countByRoleAndActiveTrue(UserRole.ADMIN) <= 1) {
            throw ApiException.conflict("LAST_ADMIN", "관리자가 한 명은 있어야 합니다.");
        }
        u.setRole(role);
        u.setRoleAt(Times.now());
        u.setRoleBy(current.getName());
        return grantService.view(u, current.getId());
    }

    private HrDirectory.Person findNew(String employeeNo) {
        if (userRepository.findByEmployeeNo(employeeNo).isPresent()) {
            throw ApiException.conflict("USER_EXISTS", "이미 등록된 사용자입니다.");
        }
        return hrDirectory.find(employeeNo)
                .orElseThrow(() -> ApiException.notFound("HR_NOT_FOUND", "인사 정보에서 찾을 수 없는 사번입니다."));
    }

    private static int order(UserAccount u) {
        return u.getRole() == UserRole.ADMIN ? 0 : 1;
    }

    /** 사번은 앞뒤 공백을 떼고 대문자로 본다. */
    private static String normalize(String employeeNo) {
        return employeeNo == null ? "" : employeeNo.trim().toUpperCase(Locale.ROOT);
    }

    private static String text(JsonNode body, String field) {
        JsonNode node = body == null ? null : body.get(field);
        return node == null || !node.isValueNode() || node.isNull() ? "" : node.asText("");
    }

    private static UserRole role(String value) {
        for (UserRole r : UserRole.values()) {
            if (r.name().equals(value)) {
                return r;
            }
        }
        return null;
    }
}
