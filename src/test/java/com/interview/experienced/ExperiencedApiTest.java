package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.attachment.service.AttachmentStore;
import com.interview.experienced.attachment.service.ExpAttachments;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.service.ExpCandidates;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.repository.ExpImportRepository;
import com.interview.experienced.sync.service.ExpAutoSync;
import com.interview.support.ApiTestSupport;

/**
 * 관리자 > 경력(API 명세의 "관리자 경력" 장): 지원자 정보 가져오기 · 지원자와 질문 · 첨부파일 추출 · 면접 일정 · 면접 평가.
 * 가져오는 곳은 견본(FakeExperiencedSource, 지원자 24명)이다. 가져온 줄은 종류마다 하나라 테스트끼리 같은 줄을 본다.
 * 그래서 테스트마다 먼저 한 번 가져온다(다시 가져와도 같은 사람이 나온다).
 * 견본의 자리: 1번(EX-2026-0001)은 면접일이 지난 지원자, 4번은 오늘 면접, 5번은 다음 평일 면접(첨부파일 정상),
 * 6번은 앞으로 면접(추출할 수 없는 형식의 첨부파일이 있다), 15번은 일정이 없는 지원자다.
 */
class ExperiencedApiTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String PAST = "EX-2026-0001";
    private static final String TODAY = "EX-2026-0004";
    private static final String NEXT = "EX-2026-0005";
    private static final String BAD_FILE = "EX-2026-0006";
    private static final String NO_SCHEDULE = "EX-2026-0015";

    @Autowired
    private ExpStore store;
    @Autowired
    private ExpAutoSync autoSync;
    @Autowired
    private ExpImportRepository importRepository;
    @Autowired
    private ExpAttachmentRepository attachmentRepository;
    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private AttachmentStore attachmentStore;
    @Autowired
    private ExpReportWork reportWork;

    @Autowired
    private ExperiencedProperties hideProps;

    /** 유형이 있는 지원자는 마지막 면접일 + hide-days 가 지나면 어디서도 빠진다(2026-12-06). 날 수를 아주 작게 해 견본으로 본다. */
    @Test
    void typedApplicantsAreHiddenAfterHideDays() throws Exception {
        String admin = login("E1001");
        JsonNode before = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        int all = before.get("applicantCount").asInt();
        int hide = hideProps.getHideDays();
        try {
            hideProps.setHideDays(-3650); // 일정이 있는 유형 있는 지원자 모두가 "지났다"
            JsonNode after = apiGet(admin, BASE + "/applicant-sync").expect(200).json;
            int hidden = after.get("hiddenCount").asInt();
            assertThat(hidden).isGreaterThan(0);
            assertThat(after.get("applicantCount").asInt()).isEqualTo(all - hidden);
            JsonNode list = apiGet(admin, BASE + "/applicants?size=100").expect(200).json;
            assertThat(list.get("total").asInt()).isEqualTo(all - hidden);
            apiGet(admin, BASE + "/applicants/" + NEXT).expect(404);
        } finally {
            hideProps.setHideDays(hide);
        }
        assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("hiddenCount").asInt()).isZero();
    }

    /** 정해진 때의 가져오기(매일 19:30)는 관리자가 단추를 누른 것과 같다. 누른 사람은 시스템으로 남는다(2026-12-17). */
    @Test
    void scheduledSyncDoesTheSameAsTheButton() throws Exception {
        String admin = login("E1001");
        // 서버가 뜬 직후 놓친 차례를 채울 때 보는 "가장 최근의 정해진 때": 19:30 전이면 어제, 지났으면 오늘
        assertThat(ExpAutoSync.lastDue("0 30 19 * * *", java.time.LocalDateTime.of(2026, 12, 17, 8, 0)))
                .isEqualTo(java.time.LocalDateTime.of(2026, 12, 16, 19, 30));
        assertThat(ExpAutoSync.lastDue("0 30 19 * * *", java.time.LocalDateTime.of(2026, 12, 17, 19, 30)))
                .isEqualTo(java.time.LocalDateTime.of(2026, 12, 17, 19, 30));
        assertThat(ExpAutoSync.lastDue("-", Times.now())).isNull();
        assertThat(autoSync.runOnce()).isTrue();
        // 방금 가져왔으므로 놓친 것이 없다. 다음 정해진 때가 지나면(내일 이 시각 + 하루) 놓친 것으로 본다
        assertThat(autoSync.missed(Times.now())).isFalse();
        assertThat(autoSync.missed(Times.now().plusDays(2))).isTrue();
        JsonNode view = apiGet(admin, BASE + "/applicant-sync").expect(200).json;
        assertThat(view.get("lastSync").get("by").asText()).isEqualTo("시스템");
        assertThat(view.get("lastSync").get("applicants").asInt()).isEqualTo(24);
        assertThat(view.get("applicantCount").asInt()).isEqualTo(24);
        assertThat(view.get("running").asBoolean()).isFalse();
        // 단추로 다시 가져와도 새 지원자는 없다(이미 받았다)
        JsonNode again = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        assertThat(again.get("lastSync").get("existing").asInt()).isEqualTo(24);
    }

    /** 불러오던 서버가 멈춰 "불러오는 중"으로 남은 기록: 30분이 지나면 화면의 단추가 풀리고, 서버를 켤 때 놓친 것으로 본다(2026-12-23). */
    @Test
    void importLeftRunningByAStoppedServerDoesNotLockTheButton() throws Exception {
        String admin = login("E1001");
        assertThat(autoSync.runOnce()).isTrue();
        LocalDateTime now = Times.now();
        ExpImport left = new ExpImport();
        left.setKind(ExpImport.KIND_SCHEDULE);
        left.setStatus(ExpImport.RUNNING);
        left.stamp("SYSTEM", now.plusSeconds(1));
        left = importRepository.saveAndFlush(left);
        try {
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("running").asBoolean()).as("30분 안이면 불러오는 중이다").isTrue();
            assertThat(autoSync.missed(now)).isFalse();
            assertThat(autoSync.missed(now.plusMinutes(32))).as("30분이 지났으면 놓친 것이다").isTrue();
            // 가장 최근 기록이 31분 전에 시작한 채 남은 모습
            for (ExpImport i : importRepository.findAll()) {
                i.stamp(i.getCreatedBy(), i.getId().equals(left.getId()) ? now.minusMinutes(31) : i.getCreatedAt().minusHours(1));
                importRepository.saveAndFlush(i);
            }
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("running").asBoolean()).isFalse();
        } finally {
            importRepository.deleteById(left.getId());
        }
    }

    @Test
    void syncStoresRowsWithoutBlindColumnsAndKeepsApplicantsWhoseInterviewDayHasPassed() throws Exception {
        String admin = login("E1001");
        JsonNode first = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        assertThat(first.get("items").size()).isEqualTo(9);
        // 지원동기는 문항마다 한 줄(견본은 지원자마다 두 문항)
        assertThat(find(first.get("items"), "table", "exp_motivation").get("rows").asInt()).isEqualTo(48);
        assertThat(first.get("applicantCount").asInt()).isEqualTo(24);
        assertThat(find(first.get("items"), "table", "exp_applicant").get("rows").asInt()).isEqualTo(24);
        assertThat(find(first.get("items"), "table", "exp_interview").get("name").asText()).isEqualTo("면접 일정");
        assertThat(first.get("lastSync").get("by").asText()).isEqualTo("김서연");
        assertThat(first.get("lastSync").get("applicants").asInt()).isEqualTo(24);
        // 일정이 없는 한 명을 뺀 23명에게 기술면접 · HR면접 한 건씩
        assertThat(first.get("lastSync").get("interviews").asInt()).isEqualTo(46);

        // 다시 불러온다: 새로 들어온 사람은 없고(모두 이미 있어 건너뛴다), 면접일이 지난 지원자의 일정은 그대로 둔다
        JsonNode second = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        assertThat(second.get("lastSync").get("added").asInt()).isZero();
        assertThat(second.get("lastSync").get("existing").asInt()).isEqualTo(24);
        assertThat(second.get("lastSync").get("skipped").asInt()).as("existing 의 새 이름").isEqualTo(24);
        assertThat(second.get("untypedCount").asInt()).isGreaterThanOrEqualTo(0);
        assertThat(second.get("hiddenCount").asInt()).as("견본의 면접일은 30일 안이다").isZero();
        assertThat(second.get("lastSync").get("kept").asInt()).isGreaterThan(0);
        assertThat(second.get("applicantCount").asInt()).isEqualTo(24);
        assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("lastSync").get("kept").asInt())
                .isEqualTo(second.get("lastSync").get("kept").asInt());

        JsonNode list = apiGet(admin, BASE + "/applicants?size=50").expect(200).json;
        assertThat(list.get("total").asInt()).isEqualTo(24);
        JsonNode past = find(list.get("items"), "applicantId", PAST);
        assertThat(past.get("closed").asBoolean()).isTrue();
        assertThat(past.get("lastInterviewDate").asText()).isLessThan(Times.today().toString());
        assertThat(find(list.get("items"), "applicantId", NEXT).get("closed").asBoolean()).isFalse();
        assertThat(find(list.get("items"), "applicantId", NO_SCHEDULE).get("lastInterviewDate").isNull()).isTrue();
        JsonNode one = find(list.get("items"), "applicantId", NEXT);
        assertThat(one.get("applicantType").asText()).isEqualTo("CAREER");
        assertThat(one.get("mainCareer").get("employed").asBoolean()).isTrue();
        assertThat(one.get("counts").get("work").asInt()).isGreaterThan(0);
        assertThat(one.get("counts").get("attachment").asInt()).isEqualTo(2);
        // 지원자 상태(2026-12-15. 신입과 같은 구성): 사전 리포트 · 면접 일정, 면접 종류마다의 요약
        assertThat(one.get("briefState").asText()).isIn("NONE", "RUNNING", "READY", "FAILED");
        assertThat(one.get("schedules").size()).isEqualTo(one.get("questions").size());
        assertThat(one.get("scheduleState").asText()).isIn("ALL", "PARTIAL");
        assertThat(find(list.get("items"), "applicantId", NO_SCHEDULE).get("scheduleState").asText()).isEqualTo("NONE");
        assertThat(list.get("interviewKinds").size()).isGreaterThan(0);
        JsonNode firstKind = list.get("interviewKinds").get(0);
        assertThat(firstKind.get("total").asInt()).isEqualTo(firstKind.get("ok").asInt() + firstKind.get("check").asInt() + firstKind.get("running").asInt());
        // 지원자 탭의 요약(2026-12-16): 사전 리포트 생성 상태(전체 지원자), 면접 종류마다 일정이 있는 지원자 수
        JsonNode briefSummary = list.get("briefSummary");
        assertThat(briefSummary.get("total").asInt()).isEqualTo(list.get("questionSummary").get("total").asInt());
        assertThat(briefSummary.get("ready").asInt() + briefSummary.get("running").asInt() + briefSummary.get("failed").asInt()
                + briefSummary.get("none").asInt()).isEqualTo(briefSummary.get("total").asInt());
        assertThat(firstKind.get("scheduled").asInt()).isBetween(1, firstKind.get("total").asInt());
        JsonNode kindCheck = apiGet(admin, BASE + "/applicants?questionState=CHECK&interviewType=" + firstKind.get("interviewType").asText() + "&size=50").expect(200).json;
        assertThat(kindCheck.get("total").asInt()).isEqualTo(firstKind.get("check").asInt());
        // 고르기(2026-12-16. 신입과 같다): 정상만, 사전 리포트 생성 · 미생성, 지원부서
        JsonNode kindOk = apiGet(admin, BASE + "/applicants?questionState=OK&interviewType=" + firstKind.get("interviewType").asText() + "&size=1").expect(200).json;
        assertThat(kindOk.get("total").asInt()).as("화면의 비율 줄 \"정상\"과 같은 수").isEqualTo(firstKind.get("byStatus").get("OK").asInt());
        assertThat(apiGet(admin, BASE + "/applicants?briefState=READY&size=1").expect(200).json.get("total").asInt()).isEqualTo(briefSummary.get("ready").asInt());
        assertThat(apiGet(admin, BASE + "/applicants?briefState=NOT_READY&size=1").expect(200).json.get("total").asInt())
                .isEqualTo(briefSummary.get("total").asInt() - briefSummary.get("ready").asInt());
        assertThat(list.get("applyDepts").size()).isGreaterThan(0);
        // NEW 표시(2026-12-16): 처음 받은 날과 그다음 날까지. 방금 가져온 지원자는 모두 NEW 다
        for (JsonNode item : list.get("items")) {
            assertThat(item.get("isNew").asBoolean()).as(item.get("applicantId").asText()).isTrue();
        }
        int byDept = 0;
        for (JsonNode d : list.get("applyDepts")) {
            JsonNode part = apiGet(admin, BASE + "/applicants?size=50&applyDeptName=" + d.asText()).expect(200).json;
            for (JsonNode item : part.get("items")) {
                assertThat(item.get("applyDeptName").asText()).isEqualTo(d.asText());
            }
            byDept += part.get("total").asInt();
        }
        assertThat(byDept).isLessThanOrEqualTo(list.get("questionSummary").get("total").asInt());
        // 유형이 없는 지원자만(applicantType=NONE)
        JsonNode none = apiGet(admin, BASE + "/applicants?applicantType=NONE&size=50").expect(200).json;
        assertThat(none.get("total").asInt()).isEqualTo(second.get("untypedCount").asInt());
        for (JsonNode item : none.get("items")) {
            assertThat(item.get("applicantType").asText()).isEmpty();
        }
        // 유형으로 거르기, 이름 · 지원자 ID 로 찾기
        JsonNode phd = apiGet(admin, BASE + "/applicants?applicantType=PHD&size=50").expect(200).json;
        assertThat(phd.get("total").asInt()).isEqualTo(6);
        for (JsonNode item : phd.get("items")) {
            assertThat(item.get("applicantType").asText()).isEqualTo("PHD");
            assertThat(item.get("mainCareer").isNull()).isTrue();
        }
        assertThat(apiGet(admin, BASE + "/applicants?q=" + NEXT.toLowerCase()).expect(200).json.get("total").asInt()).isEqualTo(1);

        // 블라인드 칸(성별 · 국적)은 저장하지 않는다. 무엇을 버렸는지만 남는다.
        // 병역은 2026-12-15 부터 저장만 한다: 표에는 있고, 화면 · AI 로 가는 줄에는 없다
        ObjectNode row = store.snapshot().applicant(NEXT);
        assertThat(row.has("gender") || row.has("nationality") || row.has("military_status") || row.has("military_period")).isFalse();
        assertThat(row.has("applicant_type")).isTrue();
        assertThat(store.blindedFields()).contains("gender", "nationality").doesNotContain("military");
        assertThat(applicantRepository.findById(NEXT).orElseThrow(IllegalStateException::new).getMilitaryServiceStatus()).isNotNull();
        String detail = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).text;
        assertThat(detail).doesNotContain("군필").doesNotContain("비대상").doesNotContain("military").doesNotContain("gender");
        JsonNode brief = objectMapper.readTree(detail).get("brief");
        assertThat(Json.write(brief.get("excluded"))).contains("성별").contains("국적").doesNotContain("병역");
        assertThat(brief.get("history").get(0).get("label").asText()).isEqualTo("학력");
        // 최종학력 · 총경력(2026-12-15): NEXT 는 근무경력이 있는 지원자다
        assertThat(brief.get("finalEducation").asText()).isNotEmpty();
        assertThat(brief.get("totalCareer").asText()).isNotEqualTo("없음");
        // Agent 로 가는 프로필(가져온 줄로 만든다)에도 블라인드 값 · 이름 · 지원자 ID가 없다
        ExpStore.Snapshot snapshot = store.snapshot();
        assertThat(ExpCandidates.blinded(snapshot)).contains("gender", "nationality").doesNotContain("military");
        java.util.Map<String, Object> profile = ExpCandidates.profile(snapshot, snapshot.applicant(NEXT));
        assertThat(row.path("name").asText()).isNotEmpty();
        assertThat(Json.write(profile)).doesNotContain("군필").doesNotContain(row.path("name").asText()).doesNotContain(NEXT);
        // 대상 조건과 같은 이름으로 간다(API 명세 4.1. 2026-12-16). 학교명 · 학교 소재지는 가지 않고, 군 복무 기간은 공백 계산에만 쓴다
        assertThat(profile).containsKeys("지원자 기본", "학력", "근무경력", "시스템 계산").doesNotContainKey("지원동기");
        assertThat(Json.write(profile)).contains("\"대표경력\"").contains("\"총 경력(개월)\"").contains("\"졸업 후 경과(개월)\"")
                .doesNotContain("소재지").doesNotContain("학교명").doesNotContain("대학교").doesNotContain("병역").doesNotContain("2010-03").doesNotContain("2011-12");
        // 첨부파일은 제대로 뽑힌 글만 간다(2026-12-23)
        boolean anyText = false;
        for (ExpAttachment file : attachmentRepository.findAll()) {
            if (NEXT.equals(file.getApplicantNumber())) {
                boolean used = ExpAttachment.OK.equals(file.getStatus());
                anyText |= used;
                ObjectNode line = store.snapshot().of(ExpKinds.ATTACHMENT, NEXT).stream()
                        .filter(x -> x.get("seq").asInt() == file.getSequenceNumber().intValue()).findFirst().get();
                assertThat(line.get("content").asText("").isEmpty()).isEqualTo(!used);
            }
        }
        assertThat(Json.write(profile).contains("\"내용\"")).isEqualTo(anyText);

        assertThat(apiGet(admin, BASE + "/applicants/EX-0000-0000").expect(404).json.get("code").asText()).isEqualTo("APPLICANT_NOT_FOUND");
        // 관리자만 쓴다
        String interviewer = login("E1002");
        apiGet(interviewer, BASE + "/applicant-sync").expect(403);
        api(HttpMethod.POST, interviewer, BASE + "/applicant-sync", null).expect(403);
        apiGet(interviewer, BASE + "/applicants").expect(403);
        apiGet(interviewer, BASE + "/schedule").expect(403);
        apiGet(interviewer, BASE + "/reports").expect(403);
        api(HttpMethod.POST, interviewer, BASE + "/questions/regenerate-check", null).expect(403);
        api(HttpMethod.POST, interviewer, BASE + "/attachments/re-extract-check", null).expect(403);
    }

    @Test
    void attachmentsAreExtractedOnSyncAndCanBeReextracted() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);

        JsonNode list = apiGet(admin, BASE + "/applicants?size=50").expect(200).json;
        JsonNode summary = list.get("attachmentSummary");
        assertThat(summary.get("total").asInt()).isGreaterThan(24);
        assertThat(summary.get("byStatus").get("FAILED").asInt()).isGreaterThan(0);
        assertThat(summary.get("byStatus").get("LOW").asInt()).isGreaterThan(0);
        assertThat(summary.get("byStatus").get("RUNNING").asInt()).isZero();
        assertThat(summary.get("byMethod").get("OCR").asInt()).isGreaterThan(0);
        assertThat(summary.get("check").asInt()).isGreaterThan(0);
        assertThat(summary.get("noFile").asInt()).isZero();
        assertThat(list.get("checkCount").asInt()).isGreaterThanOrEqualTo(summary.get("check").asInt());
        JsonNode bad = find(list.get("items"), "applicantId", BAD_FILE);
        assertThat(bad.get("attachments").get("state").asText()).isEqualTo("CHECK");
        assertThat(bad.get("attachments").get("failed").asInt()).isEqualTo(1);
        assertThat(find(list.get("items"), "applicantId", NEXT).get("attachments").get("state").asText()).isEqualTo("OK");
        JsonNode needs = apiGet(admin, BASE + "/applicants?needsCheck=Y&size=50").expect(200).json;
        assertThat(needs.get("total").asInt()).isEqualTo(list.get("checkCount").asInt());
        assertThat(find(needs.get("items"), "applicantId", BAD_FILE)).isNotNull();

        JsonNode detail = apiGet(admin, BASE + "/applicants/" + BAD_FILE).expect(200).json;
        assertThat(detail.get("attachmentState").asText()).isEqualTo("CHECK");
        JsonNode hwp = null;
        JsonNode resume = null;
        for (JsonNode f : detail.get("attachments")) {
            if (f.get("fileName").asText().endsWith(".hwp")) {
                hwp = f;
            }
            if ("이력서".equals(f.get("docType").asText())) {
                resume = f;
            }
        }
        assertThat(hwp.get("kind").asText()).isEqualTo("OTHER");
        assertThat(hwp.get("status").asText()).isEqualTo("FAILED");
        assertThat(hwp.get("reason").asText()).contains("지원하지 않는 파일 형식");
        assertThat(hwp.get("check").asBoolean()).isTrue();
        assertThat(hwp.get("text").asText()).isEmpty();
        assertThat(resume.get("status").asText()).isEqualTo("OK");
        assertThat(resume.get("method").asText()).isEqualTo("TEXT");
        assertThat(resume.get("chars").asInt()).isGreaterThanOrEqualTo(50);
        assertThat(resume.get("text").asText()).contains("이 력 서");
        assertThat(resume.get("round").asInt()).isZero();
        assertThat(resume.get("extractedAt").isNull()).isFalse();
        assertThat(resume.get("extractionStatus").asText()).isEqualTo("OK");
        // 첨부파일은 새 표의 줄이다: 원본을 받아 파일 저장소에 두고(위치), 뽑은 글을 남긴다(글자 수는 글에서 센다). 회차는 1부터
        ExpAttachment stored = attachmentRepository.findById(resume.get("attachmentId").asText()).get();
        assertThat(stored.getId()).matches("EXA[0-9]{16}");
        assertThat(stored.getSourceFileKey()).isEqualTo(BAD_FILE + "/" + resume.get("seq").asInt());
        assertThat(stored.getFileKind()).isEqualTo(resume.get("kind").asText());
        assertThat(stored.getStoragePath()).isNotEmpty();
        assertThat(attachmentStore.read(stored.getStoragePath())).isNotEmpty();
        assertThat(ExpAttachments.chars(stored.getText())).isEqualTo(resume.get("chars").asInt());
        assertThat(stored.getRound()).isEqualTo(1);
        ExpAttachment unsupported = attachmentRepository.findById(hwp.get("attachmentId").asText()).get();
        assertThat(unsupported.getStatus()).isEqualTo("FAILED");
        assertThat(unsupported.getFailureReason()).contains("지원하지 않는 파일 형식");
        assertThat(unsupported.getStoragePath()).isNotEmpty();

        // 파일 하나를 다시 추출한다(정상이어도 된다): 횟수와 누른 사람이 남는다. 형식이 안 맞는 파일은 다시 해도 실패다
        JsonNode again = api(HttpMethod.POST, admin, BASE + "/applicants/" + BAD_FILE + "/attachments/re-extract",
                "{\"seq\":" + resume.get("seq").asInt() + "}").expect(200).json;
        JsonNode resume2 = find(again.get("attachments"), "docType", "이력서");
        assertThat(resume2.get("round").asInt()).isEqualTo(1);
        assertThat(resume2.get("reextractedBy").asText()).isEqualTo("김서연");
        assertThat(resume2.get("status").asText()).isEqualTo("OK");
        // 다시 추출은 받아 둔 원본으로 한다. 회차가 늘고 누른 사람의 사번이 수정아이디에 남는다
        ExpAttachment restored = attachmentRepository.findById(resume.get("attachmentId").asText()).get();
        assertThat(restored.getRound()).isEqualTo(2);
        assertThat(restored.getUpdatedBy()).isEqualTo("E1001");
        assertThat(restored.getStoragePath()).isEqualTo(stored.getStoragePath());
        assertThat(restored.getText()).contains("이 력 서");
        JsonNode all = api(HttpMethod.POST, admin, BASE + "/applicants/" + BAD_FILE + "/attachments/re-extract", "{}").expect(200).json;
        JsonNode hwp2 = find(all.get("attachments"), "seq", String.valueOf(hwp.get("seq").asInt()));
        assertThat(hwp2.get("status").asText()).isEqualTo("FAILED");
        assertThat(hwp2.get("round").asInt()).isEqualTo(1);
        assertThat(find(all.get("attachments"), "docType", "이력서").get("round").asInt()).as("확인이 필요한 파일만 다시 추출한다").isEqualTo(1);

        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + BAD_FILE + "/attachments/re-extract", "{\"seq\":99}").expect(404).json
                .get("code").asText()).isEqualTo("ATTACHMENT_NOT_FOUND");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/attachments/re-extract", "{}").expect(409).json.get("code")
                .asText()).isEqualTo("EXTRACT_NOTHING");
        // 면접일이 지난 지원자의 첨부파일은 다시 추출할 수 없고, 확인 필요로도 세지 않는다
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + PAST + "/attachments/re-extract", "{\"seq\":1}").expect(409).json
                .get("code").asText()).isEqualTo("APPLICANT_CLOSED");
        for (JsonNode f : apiGet(admin, BASE + "/applicants/" + PAST).expect(200).json.get("attachments")) {
            assertThat(f.get("locked").asBoolean()).isTrue();
            assertThat(f.get("check").asBoolean()).isFalse();
        }
        JsonNode bulk = api(HttpMethod.POST, admin, BASE + "/attachments/re-extract-check", null).expect(200).json;
        assertThat(bulk.get("applicants").asInt()).isEqualTo(summary.get("check").asInt());
        assertThat(bulk.get("files").asInt()).isGreaterThanOrEqualTo(bulk.get("applicants").asInt());
    }

    @Test
    void questionsAreGeneratedOnSyncAndLockedFromTheInterviewDay() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);

        // 가져오면 사전 리포트(첨부파일이 모두 끝난 지원자)와 일정이 맞춰진 면접 종류의 질문 만들기를 시작한다(app.experienced.generate-on-sync).
        // 면접일이 오늘이거나 지난 것은 만들지 않는다
        await("다음 평일 면접 지원자의 직무 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "OK".equals(set(apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json, "TECH").get("status").asText());
            }
        });
        JsonNode detail = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json;
        JsonNode job = set(detail, "TECH");
        assertThat(job.get("locked").asBoolean()).isFalse();
        assertThat(job.get("interviewDate").asText()).isGreaterThan(Times.today().toString());
        assertThat(job.get("questions").size()).isEqualTo(job.get("target").asInt());
        assertThat(job.get("questions").get(0).get("text").asText()).isNotEmpty();
        assertThat(job.get("agent").get("track").asText()).isEqualTo("EXPERIENCED");
        // 면접 AI 를 쓰는 면접 종류도 예상 꼬리 질문을 에이전트의 수(처음 값 2)만큼 함께 만든다(2026-12-09)
        assertThat(job.get("agent").get("liveEnabled").asBoolean()).isTrue();
        assertThat(job.get("questions").get(0).get("followUps").size()).as("예상 꼬리 질문 수").isEqualTo(2);
        assertThat(job.get("round").asInt()).isZero();
        // 새 Agent 의 사전 리포트(2026-12-24): 공통 요약은 만들지 않고 면접 종류마다 핵심 이력 · 검증해야 할 내용이 온다
        assertThat(detail.get("brief").get("points").size()).isZero();
        assertThat(job.get("kindSummary").get("keyCareers").size()).as("핵심 이력").isGreaterThan(0);
        assertThat(job.get("kindSummary").get("verificationItems").isArray()).as("검증해야 할 내용(이 견본에는 질문 유형이 없어 비어 있다)").isTrue();
        // 질문은 새 표의 줄이다(질문 번호는 글자). 상태 · 시도 횟수가 함께 나온다
        assertThat(job.get("questions").get(0).get("id").asText()).matches("EQI[0-9]{16}");
        assertThat(job.get("attempts").asInt()).as(job.toString()).isEqualTo(1);
        assertThat(job.get("maxAttempts").asInt()).isEqualTo(3);
        assertThat(job.get("showingPrevious").asBoolean()).isFalse();
        assertThat(job.get("missingAttachments").size()).isZero();
        assertThat(job.get("changedAttachments").size()).isZero();
        assertThat(detail.get("briefInfo").get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(detail.get("briefInfo").get("generatedAt").isNull()).isFalse();
        assertThat(detail.get("briefInfo").get("stale").asBoolean()).isFalse();
        // 일정이 없는 지원자: 사전 리포트도 질문도 만든다(2026-12-17. 앞에는 맞춰진 면접 일정이 없으면 질문을 만들지 않았다)
        await("일정이 없는 지원자의 직무 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode d = apiGet(admin, BASE + "/applicants/" + NO_SCHEDULE).expect(200).json;
                return "SUCCEEDED".equals(d.get("briefInfo").get("status").asText()) && "OK".equals(set(d, "TECH").get("status").asText());
            }
        });
        JsonNode unscheduled = set(apiGet(admin, BASE + "/applicants/" + NO_SCHEDULE).expect(200).json, "TECH");
        assertThat(unscheduled.get("interviewDate").isNull()).isTrue();
        assertThat(unscheduled.get("locked").asBoolean()).isFalse();
        assertThat(unscheduled.get("questions").size()).isGreaterThan(0);

        // 오늘 면접인 지원자: 가져올 때 만든다. 질문이 생긴 뒤에도 당일에는 잠기지 않는다(2026-12-16. 면접일 다음 날부터 잠근다. 면접을 시작하면 잠근다)
        await("오늘 면접인 지원자의 직무 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return "OK".equals(set(apiGet(admin, BASE + "/applicants/" + TODAY).expect(200).json, "TECH").get("status").asText());
            }
        });
        JsonNode today = set(apiGet(admin, BASE + "/applicants/" + TODAY).expect(200).json, "TECH");
        assertThat(today.get("status").asText()).isEqualTo("OK");
        assertThat(today.get("locked").asBoolean()).isFalse();
        assertThat(today.get("check").asBoolean()).isFalse();
        assertThat(today.get("interviewDate").asText()).isEqualTo(Times.today().toString());
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + PAST + "/questions/regenerate", "{\"interviewType\":\"TECH\"}")
                .expect(409).json.get("code").asText()).isEqualTo("QUESTION_LOCKED");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/questions/regenerate", "{\"interviewType\":\"NOPE\"}")
                .expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/EX-0000-0000/questions/regenerate", "{}").expect(404).json.get("code")
                .asText()).isEqualTo("APPLICANT_NOT_FOUND");

        // 정상인 질문도 면접 종류를 짚으면 다시 만든다: 횟수와 누른 사람이 남는다
        api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/questions/regenerate", "{\"interviewType\":\"TECH\"}").expect(200);
        await("다시 만든 직무 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode s = set(apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json, "TECH");
                return "OK".equals(s.get("status").asText()) && s.get("round").asInt() == 1;
            }
        });
        JsonNode redone = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json;
        assertThat(set(redone, "TECH").get("regeneratedBy").asText()).isEqualTo("김서연");
        assertThat(redone.get("briefInfo").get("regeneratedBy").asText()).isEqualTo("김서연");

        // 사전 리포트만 다시 만들기(2026-12-09): 질문은 그대로이고, 그 전에 만든 질문에는 briefChanged 가 붙는다
        assertThat(redone.get("briefInfo").get("locked").asBoolean()).isFalse();
        assertThat(set(redone, "TECH").get("briefChanged").asBoolean()).isFalse();
        JsonNode todayInfo = apiGet(admin, BASE + "/applicants/" + TODAY).expect(200).json.get("briefInfo");
        assertThat(todayInfo.get("locked").asBoolean()).as("면접일 당일은 잠기지 않는다").isFalse();
        assertThat(apiGet(admin, BASE + "/applicants/" + PAST).expect(200).json.get("briefInfo").get("locked").asBoolean()).isTrue();
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + PAST + "/pre-interview-report/regenerate", null)
                .expect(409).json.get("code").asText()).isEqualTo("BRIEF_LOCKED");
        String questionBefore = set(redone, "TECH").get("questions").get(0).get("id").asText();
        api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/pre-interview-report/regenerate", null).expect(200);
        await("사전 리포트만 다시 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode info = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json.get("briefInfo");
                return "SUCCEEDED".equals(info.get("status").asText()) && set(apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json, "TECH")
                        .get("briefChanged").asBoolean();
            }
        });
        JsonNode briefOnly = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json;
        assertThat(set(briefOnly, "TECH").get("questions").get(0).get("id").asText()).as("질문은 그대로").isEqualTo(questionBefore);
        assertThat(set(briefOnly, "TECH").get("round").asInt()).isEqualTo(1);
        assertThat(briefOnly.get("briefInfo").get("regeneratedBy").asText()).isEqualTo("김서연");

        // 목록의 요약
        JsonNode list = apiGet(admin, BASE + "/applicants?q=" + NEXT).expect(200).json;
        JsonNode item = list.get("items").get(0);
        assertThat(find(item.get("questions"), "interviewType", "TECH").get("status").asText()).isEqualTo("OK");
        assertThat(find(item.get("questions"), "interviewType", "TECH").get("count").asInt()).isGreaterThan(0);
        assertThat(list.get("questionSummary").get("total").asInt()).isEqualTo(24);
        assertThat(list.get("questionSummary").get("locked").asInt()).isGreaterThan(0);
        assertThat(list.get("questionSummary").get("lastBatchAt").isNull()).isTrue();
    }

    @Test
    void scheduleFollowsTheImportedRowsAndEndedInterviewsShowTheirReport() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        String today = Times.today().toString();

        JsonNode schedule = apiGet(admin, BASE + "/schedule").expect(200).json;
        assertThat(schedule.get("total").asInt()).isEqualTo(46);
        assertThat(schedule.get("items").size()).isEqualTo(46);
        assertThat(schedule.get("dayCount").asInt()).isEqualTo(8);
        assertThat(schedule.get("days").size()).isEqualTo(8);
        assertThat(schedule.get("byType").size()).isEqualTo(2);
        assertThat(find(schedule.get("byType"), "interviewType", "TECH").get("count").asInt()).isEqualTo(23);
        assertThat(schedule.get("kindMissing").asInt()).isZero();
        assertThat(schedule.get("applicantCount").asInt()).isEqualTo(24);
        assertThat(schedule.get("unscheduled").size()).isEqualTo(1);
        assertThat(schedule.get("unscheduled").get(0).get("applicantId").asText()).isEqualTo(NO_SCHEDULE);
        assertThat(schedule.get("interviewerCount").asInt()).isGreaterThan(3);
        assertThat(schedule.get("lastSync").get("by").asText()).isEqualTo("김서연");

        JsonNode byDay = apiGet(admin, BASE + "/schedule?date=" + today).expect(200).json;
        assertThat(byDay.get("items").size()).isGreaterThan(0);
        assertThat(byDay.get("days").size()).as("days 는 날짜로 거르기 전의 것").isEqualTo(8);
        JsonNode jobToday = null;
        for (JsonNode x : byDay.get("items")) {
            assertThat(x.get("date").asText()).isEqualTo(today);
            if ("TECH".equals(x.get("interviewType").asText()) && TODAY.equals(x.get("applicant").get("applicantId").asText())) {
                jobToday = x;
            }
        }
        assertThat(jobToday).isNotNull();
        assertThat(jobToday.get("interviewId").asText()).as("면접 번호는 우리가 만든 면접 키").matches("EIV[0-9]{16}");
        assertThat(jobToday.get("interviewTypeName").asText()).isNotEmpty();
        assertThat(jobToday.get("kindMissing").asBoolean()).isFalse();
        assertThat(jobToday.get("room").asText()).startsWith("A동");
        assertThat(jobToday.get("status").asText()).isIn("SCHEDULED", "IN_PROGRESS", "DONE");
        assertThat(jobToday.get("interviewers").size()).isEqualTo(3);
        assertThat(jobToday.get("scheduledAt").asText()).startsWith(today);
        assertThat(apiGet(admin, BASE + "/schedule?q=" + TODAY).expect(200).json.get("items").size()).isEqualTo(2);

        // 일정의 면접위원은 계정이 생기고, 경력 면접 일정이 권한의 근거가 된다(ExperiencedGrantSource)
        String memberNo = jobToday.get("interviewers").get(0).get("employeeNo").asText();
        JsonNode users = apiGet(admin, "/api/v1/admin/users").expect(200).json;
        JsonNode member = find(users.get("items"), "employeeNo", memberNo);
        assertThat(member).isNotNull();
        assertThat(member.get("role").asText()).isEqualTo("INTERVIEWER");
        assertThat(member.get("grant").get("experiencedLast").isNull()).isFalse();
        // 권한을 받은 곳의 값(API 명세 8장)
        assertThat(member.get("grant").get("sources").toString()).contains("\"EXPERIENCED_SCHEDULE\"").doesNotContain("\"EXPERIENCED\"");
        final String interviewer = login(memberNo);
        String interviewId = jobToday.get("interviewId").asText();
        JsonNode mine = apiGet(interviewer, "/api/v1/me/experienced/interviews").expect(200).json;
        assertThat(find(mine.get("items"), "interviewId", interviewId)).isNotNull();

        // 끝난 면접만 면접 평가에 나온다. 면접 방에서 시작하고 끝낸다
        final String reportUrl = BASE + "/reports/" + interviewId;
        if (!"DONE".equals(jobToday.get("status").asText())) {
            if ("SCHEDULED".equals(jobToday.get("status").asText())) {
                assertThat(apiGet(admin, reportUrl).expect(404).json.get("code").asText()).isEqualTo("EXP_REPORT_NOT_FOUND");
            }
            String roomId = api(HttpMethod.POST, interviewer, "/api/v1/interviews/" + interviewId + "/room", null).expect(200).json.get("id").asText();
            if ("SCHEDULED".equals(jobToday.get("status").asText())) {
                api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/start", null).expect(200);
                assertThat(find(apiGet(admin, BASE + "/schedule?q=" + TODAY).expect(200).json.get("items"), "interviewType", "TECH").get("status")
                        .asText()).isEqualTo("IN_PROGRESS");
            }
            api(HttpMethod.POST, interviewer, "/api/v1/rooms/" + roomId + "/end", null).expect(200);
        }
        assertThat(find(apiGet(admin, BASE + "/schedule?q=" + TODAY).expect(200).json.get("items"), "interviewType", "TECH").get("status").asText())
                .isEqualTo("DONE");
        // 시작한 면접은 다시 가져와도 그대로다
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        assertThat(find(apiGet(admin, BASE + "/schedule?q=" + TODAY).expect(200).json.get("items"), "interviewType", "TECH").get("status").asText())
                .isEqualTo("DONE");

        await("끝난 면접의 리포트 작업", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                String state = apiGet(admin, reportUrl).expect(200).json.get("state").asText();
                return !"RUNNING".equals(state);
            }
        });
        JsonNode report = apiGet(admin, reportUrl).expect(200).json;
        assertThat(report.get("interviewId").asText()).isEqualTo(interviewId);
        assertThat(report.get("applicant").get("applicantId").asText()).isEqualTo(TODAY);
        assertThat(report.get("agent").get("interviewType").asText()).isEqualTo("TECH");
        assertThat(report.get("report").get("maxAttempts").asInt()).isEqualTo(reportWork.maxAttempts());
        // 메일은 보내지 않는다
        assertThat(report.get("mail").get("total").asInt()).isEqualTo(3);
        assertThat(report.get("mail").get("sent").asInt()).isZero();
        assertThat(report.get("mails").size()).isEqualTo(3);
        assertThat(report.get("mails").get(0).get("status").asText()).isEqualTo("SKIPPED");
        assertThat(report.get("mails").get(0).get("skipReason").asText()).isEqualTo("MAIL_OFF");
        assertThat(report.get("mails").get(0).get("employeeNo").asText()).isEqualTo(memberNo);
        String status = report.get("report").get("status").asText();
        if ("SUCCEEDED".equals(status)) {
            assertThat(report.get("state").asText()).isEqualTo("DONE");
            assertThat(report.get("report").get("content").get("items").size()).isGreaterThan(0);
            assertThat(report.get("report").get("content").get("basis").get("interviewers").asInt()).isEqualTo(3);
            assertThat(report.get("report").get("doneAt").isNull()).isFalse();
        } else {
            // 리포트를 만들지 않는 면접(에이전트의 면접 AI 사용 여부가 N 등)이거나 작업이 실패했다
            assertThat(report.get("state").asText()).isIn("SKIPPED", "CHECK");
            assertThat(report.get("report").get("content").isNull()).isTrue();
        }

        JsonNode reports = apiGet(admin, BASE + "/reports?size=50").expect(200).json;
        assertThat(reports.get("counts").get("ended").asInt()).isGreaterThanOrEqualTo(1);
        // 메일 설정은 기본이 꺼져 있다. 다른 테스트(ExperiencedRoomFlowTest)가 보낸 면접이 있으면 그 수만큼만 센다
        assertThat(reports.get("counts").get("mailDone").asInt()).isLessThan(reports.get("counts").get("ended").asInt());
        assertThat(reports.get("applicantCount").asInt()).isEqualTo(24);
        JsonNode row = find(reports.get("items"), "interviewId", interviewId);
        assertThat(row.get("state").asText()).isEqualTo(report.get("state").asText());
        assertThat(row.get("report").get("status").asText()).isEqualTo(status);
        assertThat(apiGet(admin, BASE + "/reports?state=" + report.get("state").asText() + "&q=" + TODAY).expect(200).json.get("total").asInt())
                .as("이 지원자의 끝난 면접: 이 테스트가 끝낸 기술면접과, 다른 테스트(ExperiencedMyApiTest)가 먼저 끝냈다면 HR면접").isBetween(1, 2);
        assertThat(apiGet(admin, BASE + "/reports?q=없는사람").expect(200).json.get("total").asInt()).isZero();
        assertThat(apiGet(admin, BASE + "/reports/EIV0000000000000000").expect(404).json.get("code").asText()).isEqualTo("EXP_REPORT_NOT_FOUND");
    }

    /** 팝업의 면접 종류 한 칸. */
    private static JsonNode set(JsonNode detail, String interviewType) {
        return find(detail.get("interviews"), "interviewType", interviewType);
    }

    /** 배열에서 field 의 값(글자로 견준다)이 value 인 첫 항목. 없으면 null. */
    private static JsonNode find(JsonNode items, String field, String value) {
        for (JsonNode item : items) {
            if (item.has(field) && value.equals(item.get(field).asText())) {
                return item;
            }
        }
        return null;
    }
}
