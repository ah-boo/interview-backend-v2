package com.interview.newgrad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.service.NewGradCandidates;
import com.interview.newgrad.schedule.service.NewGradScheduleService;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;

/**
 * 관리자 > 신입(API 명세의 "관리자 신입" 장): 지원자 파일 · 지원자와 질문 · 면접 일정.
 * 올린 파일은 종류마다 하나라 테스트끼리 같은 줄을 본다. 그래서 테스트마다 먼저 일정 파일과 지원자 파일을 자기 것으로 다시 올린다
 * (일정을 먼저 올려야 앞 테스트의 지원자가 "면접일이 지난 지원자"로 남지 않는다).
 */
class NewGradApiTest extends ApiTestSupport {

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradApplicantService applicantService;
    @Autowired
    private NewGradScheduleService scheduleService;
    @Autowired
    private NewGradSeasons rowSeasons;
    @Autowired
    private com.interview.newgrad.generation.repository.NewGradQuestionSetRepository questionSetRepository;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

    private static final String BASE = "/api/v1/new-grad";
    private static final String BIRTH = "1999-12-31";
    private static final String NATION = "국적표식QX";
    private static final String MILITARY = "병역표식ZW";
    private static final String REGION = "학교지역표식VK";

    @Test
    void reuploadReplacesTheTableButKeepsApplicantsWhoseInterviewDayHasPassed() throws Exception {
        String admin = login("E1001");
        String past = Times.today().minusDays(2).toString();
        String future = Times.today().plusDays(5).toString();
        // 일정: K1 은 지난 날, K2 는 앞으로
        uploadSchedule(admin, "APPLICANT", "일정.xlsx", scheduleApplicants(
                new String[] { "KP-0001", "지난지원", "KA1", "1", past }, new String[] { "KP-0002", "남은지원", "KB1", "1", future })).expect(200);
        JsonNode first = uploadTable(admin, "applicant", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "job_category", "final_education" },
                new String[][] { { "KP-0001", "지난지원", "OPEN", "회로설계", "학사" }, { "KP-0002", "남은지원", "OPEN", "회로설계", "학사" } }))
                        .expect(200).json;
        assertThat(first.get("table").asText()).isEqualTo("applicant");
        assertThat(first.get("name").asText()).isEqualTo("기본사항");
        assertThat(first.get("rows").asInt()).isEqualTo(2);
        assertThat(first.get("kept").asInt()).isZero();
        assertThat(first.get("uploadedBy").asText()).isEqualTo("김서연");

        // 다시 올린다: KP-0001 의 이름을 바꾸고, KP-0002 를 빼고, KP-0003 을 더했다
        JsonNode second = uploadTable(admin, "applicant", "기본사항2.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "job_category", "final_education", "apply_division" },
                new String[][] { { "KP-0001", "바뀐이름", "OPEN", "회로설계", "학사", "DIV-A" },
                        { "KP-0003", "새지원", "INTERN", "설비기술", "학사", "DIV-KP" } }))
                        .expect(200).json;
        assertThat(second.get("kept").asInt()).isEqualTo(1);
        assertThat(second.get("rows").asInt()).isEqualTo(2);

        JsonNode list = apiGet(admin, BASE + "/applicants?q=KP-&size=50").expect(200).json;
        assertThat(list.get("total").asInt()).isEqualTo(2);
        // 지원부문으로 거르기: 같은 값만. 고를 값은 지원자 전체에서 모아 준다
        JsonNode byDivision = apiGet(admin, BASE + "/applicants?q=KP-&applyDivision=DIV-KP").expect(200).json;
        assertThat(byDivision.get("total").asInt()).isEqualTo(1);
        assertThat(byDivision.get("items").get(0).get("applicantNo").asText()).isEqualTo("KP-0003");
        assertThat(byDivision.get("applyDivisions").toString()).contains("DIV-KP");
        assertThat(apiGet(admin, BASE + "/applicants?q=KP-&applyDivision=DIV-NONE").expect(200).json.get("total").asInt()).isZero();
        JsonNode kept = find(list.get("items"), "applicantNo", "KP-0001");
        assertThat(kept.get("name").asText()).as("면접일이 지난 지원자는 앞의 내용 그대로").isEqualTo("지난지원");
        assertThat(kept.get("closed").asBoolean()).isTrue();
        assertThat(kept.get("lastInterviewDate").asText()).isEqualTo(past);
        assertThat(find(list.get("items"), "applicantNo", "KP-0002")).as("새 파일에 없는 지원자는 빠진다").isNull();
        JsonNode added = find(list.get("items"), "applicantNo", "KP-0003");
        assertThat(added.get("applicantType").asText()).as("파일의 유형 값은 읽지 않는다: 채용차수 열이 없으면 공채(2026-12-21)").isEqualTo("OPEN");
        assertThat(added.get("closed").asBoolean()).isFalse();

        JsonNode files = apiGet(admin, BASE + "/applicant-files").expect(200).json;
        assertThat(files.get("items").size()).isEqualTo(8);
        assertThat(files.get("applicantCount").asInt()).isEqualTo(2);
        JsonNode basic = find(files.get("items"), "table", "applicant");
        // 올린 기록은 따로 두지 않는다: 가장 늦게 넣은 줄의 때 · 사람만 줄에서 읽는다(파일 이름 · 줄 수 · kept 는 올린 직후의 응답에만 있다)
        assertThat(fieldNames(basic.get("upload"))).isEqualTo("uploadedAt,uploadedBy");
        assertThat(basic.get("upload").get("uploadedBy").asText()).as("사번으로 찾은 이름").isEqualTo("김서연");
        assertThat(basic.get("upload").get("uploadedAt").asText()).isNotEmpty();
        assertThat(second.get("rows").asInt()).isEqualTo(2);
        assertThat(second.has("edits")).isFalse();
        assertThat(second.get("fileName").asText()).isEqualTo("기본사항2.xlsx");
        assertThat(second.has("applicantTypes")).as("2026-12-14 없앰").isFalse();
        assertThat(second.get("unmatchedRounds").asInt()).as("채용차수 열이 없으면 모두 공채로 본다(2026-12-21)").isEqualTo(2);

        // 엑셀이 아닌 파일, 어느 정보인지 모르는 파일, 꼭 있어야 하는 열이 없는 파일
        assertThat(uploadTable(admin, "applicant", "기본사항.csv", "a,b".getBytes("UTF-8")).expect(400).json.get("code").asText())
                .isEqualTo("NOT_EXCEL");
        assertThat(uploadTable(admin, "nothing", "기본사항.xlsx", sheet(new String[] { "applicant_no" }, new String[][] { { "X" } }))
                .expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(uploadTable(admin, "applicant", "기본사항.xlsx", sheet(new String[] { "name" }, new String[][] { { "이름만" } }))
                .expect(400).json.get("code").asText()).isEqualTo("HEADER_MISSING");
        // 관리자만 쓴다
        apiGet(login("E1002"), BASE + "/applicant-files").expect(403);
        apiGet(login("E1002"), BASE + "/applicants").expect(403);
    }

    @Test
    void blindColumnsAreNotStoredOrReturned() throws Exception {
        String admin = login("E1001");
        uploadSchedule(admin, "APPLICANT", "일정.xlsx", scheduleApplicants(
                new String[] { "BL-0001", "블라인드", "LA1", "1", Times.today().plusDays(3).toString() })).expect(200);
        // 열 이름은 칸 이름(snake_case)과 한국어 이름을 섞어 쓴다. 표에 없는 열(비고)은 읽지 않는다
        uploadTable(admin, "applicant", "기본사항.xlsx", sheet(
                new String[] { "접수번호", "생년월일", "이름", "유형", "지원직군", "nationality", "병역사항", "군별", "비고", "주요활동사항" },
                new String[][] { { "BL-0001", BIRTH, "블라인드", "OPEN", "회로설계", NATION, MILITARY, MILITARY, "표에없는값JH", "캡스톤 팀장" } }))
                        .expect(200);
        uploadTable(admin, "applicant_education", "학력.xlsx", sheet(
                new String[] { "applicant_no", "seq", "edu_level", "school_name", "major_name", "school_region", "gpa_max", "gpa_converted",
                        "is_apply_education" },
                new String[][] { { "BL-0001", "1", "학사", "한빛대학교", "전자공학", REGION, "4.5", "3.9", "Y" } })).expect(200);

        String detail = apiGet(admin, BASE + "/applicants/BL-0001").expect(200).text;
        assertNoBlind(detail);
        JsonNode brief = objectMapper.readTree(detail).get("brief");
        assertThat(brief.get("headline").asText()).contains("전자공학").contains("회로설계");
        assertThat(brief.get("history").get(0).get("label").asText()).isEqualTo("학력");
        assertThat(Json.write(brief.get("excluded"))).contains("생년월일").contains("국적").contains("학교지역")
                .as("병역은 블라인드가 아니다(저장만 한다. 2026-12-15)").doesNotContain("병역");
        assertNoBlind(apiGet(admin, BASE + "/applicants?q=BL-0001").expect(200).text);

        // Agent 로 보내는 프로필에도 값이 없다(지원자 표의 줄로 만든다)
        NewGradStore.Snapshot stored = rowStore.snapshot();
        java.util.Map<String, Object> profile = NewGradCandidates.profile(stored, stored.of(NewGradKinds.APPLICANT, "BL-0001").get(0));
        assertNoBlind(Json.write(profile));
        JsonNode sent = objectMapper.readTree(Json.write(profile));
        assertThat(sent.get("학력사항").get(0).get("전공명").asText()).isEqualTo("전자공학");
        assertThat(sent.get("학력사항").get(0).get("지원학력여부").asText()).isEqualTo("예");
        assertThat(sent.get("기본사항").get("주요활동사항").asText()).isEqualTo("캡스톤 팀장");
        assertThat(Json.write(profile)).doesNotContain("BL-0001").doesNotContain("병역").doesNotContain("블라인드");
        // 학력 파일 없이 기본사항에만 있는 학교명도 글에서 가린다(2026-12-23)
        ObjectNode basicOnly = stored.of(NewGradKinds.APPLICANT, "BL-0001").get(0).deepCopy();
        basicOnly.put("applicant_no", "BL-9999").put("school_name", "가상과학기술원").put("main_activities", "가상과학기술원 동아리");
        assertThat(Json.write(NewGradCandidates.profile(stored, basicOnly))).contains("학교 동아리").doesNotContain("가상과학기술원");
        // 입학 · 졸업년월이 없는 학력이라 계산할 수 없다: 틀린 값 대신 싣지 않는다
        assertThat(sent.has("시스템 계산")).isFalse();

        // 면접위원 파일의 생년월일도 읽지 않고, 내려받으면 그 칸은 빈칸이다
        uploadSchedule(admin, "INTERVIEWER", "위원.xlsx", sheet(
                new String[] { "번호", "평가위원조", "평가위원번호", "녹스아이디", "이름", "생년월일", "회사명", "부서명", "직급명" },
                new String[][] { { "1", "LA1", "1", "E1002", "박준호", BIRTH, "가상회사", "SW개발1팀", "직급표식" } })).expect(200);
        String export = apiGet(admin, BASE + "/schedule/export").expect(200).text;
        assertNoBlind(export);
        assertThat(export).doesNotContain("직급표식");
        assertNoBlind(apiGet(admin, BASE + "/schedule").expect(200).text);
    }

    @Test
    void questionsAreGeneratedOnRequestAndLockedFromTheInterviewDay() throws Exception {
        final String admin = login("E1001");
        String today = Times.today().toString();
        String future = Times.today().plusDays(4).toString();
        uploadSchedule(admin, "APPLICANT", "일정.xlsx", scheduleApplicants(
                new String[] { "QG-0001", "질문하나", "QA1", "1", future }, new String[] { "QG-0002", "오늘면접", "QB1", "1", today })).expect(200);
        uploadTable(admin, "applicant", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "job_category", "final_education", "major_field" },
                new String[][] { { "QG-0001", "질문하나", "OPEN", "질문검증직군", "학사", "검증전공A" },
                        { "QG-0002", "오늘면접", "OPEN", "질문검증직군", "학사", "검증전공B" },
                        { "QG-0003", "일정없음", "OPEN", "질문검증직군", "학사", "검증전공B" } })).expect(200);
        uploadTable(admin, "applicant_education", "학력.xlsx", sheet(new String[] { "applicant_no", "seq", "edu_level", "school_name", "major_name" },
                new String[][] { { "QG-0001", "1", "학사", "한빛대학교", "전자공학" } })).expect(200);
        uploadTable(admin, "applicant_essay", "에세이.xlsx", sheet(new String[] { "applicant_no", "essay_topic1", "essay1" },
                new String[][] { { "QG-0001", "지원 동기", "전공에서 배운 것을 제품에 적용하고 싶습니다." } })).expect(200);

        // 올리기만 해서는 만들지 않는다(app.new-grad.generate-on-upload=false): 모두 "만들기 전"이고 확인이 필요하다
        JsonNode list = apiGet(admin, BASE + "/applicants?q=QG-").expect(200).json;
        assertThat(list.get("total").asInt()).isEqualTo(3);
        JsonNode one = find(list.get("items"), "applicantNo", "QG-0001");
        assertThat(one.get("questions").size()).as("공채의 면접 종류 둘(인성, 직무)").isEqualTo(2);
        assertThat(one.get("questions").get(0).get("status").asText()).isEqualTo("NONE");
        assertThat(one.get("questions").get(0).get("check").asBoolean()).isTrue();
        assertThat(one.get("questions").get(0).get("interviewDate").asText()).isEqualTo(future);
        assertThat(one.get("questionState").asText()).isEqualTo("CHECK");
        // 면접일이 오늘인 지원자: 잠기지 않는다(2026-12-16. 면접일 다음 날부터 잠근다). 질문이 하나도 없으면 까닭에 오늘이 면접일임을 적는다
        JsonNode todays = find(list.get("items"), "applicantNo", "QG-0002");
        assertThat(todays.get("questions").get(0).get("locked").asBoolean()).isFalse();
        assertThat(todays.get("questions").get(0).get("check").asBoolean()).isTrue();
        assertThat(todays.get("questions").get(0).get("reason").asText()).contains("오늘이 면접일");
        assertThat(todays.get("questionState").asText()).isEqualTo("CHECK");
        JsonNode summary = list.get("questionSummary");
        assertThat(summary.get("total").asInt()).isEqualTo(3);
        assertThat(summary.get("check").asInt()).isEqualTo(3);
        assertThat(summary.get("locked").asInt()).isEqualTo(0);
        assertThat(summary.get("byStatus").get("NONE").asInt()).isEqualTo(6);
        assertThat(apiGet(admin, BASE + "/applicants?q=QG-&questionState=CHECK").expect(200).json.get("total").asInt()).isEqualTo(3);
        // 정상만(2026-12-16. "질문 상태" 고르기): 확인 필요와 겹치지 않는다
        assertThat(apiGet(admin, BASE + "/applicants?q=QG-&questionState=OK").expect(200).json.get("total").asInt()).isEqualTo(0);

        // 오늘 면접인 지원자의 질문을 바로 만든다. 질문이 생긴 뒤에도 당일에는 잠기지 않는다(2026-12-16. 급하게 다시 만들 수 있다)
        api(HttpMethod.POST, admin, BASE + "/applicants/QG-0002/questions/regenerate", "{}").expect(200);
        await("오늘 면접인 지원자의 질문 만들기", () -> "OK".equals(apiGet(admin, BASE + "/applicants/QG-0002").json.path("questionState").asText()));
        JsonNode todayJob = find(apiGet(admin, BASE + "/applicants/QG-0002").json.get("interviews"), "interviewType", "JOB");
        assertThat(todayJob.get("status").asText()).isEqualTo("OK");
        assertThat(todayJob.get("locked").asBoolean()).isFalse();
        // interviewKinds(2026-12-14)는 면접 종류마다의 요약
        JsonNode kindList = apiGet(admin, BASE + "/applicants?q=QG-").expect(200).json;
        assertThat(kindList.get("questionSummary").get("generated").asInt()).as("요약은 시즌 전체: 지원자 × 면접 종류").isGreaterThanOrEqualTo(2);
        assertThat(kindList.get("items").get(0).get("questions").size()).as("줄은 늘 모든 면접 종류").isEqualTo(2);
        JsonNode kinds = kindList.get("interviewKinds");
        assertThat(kinds.size()).isEqualTo(2);
        // 면접 종류의 순서는 직무 → 인성이다(2026-12-18 사용자 결정. 앞에는 인성 → 직무였다)
        assertThat(kinds.get(0).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(kinds.get(1).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(kinds.get(0).get("name").asText()).isNotEmpty();
        JsonNode jobKind = find(kinds, "interviewType", "JOB");
        assertThat(jobKind.get("total").asInt()).isEqualTo(jobKind.get("ok").asInt() + jobKind.get("check").asInt() + jobKind.get("running").asInt());
        assertThat(jobKind.get("generated").asInt()).as("QG-0002 의 직무 질문").isGreaterThanOrEqualTo(1);
        assertThat(jobKind.get("byStatus").get("OK").asInt()).isGreaterThanOrEqualTo(1);
        // 지원자 탭의 요약(2026-12-16): 사전 리포트 생성 상태(시즌 전체), 면접 종류마다 일정이 있는 지원자 수
        JsonNode briefSummary = kindList.get("briefSummary");
        assertThat(briefSummary.get("total").asInt()).isEqualTo(kindList.get("questionSummary").get("total").asInt());
        assertThat(briefSummary.get("ready").asInt() + briefSummary.get("running").asInt() + briefSummary.get("failed").asInt()
                + briefSummary.get("none").asInt()).isEqualTo(briefSummary.get("total").asInt());
        assertThat(briefSummary.get("ready").asInt()).as("질문을 만든 지원자는 사전 리포트가 있다").isGreaterThanOrEqualTo(1);
        assertThat(jobKind.get("scheduled").asInt()).isBetween(0, jobKind.get("total").asInt());
        // 면접 종류마다의 사전 리포트(2026-12-30): 상태마다의 수를 더하면 그 면접 종류의 지원자 수
        JsonNode jobBriefs = jobKind.get("briefs");
        assertThat(jobBriefs.get("ready").asInt()).as("QG-0002 의 직무 리포트").isBetween(1, briefSummary.get("ready").asInt());
        assertThat(jobBriefs.get("ready").asInt() + jobBriefs.get("running").asInt() + jobBriefs.get("failed").asInt() + jobBriefs.get("none").asInt())
                .isEqualTo(jobKind.get("total").asInt());
        // 지원자 탭의 고르기(2026-12-16): 지원 직군 · 전공계열 · 사전 리포트 생성 상태. 고를 값은 거르기 전 시즌 전체의 것
        JsonNode whole = apiGet(admin, BASE + "/applicants?size=1").expect(200).json;
        assertThat(whole.get("jobCategories").size()).isGreaterThan(0);
        assertThat(whole.get("majorFields").size()).isGreaterThan(0);
        String oneJob = whole.get("jobCategories").get(0).asText();
        JsonNode byJob = apiGet(admin, BASE + "/applicants?size=50&jobCategory=" + oneJob).expect(200).json;
        assertThat(byJob.get("total").asInt()).isBetween(1, whole.get("total").asInt());
        assertThat(byJob.get("jobCategories").size()).as("고를 값은 거르기 전").isEqualTo(whole.get("jobCategories").size());
        for (JsonNode item : byJob.get("items")) {
            assertThat(item.get("jobCategory").asText()).isEqualTo(oneJob);
        }
        String oneMajor = whole.get("majorFields").get(0).asText();
        assertThat(apiGet(admin, BASE + "/applicants?q=QG-&majorField=검증전공B").expect(200).json.get("total").asInt()).isEqualTo(2);
        for (JsonNode item : apiGet(admin, BASE + "/applicants?size=50&majorField=" + oneMajor).expect(200).json.get("items")) {
            assertThat(item.get("majorField").asText()).isEqualTo(oneMajor);
        }
        int byBrief = 0;
        for (String st : new String[] { "READY", "RUNNING", "FAILED", "NONE" }) {
            JsonNode part = apiGet(admin, BASE + "/applicants?size=50&briefState=" + st).expect(200).json;
            assertThat(part.get("total").asInt()).as(st).isEqualTo(whole.get("briefSummary").get(st.toLowerCase()).asInt());
            for (JsonNode item : part.get("items")) {
                assertThat(item.get("briefState").asText()).isEqualTo(st);
                for (JsonNode kindRow : item.get("questions")) {
                    if ("READY".equals(st)) {
                        assertThat(kindRow.get("briefState").asText()).isIn("NONE", "RUNNING", "READY", "FAILED");
                    } else {
                        assertThat(kindRow.get("briefState").asText()).as("공통 부분이 없으면 면접 종류마다도 같은 값").isEqualTo(st);
                    }
                }
            }
            byBrief += part.get("total").asInt();
        }
        assertThat(byBrief).isEqualTo(whole.get("total").asInt());
        // 화면의 고르기는 생성 · 미생성 두 가지: NOT_READY 는 READY 가 아닌 모두
        assertThat(apiGet(admin, BASE + "/applicants?size=1&briefState=NOT_READY").expect(200).json.get("total").asInt())
                .isEqualTo(whole.get("total").asInt() - whole.get("briefSummary").get("ready").asInt());
        assertThat(jobKind.get("check").asInt()).isGreaterThanOrEqualTo(2);
        // 잠긴 지원자(면접일이 지났다. 일정을 어제로 다시 올린다), 없는 면접 종류, 없는 지원자
        String yesterday = Times.today().minusDays(1).toString();
        uploadSchedule(admin, "APPLICANT", "일정.xlsx", scheduleApplicants(
                new String[] { "QG-0001", "질문하나", "QA1", "1", future }, new String[] { "QG-0002", "오늘면접", "QB1", "1", yesterday })).expect(200);
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0002/questions/regenerate", "{\"interviewType\":\"JOB\"}")
                .expect(409).json.get("code").asText()).isEqualTo("QUESTION_LOCKED");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0002/questions/regenerate", "{}").expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_NOTHING");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate", "{\"interviewType\":\"NOPE\"}")
                .expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-9999/questions/regenerate", "{}").expect(404).json.get("code").asText())
                .isEqualTo("APPLICANT_NOT_FOUND");
        assertThat(apiGet(admin, BASE + "/applicants/QG-9999").expect(404).json.get("code").asText()).isEqualTo("APPLICANT_NOT_FOUND");

        // 확인이 필요한 면접 종류 모두 다시 만들기 → 만드는 중 → 정상
        JsonNode started = api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate", "{}").expect(200).json;
        assertThat(started.get("interviews").size()).isEqualTo(2);
        await("질문 만들기", () -> "OK".equals(apiGet(admin, BASE + "/applicants/QG-0001").json.path("questionState").asText()));
        JsonNode detail = apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json;
        JsonNode set = detail.get("interviews").get(0);
        assertThat(set.get("status").asText()).isEqualTo("OK");
        assertThat(set.get("round").asInt()).isEqualTo(1);
        assertThat(set.get("regeneratedBy").asText()).isEqualTo("김서연");
        assertThat(set.get("target").asInt()).as("에이전트의 질문 생성 설정(최대 질문 수)").isEqualTo(5);
        assertThat(set.get("questions").size()).isEqualTo(5);
        assertThat(set.get("questions").get(0).get("order").asInt()).isEqualTo(1);
        assertThat(set.get("questions").get(0).get("followUps").size()).as("예상 꼬리 질문 수").isEqualTo(2);
        assertThat(set.get("generatedAt").asText()).isNotEmpty();
        assertThat(set.get("agent").get("track").asText()).isEqualTo("NEW_GRAD");
        assertThat(set.get("check").asBoolean()).isFalse();
        // 2026-12-24: 사전 리포트는 새 Agent 가 만든다. 공통 요약은 없고 면접 종류마다 핵심 이력이 있다
        assertThat(detail.get("brief").get("points").size()).isZero();
        assertThat(set.get("kindSummary").get("keyCareers").size()).as("AI 가 만든 핵심 이력").isGreaterThan(0);
        assertThat(detail.get("briefInfo").get("regeneratedBy").asText()).isEqualTo("김서연");

        // 한꺼번에: 남은 것은 일정이 없는 QG-0003 뿐이다(오늘 면접인 QG-0002 는 위에서 만들었다)
        JsonNode all = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", null).expect(200).json;
        assertThat(all.get("applicants").asInt()).isEqualTo(1);
        assertThat(all.get("sets").asInt()).isEqualTo(2);
        await("남은 질문 만들기", () -> "OK".equals(apiGet(admin, BASE + "/applicants/QG-0003").json.path("questionState").asText()));
        assertThat(api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", null).expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_NOTHING");
        // 차례로 돌리던 것이 남아 있으면 지운다: 남아 있으면 뒤의 테스트가 올린 지원자까지 접수한다(테스트들이 DB 를 같이 쓴다)
        api(HttpMethod.DELETE, admin, BASE + "/questions/regenerate-plan", null).expect(204);

        // 정상인 것도 면접 종류를 정해 다시 만들 수 있다(횟수가 오른다)
        api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate", "{\"interviewType\":\"JOB\"}").expect(200);
        await("직무 질문 다시 만들기", () -> "OK".equals(apiGet(admin, BASE + "/applicants/QG-0001").json.path("questionState").asText()));
        JsonNode job = find(apiGet(admin, BASE + "/applicants/QG-0001").json.get("interviews"), "interviewType", "JOB");
        assertThat(job.get("round").asInt()).isEqualTo(2);

        // 고른 질문만 다시 만들기(2026-12-06. API 명세 10.3): 고른 질문만 바뀌고 순서 · 수는 그대로다.
        // 2026-12-09: 요청 안에서 기다리지 않는다. 접수한 뒤의 모습을 돌려주고, 만드는 동안 앞의 질문이 그대로 보인다(partialRunning)
        String pick = job.get("questions").get(1).get("id").asText();
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate", "{\"questionIds\":[\"" + pick + "\"]}")
                .expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate", "{\"interviewType\":\"JOB\",\"questionIds\":[\"NOPE\"]}")
                .expect(409).json.get("code").asText()).isEqualTo("QUESTION_CHANGED");
        JsonNode accepted = find(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate",
                "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + pick + "\"]}").expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(accepted.get("status").asText()).as("만드는 동안에도 앞의 질문의 결과").isEqualTo("OK");
        assertThat(accepted.get("questions").size()).isEqualTo(5);
        await("고른 질문 다시 만들기", () -> {
            JsonNode s = find(apiGet(admin, BASE + "/applicants/QG-0001").json.get("interviews"), "interviewType", "JOB");
            return !s.get("partialRunning").asBoolean() && s.get("questions").get(1).get("regenerated").asBoolean();
        });
        JsonNode picked = find(apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(picked.get("status").asText()).isEqualTo("OK");
        assertThat(picked.get("round").asInt()).isEqualTo(3);
        assertThat(picked.get("questions").size()).isEqualTo(5);
        assertThat(picked.get("questions").get(0).get("text").asText()).isEqualTo(job.get("questions").get(0).get("text").asText());
        assertThat(picked.get("questions").get(0).get("followUps").size()).as("그대로 둔 질문의 예상 꼬리 질문").isEqualTo(2);
        assertThat(picked.get("questions").get(0).get("regenerated").asBoolean()).isFalse();
        assertThat(picked.get("questions").get(1).get("regenerated").asBoolean()).isTrue();
        assertThat(picked.get("questions").get(1).get("id").asText()).isNotEqualTo(pick);
        assertThat(picked.get("questions").get(1).get("followRegenerated").get(0).asBoolean()).as("질문과 함께 새로 나온 꼬리질문").isTrue();
        assertThat(picked.get("questions").get(0).get("followRegenerated").get(0).asBoolean()).isFalse();

        // 예상 꼬리질문만 골라 다시 만들기(2026-12-09): "질문 ID#f순번(0부터)". 질문과 나머지 꼬리질문은 그대로다
        final JsonNode first = picked.get("questions").get(0);
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate",
                "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + first.get("id").asText() + "#f9\"]}").expect(409).json.get("code").asText())
                .isEqualTo("QUESTION_CHANGED");
        api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate",
                "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + first.get("id").asText() + "#f1\"]}").expect(200);
        await("예상 꼬리질문만 다시 만들기", () -> {
            JsonNode s = find(apiGet(admin, BASE + "/applicants/QG-0001").json.get("interviews"), "interviewType", "JOB");
            return !s.get("partialRunning").asBoolean() && s.get("questions").get(0).get("followRegenerated").get(1).asBoolean();
        });
        JsonNode onlyFollow = find(apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json.get("interviews"), "interviewType", "JOB");
        JsonNode firstAfter = onlyFollow.get("questions").get(0);
        assertThat(onlyFollow.get("status").asText()).isEqualTo("OK");
        assertThat(firstAfter.get("text").asText()).isEqualTo(first.get("text").asText());
        assertThat(firstAfter.get("regenerated").asBoolean()).as("질문은 그대로").isFalse();
        assertThat(firstAfter.get("followUps").get(0).asText()).isEqualTo(first.get("followUps").get(0).asText());
        assertThat(firstAfter.get("followUps").get(1).asText()).isNotEqualTo(first.get("followUps").get(1).asText());
        assertThat(firstAfter.get("followRegenerated").get(0).asBoolean()).isFalse();
        assertThat(onlyFollow.get("questions").size()).isEqualTo(5);

        // 사전 리포트만 다시 만들기(2026-12-09. API 명세 10.3): 질문은 그대로이고, 그 전에 만든 질문에는 briefChanged 가 붙는다
        JsonNode beforeBrief = apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json;
        assertThat(beforeBrief.get("briefInfo").get("locked").asBoolean()).isFalse();
        assertThat(find(beforeBrief.get("interviews"), "interviewType", "JOB").get("briefChanged").asBoolean()).isFalse();
        assertThat(apiGet(admin, BASE + "/applicants/QG-0002").expect(200).json.get("briefInfo").get("lockedDate").asText())
                .isEqualTo(yesterday);
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/QG-0002/pre-interview-report/regenerate", null).expect(409).json.get("code")
                .asText()).isEqualTo("BRIEF_LOCKED");
        api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/pre-interview-report/regenerate", null).expect(200);
        await("사전 리포트만 다시 만들기", () -> {
            JsonNode d = apiGet(admin, BASE + "/applicants/QG-0001").json;
            return "SUCCEEDED".equals(d.get("briefInfo").path("status").asText())
                    && find(d.get("interviews"), "interviewType", "JOB").get("briefChanged").asBoolean();
        });
        JsonNode afterBrief = apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json;
        JsonNode jobAfter = find(afterBrief.get("interviews"), "interviewType", "JOB");
        assertThat(jobAfter.get("round").asInt()).as("질문은 그대로").isEqualTo(4);
        assertThat(jobAfter.get("questions").get(1).get("id").asText()).isEqualTo(onlyFollow.get("questions").get(1).get("id").asText());
        assertThat(afterBrief.get("briefInfo").get("regeneratedBy").asText()).isEqualTo("김서연");

        // 꼬리 질문 하나만 다시 만들어도 나머지는 앞의 리포트로 만든 것이라 briefChanged 가 남는다(2026-12-10. 점검 L6)
        assertThat(jobAfter.get("briefChanged").asBoolean()).isTrue();
        api(HttpMethod.POST, admin, BASE + "/applicants/QG-0001/questions/regenerate",
                "{\"interviewType\":\"JOB\",\"questionIds\":[\"" + jobAfter.get("questions").get(0).get("id").asText() + "#f0\"]}").expect(200);
        await("꼬리 질문 하나 다시 만들기", () -> !find(apiGet(admin, BASE + "/applicants/QG-0001").json.get("interviews"), "interviewType", "JOB")
                .get("partialRunning").asBoolean());
        JsonNode keepWarn = find(apiGet(admin, BASE + "/applicants/QG-0001").expect(200).json.get("interviews"), "interviewType", "JOB");
        assertThat(keepWarn.get("questions").get(0).get("followRegenerated").get(0).asBoolean()).isTrue();
        assertThat(keepWarn.get("briefChanged").asBoolean()).as("고르지 않은 질문은 앞의 리포트로 만든 것").isTrue();

        // 질문 엑셀: 정상 · 개수 부족 · 대체 질문인 것(2026-12-29 고객 요청. 앞에는 정상만). 창을 열 때는 수만 받는다
        JsonNode count = apiGet(admin, BASE + "/questions/export?countOnly=Y").expect(200).json;
        assertThat(count.get("applicants").asInt()).isEqualTo(3);
        assertThat(count.get("questions").asInt()).isEqualTo(30);
        assertThat(count.has("rows")).isFalse();
        JsonNode export = apiGet(admin, BASE + "/questions/export?date=" + future + "&interviewTypes=JOB&followUps=N").expect(200).json;
        assertThat(export.get("rows").size()).isEqualTo(5);
        assertThat(export.get("columns").size()).as("예상 꼬리 질문 열이 없다").isEqualTo(15);
        assertThat(export.get("columns").get(9).asText()).isEqualTo("질문 상태");
        assertThat(export.get("widths").size()).isEqualTo(15);
        assertThat(export.get("rows").get(0).get(9).asText()).isEqualTo("정상");
        assertThat(export.get("rows").get(0).get(10).asInt()).as("질문 순서").isEqualTo(1);
        assertThat(export.get("rows").get(0).get(4).asText()).isEqualTo("QG-0001");
        assertThat(export.get("rows").get(0).get(2).asText()).isEqualTo("QA1");
        assertThat(apiGet(admin, BASE + "/questions/export?date=2000-01-01").expect(404).json.get("code").asText())
                .isEqualTo("SCHEDULE_DAY_NOT_FOUND");
        assertThat(apiGet(admin, BASE + "/questions/export?interviewTypes=NOPE").expect(400).json.get("code").asText()).isEqualTo("VALIDATION");

        // 개수 부족 · 대체 질문도 만들어진 질문이 내려가고 상태가 적힌다
        List<NewGradQuestionSet> current = new java.util.ArrayList<NewGradQuestionSet>();
        for (NewGradQuestionSet made : questionSetRepository.findByRecruitmentIdAndApplicantNumberInAndDeletedFalse(rowSeasons.findDefault().getId(),
                java.util.Collections.singletonList("QG-0001"))) {
            if (made.isCurrent()) {
                current.add(made);
            }
        }
        String day = BASE + "/questions/export?date=" + future + "&interviewTypes=JOB&followUps=N";
        try {
            assertThat(statusOnExport(admin, day, current, NewGradQuestionSet.SHORT)).isEqualTo("개수 부족");
            assertThat(statusOnExport(admin, day, current, NewGradQuestionSet.FALLBACK)).isEqualTo("대체 질문");
        } finally {
            mark(current, NewGradQuestionSet.OK);
        }
    }

    private String statusOnExport(String admin, String url, List<NewGradQuestionSet> sets, String result) throws Exception {
        mark(sets, result);
        JsonNode export = apiGet(admin, url).expect(200).json;
        JsonNode rows = export.get("rows");
        assertThat(rows.size()).as("질문 수는 그대로").isEqualTo(5);
        assertThat(export.get("excluded").get("check").asInt()).as("내려간 것은 빠진 수에 세지 않는다").isZero();
        return rows.get(0).get(9).asText();
    }

    private void mark(List<NewGradQuestionSet> sets, String result) {
        for (NewGradQuestionSet set : sets) {
            set.setGenerationResult(result);
        }
        questionSetRepository.saveAll(sets);
    }

    @Test
    void scheduleFilesBecomeGroupsAndGroupsCanBeEditedUntilTheirDayPasses() throws Exception {
        String admin = login("E1001");
        String past = Times.today().minusDays(3).toString();
        String today = Times.today().toString();
        String future = Times.today().plusDays(6).toString();
        JsonNode up = uploadSchedule(admin, "APPLICANT", "일정_지원자.xlsx", scheduleApplicants(
                new String[] { "SG-0002", "조둘", "SC2", "2", future }, new String[] { "SG-0001", "조하나", "SC2", "1", future },
                new String[] { "SG-0003", "목록에없음", "SC10", "1", future }, new String[] { "SG-0004", "지난조", "SA1", "1", past },
                new String[] { "SG-0005", "오늘조", "SB1", "1", today })).expect(200).json;
        assertThat(up.get("kind").asText()).isEqualTo("APPLICANT");
        assertThat(up.get("name").asText()).isEqualTo("지원자 일정");
        assertThat(up.get("rows").asInt()).isEqualTo(5);
        uploadTable(admin, "applicant", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field" },
                new String[][] { { "SG-0001", "조하나", "OPEN", "가상사업부", "회로설계", "전기전자" }, { "SG-0002", "조둘", "OPEN", "가상사업부", "회로설계", "전기전자" },
                        { "SG-0009", "조없음", "OPEN", "가상사업부", "회로설계", "전기전자" } })).expect(200);
        // 일정에만 있고 사용자로는 없는 사번(E1012. 사내 사람 정보에는 있다)은 면접위원으로 더해진다
        uploadSchedule(admin, "INTERVIEWER", "일정_면접위원.xlsx", sheet(
                new String[] { "번호", "평가위원조", "평가위원번호", "평가위원아이디", "구분", "녹스아이디", "이름", "회사명", "부서명", "사번" },
                new String[][] { { "1", "SC2", "1", "SC2-1", "위원장", "E1002", "박준호", "가상회사", "SW개발1팀", "junho" },
                        { "2", "SC2", "2", "SC2-2", "", "E1012", "서예린", "가상회사", "AI연구소", "" },
                        { "3", "SA1", "1", "SA1-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" },
                        { "4", "SC10", "1", "SC10-1", "", "E1003", "이하린", "가상회사", "HW설계팀", "" } })).expect(200);
        assertThat(uploadSchedule(admin, "ELSE", "일정.xlsx", scheduleApplicants(new String[] { "X", "X", "X1", "1", future })).expect(400).json
                .get("code").asText()).isEqualTo("VALIDATION");

        JsonNode schedule = apiGet(admin, BASE + "/schedule").expect(200).json;
        JsonNode items = schedule.get("items");
        // 순서: 날짜 → 조 코드(SC2 가 SC10 보다 앞)
        assertThat(codes(items)).containsExactly("SA1", "SB1", "SC2", "SC10");
        JsonNode sa1 = items.get(0);
        assertThat(sa1.get("locked").asBoolean()).as("면접일이 지난 조").isTrue();
        assertThat(items.get(1).get("locked").asBoolean()).as("오늘의 조는 고칠 수 있다").isFalse();
        JsonNode sc2 = items.get(2);
        assertThat(sc2.get("date").asText()).isEqualTo(future);
        assertThat(sc2.get("applicants").get(0).get("applicantNo").asText()).as("순번대로").isEqualTo("SG-0001");
        assertThat(sc2.get("applicants").get(0).get("known").asBoolean()).isTrue();
        // 지원부문 · 직무 · 전공은 일정 파일의 값이 아니라 지원자 표의 값이다(일정 표에는 저장하지 않는다)
        assertThat(sc2.get("applicants").get(0).get("applyDivision").asText()).isEqualTo("가상사업부");
        assertThat(sc2.get("interviewType").asText()).as("면접 종류를 주지 않으면 인성").isEqualTo("PERSONALITY");
        assertThat(sc2.get("updatedAt").asText()).isNotEmpty();
        assertThat(sc2.get("interviewers").size()).isEqualTo(2);
        assertThat(sc2.get("interviewers").get(0).get("knoxId").asText()).as("면접위원은 녹스아이디 열의 값(사번 열은 읽지 않는다. 2026-12-18)").isEqualTo("E1002");
        assertThat(items.get(3).get("applicants").get(0).get("known").asBoolean()).as("지원자 목록에 없는 접수번호").isFalse();
        JsonNode summary = schedule.get("summary");
        assertThat(summary.get("groups").asInt()).isEqualTo(4);
        assertThat(summary.get("days").asInt()).isEqualTo(3);
        assertThat(summary.get("applicants").asInt()).isEqualTo(5);
        assertThat(summary.get("interviewers").asInt()).isEqualTo(3);
        assertThat(summary.get("unknownApplicants").asInt()).isEqualTo(3);
        assertThat(summary.get("unassignedApplicants").asInt()).isEqualTo(1);
        assertThat(summary.get("lockedGroups").asInt()).isEqualTo(1);
        assertThat(schedule.get("unassigned").get(0).get("applicantNo").asText()).isEqualTo("SG-0009");

        // 일정으로 들어온 면접위원은 로그인할 수 있다(권한의 근거 = 조의 면접일)
        String member = login("E1012");
        JsonNode me = apiGet(member, "/api/v1/me").expect(200).json;
        assertThat(me.toString()).contains("서예린");

        // 넣을 사람 찾기: 같은 날 다른 조에 있는 면접위원, 인사 정보의 사번, 지금 조와 순번
        JsonNode members = apiGet(admin, BASE + "/schedule/members?q=이하린&groupCode=SC2").expect(200).json.get("items");
        assertThat(members.get(0).get("employeeNo").asText()).isEqualTo("E1003");
        assertThat(members.get(0).get("sameDay").get(0).asText()).isEqualTo("SC10");
        assertThat(apiGet(admin, BASE + "/schedule/members?q=e1010&groupCode=SC2").expect(200).json.get("items").get(0).get("name").asText())
                .as("인사 정보의 사번").isEqualTo("한지우");
        assertThat(apiGet(admin, BASE + "/schedule/members?q=").expect(200).json.get("items").size()).isZero();
        JsonNode found = apiGet(admin, BASE + "/schedule/applicants?q=SG-000").expect(200).json.get("items");
        assertThat(find(found, "applicantNo", "SG-0002").get("groupCode").asText()).isEqualTo("SC2");
        assertThat(find(found, "applicantNo", "SG-0002").get("order").asInt()).isEqualTo(2);
        assertThat(find(found, "applicantNo", "SG-0009").get("groupCode").isNull()).isTrue();
        assertThat(find(found, "applicantNo", "SG-0004").get("locked").asBoolean()).isTrue();

        // 조 고치기: 순서를 바꾸고, 조가 없던 지원자와 다른 조의 지원자를 넣고, 면접위원을 바꾼다
        JsonNode saved = api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SC2",
                "{\"interviewers\":[{\"employeeNo\":\"E1013\"},{\"employeeNo\":\"E1002\"}],\"applicants\":[\"SG-0009\",\"SG-0003\",\"SG-0001\"]}")
                        .expect(200).json;
        assertThat(saved.get("groupCode").asText()).isEqualTo("SC2");
        assertThat(saved.get("applicants").size()).isEqualTo(3);
        assertThat(saved.get("applicants").get(0).get("applicantNo").asText()).isEqualTo("SG-0009");
        assertThat(saved.get("applicants").get(0).get("order").asInt()).isEqualTo(1);
        assertThat(saved.get("applicants").get(2).get("order").asInt()).isEqualTo(3);
        // 조 안의 면접위원 순서(평가위원번호)는 저장하지 않는다: 사번 순서로 보이고 번호는 그 순서대로 1부터다
        assertThat(values(saved.get("interviewers"), "employeeNo")).containsExactly("E1002", "E1013");
        assertThat(saved.get("interviewers").get(0).get("memberNo").asInt()).isEqualTo(1);
        JsonNode after = apiGet(admin, BASE + "/schedule").expect(200).json;
        JsonNode sc10 = find(after.get("items"), "groupCode", "SC10");
        assertThat(sc10.get("applicants").size()).as("지원자를 모두 뺀 조도 날짜와 함께 남는다").isZero();
        assertThat(sc10.get("date").asText()).isEqualTo(future);
        assertThat(after.get("summary").get("unassignedApplicants").asInt()).as("SG-0002 가 조에서 빠졌다").isEqualTo(1);
        JsonNode scheduleFiles = apiGet(admin, BASE + "/schedule-files").expect(200).json.get("items");
        // 일정 파일 칸은 면접 종류 × 파일 종류로 넷이다. 올리지 않은 기술면접 칸은 비어 있다. 올린 기록은 올린 때 · 사람만
        // 칸의 순서는 직무 → 인성이다(2026-12-18 사용자 결정. 앞에는 인성 → 직무였다)
        assertThat(scheduleFiles.size()).isEqualTo(4);
        assertThat(scheduleFiles.get(0).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(scheduleFiles.get(1).get("interviewType").asText()).isEqualTo("JOB");
        assertThat(scheduleFiles.get(0).get("upload").isNull()).isTrue();
        assertThat(scheduleFiles.get(2).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(scheduleFiles.get(3).get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(fieldNames(scheduleFiles.get(2).get("upload"))).isEqualTo("uploadedAt,uploadedBy");

        // 막는 것: 지난 조, 지난 조의 지원자 데려오기, 없는 조, 같은 사람 두 번, 없는 사람
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SA1", "{\"interviewers\":[],\"applicants\":[]}").expect(409).json
                .get("code").asText()).isEqualTo("SCHEDULE_LOCKED");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SC2", "{\"interviewers\":[],\"applicants\":[\"SG-0004\"]}").expect(409)
                .json.get("code").asText()).isEqualTo("SCHEDULE_LOCKED");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/NOPE", "{}").expect(404).json.get("code").asText())
                .isEqualTo("GROUP_NOT_FOUND");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SC2", "{\"applicants\":[\"SG-0001\",\"SG-0001\"]}").expect(400).json
                .get("code").asText()).isEqualTo("VALIDATION");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SC2", "{\"interviewers\":[{\"employeeNo\":\"NOBODY\"}]}").expect(400)
                .json.get("code").asText()).isEqualTo("MEMBER_NOT_FOUND");
        assertThat(api(HttpMethod.PUT, admin, BASE + "/schedule/groups/SC2", "{\"applicants\":[\"SG-7777\"]}").expect(400).json.get("code")
                .asText()).isEqualTo("APPLICANT_NOT_FOUND");
        api(HttpMethod.PUT, login("E1002"), BASE + "/schedule/groups/SC2", "{}").expect(403);

        // 내려받기: 올리는 양식과 같은 열, 고친 내용이 들어 있다. 하루만 받을 수도 있다
        JsonNode export = apiGet(admin, BASE + "/schedule/export?date=" + future).expect(200).json;
        JsonNode applicantFile = export.get("files").get(0);
        assertThat(applicantFile.get("fileName").asText()).isEqualTo("면접일정_임원_지원자_" + future.replace("-", "") + ".xlsx");
        assertThat(applicantFile.get("columns").get(6).asText()).isEqualTo("평가위원조");
        assertThat(applicantFile.get("rows").size()).isEqualTo(3);
        assertThat(applicantFile.get("rows").get(0).get(0).asInt()).as("번호는 1부터 다시").isEqualTo(1);
        assertThat(applicantFile.get("rows").get(0).get(2).asText()).isEqualTo("SG-0009");
        JsonNode memberFile = export.get("files").get(1);
        assertThat(memberFile.get("columns").size()).isEqualTo(14);
        assertThat(memberFile.get("rows").size()).isEqualTo(3);
        assertThat(apiGet(admin, BASE + "/schedule/export").expect(200).json.get("files").get(0).get("rows").size()).isEqualTo(5);
        assertThat(apiGet(admin, BASE + "/schedule/export?date=2000-01-01").expect(404).json.get("code").asText())
                .isEqualTo("SCHEDULE_DAY_NOT_FOUND");

        // 지원자 일정 파일을 다시 올리면 화면에서 고친 내용은 새 파일의 내용으로 바뀐다(2026-12-14: 그 면접 종류의 지원자 일정 전체. 면접일이 지난 조만 남는다)
        uploadSchedule(admin, "APPLICANT", "일정_지원자2.xlsx", scheduleApplicants(new String[] { "SG-0001", "조하나", "SC2", "1", future }))
                .expect(200);
        JsonNode reset = apiGet(admin, BASE + "/schedule").expect(200).json;
        assertThat(values(find(reset.get("items"), "groupCode", "SC2").get("applicants"), "applicantNo")).containsExactly("SG-0001");
        assertThat(find(reset.get("items"), "groupCode", "SA1").get("applicants").size()).as("면접일이 지난 조는 다시 올려도 남는다").isEqualTo(1);
        // 임원면접의 지원자 일정 칸(2026-12-18 부터 직무가 앞이라 셋째 칸이다. 앞에는 첫 칸이었다)
        JsonNode personalityFile = apiGet(admin, BASE + "/schedule-files").expect(200).json.get("items").get(2);
        assertThat(personalityFile.get("interviewType").asText()).isEqualTo("PERSONALITY");
        assertThat(personalityFile.get("upload").get("uploadedAt").asText()).isNotEmpty();
    }

    @Test
    void uploadedByIsDashWhenTheUploaderHasNoName() throws Exception {
        // 올린 사람의 이름이 없으면(이름 없이 들어온 로그인) 올리기 응답의 uploadedBy 는 목록(GET)과 같이 "-"
        com.interview.auth.dto.CurrentUser nameless = new com.interview.auth.dto.CurrentUser("E1001", null, com.interview.user.dto.UserRole.ADMIN);
        byte[] basic = sheet(new String[] { "applicant_no", "name", "applicant_type", "job_category", "final_education" },
                new String[][] { { "KN-0001", "이름없음", "OPEN", "회로설계", "학사" } });
        ObjectNode up = applicantService.upload(null, "applicant", new org.springframework.mock.web.MockMultipartFile("file", "기본사항.xlsx", XLSX, basic),
                nameless);
        assertThat(up.get("uploadedBy").asText()).isEqualTo("-");
        String future = Times.today().plusDays(5).toString();
        ObjectNode sched = scheduleService.upload(null, "APPLICANT", null, java.util.Collections.<org.springframework.web.multipart.MultipartFile>singletonList(
                new org.springframework.mock.web.MockMultipartFile("file", "일정.xlsx", XLSX, scheduleApplicants(new String[] { "KN-0001", "이름없음", "KN1", "1", future }))),
                nameless);
        assertThat(sched.get("uploadedBy").asText()).isEqualTo("-");
    }

    // ---- 도우미 ----

    private Result uploadTable(String token, String table, String fileName, byte[] content) throws Exception {
        return uploadTo(token, BASE + "/applicant-files", fileName, content, "table", table);
    }

    private Result uploadSchedule(String token, String kind, String fileName, byte[] content) throws Exception {
        return uploadTo(token, BASE + "/schedule-files", fileName, content, "kind", kind);
    }

    /** 지원자 일정 파일. 줄: [접수번호, 이름, 평가위원조, 순번, 면접일자] */
    private static byte[] scheduleApplicants(String[]... rows) throws Exception {
        String[][] lines = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            lines[i] = new String[] { String.valueOf(i + 1), r[1], r[0], "부문값", "회로설계", "전기전자", r[2], r[3], r[4], "오전" };
        }
        return sheet(new String[] { "번호", "이름", "접수번호", "부문", "직군", "전공계열", "평가위원조", "평가조", "면접일자", "시간" }, lines);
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

    private static JsonNode find(JsonNode items, String field, String value) {
        for (JsonNode item : items) {
            if (value.equals(item.path(field).asText())) {
                return item;
            }
        }
        return null;
    }

    private static java.util.List<String> values(JsonNode items, String field) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        for (JsonNode item : items) {
            out.add(item.get(field).asText());
        }
        return out;
    }

    private static java.util.List<String> codes(JsonNode groups) {
        java.util.List<String> codes = new java.util.ArrayList<String>();
        for (JsonNode g : groups) {
            codes.add(g.get("groupCode").asText());
        }
        return codes;
    }

    /** JSON 객체의 칸 이름을 쉼표로 이은 것(순서 그대로). */
    private static String fieldNames(JsonNode o) {
        java.util.List<String> names = new java.util.ArrayList<String>();
        java.util.Iterator<String> it = o.fieldNames();
        while (it.hasNext()) {
            names.add(it.next());
        }
        return String.join(",", names);
    }

    private static void assertNoBlind(String text) {
        assertThat(text).doesNotContain(BIRTH).doesNotContain(NATION).doesNotContain(MILITARY).doesNotContain(REGION).doesNotContain("표에없는값JH");
    }
}
