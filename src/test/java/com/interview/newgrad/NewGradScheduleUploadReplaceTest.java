package com.interview.newgrad;

import com.fasterxml.jackson.databind.node.ObjectNode;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroupKey;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.entity.NewGradInterviewerScheduleKey;
import com.interview.newgrad.schedule.repository.NewGradInterviewerGroupRepository;
import com.interview.newgrad.schedule.repository.NewGradInterviewerScheduleRepository;
import com.interview.newgrad.schedule.service.NewGradScheduleStore;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 신입 면접 일정 파일(지원자 일정, 면접위원) 올리기.
 * - 2026-12-21 사용자 결정: 같은 면접 종류의 파일 여러 개(면접 차수마다 따로 온 파일)를 한 번에 받아 합쳐 넣고,
 *   다시 올리면 파일에 든 조만 바뀐다(파일에 없는 조는 그대로). 그 전(2026-12-14)에는 그 면접 종류 · 그 파일의 줄 전체가 바뀌었다.
 * 올린 파일은 종류마다 하나라 다른 테스트와 같은 줄을 본다. 그래서 테스트마다 시작할 때 이 테스트가 올리는 세 종류(기본사항, 일정 두 가지)의
 * 저장된 줄을 따로 들어 두고 비운 뒤, 끝날 때 들어 둔 것으로 되돌린다(NewGradUploadReplaceTest 와 같은 방식).
 */
class NewGradScheduleUploadReplaceTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";
    private static final String[] BASIC = { "접수번호", "이름", "유형" };
    private static final String[] APPLICANTS = { "접수번호", "이름", "평가위원조", "평가조", "면접일자" };
    private static final String[] MEMBERS = { "평가위원조", "평가위원번호", "녹스아이디", "이름" };

    private String day;

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private NewGradInterviewerScheduleRepository memberRepository;
    @Autowired
    private NewGradInterviewerGroupRepository groupRepository;
    @Autowired
    private NewGradScheduleStore scheduleStore;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideStoredFiles() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
        day = Times.today().plusDays(6).toString();
    }

    @AfterEach
    void putStoredFilesBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    /**
     * 면접위원은 녹스아이디로 가리키고(2026-12-18) 사번 열은 읽지 않는다. 계정은 사내 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19 사용자 규칙):
     * 파일의 글자가 아니라 USERS 의 값으로 저장하고, 재직 · 휴직자 가운데 없는 녹스아이디가 있으면 파일을 받지 않는다(자르지도 않는다).
     */
    @Test
    void interviewerIdsAreStoredAsUsersHasThemAndUnknownOnesRejectTheFile() throws Exception {
        String admin = login("E1001");
        uploadTo(admin, BASE + "/schedule-files", "면접위원.xlsx", sheet(new String[] { "평가위원조", "녹스아이디", "사번", "이름" },
                new String[][] { { "KX1", "e1004", "12345678", "소문자" }, { "KX1", " E1004 ", "12345678", "같은 사람" }, { "KX1", "t9103", "", "휴직자" } }),
                "kind", "INTERVIEWER").expect(200);
        List<String> stored = new ArrayList<String>();
        for (NewGradInterviewerSchedule m : memberRepository.findAll()) {
            if ("KX1".equals(m.getGroupCode())) {
                stored.add(m.getUserId());
            }
            assertThat(m.getUserId()).isNotEqualTo("12345678");
        }
        assertThat(stored).as("USERS 의 값으로, 같은 사람은 한 번만. 휴직자는 재직처럼 받는다").containsExactlyInAnyOrder("E1004", "T9103");

        StringBuilder id = new StringBuilder("K");
        while (id.length() < 60) {
            id.append('x');
        }
        JsonNode refused = uploadTo(admin, BASE + "/schedule-files", "면접위원.xlsx", sheet(new String[] { "평가위원조", "녹스아이디", "사번", "이름" },
                new String[][] { { "KX2", "E1005", "", "있는 사람" }, { "KX2", id.toString(), "12345678", "긴아이디" }, { "KX2", "T9104", "", "퇴직자" } }),
                "kind", "INTERVIEWER").expect(400).json;
        assertThat(refused.get("code").asText()).isEqualTo("KNOX_ID_NOT_FOUND");
        assertThat(refused.get("message").asText()).contains("2건").contains("3행 " + id).contains("4행 T9104");
        for (NewGradInterviewerSchedule m : memberRepository.findAll()) {
            assertThat(m.getGroupCode()).as("받지 않은 파일은 아무것도 저장하지 않는다").isNotEqualTo("KX2");
        }
    }

    /**
     * 2026-12-21 사용자 결정: 다른 부분에 넣은 파일(지원자 일정 부분에 면접위원 파일 등)은 창에서 미리 경고하지 않고, 서버가 첫 줄의 열 이름을 보고 알린다.
     * 어느 양식도 아니면 본래 오류(HEADER_MISSING)다. 여러 파일에서 한 조의 면접일이 섞이면 어느 파일 · 어느 줄끼리 다른지 적는다.
     */
    @Test
    void fileOfTheOtherKindAndMixedDatesAcrossFilesAreExplained() throws Exception {
        String admin = login("E1001");
        Map<String, byte[]> members = new LinkedHashMap<String, byte[]>();
        members.put("65_직무_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "WK1", "1", "E1002", "박준호" } }));
        JsonNode asSeats = uploadFilesTo(admin, BASE + "/schedule-files", members, "kind", "APPLICANT", "interviewType", "JOB").expect(400).json;
        assertThat(asSeats.get("code").asText()).isEqualTo("SCHEDULE_FILE_WRONG_KIND");
        assertThat(asSeats.get("message").asText()).contains("65_직무_면접위원.xlsx").contains("면접위원 부분에 넣어 주세요");

        Map<String, byte[]> seats = new LinkedHashMap<String, byte[]>();
        seats.put("65_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1001", "공채하나", "WK2", "1", day } }));
        JsonNode asMembers = uploadFilesTo(admin, BASE + "/schedule-files", seats, "kind", "INTERVIEWER", "interviewType", "PERSONALITY").expect(400).json;
        assertThat(asMembers.get("code").asText()).isEqualTo("SCHEDULE_FILE_WRONG_KIND");
        assertThat(asMembers.get("message").asText()).contains("65_인성_지원자.xlsx").contains("지원자 일정 부분에 넣어 주세요");

        Map<String, byte[]> neither = new LinkedHashMap<String, byte[]>();
        neither.put("명단.xlsx", sheet(new String[] { "이름", "메모" }, new String[][] { { "누구", "없음" } }));
        assertThat(uploadFilesTo(admin, BASE + "/schedule-files", neither, "kind", "APPLICANT").expect(400).json.get("code").asText())
                .as("어느 양식도 아니면 본래 오류").isEqualTo("HEADER_MISSING");

        String other = Times.today().plusDays(7).toString();
        Map<String, byte[]> twoDays = new LinkedHashMap<String, byte[]>();
        twoDays.put("65_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1001", "공채하나", "WK3", "1", day } }));
        twoDays.put("66_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1002", "공채둘", "WK3", "2", other } }));
        JsonNode mixed = uploadFilesTo(admin, BASE + "/schedule-files", twoDays, "kind", "APPLICANT").expect(400).json;
        assertThat(mixed.get("code").asText()).isEqualTo("SCHEDULE_GROUP_DATE_MIXED");
        assertThat(mixed.get("message").asText()).contains("WK3(65_인성_지원자.xlsx 2행 " + day + ", 66_인성_지원자.xlsx 2행 " + other + ")");
        assertThat(group(admin, "WK3")).as("받지 않은 요청은 아무것도 넣지 않는다").isNull();
    }

    /**
     * 2026-12-22 PR 검토 뒤 사용자 결정:
     * - 같은 접수번호가 여러 파일에 나오면 받지 않고 어느 파일 · 어느 줄인지 알린다(받으면 뒤 파일의 조로 조용히 들어간다).
     * - 면접일이 지난 조는 늘 그대로 둔다: 지원자 일정만 올린 채 면접일이 지난 조에 나중에 면접위원 파일을 올려도 사람이 더해지지 않는다.
     */
    @Test
    void duplicateApplicantsAcrossFilesAreRejectedAndPastGroupsNeverChange() throws Exception {
        String admin = login("E1001");
        Map<String, byte[]> seats = new LinkedHashMap<String, byte[]>();
        seats.put("65_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1001", "공채하나", "DA1", "1", day } }));
        seats.put("66_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1002", "공채둘", "DB1", "1", day }, { "SY-1001", "공채하나", "DB1", "2", day } }));
        JsonNode twice = uploadFilesTo(admin, BASE + "/schedule-files", seats, "kind", "APPLICANT").expect(400).json;
        assertThat(twice.get("code").asText()).isEqualTo("DUPLICATE_IN_FILE");
        assertThat(twice.get("message").asText()).contains("SY-1001(65_인성_지원자.xlsx 2행, 66_인성_지원자.xlsx 3행)");
        assertThat(group(admin, "DA1")).as("받지 않은 요청은 아무것도 넣지 않는다").isNull();

        // 지원자 일정만 올린 조 PZ1 의 면접일이 지났다. 그 뒤 PZ1 이 든 면접위원 파일을 올려도 PZ1 은 그대로이고, 다른 조(PZ2)만 들어간다
        String past = Times.today().minusDays(2).toString();
        upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-1001", "공채하나", "PZ1", "1", past } }).expect(200);
        JsonNode members = upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "PZ1", "1", "E1002", "박준호" }, { "PZ2", "1", "E1003", "이하린" } }).expect(200).json;
        assertThat(members.get("keptGroups").asInt()).as("파일에 들었지만 면접일이 지나 바꾸지 않은 조").isEqualTo(1);
        assertThat(membersOf(admin, "PZ1")).isEmpty();
        assertThat(membersOf(admin, "PZ2")).containsExactly("E1003");
    }

    /** 2026-12-21 사용자 결정: 다시 올리면 파일에 든 조만 새 내용으로 바뀌고, 파일에 없는 조는 그대로 남는다(나눠 올려도 다 남는다). */
    @Test
    void uploadingAgainReplacesOnlyTheGroupsInTheFile() throws Exception {
        String admin = login("E1001");
        seed(admin);

        // 지원자 일정: SB1 에 있던 SY-2001 을 SB2 로 옮긴 파일. SB1 의 줄은 지원자가 옮겨 가서 없어지고(면접위원이 남아 조는 남는다), 파일에 없는 SA1 은 그대로다
        JsonNode up = upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-2001", "인턴하나", "SB2", "1", day } }).expect(200).json;
        assertThat(up.get("rows").asInt()).as("올린 파일의 줄 수").isEqualTo(1);
        assertThat(up.has("applicantTypes")).isFalse();
        assertThat(up.has("keptOtherRows")).isFalse();
        assertThat(up.get("keptGroups").asInt()).isZero();
        assertThat(up.get("fileNames")).hasSize(1);
        assertThat(applicantsOf(admin, "SB2")).containsExactly("SY-2001");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1001", "SY-1002");
        assertThat(applicantsOf(admin, "SB1")).isEmpty();
        assertThat(membersOf(admin, "SB1")).containsExactly("E1003");

        // 면접위원: SB2 만 든 파일. 파일에 없는 조(SA1 · SB1)의 면접위원은 그대로다
        JsonNode members = upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SB2", "1", "E1003", "이하린" } }).expect(200).json;
        assertThat(members.get("rows").asInt()).isEqualTo(1);
        assertThat(membersOf(admin, "SB2")).containsExactly("E1003");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
        assertThat(membersOf(admin, "SB1")).containsExactly("E1003");

        // 같은 조를 다시 올리면 그 조만 바뀐다: SA1 에 SY-1001 만 남기고, SA1 면접위원을 E1004 로 바꾼다
        upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-1001", "공채하나", "SA1", "1", day } }).expect(200);
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1004", "최다은" } }).expect(200);
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1001");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1004");
        assertThat(applicantsOf(admin, "SB2")).containsExactly("SY-2001");
        assertThat(membersOf(admin, "SB2")).containsExactly("E1003");
    }

    /**
     * 2026-12-21 사용자 예: 면접위원 파일 다섯 개(65 인성 · 65 직무 · 66 인성 · 67 인성 · 67 직무)를 면접 종류를 골라 올리면 다섯 파일의 내용이 모두 들어간다.
     * 화면은 같은 면접 종류의 파일을 요청 하나로 함께 보낸다(인성 셋, 직무 둘). 다른 차수의 같은 조 이름은 같은 조로 합친다.
     * 하나씩 따로 올려도 앞서 올린 차수의 조가 남는다. 여러 파일 가운데 하나라도 틀리면 아무것도 넣지 않고, 오류에 그 파일 이름과 행을 적는다.
     */
    @Test
    void severalFilesOfOneKindAreMergedAndEveryFileStays() throws Exception {
        String admin = login("E1001");
        Map<String, byte[]> personality = new LinkedHashMap<String, byte[]>();
        personality.put("65_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P65A", "1", "E1002", "박준호" }, { "SAME", "1", "E1003", "이하린" } }));
        personality.put("66_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P66A", "1", "E1003", "이하린" }, { "SAME", "1", "E1004", "최다은" } }));
        personality.put("67_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P67A", "1", "E1004", "최다은" } }));
        Map<String, byte[]> job = new LinkedHashMap<String, byte[]>();
        job.put("65_직무_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "J65A", "1", "E1005", "정민" } }));
        job.put("67_직무_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "J67A", "1", "E1002", "박준호" } }));

        JsonNode up = uploadFilesTo(admin, BASE + "/schedule-files", personality, "kind", "INTERVIEWER", "interviewType", "PERSONALITY").expect(200).json;
        assertThat(up.get("rows").asInt()).as("세 파일의 줄을 합친 수").isEqualTo(5);
        assertThat(values(up.get("fileNames"))).containsExactly("65_인성_면접위원.xlsx", "66_인성_면접위원.xlsx", "67_인성_면접위원.xlsx");
        assertThat(up.get("fileName").asText()).isEqualTo("65_인성_면접위원.xlsx · 66_인성_면접위원.xlsx · 67_인성_면접위원.xlsx");
        uploadFilesTo(admin, BASE + "/schedule-files", job, "kind", "INTERVIEWER", "interviewType", "JOB").expect(200);

        assertThat(membersOf(admin, "PERSONALITY", "P65A")).containsExactly("E1002");
        assertThat(membersOf(admin, "PERSONALITY", "P66A")).containsExactly("E1003");
        assertThat(membersOf(admin, "PERSONALITY", "P67A")).containsExactly("E1004");
        assertThat(membersOf(admin, "PERSONALITY", "SAME")).as("다른 차수의 같은 조 이름은 같은 조").containsExactlyInAnyOrder("E1003", "E1004");
        assertThat(membersOf(admin, "JOB", "J65A")).containsExactly("E1005");
        assertThat(membersOf(admin, "JOB", "J67A")).containsExactly("E1002");
        assertThat(membersOf(admin, "JOB", "P65A")).as("면접 종류가 다르면 다른 조").isEmpty();

        // 지원자 일정 파일도 여러 개를 합쳐 넣는다
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx",
                sheet(BASIC, new String[][] { { "SY-1001", "공채하나", "공채" }, { "SY-1002", "공채둘", "공채" } }), "table", "applicant").expect(200);
        Map<String, byte[]> seats = new LinkedHashMap<String, byte[]>();
        seats.put("65_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1001", "공채하나", "P65A", "1", day } }));
        seats.put("66_인성_지원자.xlsx", sheet(APPLICANTS, new String[][] { { "SY-1002", "공채둘", "P66A", "1", day } }));
        uploadFilesTo(admin, BASE + "/schedule-files", seats, "kind", "APPLICANT", "interviewType", "PERSONALITY").expect(200);
        assertThat(applicantsOf(admin, "P65A")).containsExactly("SY-1001");
        assertThat(applicantsOf(admin, "P66A")).containsExactly("SY-1002");

        // 하나씩 따로 올려도 앞서 올린 차수의 조는 남는다
        Map<String, byte[]> later = new LinkedHashMap<String, byte[]>();
        later.put("68_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P68A", "1", "E1005", "정민" } }));
        uploadFilesTo(admin, BASE + "/schedule-files", later, "kind", "INTERVIEWER", "interviewType", "PERSONALITY").expect(200);
        assertThat(membersOf(admin, "PERSONALITY", "P68A")).containsExactly("E1005");
        assertThat(membersOf(admin, "PERSONALITY", "P65A")).containsExactly("E1002");
        assertThat(membersOf(admin, "PERSONALITY", "SAME")).containsExactlyInAnyOrder("E1003", "E1004");

        // 두 파일 가운데 하나에 없는 녹스아이디가 있으면 아무것도 넣지 않고, 그 파일 이름과 행을 알린다
        Map<String, byte[]> bad = new LinkedHashMap<String, byte[]>();
        bad.put("69_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P69A", "1", "E1002", "박준호" } }));
        bad.put("70_인성_면접위원.xlsx", sheet(MEMBERS, new String[][] { { "P70A", "1", "E1003", "이하린" }, { "P70A", "2", "T9104", "퇴직자" } }));
        JsonNode refused = uploadFilesTo(admin, BASE + "/schedule-files", bad, "kind", "INTERVIEWER", "interviewType", "PERSONALITY").expect(400).json;
        assertThat(refused.get("code").asText()).isEqualTo("KNOX_ID_NOT_FOUND");
        assertThat(refused.get("message").asText()).contains("70_인성_면접위원.xlsx 3행 T9104");
        assertThat(membersOf(admin, "PERSONALITY", "P69A")).as("받지 않은 요청은 아무것도 저장하지 않는다").isEmpty();
    }

    /**
     * 조 고치기: 조마다의 수정일(updatedAt)로 그 사이에 다른 사람이 고쳤는지 본다(API 명세 10장. 2026-12-06 version 을 없앰).
     * 지원자를 데려오는 조는 sourceUpdatedAt 으로 그 조의 수정일도 본다. 먼저 저장한 사람의 것이 남는다.
     */
    @Test
    void savingAGroupWithAnOldUpdatedAtIsRejected() throws Exception {
        String admin = login("E1001");
        seed(admin);
        JsonNode read = apiGet(admin, BASE + "/schedule").expect(200).json;
        assertThat(read.has("version")).as("version 은 없앴다").isFalse();
        String a1 = group(admin, "SA1").get("updatedAt").asText();
        String b1 = group(admin, "SB1").get("updatedAt").asText();
        assertThat(a1).isNotEmpty();

        // 두 사람이 같은 화면을 보고 있다. 첫 사람이 SA1 의 순번을 바꾼다: SA1 의 수정일 · 고친 사람이 바뀐다
        JsonNode saved = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"updatedAt\":\"" + a1 + "\",\"interviewers\":[{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SY-1002\",\"SY-1001\"]}").expect(200).json;
        String a2 = saved.get("updatedAt").asText();
        assertThat(a2).isNotEqualTo(a1);
        assertThat(saved.get("updatedBy").asText()).isEqualTo("김서연");
        assertThat(group(admin, "SB1").get("updatedAt").asText()).as("다른 조의 수정일은 그대로").isEqualTo(b1);

        // 둘째 사람이 옛 수정일로 SA1 을 고치려 한다: 거절되고 아무것도 바뀌지 않는다
        JsonNode stale = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"updatedAt\":\"" + a1 + "\",\"interviewers\":[],\"applicants\":[]}").expect(409).json;
        assertThat(stale.get("code").asText()).isEqualTo("SCHEDULE_CHANGED");
        assertThat(stale.get("message").asText()).isEqualTo("다른 사람이 먼저 고쳤습니다. 다시 읽어 주세요.");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1002", "SY-1001");
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");

        // SB1 은 아무도 고치지 않았으니 둘째 사람이 읽은 수정일로 고칠 수 있다(조마다 따로 본다)
        String b2 = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"updatedAt\":\"" + b1 + "\",\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SY-2001\"]}").expect(200).json.get("updatedAt")
                .asText();

        // SA1 의 지원자를 SB1 로 데려온다: 데려오는 조(SA1)의 수정일이 옛것이면 거절
        String move = "\"interviewers\":[{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SY-2001\",\"SY-1001\"]";
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1",
                "{\"updatedAt\":\"" + b2 + "\",\"sourceUpdatedAt\":{\"SA1\":\"" + a1 + "\"}," + move + "}").expect(409).json.get("code").asText())
                .isEqualTo("SCHEDULE_CHANGED");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1", "{\"updatedAt\":\"" + b2 + "\"," + move + "}").expect(409).json.get("code")
                .asText()).as("데려오는 조의 수정일을 보내지 않음").isEqualTo("SCHEDULE_CHANGED");
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001");
        // 지금의 수정일이면 된다. 데려온 조의 수정일도 바뀐다
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SB1", "{\"updatedAt\":\"" + b2 + "\",\"sourceUpdatedAt\":{\"SA1\":\"" + a2 + "\"}," + move + "}")
                .expect(200);
        assertThat(applicantsOf(admin, "SB1")).containsExactly("SY-2001", "SY-1001");
        assertThat(applicantsOf(admin, "SA1")).containsExactly("SY-1002");
        String a3 = group(admin, "SA1").get("updatedAt").asText();
        assertThat(a3).isNotEqualTo(a2);

        // updatedAt 을 보내지 않으면 견주지 않는다(앞 판의 화면)
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1", "{\"interviewers\":[{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SY-1002\"]}").expect(200);

        // 일정 파일을 올려 그 조의 줄이 바뀌면 그 조의 수정일도 바뀐다
        String before = group(admin, "SA1").get("updatedAt").asText();
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(group(admin, "SA1").get("updatedAt").asText()).isNotEqualTo(before);
    }

    /**
     * 참석 여부(2026-12-17): 면접일에 조 면접 화면에 들어온 면접위원만 Y 가 된다. 파일을 다시 올리거나 조를 고쳐 줄을 새로 넣어도 남는 사람의 것은 그대로이고,
     * 면접 날짜가 바뀌면 비운다.
     */
    @Test
    void enteringTheGroupRoomOnTheDayMarksAttendance() throws Exception {
        String admin = login("E1001");
        day = Times.today().toString();
        seed(admin);
        String first = login("E1002");
        String second = login("E1003");
        String groups = "/api/v1/me/new-grad/seasons/" + rowSeasons.defaultSeason().getId() + "/groups/PERSONALITY/";

        assertThat(attended("SA1", "E1002")).as("들어오기 전").isNull();
        apiGet(first, groups + "SA1").expect(200);
        assertThat(attended("SA1", "E1002")).as("조를 읽기만 하면(조 준비) 참석이 아니다").isNull();
        api(HttpMethod.POST, first, groups + "SA1/enter", null).expect(204);
        api(HttpMethod.POST, first, groups + "SA1/enter", null).expect(204);
        assertThat(attended("SA1", "E1002")).isTrue();
        assertThat(attended("SB1", "E1003")).as("다른 조는 그대로").isNull();
        assertThat(api(HttpMethod.POST, second, groups + "SA1/enter", null).expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");

        // 조에 면접위원을 더한다: 줄을 새로 넣지만 있던 사람의 참석은 남고, 새 사람은 비어 있다
        api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1",
                "{\"interviewers\":[{\"employeeNo\":\"E1002\"},{\"employeeNo\":\"E1003\"}],\"applicants\":[\"SY-1001\",\"SY-1002\"]}").expect(200);
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002", "E1003");
        assertThat(attended("SA1", "E1002")).isTrue();
        assertThat(attended("SA1", "E1003")).isNull();
        // 면접위원 파일을 다시 올려도 남는다
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SB1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
        assertThat(attended("SA1", "E1002")).isTrue();

        // 면접 날짜가 바뀌면 비우고, 면접일이 아니면 들어와도 기록하지 않는다
        String later = Times.today().plusDays(3).toString();
        upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-1001", "공채하나", "SA1", "1", later } }).expect(200);
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
        assertThat(attended("SA1", "E1002")).as("날짜가 바뀜").isNull();
        assertThat(member("SA1", "E1002").getUpdatedBy()).as("비운 사람은 관리자").isEqualTo("E1001");
        api(HttpMethod.POST, first, groups + "SA1/enter", null).expect(204);
        assertThat(attended("SA1", "E1002")).as("면접일이 아님").isNull();
    }

    /**
     * 접속 중(2026-12-18. API 명세 12.1): 조 면접 화면이 "지금 있다"고 알리면 내 줄의 마지막 참석 일시만 바뀌고, 그 조의 면접위원이 누가 참석했고
     * 누가 접속 중인지 돌려준다. 조(시즌 × 면접 종류 × 조)마다 따로다. 일정 파일을 다시 올려도 "달라짐"으로 보지 않고, 면접 날짜가 바뀌면 참석과 함께 비운다.
     */
    @Test
    void presenceRecordsLastSeenAndTellsWhoIsOnline() throws Exception {
        String admin = login("E1001");
        day = Times.today().toString();
        seed(admin);
        // SA1 에 면접위원 둘(E1002 · E1003)
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SA1", "2", "E1003", "이하린" },
                { "SB1", "1", "E1003", "이하린" } }).expect(200);
        String first = login("E1002");
        String second = login("E1003");
        String groups = "/api/v1/me/new-grad/seasons/" + rowSeasons.defaultSeason().getId() + "/groups/PERSONALITY/";

        // 내가 들어가는 조가 아니면 조 면접 화면과 같이 404
        assertThat(api(HttpMethod.POST, first, groups + "SB1/presence", null).expect(404).json.get("code").asText()).isEqualTo("GROUP_NOT_FOUND");
        assertThat(member("SA1", "E1002").getLastAttendedAt()).isNull();

        // 처음 알린다: 참석이 남고(enter 를 부르지 않아도) 접속 중이 된다. 다른 사람은 아직이다
        JsonNode one = api(HttpMethod.POST, first, groups + "SA1/presence", null).expect(200).json;
        assertThat(one.get("onlineSeconds").asInt()).isEqualTo(60);
        assertThat(one.get("interviewers").size()).isEqualTo(2);
        JsonNode me = one.get("interviewers").get(0);
        java.util.List<String> fields = new java.util.ArrayList<String>();
        me.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).as("ID · 이름 말고 다른 사람 정보는 주지 않는다").containsExactly("employeeNo", "name", "attended", "online", "me");
        assertThat(me.get("employeeNo").asText()).isEqualTo("E1002");
        assertThat(me.get("name").asText()).isEqualTo("박준호");
        assertThat(me.get("attended").asBoolean()).isTrue();
        assertThat(me.get("online").asBoolean()).isTrue();
        assertThat(me.get("me").asBoolean()).isTrue();
        JsonNode other = one.get("interviewers").get(1);
        assertThat(other.get("employeeNo").asText()).isEqualTo("E1003");
        assertThat(other.get("attended").asBoolean()).isFalse();
        assertThat(other.get("online").asBoolean()).isFalse();
        assertThat(other.get("me").asBoolean()).isFalse();
        assertThat(attended("SA1", "E1002")).isTrue();
        assertThat(attended("SA1", "E1003")).as("알리지 않은 사람의 줄은 그대로").isNull();
        assertThat(member("SA1", "E1003").getLastAttendedAt()).isNull();
        java.time.LocalDateTime seenAt = member("SA1", "E1002").getLastAttendedAt();
        assertThat(seenAt).isNotNull();
        java.time.LocalDateTime updatedAt = member("SA1", "E1002").getUpdatedAt();

        // 관리자 일정 응답에 참석이 나온다
        for (JsonNode m : group(admin, "SA1").get("interviewers")) {
            assertThat(m.get("attended").asBoolean()).isEqualTo("E1002".equals(m.get("employeeNo").asText()));
        }

        // 알린 지 정해 둔 시간(60초)이 지나면 접속 중이 아니다(참석은 남는다). 다른 사람이 보아도 같다
        NewGradInterviewerSchedule away = member("SA1", "E1002");
        away.setLastAttendedAt(Times.now().minusSeconds(61));
        memberRepository.saveAndFlush(away);
        JsonNode seenBySecond = api(HttpMethod.POST, second, groups + "SA1/presence", null).expect(200).json.get("interviewers");
        assertThat(seenBySecond.get(0).get("attended").asBoolean()).isTrue();
        assertThat(seenBySecond.get(0).get("online").asBoolean()).as("60초 넘게 알리지 않았다").isFalse();
        assertThat(seenBySecond.get(0).get("me").asBoolean()).isFalse();
        assertThat(seenBySecond.get(1).get("online").asBoolean()).isTrue();
        assertThat(seenBySecond.get(1).get("me").asBoolean()).isTrue();
        // 다시 알리면 접속 중이다. 마지막 참석 일시만 바뀌고 수정일은 그대로다
        JsonNode back = api(HttpMethod.POST, first, groups + "SA1/presence", null).expect(200).json.get("interviewers");
        assertThat(back.get(0).get("online").asBoolean()).isTrue();
        assertThat(back.get(1).get("online").asBoolean()).isTrue();
        assertThat(member("SA1", "E1002").getLastAttendedAt()).isAfter(Times.now().minusSeconds(30));
        assertThat(member("SA1", "E1002").getUpdatedAt()).as("자료를 고친 것이 아니다").isEqualTo(updatedAt);

        // 같은 면접위원 파일을 다시 올려도 달라진 것으로 보지 않는다(조의 수정일이 그대로). 줄을 새로 넣게 고쳐도 남는 사람의 값은 남는다
        String before = group(admin, "SA1").get("updatedAt").asText();
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SA1", "2", "E1003", "이하린" },
                { "SB1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(group(admin, "SA1").get("updatedAt").asText()).as("마지막 참석 일시는 비교하지 않는다").isEqualTo(before);
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SB1", "1", "E1003", "이하린" } }).expect(200);
        assertThat(membersOf(admin, "SA1")).containsExactly("E1002");
        assertThat(attended("SA1", "E1002")).isTrue();
        assertThat(member("SA1", "E1002").getLastAttendedAt()).as("남는 사람의 마지막 참석 일시").isNotNull();

        // 면접 날짜가 바뀌면 참석과 함께 비우고, 면접일이 아니면 알려도 기록하지 않는다(읽기만 한다)
        String later = Times.today().plusDays(3).toString();
        upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-1001", "공채하나", "SA1", "1", later } }).expect(200);
        assertThat(attended("SA1", "E1002")).as("날짜가 바뀜").isNull();
        assertThat(member("SA1", "E1002").getLastAttendedAt()).as("날짜가 바뀜").isNull();
        JsonNode otherDay = api(HttpMethod.POST, first, groups + "SA1/presence", null).expect(200).json.get("interviewers");
        assertThat(otherDay.get(0).get("attended").asBoolean()).isFalse();
        assertThat(otherDay.get(0).get("online").asBoolean()).isFalse();
        assertThat(attended("SA1", "E1002")).as("면접일이 아님").isNull();
        assertThat(member("SA1", "E1002").getLastAttendedAt()).as("면접일이 아님").isNull();
    }

    /** 관리자가 조의 날짜를 바꾸거나 시즌을 마감하는 사이에 들어온 사람: 기다렸다가 바뀐 것을 보고 기록하지 않는다(PR 검토. 2026-12-17). */
    @Test
    void enteringWhileTheDateIsBeingMovedDoesNotMarkAttendance() throws Exception {
        String admin = login("E1001");
        day = Times.today().toString();
        seed(admin);
        final String first = login("E1002");
        final String seasonId = rowSeasons.defaultSeason().getId();
        final String url = "/api/v1/me/new-grad/seasons/" + seasonId + "/groups/PERSONALITY/SA1/enter";
        final ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            final List<Future<Result>> waiting = new ArrayList<Future<Result>>();
            new TransactionTemplate(transactionManager).execute(status -> {
                scheduleStore.lock(seasonId);
                NewGradInterviewerGroup g = groupRepository.findById(new NewGradInterviewerGroupKey(seasonId, "PERSONALITY", "SA1")).get();
                g.setInterviewAt(g.getInterviewAt().plusDays(7));
                groupRepository.saveAndFlush(g);
                waiting.add(pool.submit(() -> api(HttpMethod.POST, first, url, null)));
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                assertThat(waiting.get(0).isDone()).as("시즌 줄이 잠겨 기다린다").isFalse();
                return null;
            });
            waiting.get(0).get(10, TimeUnit.SECONDS).expect(204);
            assertThat(attended("SA1", "E1002")).isNull();

            // 시즌을 마감하는 사이에 들어온 사람(조의 날짜는 다시 오늘)
            new TransactionTemplate(transactionManager).execute(status -> {
                NewGradInterviewerGroup g = groupRepository.findById(new NewGradInterviewerGroupKey(seasonId, "PERSONALITY", "SA1")).get();
                g.setInterviewAt(g.getInterviewAt().minusDays(7));
                return groupRepository.saveAndFlush(g);
            });
            final String before = rowSeasons.defaultSeason().getStatus();
            waiting.clear();
            setSeasonStatus(seasonId, NewGradRecruitment.CLOSED, () -> {
                waiting.add(pool.submit(() -> api(HttpMethod.POST, first, url, null)));
                Thread.sleep(500);
                assertThat(waiting.get(0).isDone()).as("시즌 줄이 잠겨 기다린다").isFalse();
                return null;
            });
            try {
                waiting.get(0).get(10, TimeUnit.SECONDS).expect(204);
                assertThat(attended("SA1", "E1002")).as("마감한 시즌").isNull();
            } finally {
                setSeasonStatus(seasonId, before, () -> null);
            }
            api(HttpMethod.POST, first, url, null).expect(204);
            assertThat(attended("SA1", "E1002")).as("다시 열린 시즌의 오늘 조").isTrue();
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- 도우미 ----

    /** 시즌의 상태를 바꾸고, 저장을 끝내기 전에 meanwhile 을 한다. */
    private void setSeasonStatus(String seasonId, String to, Callable<Object> meanwhile) {
        new TransactionTemplate(transactionManager).execute(status -> {
            NewGradRecruitment season = seasonRepository.lockById(seasonId).get();
            season.setStatus(to);
            seasonRepository.saveAndFlush(season);
            try {
                return meanwhile.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private NewGradInterviewerSchedule member(String groupCode, String employeeNo) {
        return memberRepository.findById(new NewGradInterviewerScheduleKey(rowSeasons.defaultSeason().getId(), "PERSONALITY", groupCode, employeeNo)).get();
    }

    /** DB 에 적힌 참석 여부. 비어 있으면 null. */
    private Boolean attended(String groupCode, String employeeNo) {
        return memberRepository.findById(new NewGradInterviewerScheduleKey(rowSeasons.defaultSeason().getId(), "PERSONALITY", groupCode, employeeNo)).get()
                .getAttended();
    }

    /** 기본사항(셋)과 일정 두 파일(조 SA1 · SB1)을 올린다. */
    private void seed(String admin) throws Exception {
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx",
                sheet(BASIC, new String[][] { { "SY-1001", "공채하나", "공채" }, { "SY-1002", "공채둘", "공채" }, { "SY-2001", "인턴하나", "인턴" } }), "table",
                "applicant").expect(200);
        upload(admin, "APPLICANT", APPLICANTS, new String[][] { { "SY-1001", "공채하나", "SA1", "1", day }, { "SY-1002", "공채둘", "SA1", "2", day },
                { "SY-2001", "인턴하나", "SB1", "1", day } }).expect(200);
        upload(admin, "INTERVIEWER", MEMBERS, new String[][] { { "SA1", "1", "E1002", "박준호" }, { "SB1", "1", "E1003", "이하린" } }).expect(200);
    }

    private Result upload(String token, String kind, String[] headers, String[][] rows) throws Exception {
        return uploadTo(token, BASE + "/schedule-files", "일정.xlsx", sheet(headers, rows), "kind", kind);
    }

    /** 일정 응답에서 그 조. 없으면 null. */
    private JsonNode group(String token, String groupCode) throws Exception {
        for (JsonNode g : apiGet(token, BASE + "/schedule").expect(200).json.get("items")) {
            if (groupCode.equals(g.get("groupCode").asText())) {
                return g;
            }
        }
        return null;
    }

    private List<String> applicantsOf(String token, String groupCode) throws Exception {
        return valuesOf(token, groupCode, "applicants", "applicantNo");
    }

    private List<String> membersOf(String token, String groupCode) throws Exception {
        return valuesOf(token, groupCode, "interviewers", "employeeNo");
    }

    private List<String> membersOf(String token, String interviewType, String groupCode) throws Exception {
        return valuesOf(token, BASE + "/schedule?interviewType=" + interviewType, groupCode, "interviewers", "employeeNo");
    }

    private static List<String> values(JsonNode array) {
        List<String> out = new ArrayList<String>();
        for (JsonNode x : array) {
            out.add(x.asText());
        }
        return out;
    }

    private List<String> valuesOf(String token, String groupCode, String list, String field) throws Exception {
        return valuesOf(token, BASE + "/schedule", groupCode, list, field);
    }

    private List<String> valuesOf(String token, String url, String groupCode, String list, String field) throws Exception {
        List<String> out = new ArrayList<String>();
        for (JsonNode g : apiGet(token, url).expect(200).json.get("items")) {
            if (groupCode.equals(g.get("groupCode").asText())) {
                for (JsonNode x : g.get(list)) {
                    out.add(x.get(field).asText());
                }
            }
        }
        return out;
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
