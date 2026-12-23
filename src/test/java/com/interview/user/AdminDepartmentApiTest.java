package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;
import com.interview.user.entity.HrDepartment;
import com.interview.user.repository.HrDepartmentRepository;

/** 부서에 관리자 권한 주기(API 명세 8장. 2026-12-06). 부서는 견본(FakePersonDirectory, resources/people)이다. 시드의 이하린(E1003)은 HW설계팀(D3001)이다. */
class AdminDepartmentApiTest extends ApiTestSupport {

    private static final String USERS = "/api/v1/admin/users";
    private static final String DEPTS = "/api/v1/admin/departments";

    @Autowired
    private HrDepartmentRepository departments;

    @Test
    void departmentAdminsCountAsAdmins() throws Exception {
        String admin = login("E1001");
        // 찾기
        assertThat(apiGet(admin, DEPTS + "?q=").expect(200).json.get("items")).isEmpty();
        JsonNode found = apiGet(admin, DEPTS + "?q=HW").expect(200).json.get("items");
        assertThat(found.get(0).get("code").asText()).isEqualTo("D3001");
        assertThat(found.get(0).get("admin").asBoolean()).isFalse();
        assertThat(found.get(0).get("memberCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(apiGet(login("E1002"), DEPTS + "?q=HW").expect(403));

        // 추가
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"departmentCode\":\"NOPE\",\"role\":\"ADMIN\"}").expect(404).json.get("code").asText())
                .isEqualTo("DEPARTMENT_NOT_FOUND");
        JsonNode dept = api(HttpMethod.POST, admin, USERS, "{\"departmentCode\":\"D3001\",\"role\":\"ADMIN\"}").expect(200).json;
        try {
            assertThat(dept.get("kind").asText()).isEqualTo("DEPARTMENT");
            assertThat(dept.get("name").asText()).isEqualTo("HW설계팀");
            assertThat(dept.get("roleBy").asText()).isEqualTo("김서연");
            assertThat(api(HttpMethod.POST, admin, USERS, "{\"departmentCode\":\"D3001\",\"role\":\"ADMIN\"}").expect(409).json.get("code").asText())
                    .isEqualTo("DEPARTMENT_EXISTS");
            assertThat(apiGet(admin, DEPTS + "?q=HW").expect(200).json.get("items").get(0).get("admin").asBoolean()).isTrue();

            // 목록: 부서 줄이 맨 앞, 그 부서 사람은 관리자(부서로)
            JsonNode items = apiGet(admin, USERS).expect(200).json.get("items");
            assertThat(items.get(0).get("kind").asText()).isEqualTo("DEPARTMENT");
            JsonNode lee = find(items, "employeeNo", "E1003");
            assertThat(lee.get("role").asText()).isEqualTo("ADMIN");
            assertThat(lee.get("adminVia").asText()).isEqualTo("DEPARTMENT");
            assertThat(lee.get("grant").isNull()).isTrue();
            assertThat(find(items, "employeeNo", "E1001").get("adminVia").asText()).isEqualTo("PERSON");

            // 그 부서 사람은 관리자로 로그인하고, 개인 화면에서 바꾸지 않는다
            String leeToken = login("E1003");
            apiGet(leeToken, USERS).expect(200);
            assertThat(api(HttpMethod.PATCH, admin, USERS + "/E1003", "{\"role\":\"INTERVIEWER\"}").expect(409).json.get("code").asText())
                    .isEqualTo("DEPT_ADMIN");
            assertThat(api(HttpMethod.PATCH, admin, USERS + "/E1003", "{\"role\":\"ADMIN\"}").expect(409).json.get("code").asText())
                    .isEqualTo("ALREADY_ADMIN");
            // 부서로만 관리자인 사람은 자기 부서를 빼지 못한다
            assertThat(api(HttpMethod.DELETE, leeToken, DEPTS + "/D3001", null).expect(409).json.get("code").asText()).isEqualTo("SELF_ROLE");
        } finally {
            // 빼기: 그 부서 사람은 면접위원으로 돌아간다(테스트들이 DB 를 같이 쓰므로 꼭 지운다)
            api(HttpMethod.DELETE, admin, DEPTS + "/D3001", null).expect(204);
        }
        assertThat(api(HttpMethod.DELETE, admin, DEPTS + "/D3001", null).expect(404).json.get("code").asText()).isEqualTo("DEPARTMENT_NOT_FOUND");
        JsonNode after = find(apiGet(admin, USERS).expect(200).json.get("items"), "employeeNo", "E1003");
        assertThat(after.get("role").asText()).isEqualTo("INTERVIEWER");
        assertThat(after.get("adminVia").isNull()).isTrue();
    }

    /** 사내 DEPARTMENT.DEPT_CODE 는 120바이트까지다. 권한 표의 부서코드 칸(ITV_PERM_ASGN.DEPT_CD)도 그 길이를 받는다(2026-12-19 30자에서 120자로). */
    @Test
    void aDepartmentCodeAsLongAsTheInhouseTableAllowsCanBeGranted() throws Exception {
        String admin = login("E1001");
        StringBuilder sb = new StringBuilder("LONGDEPT");
        while (sb.length() < 120) {
            sb.append('X');
        }
        String code = sb.toString();
        HrDepartment d = new HrDepartment();
        d.setDepartmentCode(code);
        d.setDepartmentName("긴코드견본부서");
        d.setSortKey("9990");
        departments.save(d);
        try {
            JsonNode dept = api(HttpMethod.POST, admin, USERS, "{\"departmentCode\":\"" + code + "\",\"role\":\"ADMIN\"}").expect(200).json;
            try {
                assertThat(dept.get("code").asText()).isEqualTo(code);
                assertThat(dept.get("name").asText()).isEqualTo("긴코드견본부서");
                assertThat(find(apiGet(admin, USERS).expect(200).json.get("items"), "code", code)).isNotNull();
            } finally {
                api(HttpMethod.DELETE, admin, DEPTS + "/" + code, null).expect(204);
            }
        } finally {
            // 테스트들이 DB 를 같이 쓰므로 넣은 부서를 꼭 지운다(DbPersonDirectoryTest 가 부서 수를 센다)
            departments.deleteById(code);
        }
    }

    private static JsonNode find(JsonNode items, String field, String value) {
        for (JsonNode item : items) {
            if (item.has(field) && value.equals(item.get(field).asText())) {
                return item;
            }
        }
        return null;
    }
}
