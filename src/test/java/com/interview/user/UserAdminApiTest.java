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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.ExpInterviewSchedule;
import com.interview.experienced.ExpInterviewScheduleInterviewer;
import com.interview.experienced.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.ExpInterviewScheduleRepository;
import com.interview.newgrad.NewGradInterviewerGroup;
import com.interview.newgrad.NewGradInterviewerGroupRepository;
import com.interview.newgrad.NewGradInterviewerSchedule;
import com.interview.newgrad.NewGradInterviewerScheduleRepository;
import com.interview.newgrad.NewGradRecruitment;
import com.interview.newgrad.NewGradRecruitmentRepository;
import com.interview.support.ApiTestSupport;

/**
 * 사용자와 권한(API 명세의 "사용자와 권한 · 내 메모" 절): 사용자 목록, 인사 정보 찾기, 관리자 추가, 역할 바꾸기, 면접위원 권한과 로그인 막기.
 * 면접위원 권한의 근거는 신입 평가위원조(NewGradGrantSource)와 경력 면접 일정(ExperiencedGrantSource)이다. 테스트가 그 줄을 repository 로 넣고 끝나면 지운다.
 * 테스트들은 DB 를 함께 쓴다. 여기서 추가한 관리자는 끝나면 지우고, 여기서 만든 면접위원은 비활성으로 돌린다.
 */
class UserAdminApiTest extends ApiTestSupport {

    private static final String USERS = "/api/v1/admin/users";
    /** 시드의 관리자(E1001) 이름. */
    private static final String ADMIN_NAME = "김서연";
    /** 견본 사람 정보(FakePersonDirectory)에만 있고 사용자는 아닌 사번. */
    private static final String HR_ONLY_1 = "E1010";
    private static final String HR_ONLY_2 = "E1011";

    @Autowired
    private UserAccountRepository userRepository;
    @Autowired
    private PermissionService permissionService;
    @Autowired
    private PermissionAssignmentRepository permissionRepository;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private NewGradInterviewerGroupRepository newGradGroupRepository;
    @Autowired
    private NewGradInterviewerScheduleRepository newGradMemberRepository;
    @Autowired
    private ExpInterviewScheduleRepository expScheduleRepository;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository expMemberRepository;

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
            permissionService.revokeAdmin(employeeNo);
        }
        for (String employeeNo : createdInterviewers) {
            userRepository.findByEmployeeNo(employeeNo).ifPresent(u -> userRepository.delete(u));
            permissionRepository.deleteAll(permissionRepository.findByEmployeeNumber(employeeNo));
        }
        // 시드의 관리자(E1001)는 처음 관리자 설정으로 개인 관리자 줄을 받는다. 테스트가 뺐으면 되돌린다
        permissionService.grantAdmin("E1001", "SYSTEM");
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
            // 필드(2026-12-06): 사번으로 가리키고 숫자 id · 담당 직무는 없다
            for (String field : new String[] { "kind", "employeeNo", "name", "department", "role", "adminVia", "hasGrant", "roleAt",
                    "roleBy", "grant", "me" }) {
                assertThat(u.has(field)).as(field).isTrue();
            }
            assertThat(u.has("id")).isFalse();
            assertThat(u.has("jobCodes")).isFalse();
            assertThat(u.get("grant").isNull()).as("관리자만 grant 가 null").isEqualTo("ADMIN".equals(role));
        }

        JsonNode me = find(items, "E1001");
        assertThat(me.get("me").asBoolean()).isTrue();
        assertThat(me.get("name").asText()).isEqualTo(ADMIN_NAME);

        // 시드의 면접위원은 권한이 있다(근거와 날짜는 다른 테스트가 넣은 일정에 따라 달라 모양만 본다): 만료일 = 마지막 면접일 + 3일
        JsonNode interviewer = find(items, "E1002");
        assertThat(interviewer.get("me").asBoolean()).isFalse();
        JsonNode grant = interviewer.get("grant");
        assertThat(grant.get("state").asText()).isIn("ACTIVE", "SOON");
        assertThat(grant.get("sources").size()).isGreaterThan(0);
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
        api(HttpMethod.PATCH, interviewer, USERS + "/E1001", "{\"role\":\"ADMIN\"}").expect(403);
        apiGet(null, USERS).expect(401);
        assertThat(permissionService.isPersonalAdmin(HR_ONLY_1)).isFalse();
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
        assertThat(exists.get("message").asText()).isEqualTo("이미 목록에 있는 면접위원입니다. 목록에서 눌러 관리자로 바꿔 주세요.");
        assertThat(apiGet(admin, USERS + "/lookup?employeeNo=E1001").expect(409).json.get("message").asText()).isEqualTo("이미 관리자입니다.");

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
        assertThat(permissionService.isPersonalAdmin(HR_ONLY_1)).isFalse();

        JsonNode added = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\" e1010\",\"role\":\"ADMIN\"}").expect(200).json;
        assertThat(added.get("employeeNo").asText()).isEqualTo("E1010");
        assertThat(added.get("name").asText()).isEqualTo("한지우");
        assertThat(added.get("department").asText()).isEqualTo("People팀");
        assertThat(added.get("role").asText()).isEqualTo("ADMIN");
        assertThat(added.get("roleBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(added.get("roleAt").asText()).isNotEmpty();
        assertThat(added.get("grant").isNull()).isTrue();
        assertThat(added.get("me").asBoolean()).isFalse();
        assertThat(added.get("hasGrant").asBoolean()).isFalse();
        assertThat(added.has("id")).isFalse();

        // 추가한 사람은 그 사번으로 로그인해 관리자 화면을 쓴다. 관리자는 맡은 면접이 없어도 막히지 않는다
        String added1 = login(HR_ONLY_1);
        assertThat(find(apiGet(added1, USERS).expect(200).json.get("items"), HR_ONLY_1).get("me").asBoolean()).isTrue();
        assertThat(api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_1 + "\",\"role\":\"ADMIN\"}").expect(409).json
                .get("code").asText()).isEqualTo("USER_EXISTS");
    }

    @Test
    void changeRoleChecksInOrderAndRecordsWhoChanged() throws Exception {
        String myId = "E1001";
        String otherId = HR_ONLY_2;
        // 목록에 없는 사람(권한 줄이 없다)은 찾지 못한다
        assertThat(api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"ADMIN\"}").expect(404).json.get("code").asText())
                .isEqualTo("USER_NOT_FOUND");
        api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_2 + "\",\"role\":\"ADMIN\"}").expect(200);

        assertThat(api(HttpMethod.PATCH, admin, USERS + "/E9999", "{\"role\":\"ADMIN\"}").expect(404).json.get("code").asText())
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

        // 관리자 → 면접위원 = 개인 관리자 줄을 뺀다. 맡은 면접이 없으니 목록에서 빠진다(listed false)
        JsonNode changed = api(HttpMethod.PATCH, admin, USERS + "/" + otherId.toLowerCase(), "{\"role\":\"INTERVIEWER\"}").expect(200).json;
        assertThat(changed.get("role").asText()).isEqualTo("INTERVIEWER");
        assertThat(changed.get("listed").asBoolean()).isFalse();
        assertThat(changed.get("roleBy").isNull()).isTrue();
        assertThat(changed.get("grant").toString()).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
        assertThat(permissionService.isPersonalAdmin(otherId)).isFalse();
        assertThat(api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"ADMIN\"}").expect(404).json.get("code").asText())
                .isEqualTo("USER_NOT_FOUND");
        // 다시 관리자 추가: 기한이 없고, 등록한 사람이 roleBy
        JsonNode back = api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + otherId + "\",\"role\":\"ADMIN\"}").expect(200).json;
        assertThat(back.get("role").asText()).isEqualTo("ADMIN");
        assertThat(back.get("roleBy").asText()).isEqualTo(ADMIN_NAME);
        assertThat(back.get("grant").isNull()).isTrue();
        // 면접 일정에 든 사람(E1002)은 관리자 권한을 빼도 면접위원으로 남는다
        JsonNode lee = api(HttpMethod.PATCH, admin, USERS + "/E1002", "{\"role\":\"ADMIN\"}").expect(200).json;
        assertThat(lee.get("adminVia").asText()).isEqualTo("PERSON");
        assertThat(lee.get("hasGrant").asBoolean()).isTrue();
        JsonNode stay = api(HttpMethod.PATCH, admin, USERS + "/E1002", "{\"role\":\"INTERVIEWER\"}").expect(200).json;
        assertThat(stay.get("listed").asBoolean()).isTrue();
        assertThat(stay.get("grant").get("state").asText()).isIn("ACTIVE", "SOON");
        assertThat(stay.get("roleBy").isNull()).as("면접위원 줄은 서버가 넣었다").isTrue();
    }

    @Test
    void lastAdminCannotBecomeInterviewer() throws Exception {
        String otherId = HR_ONLY_2;
        api(HttpMethod.POST, admin, USERS, "{\"employeeNo\":\"" + HR_ONLY_2 + "\",\"role\":\"ADMIN\"}").expect(200);
        // 하나 남은 관리자를 만든다: 시드의 관리자의 개인 관리자 줄만 지운다(이미 받은 관리자 토큰은 그대로 쓴다). 끝나면 cleanUp 이 되돌린다.
        permissionService.revokeAdmin("E1001");
        assertThat(permissionService.personalAdmins()).containsExactly(HR_ONLY_2);

        JsonNode last = api(HttpMethod.PATCH, admin, USERS + "/" + otherId, "{\"role\":\"INTERVIEWER\"}").expect(409).json;
        assertThat(last.get("code").asText()).isEqualTo("LAST_ADMIN");
        assertThat(last.get("message").asText()).isEqualTo("관리자가 한 명은 있어야 합니다.");
        assertThat(permissionService.isPersonalAdmin(HR_ONLY_2)).isTrue();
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

        // 신입: 면접일이 없는 평가위원조는 세지 않는다(NewGradGrantSource)
        String seasonId = openSeasonId();
        String groupCode = "GT" + (System.nanoTime() % 1000000L);
        NewGradInterviewerGroup group = newGradGroup(seasonId, groupCode, null);
        NewGradInterviewerSchedule member = newGradMember(seasonId, groupCode, employeeNo);
        List<String> expSchedules = new ArrayList<String>();
        try {
            assertThat(grantOf(employeeNo).get("state").asText()).isEqualTo("NONE");

            // 경력: 지운 면접 일정은 세지 않는다(ExperiencedGrantSource)
            String deletedSchedule = expSchedule(today.plusDays(30), true);
            expSchedules.add(deletedSchedule);
            expMember(deletedSchedule, employeeNo);
            assertThat(grantOf(employeeNo).get("state").asText()).isEqualTo("NONE");

            // 신입 조의 면접일이 10일 뒤: 만료일은 13일 뒤, 사용 중
            setGroupDate(group, today.plusDays(10));
            JsonNode active = grantOf(employeeNo);
            assertThat(active.get("state").asText()).isEqualTo("ACTIVE");
            assertThat(active.get("newGradLast").asText()).isEqualTo(today.plusDays(10).toString());
            assertThat(active.get("experiencedLast").isNull()).isTrue();
            assertThat(active.get("lastDate").asText()).isEqualTo(today.plusDays(10).toString());
            assertThat(active.get("expiresOn").asText()).isEqualTo(today.plusDays(13).toString());
            assertThat(active.get("daysLeft").asInt()).isEqualTo(13);
            assertThat(active.get("sources").toString()).isEqualTo("[\"NEW_GRAD_SCHEDULE\"]");

            // 면접일이 당겨지면 만료일도 줄어든다. 마지막 면접이 오늘이면 만료일까지 3일: 곧 만료
            setGroupDate(group, today);
            JsonNode soon = grantOf(employeeNo);
            assertThat(soon.get("state").asText()).isEqualTo("SOON");
            assertThat(soon.get("daysLeft").asInt()).isEqualTo(3);
            // 마지막 면접이 3일 전이면 오늘이 만료일: 아직 쓸 수 있다
            setGroupDate(group, today.minusDays(3));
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

            // 권한 줄: 받은 곳마다 하나, 끝 = 만료일 다음 날 0시, 등록아이디 SYSTEM
            List<PermissionAssignment> rows = permissionRepository.findByEmployeeNumber(employeeNo);
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).getPermissionCode()).isEqualTo("INTERVIEWER");
            assertThat(rows.get(0).getGrantSource()).isEqualTo("NEW_GRAD_SCHEDULE");
            assertThat(rows.get(0).getEndAt()).isEqualTo(today.plusDays(1).atStartOfDay());
            assertThat(rows.get(0).getCreatedBy()).isEqualTo("SYSTEM");

            // 마지막 면접이 4일 전이면 만료일이 어제: 줄이 끝나 쓸 수 없다(회수됨은 없앴다. 끝난 줄은 지운다). 로그인도 토큰 갱신도 막힌다
            setGroupDate(group, today.minusDays(4));
            JsonNode expired = devLogin(employeeNo).expect(403).json;
            assertThat(expired.get("code").asText()).isEqualTo("GRANT_NONE");
            assertThat(api(HttpMethod.POST, null, "/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}").expect(403).json
                    .get("code").asText()).isEqualTo("GRANT_NONE");
            assertThat(grantOf(employeeNo).toString()).isEqualTo("{\"sources\":[],\"state\":\"NONE\"}");
            // 끝난 줄 지우기: 줄이 없어진다. 같은 지난 일정으로 다시 맞춰도 줄을 다시 만들지 않는다
            assertThat(permissionService.deleteExpired()).isGreaterThanOrEqualTo(1);
            assertThat(permissionRepository.findByEmployeeNumber(employeeNo)).isEmpty();
            assertThat(grantOf(employeeNo).get("state").asText()).isEqualTo("NONE");
            assertThat(permissionRepository.findByEmployeeNumber(employeeNo)).isEmpty();

            // 경력 면접 일정에 새로 들어가면 경력 줄이 생긴다. 신입 조가 다시 앞으로 오면 신입 줄도 다시 생기고, 늦은 쪽까지 쓴다
            String expSchedule = expSchedule(today.plusDays(1), false);
            expSchedules.add(expSchedule);
            expMember(expSchedule, employeeNo);
            JsonNode onlyExp = devLogin(employeeNo).expect(200).json.get("user").get("grant");
            assertThat(onlyExp.get("state").asText()).isEqualTo("ACTIVE");
            assertThat(onlyExp.get("sources").toString()).isEqualTo("[\"EXPERIENCED_SCHEDULE\"]");
            assertThat(onlyExp.get("newGradLast").isNull()).isTrue();
            setGroupDate(group, today);
            JsonNode both = devLogin(employeeNo).expect(200).json.get("user").get("grant");
            assertThat(both.get("sources").toString()).isEqualTo("[\"NEW_GRAD_SCHEDULE\",\"EXPERIENCED_SCHEDULE\"]");
            assertThat(both.get("newGradLast").asText()).isEqualTo(today.toString());
            assertThat(both.get("experiencedLast").asText()).isEqualTo(today.plusDays(1).toString());
            assertThat(both.get("lastDate").asText()).isEqualTo(today.plusDays(1).toString());
            assertThat(both.get("expiresOn").asText()).isEqualTo(today.plusDays(4).toString());
            assertThat(permissionRepository.findByEmployeeNumber(employeeNo)).hasSize(2);

            // 일정에서 모두 빠진 사람은 앞서 받은 만료일을 그대로 둔다
            newGradMemberRepository.deleteById(member.getId()); // 저장한 엔티티는 새 줄 표시(fresh)가 남아 delete 가 무시된다
            member = null;
            removeExpMembers(expSchedule);
            JsonNode kept = grantOf(employeeNo);
            assertThat(kept.get("expiresOn").asText()).isEqualTo(today.plusDays(4).toString());
            assertThat(kept.get("state").asText()).isEqualTo("ACTIVE");
        } finally {
            // 다른 테스트가 일정 · 권한을 셀 때 섞이지 않게 넣은 줄을 지운다
            if (member != null) {
                newGradMemberRepository.deleteById(member.getId()); // 저장한 엔티티는 새 줄 표시(fresh)가 남아 delete 가 무시된다
            }
            newGradGroupRepository.deleteById(group.getId());
            for (String interviewId : expSchedules) {
                removeExpMembers(interviewId);
                expScheduleRepository.deleteById(interviewId);
            }
        }
    }

    // ---- 도우미 ----

    /**
     * 새 면접위원(맡은 면접 없음)을 만들고 사번을 돌려준다. 로그인은 사내 사람 정보에 있는 사번만 받으므로
     * 테스트 전용 견본 사람 T9101 을 쓴다(끝나면 cleanUp 이 사용자 줄과 권한 줄을 지운다).
     */
    private String newInterviewer(String name) {
        String employeeNo = "T9101";
        UserAccount u = new UserAccount();
        u.setEmployeeNo(employeeNo);
        u.setName(name);
        u.setDepartment("가상부서");
        u.setRole(UserRole.INTERVIEWER);
        userRepository.save(u);
        createdInterviewers.add(employeeNo);
        return employeeNo;
    }

    /** 마감하지 않은 신입 채용 시즌 하나(서버가 뜰 때 기본 시즌을 만들어 둔다). 권한의 근거는 이런 시즌의 조만 읽는다. */
    private String openSeasonId() {
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!season.isClosed()) {
                return season.getId();
            }
        }
        throw new AssertionError("마감하지 않은 신입 채용 시즌이 없다");
    }

    private NewGradInterviewerGroup newGradGroup(String seasonId, String groupCode, LocalDate date) {
        NewGradInterviewerGroup g = new NewGradInterviewerGroup();
        g.setRecruitmentId(seasonId);
        g.setInterviewKindCode("JOB");
        g.setGroupCode(groupCode);
        g.setInterviewAt(date == null ? null : date.atStartOfDay());
        g.stamp(AuditedRow.SYSTEM, Times.now());
        g.setFresh(true);
        return newGradGroupRepository.save(g);
    }

    private void setGroupDate(NewGradInterviewerGroup group, LocalDate date) {
        NewGradInterviewerGroup g = newGradGroupRepository.findById(group.getId()).get();
        g.setInterviewAt(date.atStartOfDay());
        g.touch(AuditedRow.SYSTEM, Times.now());
        newGradGroupRepository.save(g);
    }

    private NewGradInterviewerSchedule newGradMember(String seasonId, String groupCode, String employeeNo) {
        NewGradInterviewerSchedule m = new NewGradInterviewerSchedule();
        m.setRecruitmentId(seasonId);
        m.setInterviewKindCode("JOB");
        m.setGroupCode(groupCode);
        m.setEmployeeNumber(employeeNo);
        m.stamp(AuditedRow.SYSTEM, Times.now());
        m.setFresh(true);
        return newGradMemberRepository.save(m);
    }

    /** 경력 면접 일정 한 줄(그날 10시)을 넣고 면접 키를 돌려준다. 지원자 · 에이전트는 맞추지 못한 일정으로 둔다(질문 만들기가 집지 않는다). */
    private String expSchedule(LocalDate date, boolean deleted) {
        ExpInterviewSchedule s = new ExpInterviewSchedule();
        s.setScheduleNumber("GT-" + System.nanoTime());
        s.setApplicantNumber("GT-NONE");
        s.setInterviewKindCode("JOB");
        s.setStartAt(date.atTime(10, 0));
        s.setMatchStatus(ExpInterviewSchedule.NO_APPLICANT);
        s.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            s.remove(AuditedRow.SYSTEM, Times.now());
        }
        return expScheduleRepository.save(s).getInterviewId();
    }

    private void expMember(String interviewId, String employeeNo) {
        ExpInterviewScheduleInterviewer m = new ExpInterviewScheduleInterviewer();
        m.setInterviewId(interviewId);
        m.setEmployeeNumber(employeeNo);
        m.stamp(AuditedRow.SYSTEM, Times.now());
        m.setFresh(true);
        expMemberRepository.save(m);
    }

    private void removeExpMembers(String interviewId) {
        for (ExpInterviewScheduleInterviewer m : expMemberRepository.findAll()) {
            if (m.getInterviewId().equals(interviewId)) {
                expMemberRepository.delete(m);
            }
        }
    }

    /**
     * 사용자 목록(읽을 때 권한을 다시 맞춘다)에서 본 그 사람의 grant. 쓸 수 있는 권한 줄이 없는 면접위원은 목록에 나오지 않으므로
     * 그때는 없음({ sources: [], state: NONE })으로 본다.
     */
    private JsonNode grantOf(String employeeNo) throws Exception {
        for (JsonNode u : apiGet(admin, USERS).expect(200).json.get("items")) {
            if (u.has("employeeNo") && employeeNo.equals(u.get("employeeNo").asText())) {
                return u.get("grant");
            }
        }
        return objectMapper.readTree("{\"sources\":[],\"state\":\"NONE\"}");
    }

    private Result devLogin(String employeeNo) throws Exception {
        return api(HttpMethod.POST, null, "/api/v1/auth/dev-login", "{\"employeeNo\":\"" + employeeNo + "\"}");
    }

    private static JsonNode find(JsonNode items, String employeeNo) {
        for (JsonNode u : items) {
            if (u.has("employeeNo") && employeeNo.equals(u.get("employeeNo").asText())) {
                return u;
            }
        }
        throw new AssertionError("목록에 없는 사번: " + employeeNo);
    }
}
