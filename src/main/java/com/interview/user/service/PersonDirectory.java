package com.interview.user.service;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lombok.Getter;

/**
 * 사내 사람 정보(`USERS`)와 부서(`DEPARTMENT`)를 읽는 곳의 교체 지점(새 DB 구상 `system-db.md` 1절. 2026-12-06).
 * 우리 쪽에는 사람 · 부서 표를 두지 않는다. 이름 · 부서 · 녹스아이디 · 메일 주소는 모두 여기서 읽는다.
 * <ul>
 * <li>이름 보이기: 찾지 못하면(퇴사 등) 이름 자리에 "-" 를 보인다(부르는 쪽이 정한다).</li>
 * <li>메일: 보낼 때마다 {@link Person#getEmail()} 을 읽는다.</li>
 * </ul>
 * 구현은 app.hr.mode 로 고른다: db = 같은 DB 계정의 USERS · DEPARTMENT 표({@link DbPersonDirectory}. 2026-12-18. 재직 · 휴직만 사람),
 * fake = 같은 견본을 DB 없이 읽는다({@link FakePersonDirectory}. 단위 테스트용).
 */
public interface PersonDirectory {

    /** 사람 ID(녹스아이디)로 한 사람. 앞뒤 공백을 뗀 값으로 찾는다. 없으면 빈 값. 인자 이름 employeeNo 는 API 필드 이름을 따른 것이고 값은 녹스아이디다. */
    Optional<Person> find(String employeeNo);

    /**
     * 우리 표나 토큰에 저장된 사람 ID 로 한 사람(2026-12-19 코드 검토). 저장된 값은 USERS 의 값 그대로이므로 정확히 같은 값으로 찾는다
     * (대소문자를 가리지 않는 {@link #find} 는 밖에서 값을 받는 곳 — 로그인 · 관리자 추가 · 설정 — 에서만 쓴다). 여럿이면 {@link #findAll} 로 한 번에 읽는다.
     */
    default Optional<Person> findStored(String employeeNo) {
        if (employeeNo == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(findAll(Collections.singletonList(employeeNo)).get(employeeNo));
    }

    /** 부서 이름 · 코드에 q 가 든 부서(대소문자 무시). q 가 비면 없다. 많아도 limit 개까지. */
    List<Department> searchDepartments(String q, int limit);

    /** 부서 코드로 한 부서. 없으면 빈 값. */
    Optional<Department> findDepartment(String code);

    /** 그 부서에 든 사람 수(부서 코드가 같은 재직 · 휴직자. 하위 부서는 세지 않는다). */
    int memberCount(String departmentCode);

    /**
     * 그 부서에 로그인할 수 있는 사람이 한 명이라도 있는가("관리자는 한 명 이상" 검사용. 2026-12-19 코드 검토).
     * 사람 수({@link #memberCount})와 달리 녹스아이디가 없거나 다른 사람과 겹쳐 찾을 수 없는 사람은 세지 않는다.
     */
    default boolean hasLoginMember(String departmentCode) {
        return memberCount(departmentCode) > 0;
    }

    /** 여러 사람 ID(녹스아이디)를 한 번에 찾는다. 찾은 사람만 들어 있다. */
    default Map<String, Person> findAll(Collection<String> employeeNos) {
        Map<String, Person> out = new LinkedHashMap<String, Person>();
        for (String no : employeeNos) {
            if (no != null && !out.containsKey(no)) {
                Optional<Person> p = find(no);
                if (p.isPresent()) {
                    out.put(no, p.get());
                }
            }
        }
        return out;
    }

    /**
     * 밖에서 받은 ID(채용 시스템 뷰 · 올린 파일 · 설정에 적힌 값) 여럿을 사내 USERS 의 사람으로 바꾼다(2026-12-19 사용자 규칙:
     * 계정을 넣을 때는 USERS 에서 찾은 녹스아이디만 넣는다). 대소문자를 가리지 않고 찾고, 열쇠는 받은 글자 그대로, 값의
     * {@link Person#getEmployeeNo()} 가 저장할 값(USERS.KNOX_ID)이다. 찾지 못한 ID 는 들어 있지 않다.
     */
    default Map<String, Person> resolveAll(Collection<String> ids) {
        return findAll(ids);
    }

    /** 저장된 사람 ID(녹스아이디)의 이름. 없거나 이름이 비었으면 null. */
    default String nameOf(String employeeNo) {
        Person p = findStored(employeeNo).orElse(null);
        return p == null || p.getName() == null || p.getName().isEmpty() ? null : p.getName();
    }

    /** 사내 USERS 의 한 줄. */
    @Getter
    class Person {

        /** 사람 ID. 녹스아이디(USERS.KNOX_ID)다(2026-12-18). USERS.EMP_NO 가 아니다. 이름은 API 필드 employeeNo 를 따랐다. */
        private final String employeeNo;
        /** 녹스아이디(KNOX_ID). */
        private final String knoxId;
        /** 부서코드(DEPT_CODE). */
        private final String departmentCode;
        /** 부서명(DEPT_NAME). */
        private final String departmentName;
        /** 이름(NAME). */
        private final String name;
        /** 메일 주소(EMAIL). 없으면 null. */
        private final String email;

        public Person(String employeeNo, String knoxId, String departmentCode, String departmentName, String name, String email) {
            this.employeeNo = employeeNo;
            this.knoxId = knoxId;
            this.departmentCode = departmentCode;
            this.departmentName = departmentName;
            this.name = name;
            this.email = email;
        }
    }

    /** 사내 DEPARTMENT 의 한 줄. */
    @Getter
    class Department {

        private final String code;
        private final String name;

        public Department(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }
}
