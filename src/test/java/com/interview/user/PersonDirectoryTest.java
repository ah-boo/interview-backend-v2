package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.interview.user.service.FakePersonDirectory;
import com.interview.user.service.PersonDirectory;

/** 견본 사람 정보(FakePersonDirectory): 사내 USERS · DEPARTMENT 를 흉내 낸 리소스 people/*.tsv 를 읽는다. */
class PersonDirectoryTest {

    private final PersonDirectory people = new FakePersonDirectory();

    @Test
    void findsPeopleWithDepartmentKnoxAndMail() {
        PersonDirectory.Person lee = people.find(" E1003 ").get();
        assertThat(lee.getName()).isEqualTo("이하린");
        assertThat(lee.getDepartmentCode()).isEqualTo("D3001");
        assertThat(lee.getDepartmentName()).isEqualTo("HW설계팀");
        assertThat(lee.getKnoxId()).isEqualTo("E1003");
        // 사람 ID 는 녹스아이디다(2026-12-18). 대소문자를 가리지 않고 찾고, 돌려주는 ID 는 견본의 값 그대로
        assertThat(lee.getEmployeeNo()).isEqualTo("E1003");
        assertThat(people.find("e1003").get().getEmployeeNo()).isEqualTo("E1003");
        assertThat(lee.getEmail()).isEqualTo("e1003@example.com");
        // 가짜 채용 시스템(FakeExperiencedSource)의 면접위원도 있다
        assertThat(people.nameOf("K2001")).isEqualTo("강민수");

        // 없는 사번: 빈 값, 이름은 null(부르는 쪽이 "-" 로 보인다)
        assertThat(people.find("E9999")).isEmpty();
        assertThat(people.find(null)).isEmpty();
        assertThat(people.nameOf("E9999")).isNull();
        assertThat(people.nameOf(null)).isNull();

        Map<String, PersonDirectory.Person> some = people.findAll(Arrays.asList("E1001", "E9999", "E1001", null));
        assertThat(some.keySet()).containsExactly("E1001");

        // 휴직자는 재직처럼 찾고 퇴직자는 찾지 못한다(2026-12-19). 받은 ID 는 대소문자를 가리지 않고 견본의 값으로 바꾼다
        assertThat(people.nameOf("T9103")).isEqualTo("휴직위원");
        assertThat(people.find("T9104")).isEmpty();
        Map<String, PersonDirectory.Person> resolved = people.resolveAll(Arrays.asList("e1001", "T9104", "E9999"));
        assertThat(resolved.keySet()).containsExactly("e1001");
        assertThat(resolved.get("e1001").getEmployeeNo()).isEqualTo("E1001");
    }

    @Test
    void searchesDepartmentsAndCountsMembers() {
        assertThat(people.searchDepartments("", 8)).isEmpty();
        assertThat(people.searchDepartments("hw", 8)).extracting(PersonDirectory.Department::getCode).containsExactly("D3001");
        assertThat(people.searchDepartments("팀", 2)).hasSize(2);
        assertThat(people.findDepartment(" D3001 ").get().getName()).isEqualTo("HW설계팀");
        assertThat(people.findDepartment("NOPE")).isEmpty();
        assertThat(people.memberCount("D3001")).isEqualTo(3); // 이하린 · 문태호 · 휴직위원(휴직자도 센다. 2026-12-19)
        assertThat(people.memberCount("NOPE")).isZero();
    }
}
