package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.support.ApiTestSupport;

/**
 * 사내 USERS · DEPARTMENT 표를 읽는 사람 정보(app.hr.mode=db. 2026-12-18). 테스트 DB(H2)의 두 표에는 HrSampleSeed 가 견본(resources/people)을 넣었다.
 * 사람은 녹스아이디(USERS.KNOX_ID)로 찾는다(2026-12-18). USERS.EMP_NO(견본은 지어낸 숫자)로는 찾지 못한다.
 * 재직(STATUS 0) · 휴직(3)만 사람으로 본다(2026-12-19 휴직자는 재직처럼): 휴직 T9103 은 찾고, 퇴직 T9104 는 표에 있지만 없는 사람과 같다.
 */
class DbPersonDirectoryTest extends ApiTestSupport {

    @Autowired
    private PersonDirectory people;

    @Autowired
    private HrUserRepository users;

    @Autowired
    private HrDepartmentRepository departments;

    @Test
    void readsTheTablesAndSeesOnlyEmployedPeople() {
        assertThat(people).isInstanceOf(DbPersonDirectory.class);
        // 견본이 두 표에 모두 들어갔다(재직이 아닌 두 사람도 표에는 있다)
        assertThat(users.count()).isEqualTo(FakePersonDirectory.read(HrSampleSeed.PEOPLE).size());
        assertThat(departments.count()).isEqualTo(FakePersonDirectory.read(HrSampleSeed.DEPARTMENTS).size());
        assertThat(users.findByKnoxIdIgnoreCaseAndStatusIn("T9103", Arrays.asList("3"))).hasSize(1);
        assertThat(users.findByKnoxIdIgnoreCaseAndStatusIn("T9104", Arrays.asList("DA"))).hasSize(1);

        PersonDirectory.Person lee = people.find(" E1003 ").get();
        assertThat(lee.getName()).isEqualTo("이하린");
        assertThat(lee.getDepartmentCode()).isEqualTo("D3001");
        assertThat(lee.getDepartmentName()).isEqualTo("HW설계팀");
        assertThat(lee.getKnoxId()).isEqualTo("E1003");
        assertThat(lee.getEmployeeNo()).as("사람 ID 는 녹스아이디").isEqualTo("E1003");
        // 대소문자를 가리지 않고 찾고, ID 는 USERS 의 값 그대로 돌려준다
        assertThat(people.find("e1003").get().getEmployeeNo()).isEqualTo("E1003");
        // USERS.EMP_NO(사번)로는 찾지 못한다
        String empNo = users.findByKnoxIdIgnoreCaseAndStatusIn("E1003", HrUser.ACTIVE).get(0).getEmployeeNo();
        assertThat(empNo).isNotEqualTo("E1003");
        assertThat(people.find(empNo)).isEmpty();
        assertThat(lee.getEmail()).isEqualTo("e1003@example.com");

        // 휴직자는 재직처럼 찾는다(2026-12-19). 퇴직 · 없는 ID 는 찾지 못한다(이름 자리는 부르는 쪽이 "-" 로 보인다)
        assertThat(people.find("T9103").get().getName()).isEqualTo("휴직위원");
        assertThat(people.find("T9104")).isEmpty();
        assertThat(people.find("E9999")).isEmpty();
        assertThat(people.find(null)).isEmpty();
        assertThat(people.find(" ")).isEmpty();
        assertThat(people.nameOf("T9104")).isNull();

        // 여러 사번: 넘긴 사번 그대로를 열쇠로, 찾은 사람만
        Map<String, PersonDirectory.Person> some = people.findAll(Arrays.asList("E1001", "T9103", "E9999", "E1001", " E1002 ", null));
        assertThat(some.keySet()).containsExactly("E1001", "T9103", " E1002 ");
        assertThat(some.get(" E1002 ").getName()).isEqualTo("박준호");

        // 밖에서 받은 ID 를 USERS 의 값으로 바꾸기(2026-12-19): 대소문자를 가리지 않고 한 번에 찾는다. 열쇠는 받은 글자, 값의 ID 는 USERS 의 값
        Map<String, PersonDirectory.Person> resolved = people.resolveAll(Arrays.asList("e1001", " E1002 ", "t9103", "T9104", "E9999", "e1001", "", null));
        assertThat(resolved.keySet()).containsExactly("e1001", " E1002 ", "t9103");
        assertThat(resolved.get("e1001").getEmployeeNo()).isEqualTo("E1001");
        assertThat(resolved.get("t9103").getEmployeeNo()).isEqualTo("T9103");
        assertThat(people.resolveAll(Arrays.<String>asList())).isEmpty();
    }

    @Test
    void searchesDepartmentsAndCountsEmployedMembers() {
        assertThat(people.searchDepartments("", 8)).isEmpty();
        assertThat(people.searchDepartments("hw", 8)).extracting(PersonDirectory.Department::getCode).containsExactly("D3001");
        // 부서정렬순서(DEPT_BLD_NO)대로, limit 개까지
        assertThat(people.searchDepartments("sw개발", 8)).extracting(PersonDirectory.Department::getCode).containsExactly("D2001", "D2002", "D2003");
        assertThat(people.searchDepartments("팀", 2)).hasSize(2);
        assertThat(people.searchDepartments("d300", 8)).extracting(PersonDirectory.Department::getCode).containsExactly("D3001", "D3002");
        assertThat(people.findDepartment(" D3001 ").get().getName()).isEqualTo("HW설계팀");
        assertThat(people.findDepartment("NOPE")).isEmpty();
        // D3001 에는 넷이 있다: 재직 둘(이하린 · 문태호)과 휴직 하나를 세고, 퇴직은 세지 않는다(2026-12-19)
        assertThat(people.memberCount("D3001")).isEqualTo(3);
        assertThat(people.memberCount("NOPE")).isZero();
    }
}
