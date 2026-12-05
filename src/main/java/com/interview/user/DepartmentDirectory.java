package com.interview.user;

import java.util.List;
import java.util.Optional;

import lombok.Getter;

/**
 * 부서(사내 DEPARTMENT 표)와 사람의 부서를 읽는 곳의 교체 지점. 사용자와 권한의 "부서에 관리자 권한 주기"가 쓴다(API 명세 8장. 2026-12-06).
 * 구현은 app.hr.mode 로 고른다. 지금은 fake({@link FakeDepartmentDirectory}) 하나다.
 * 실제 연동(사내 DEPARTMENT · USERS 표 읽기)은 정해지지 않았다. 정해지면 새 클래스 + 새 설정값으로 붙인다(새 DB 구상 system-db.md 1절).
 */
public interface DepartmentDirectory {

    /** 부서 이름 · 코드에 q 가 든 부서(대소문자 무시). 많아도 limit 개까지. */
    List<Department> search(String q, int limit);

    /** 부서 코드로 한 부서. 없으면 빈 값. */
    Optional<Department> find(String code);

    /** 그 사람의 부서 코드(사내 USERS.DEPT_CODE). departmentName 은 우리 사용자 표에 있는 부서 이름(견본은 이것으로 찾는다). 모르면 빈 값. */
    Optional<String> departmentCodeOf(String employeeNo, String departmentName);

    /** 그 부서에 든 사람 수. */
    int memberCount(String code);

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
