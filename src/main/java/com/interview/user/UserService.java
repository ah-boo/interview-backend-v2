package com.interview.user;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.ApiException;
import com.interview.common.Chunks;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserAccountRepository userRepository;

    public UserAccount get(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없습니다."));
    }

    /** 면접관 후보: 활성 사용자 전체(ADMIN 도 면접관이 될 수 있다). jobCode 를 주면 그 직무를 담당하는 사람만. */
    public List<UserAccount> findInterviewers(String jobCode) {
        List<UserAccount> result = new ArrayList<UserAccount>();
        for (UserAccount u : userRepository.findByActiveTrueOrderByNameAsc()) {
            if (jobCode == null || jobCode.trim().isEmpty() || u.getJobCodes().contains(jobCode.trim())) {
                result.add(u);
            }
        }
        return result;
    }

    /** 사번으로 찾는다. 없으면 null. */
    public UserAccount findByEmployeeNo(String employeeNo) {
        return employeeNo == null ? null : userRepository.findByEmployeeNo(employeeNo).orElse(null);
    }

    /** 활성 사용자 전부(이름 순). */
    public List<UserAccount> listActive() {
        return userRepository.findByActiveTrueOrderByNameAsc();
    }

    /**
     * 면접 일정에 든 면접위원이 사용자로 없으면 면접위원으로 더한다(권한의 근거는 사용자 id 로 가리킨다. user.GrantSource).
     * 이미 있는 사용자는 고치지 않는다(관리자는 관리자인 채로 둔다). 돌려주는 값은 그 사용자다.
     */
    @Transactional
    public UserAccount ensureInterviewer(String employeeNo, String name, String department, String roleBy) {
        UserAccount found = userRepository.findByEmployeeNo(employeeNo).orElse(null);
        if (found != null) {
            return found;
        }
        UserAccount u = new UserAccount();
        u.setEmployeeNo(employeeNo);
        u.setName(name == null || name.trim().isEmpty() ? employeeNo : name.trim());
        u.setDepartment(department);
        u.setRole(UserRole.INTERVIEWER);
        u.setRoleAt(com.interview.common.Times.now());
        u.setRoleBy(roleBy);
        return userRepository.save(u);
    }

    /** 사번 → 사용자. 사용자 표에 없는 사번은 빠진다. */
    public Map<String, UserAccount> mapByEmployeeNos(Collection<String> employeeNos) {
        Map<String, UserAccount> map = new HashMap<String, UserAccount>();
        for (List<String> chunk : Chunks.of(employeeNos)) {
            for (UserAccount u : userRepository.findByEmployeeNoIn(chunk)) {
                map.put(u.getEmployeeNo(), u);
            }
        }
        return map;
    }

    public Map<Long, UserAccount> mapByIds(Collection<Long> ids) {
        Map<Long, UserAccount> map = new HashMap<Long, UserAccount>();
        for (List<Long> chunk : Chunks.of(ids)) {
            for (UserAccount u : userRepository.findAllById(chunk)) {
                map.put(u.getId(), u);
            }
        }
        return map;
    }
}
