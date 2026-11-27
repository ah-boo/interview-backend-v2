package com.interview.user;

import java.util.Optional;

import lombok.Getter;

/**
 * 인사 정보에서 사번으로 한 사람(이름 · 부서)을 찾는 곳의 교체 지점. 관리자 추가(/admin/users)가 쓴다.
 * 구현은 app.hr.mode 로 고른다. 지금은 fake({@link FakeHrDirectory}) 하나다.
 * 실제 인사 시스템 연동 방식은 정해지지 않았다. 정해지면 새 클래스 + 새 설정값으로 붙인다.
 */
public interface HrDirectory {

    /** 사번은 앞뒤 공백을 떼고 대문자로 다듬어 넘어온다. 없으면 빈 값. */
    Optional<Person> find(String employeeNo);

    @Getter
    class Person {

        private final String employeeNo;
        private final String name;
        private final String department;

        public Person(String employeeNo, String name, String department) {
            this.employeeNo = employeeNo;
            this.name = name;
            this.department = department;
        }
    }
}
