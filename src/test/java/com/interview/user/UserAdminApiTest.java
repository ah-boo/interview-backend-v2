package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.candidate.Candidate;
import com.interview.common.Times;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 사용자와 권한(API 명세의 "사용자와 권한 · 내 메모" 절): 사용자 목록, 인사 정보 찾기, 관리자 추가, 역할 바꾸기, 면접위원 권한과 로그인 막기.
 * 테스트들은 DB 를 함께 쓴다. 여기서 추가한 관리자는 끝나면 지우고, 여기서 만든 면접위원(면접에 배정돼 지울 수 없다)은 비활성으로 돌린다.
 */
class UserAdminApiTest extends FixtureTestSupport {

    private static final String USERS = "/api/v1/admin/users";
    /** 시드의 관리자(E1001) 이름. */
    private static final String ADMIN_NAME = "김서연";
    /** 가짜 인사 정보(FakeHrDirectory)에만 있는 사번. */
    private static final String HR_ONLY_1 = "E1010";
    private static final String HR_ONLY_2 = "E1011";

    private String admin;
    private final List<String> createdInterviewers = new ArrayList<String>();

    @BeforeEach
    void setUp() throws Exception {
        admin = login("E1001");
    }

    @AfterEach
    void cleanUp() {
        for (String employeeNo : new String[] { HR_ONLY_1, HR_ONLY_2 }) {
            userRepository.findByEmployeeNo(employeeNo).ifPresent(u -> userRepository.delete(u));
        }
        for (String employeeNo : createdInterviewers) {
            UserAccount u = userRepository.findByEmployeeNo(employeeNo).get();
            u.setActive(false);
            userRepository.save(u);
        }
        UserAccount seedAdmin = userRepository.findByEmployeeNo("E1001").get();
        if (seedAdmin.getRole() != UserRole.ADMIN) {
            seedAdmin.setRole(UserRole.ADMIN);
            userRepository.save(seedAdmin);
        }
    }

    @Test
    void listPutsAdminsFirstThenInterviewersByNameWithGrant() throws Exception {
        JsonNode items = apiGet(admin, USERS).expect(200).json.get("items");

        Collator korean = Collator.getInstance(Locale.KOREAN);
        boolean interviewerSeen = false;
        String previousName = null;
        String previousRole = null;
        for (JsonNode u : items) {
            String role = u.get("role").asText();
            if ("INTERVIEWER".equals(role)) {
                interviewerSeen = true;
            } else {
                assertThat(interviewerSeen).as("관리자가 면접위원보다 먼저").isFalse();
            }
            if (role.equals(previousRole)) {
                assertThat(korean.compare(previousName, u.get("name").asText())).as("이름 순").isLessThanOrEqualTo(0);
            }
            previousRole = role;
            previousName = u.get("name").asText();
            // 필드: 기존 사용자 필드 + roleAt, roleBy, grant, me
            for (String field : new String[] { "id", "employeeNo", "name", "department", "role", "jobCodes", "roleAt", "roleBy",
                    "grant", "me" }) {
                assertThat(u.has(field)).as(field).isTrue();
            }
            assertThat(u.get("grant").isNull()).as("관리자만 grant 가 null").isEqualTo("ADMIN".equals(role));
        }

        JsonNode me = find(items, "E1001");
        assertThat(me.get("me").asBoolean()).isTrue();
        assertThat(me.get("name").asText()).isEqualTo(ADMIN_NAME);

        // 시드의 면접위원은 오늘 · 내일 면접을 맡고 있다: 권한이 있고 만료일 = 마지막 면접일 + 3일
        JsonNode interviewer = find(items, "E1002");
        assertThat(interviewer.get("me").asBoolean()).isFalse();
        JsonNode grant = interviewer.get("grant");
        assertThat(grant.get("state").asText()).isIn("ACTIVE", "SOON");
        assertThat(grant.get("sources").toString()).isEqualTo("[\"NEW_GRAD\",\"EXPERIENCED\"]");
        LocalDate lastDate = LocalDate.parse(grant.get("lastDate").asText());
        assertThat(grant.get("expiresOn").asText()).isEqualTo(lastDate.plusDays(3).toString());
        assertThat(grant.get("daysLeft").asInt()).isEqualTo((int) (lastDate.plusDays(3).toEpochDay() - Times.today().toEpochDay()));
    }

    @Test
    void interviewerCannotUseAdminUsers() throws Exception {
        String interviewer = login("E1002");
        assertThat(apiGet(interviewer, USERS).expect(403).json.get("code").asText()).isEqualTo("FORBIDDEN");
        apiGet(interviewer, USERS + "/lookup?employeeNo=" + HR_ONLY_1).expect(403);
        api(HttpMethod.POST, interviewer, USERS, "{\"employeeNo\":\"" + HR_ONLY_1 + "\",\"role\":\"ADMIN\"}").expect(403);
        api(HttpMethod.PATCH, interviewer, USERS + "/1", "{\"role\":\"ADMIN\"}").expect(403);
        apiGet(null, USERS).expect(401);
        assertThat(userRepository.findByEmployeeNo(HR_ONLY_1).isPresent()).isFalse();
    }

    @Test
    void lookupFindsPersonInHrOrFails() throws Exception {
        // 사번은 앞뒤 공백을 떼고 대소문자를 가리지 않는다
        JsonNode found = apiGet(admin, USERS + "/lookup?employeeNo= e1010 ").expect(200).json;
        assertThat(found.get("employeeNo").asText()).isEqualTo("E1010");
        assertThat(found.get("name").asText()).isEqualTo("한지우");
        assertThat(found.get("department").asText()).isEqualTo("People팀");

        JsonNode exists = apiGet(admin, USERS + "/lookup?employeeNo=e1002").expect(409).json;
        assertThat(exists.get("code").asText()).isEqualTo("USER_EXISTS");
        assertThat(exists.get("message").asText()).isEqualTo("이미 등록된 사용자입니다.");

        JsonNode missing = apiGet(admin, USERS + "/lookup?employeeNo=E9999").expect(404).json;
        assertThat(missing.get("code").asText()).isEqualTo("HR_NOT_FOUND");
        assertThat(missing.get("message").asText()).isEqualTo("인사 정보에서 찾을 수 없는 사번입니다.");
        assertThat(apiGet(admin, USERS + "/lookup").expect(404).json.get("code").asText()).isEqualTo("HR_NOT_FOUND");
    }

    @Test
    void addCreatesAdminOnly() throws Exception {
        // 검사 순서: 이미 있는 사번 → 인사 정보에 없는 사번 → 역할
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"E1002\",\"role\":\"INTERVIEWER\"}").expect(409).json.get("code")
                .asText()).isEqualTo("USER_EXISTS");
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"E9999\",\"role\":\"INTERVIEWER\"}").expect(404).json.get("code")
                .asText()).isEqualTo("HR_NOT_FOUND");
        JsonNode invalid = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_1 + "\",\"role\":\"INTERVIEWER\"}")
                .expect(400).json;
        assertThat(invalid.get("code").asText()).isEqualTo("ROLE_INVALID");
        assertThat(invalid.get("message").asText()).isEqualTo("면접위원은 면접 일정이 들어오면 저절로 추가됩니다. 여기서는 관리자만 추가합니다.");
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_1 + "\"}").expect(400).json.get("code").asText())
                .isEqualTo("ROLE_INVALID");
        assertThat(userRepository.findByEmployeeNo(HR_ONLY_1).isPresent()).isFalse();

        JsonNode added = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\" e1010\",\"role\":\"ADMIN\"}").expect(200).json;
        assertThat(added.get("employeeNo").asText()).isEqualTo("E1010");
        assertThat(added.get("name").asText()).isEqualTo("한지우");
        assertThat(added.get("department").asText()).isEqualTo("People팀");
        assertThat(added.get("role").asText()).isEqualTo("ADMIN");
        assertThat(added.get("roleBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(added.get("roleAt").asText()).isNotEmpty();
        assertThat(added.get("grant").isNull()).isTrue();
        assertThat(added.get("me").asBoolean()).isFalse();

        // 추가한 사람은 그 사번으로 로그인해 관리자 화면을 쓴다. 관리자는 맡은 면접이 없어도 막히지 않는다
        String added1 = login(HR_ONLY_1);
        assertThat(find(apiGet(added1, USERS).expect(200).json.get("items"), HR_ONLY_1).get("me").asBoolean()).isTrue();
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_1 + "\",\"role\":\"ADMIN\"}").expect(409).json
                .get("code").asText()).isEqualTo("USER_EXISTS");
    }

    @Test
    void changeRoleChecksInOrderAndRecordsWhoChanged() throws Exception {
        long myId = userRepository.findByEmployeeNo("E1001").get().getId();
        long otherId = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_2 + "\",\"role\":\"ADMIN\"}").expect(200).json
                .get("id").asLong();

        assertThat(api(HttpMethod.PATCH, admin, USERS + "/999999999", "{\"role\":\"ADMIN\"}").expect(404).json.get("code").asText())
                .isEqualTo("USER_NOT_FOUND");
        JsonNode invalid = api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"OWNER\"}").expect(400).json;
        assertThat(invalid.get("code").asText()).isEqualTo("ROLE_INVALID");
        assertThat(invalid.get("message").asText()).isEqualTo("역할을 골라 주세요.");
        api(HttpMethod.PATCH, admin, USERS + "/" + otherId, null).expect(400);

        JsonNode self = api(HttpMethod.PATCH, admin, USERS + "/" + myId, "{\"role\":\"INTERVIEWER\"}").expect(409).json;
        assertThat(self.get("code").asText()).isEqualTo("SELF_ROLE");
        assertThat(self.get("message").asText()).isEqualTo("내 역할은 스스로 바꿀 수 없습니다. 다른 관리자에게 요청해 주세요.");
        // 본인 검사가 역할 검사보다 뒤다
        assertThat(api(HttpMethod.PATCH, admin, USERS + "/" + myId, "{\"role\":\"OWNER\"}").expect(400).json.get("code").asText())
                .isEqualTo("ROLE_INVALID");

        // 관리자 → 면접위원: 맡은 면접이 없으니 "맡은 면접 없음"
        JsonNode changed = api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"INTERVIEWER\"}").expect(200).json;
        assertThat(changed.get("role").asText()).isEqualTo("INTERVIEWER");
        assertThat(changed.get("roleBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(changed.get("grant").toString()).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
        // 면접위원 → 관리자: 기한이 없어진다
        JsonNode back = api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"ADMIN\"}").expect(200).json;
        assertThat(back.get("role").asText()).isEqualTo("ADMIN");
        assertThat(back.get("grant").isNull()).isTrue();
    }

    @Test
    void lastAdminCannotBecomeInterviewer() throws Exception {
        long otherId = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_2 + "\",\"role\":\"ADMIN\"}").expect(200).json
                .get("id").asLong();
        // 하나 남은 관리자를 만든다: 시드의 관리자를 DB 에서만 면접위원으로 돌린다(이미 받은 관리자 토큰은 그대로 쓴다). 끝나면 cleanUp 이 되돌린다.
        UserAccount seedAdmin = userRepository.findByEmployeeNo("E1001").get();
        seedAdmin.setRole(UserRole.INTERVIEWER);
        userRepository.save(seedAdmin);
        assertThat(userRepository.countByRoleAndActiveTrue(UserRole.ADMIN)).isEqualTo(1L);

        JsonNode last = api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"INTERVIEWER\"}").expect(409).json;
        assertThat(last.get("code").asText()).isEqualTo("LAST_ADMIN");
        assertThat(last.get("message").asText()).isEqualTo("관리자가 한 명은 있어야 합니다.");
        assertThat(userRepository.findById(otherId).get().getRole()).isEqualTo(UserRole.ADMIN);
        // 같은 역할로 "바꾸는" 것은 막지 않는다
        api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"ADMIN\"}").expect(200);
    }

    @Test
    void grantFollowsLastInterviewDateAndBlocksLogin() throws Exception {
        String employeeNo = newInterviewer("권한면접위원");
        LocalDate today = Times.today();

        // 맡은 면접이 없다: NONE, 로그인 403 GRANT_NONE
        assertThat(grantOf(employeeNo).toString()).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
        JsonNode none = devLogin(employeeNo).expect(403).json;
        assertThat(none.get("code").asText()).isEqualTo("GRANT_NONE");
        assertThat(none.get("message").asText()).isEqualTo("맡은 면접이 없어 면접위원 권한이 없습니다. 면접 일정에 들어가면 권한이 생깁니다.");

        // 일정이 없는 면접, 취소된 면접은 세지 않는다
        long newGrad = newRecruitment(admin, Track.NEW_GRAD, "권한신입직무");
        Candidate c1 = newCandidate(newGrad, Track.NEW_GRAD, "GR-1", "권한신입직무", null);
        long first = newInterview(admin, c1.getId(), "JOB", employeeNo);
        assertThat(grantOf(employeeNo).get("state").asText()).isEqualTo("NONE");
        long canceled = newInterview(admin, c1.getId(), "PERSONALITY", employeeNo);
        schedule(canceled, today.plusDays(30));
        api(HttpMethod.PATCH, admin, "/api/v1/interviews/" + canceled, "{\"status\":\"CANCELED\"}").expect(200);
        assertThat(grantOf(employeeNo).get("state").asText()).isEqualTo("NONE");

        // 마지막 면접이 10일 뒤: 만료일은 13일 뒤, 사용 중
        schedule(first, today.plusDays(10));
        JsonNode active = grantOf(employeeNo);
        assertThat(active.get("state").asText()).isEqualTo("ACTIVE");
        assertThat(active.get("newGradLast").asText()).isEqualTo(today.plusDays(10).toString());
        assertThat(active.get("experiencedLast").isNull()).isTrue();
        assertThat(active.get("lastDate").asText()).isEqualTo(today.plusDays(10).toString());
        assertThat(active.get("expiresOn").asText()).isEqualTo(today.plusDays(13).toString());
        assertThat(active.get("daysLeft").asInt()).isEqualTo(13);
        assertThat(active.get("sources").toString()).isEqualTo("[\"NEW_GRAD\"]");

        // 일정이 당겨지면 만료일도 줄어든다. 마지막 면접이 오늘이면 만료일까지 3일: 곧 만료
        schedule(first, today);
        JsonNode soon = grantOf(employeeNo);
        assertThat(soon.get("state").asText()).isEqualTo("SOON");
        assertThat(soon.get("daysLeft").asInt()).isEqualTo(3);
        // 마지막 면접이 3일 전이면 오늘이 만료일: 아직 쓸 수 있다
        schedule(first, today.minusDays(3));
        assertThat(grantOf(employeeNo).get("daysLeft").asInt()).isEqualTo(0);
        JsonNode loggedIn = devLogin(employeeNo).expect(200).json;
        assertThat(loggedIn.get("user").get("grant").get("state").asText()).isEqualTo("SOON");
        assertThat(loggedIn.get("user").get("grant").get("expiresOn").asText()).isEqualTo(today.toString());
        assertThat(loggedIn.get("user").has("roleAt")).isTrue();
        assertThat(loggedIn.get("user").has("roleBy")).isTrue();
        assertThat(loggedIn.get("user").has("me")).isFalse();
        String refreshToken = loggedIn.get("refreshToken").asText();
        JsonNode meView = apiGet(loggedIn.get("accessToken").asText(), "/api/v1/me").expect(200).json;
        assertThat(meView.get("employeeNo").asText()).isEqualTo(employeeNo);
        assertThat(meView.get("grant").get("state").asText()).isEqualTo("SOON");

        // 마지막 면접이 4일 전이면 만료일이 어제: 회수됨. 로그인도 토큰 갱신도 막힌다(사용자 화면을 열지 않아도 로그인 때 일정으로 다시 맞춘다)
        schedule(first, today.minusDays(4));
        JsonNode expired = devLogin(employeeNo).expect(403).json;
        assertThat(expired.get("code").asText()).isEqualTo("GRANT_EXPIRED");
        assertThat(expired.get("message").asText())
                .isEqualTo("면접위원 권한이 " + GrantService.dayText(today.minusDays(1)) + "에 끝났습니다. 관리자에게 문의해 주세요.");
        assertThat(api(HttpMethod.POST, null, "/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}").expect(403).json
                .get("code").asText()).isEqualTo("GRANT_EXPIRED");
        JsonNode revoked = grantOf(employeeNo);
        assertThat(revoked.get("state").asText()).isEqualTo("REVOKED");
        assertThat(revoked.get("daysLeft").asInt()).isEqualTo(-1);

        // 경력 면접을 새로 맡으면 신입 · 경력을 합쳐 가장 늦은 날로 다시 정한다
        long experienced = newRecruitment(admin, Track.EXPERIENCED, "권한경력직무");
        Candidate c2 = newCandidate(experienced, Track.EXPERIENCED, "GR-2", "권한경력직무", null);
        long second = newInterview(admin, c2.getId(), "JOB", employeeNo);
        schedule(second, today.plusDays(1));
        JsonNode both = devLogin(employeeNo).expect(200).json.get("user").get("grant");
        assertThat(both.get("state").asText()).isEqualTo("ACTIVE");
        assertThat(both.get("sources").toString()).isEqualTo("[\"NEW_GRAD\",\"EXPERIENCED\"]");
        assertThat(both.get("newGradLast").asText()).isEqualTo(today.minusDays(4).toString());
        assertThat(both.get("experiencedLast").asText()).isEqualTo(today.plusDays(1).toString());
        assertThat(both.get("lastDate").asText()).isEqualTo(today.plusDays(1).toString());
        assertThat(both.get("expiresOn").asText()).isEqualTo(today.plusDays(4).toString());

        // 면접에서 모두 빠진 사람은 앞서 받은 만료일을 그대로 둔다
        long otherId = userRepository.findByEmployeeNo("E1002").get().getId();
        api(HttpMethod.PUT, admin, "/api/v1/interviews/" + first + "/interviewers", "{\"interviewerIds\":[" + otherId + "]}").expect(200);
        api(HttpMethod.PUT, admin, "/api/v1/interviews/" + second + "/interviewers", "{\"interviewerIds\":[" + otherId + "]}")
                .expect(200);
        JsonNode kept = grantOf(employeeNo);
        assertThat(kept.get("expiresOn").asText()).isEqualTo(today.plusDays(4).toString());
        assertThat(kept.get("state").asText()).isEqualTo("ACTIVE");
    }

    // ---- 도우미 ----

    /** 새 면접위원(맡은 면접 없음)을 만들고 사번을 돌려준다. */
    private String newInterviewer(String name) {
        String employeeNo = "GT" + (System.nanoTime() % 100000000L);
        UserAccount u = new UserAccount();
        u.setEmployeeNo(employeeNo);
        u.setName(name);
        u.setDepartment("가상부서");
        u.setRole(UserRole.INTERVIEWER);
        userRepository.save(u);
        createdInterviewers.add(employeeNo);
        return employeeNo;
    }

    /** 면접 일정을 그날 10시로 정한다. */
    private void schedule(long interviewId, LocalDate date) throws Exception {
        String at = Times.toOffset(date.atTime(10, 0)).toString();
        api(HttpMethod.PATCH, admin, "/api/v1/interviews/" + interviewId, "{\"scheduledAt\":\"" + at + "\"}").expect(200);
    }

    /** 사용자 목록(읽을 때 권한을 다시 맞춘다)에서 본 그 사람의 grant. */
    private JsonNode grantOf(String employeeNo) throws Exception {
        return find(apiGet(admin, USERS).expect(200).json.get("items"), employeeNo).get("grant");
    }

    private Result devLogin(String employeeNo) throws Exception {
        return api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"" + employeeNo + "\"}");
    }

    private static JsonNode find(JsonNode items, String employeeNo) {
        for (JsonNode u : items) {
            if (employeeNo.equals(u.get("employeeNo").asText())) {
                return u;
            }
        }
        throw new AssertionError("목록에 없는 사번: " + employeeNo);
    }
}
