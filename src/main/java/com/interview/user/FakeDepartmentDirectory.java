package com.interview.user;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * app.hr.mode=fake: 지어낸 견본 부서 여섯(화면의 가짜 서버와 같은 값). 실제 부서가 아니다.
 * 사람의 부서는 우리 사용자 표의 부서 이름으로 찾고, 부서의 사람 수는 우리 사용자 가운데 그 부서 이름인 사람을 센다.
 */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "fake", matchIfMissing = true)
public class FakeDepartmentDirectory implements DepartmentDirectory {

    private final Map<String, Department> departments = new LinkedHashMap<String, Department>();
    private final UserAccountRepository userRepository;

    public FakeDepartmentDirectory(UserAccountRepository userRepository) {
        this.userRepository = userRepository;
        add("D1001", "People팀");
        add("D2001", "SW개발1그룹");
        add("D2002", "SW개발2그룹");
        add("D3001", "HW설계팀");
        add("D4001", "AI연구소");
        add("D5001", "공정개발팀");
    }

    private void add(String code, String name) {
        departments.put(code, new Department(code, name));
    }

    @Override
    public List<Department> search(String q, int limit) {
        List<Department> out = new ArrayList<Department>();
        String k = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (k.isEmpty()) {
            return out;
        }
        for (Department d : departments.values()) {
            if (out.size() < limit && (d.getName().toLowerCase(Locale.ROOT).contains(k) || d.getCode().toLowerCase(Locale.ROOT).contains(k))) {
                out.add(d);
            }
        }
        return out;
    }

    @Override
    public Optional<Department> find(String code) {
        return Optional.ofNullable(code == null ? null : departments.get(code.trim()));
    }

    @Override
    public Optional<String> departmentCodeOf(String employeeNo, String departmentName) {
        for (Department d : departments.values()) {
            if (d.getName().equals(departmentName)) {
                return Optional.of(d.getCode());
            }
        }
        return Optional.empty();
    }

    @Override
    public int memberCount(String code) {
        Department d = departments.get(code);
        int n = 0;
        for (UserAccount u : d == null ? new ArrayList<UserAccount>() : userRepository.findByActiveTrueOrderByNameAsc()) {
            if (d.getName().equals(u.getDepartment())) {
                n++;
            }
        }
        return n;
    }
}
