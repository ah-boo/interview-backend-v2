package com.interview.user.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.common.Chunks;
import com.interview.user.entity.HrDepartment;
import com.interview.user.entity.HrUser;
import com.interview.user.repository.HrDepartmentRepository;
import com.interview.user.repository.HrUserRepository;

import lombok.RequiredArgsConstructor;

/**
 * app.hr.mode=db: 사내 USERS · DEPARTMENT 표를 읽는다(2026-12-18). 표 이름에는 다른 표처럼 환경 접두사가 붙는다(개발 DEV_USERS, 운영 USERS).
 * 사람은 녹스아이디(USERS.KNOX_ID)로 찾는다(2026-12-18): 우리 표의 직원 칸(USR_ID · REG_ID …)에는 녹스아이디가 들어 있다.
 * 재직(STATUS = '0') · 휴직('3')인 사람만 찾는다(2026-12-19 휴직자는 재직처럼). 퇴직은 없는 사람과 같다(로그인하지 못하고 이름 자리에 "-"). 부서 사람 수도 같은 사람만 센다.
 * 로컬 · 테스트는 H2 에 같은 이름의 표를 만들고 지어낸 견본을 넣는다(HrSampleSeed).
 */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "db")
@RequiredArgsConstructor
public class DbPersonDirectory implements PersonDirectory {

    private static final Logger log = LoggerFactory.getLogger(DbPersonDirectory.class);

    private final HrUserRepository users;
    private final HrDepartmentRepository departments;

    /**
     * id = 녹스아이디(USERS.KNOX_ID). 대소문자를 가리지 않고 찾고, 돌려주는 사람 ID 는 USERS 의 값 그대로다(로그인 · 관리자 추가가 이 값을 저장한다).
     * 재직 · 휴직자 가운데 같은 녹스아이디가 둘 이상이면 누구인지 모르므로 찾지 못한 것으로 본다.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<Person> find(String employeeNo) {
        String id = trim(employeeNo);
        if (id == null) {
            return Optional.empty();
        }
        List<HrUser> rows = users.findByKnoxIdIgnoreCaseAndStatusIn(id, HrUser.ACTIVE);
        if (rows.size() > 1) {
            log.warn("재직 · 휴직자 가운데 녹스아이디가 같은 사람이 {}명입니다. 찾지 못한 것으로 봅니다: {}", rows.size(), id);
        }
        return rows.size() == 1 ? Optional.of(person(rows.get(0))) : Optional.<Person>empty();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Person> findAll(Collection<String> employeeNos) {
        Set<String> wanted = new LinkedHashSet<String>();
        for (String no : employeeNos) {
            String t = trim(no);
            if (t != null) {
                wanted.add(t);
            }
        }
        Map<String, Person> found = new LinkedHashMap<String, Person>();
        Set<String> twice = new HashSet<String>();
        for (List<String> chunk : Chunks.of(wanted)) {
            for (HrUser u : users.findByKnoxIdInAndStatusIn(chunk, HrUser.ACTIVE)) {
                if (found.put(u.getKnoxId(), person(u)) != null) {
                    twice.add(u.getKnoxId());
                }
            }
        }
        for (String id : twice) {
            log.warn("재직 · 휴직자 가운데 녹스아이디가 같은 사람이 둘 이상입니다. 찾지 못한 것으로 봅니다: {}", id);
            found.remove(id);
        }
        // 부르는 쪽이 넘긴 값 그대로를 열쇠로, 넘긴 순서대로 돌려준다(견본 구현과 같다)
        Map<String, Person> out = new LinkedHashMap<String, Person>();
        for (String no : employeeNos) {
            Person p = no == null ? null : found.get(no.trim());
            if (p != null && !out.containsKey(no)) {
                out.put(no, p);
            }
        }
        return out;
    }

    /**
     * 밖에서 받은 ID 여럿을 USERS 의 사람으로 바꾼다(2026-12-19). 대소문자를 가리지 않고 한 번에 찾는다. 열쇠는 받은 글자 그대로다.
     * 같은 녹스아이디가 둘 이상이면 찾지 못한 것으로 본다(find 와 같다).
     */
    @Override
    @Transactional(readOnly = true)
    public Map<String, Person> resolveAll(Collection<String> ids) {
        Map<String, String> upperOf = new LinkedHashMap<String, String>();
        for (String raw : ids) {
            String t = trim(raw);
            if (t != null && !upperOf.containsKey(raw)) {
                upperOf.put(raw, t.toUpperCase(Locale.ROOT));
            }
        }
        Map<String, Person> found = new LinkedHashMap<String, Person>();
        Set<String> twice = new HashSet<String>();
        for (List<String> chunk : Chunks.of(new LinkedHashSet<String>(upperOf.values()))) {
            for (HrUser u : users.findByUpperKnoxIdIn(chunk, HrUser.ACTIVE)) {
                String key = u.getKnoxId().toUpperCase(Locale.ROOT);
                if (found.put(key, person(u)) != null) {
                    twice.add(key);
                }
            }
        }
        for (String key : twice) {
            log.warn("재직 · 휴직자 가운데 녹스아이디가 같은 사람이 둘 이상입니다. 찾지 못한 것으로 봅니다: {}", key);
            found.remove(key);
        }
        Map<String, Person> out = new LinkedHashMap<String, Person>();
        for (Map.Entry<String, String> e : upperOf.entrySet()) {
            Person p = found.get(e.getValue());
            if (p != null) {
                out.put(e.getKey(), p);
            }
        }
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Department> searchDepartments(String q, int limit) {
        List<Department> out = new ArrayList<Department>();
        String k = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (k.isEmpty() || limit <= 0) {
            return out;
        }
        for (HrDepartment d : departments.search(k, PageRequest.of(0, limit))) {
            out.add(department(d));
        }
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Department> findDepartment(String code) {
        String c = trim(code);
        if (c == null) {
            return Optional.empty();
        }
        Optional<HrDepartment> d = departments.findById(c);
        return d.isPresent() ? Optional.of(department(d.get())) : Optional.<Department>empty();
    }

    @Override
    @Transactional(readOnly = true)
    public int memberCount(String departmentCode) {
        String c = trim(departmentCode);
        return c == null ? 0 : (int) users.countByDepartmentCodeAndStatusIn(c, HrUser.ACTIVE);
    }

    /** 그 부서 사람 가운데 녹스아이디로 찾을 수 있는(= 로그인할 수 있는) 사람이 있는가. 빈 녹스아이디 · 겹친 녹스아이디는 찾지 못한다. */
    @Override
    @Transactional(readOnly = true)
    public boolean hasLoginMember(String departmentCode) {
        String c = trim(departmentCode);
        return c != null && !resolveAll(users.findKnoxIdsByDepartment(c, HrUser.ACTIVE)).isEmpty();
    }

    /** 사람 ID(Person.employeeNo)는 녹스아이디다(2026-12-18 사용자: 사내 시스템이 계정을 녹스아이디로 넘긴다). USERS.EMP_NO 는 쓰지 않는다. */
    private static Person person(HrUser u) {
        String email = u.getEmail() == null || u.getEmail().trim().isEmpty() ? null : u.getEmail().trim();
        return new Person(u.getKnoxId(), u.getKnoxId(), u.getDepartmentCode(), u.getDepartmentName(), u.getName(), email);
    }

    private static Department department(HrDepartment d) {
        return new Department(d.getDepartmentCode(), d.getDepartmentName());
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
