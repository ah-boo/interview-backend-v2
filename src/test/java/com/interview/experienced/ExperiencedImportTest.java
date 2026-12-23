package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.entity.ExpApplicantEducation;
import com.interview.experienced.applicant.entity.ExpApplicantSeqKey;
import com.interview.experienced.applicant.repository.ExpApplicantCertificateRepository;
import com.interview.experienced.applicant.repository.ExpApplicantEducationRepository;
import com.interview.experienced.applicant.repository.ExpApplicantMotivationRepository;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.sync.entity.ExpImport;
import com.interview.experienced.sync.entity.ExpImportResult;
import com.interview.experienced.sync.entity.ExpImportResultKey;
import com.interview.experienced.sync.repository.ExpImportRepository;
import com.interview.experienced.sync.repository.ExpImportResultRepository;
import com.interview.experienced.sync.service.ExpImporter;
import com.interview.experienced.sync.service.ExpImports;
import com.interview.experienced.sync.service.ExperiencedSource;
import com.interview.support.ApiTestSupport;

/**
 * 경력 불러오기의 새 규칙(`docs/db-v2/20261204/experienced-db.md` 2절. 2026-12-05): 새 지원자만 받고, 받은 지원자마다 결과를 남기고,
 * 유형은 서버가 정하고, 한 번에 하나만 돈다. 가져오는 곳은 견본(FakeExperiencedSource, 지원자 24명)이다.
 * 테스트끼리 DB 를 같이 쓰므로 누가 먼저 불러왔는지에 기대지 않는다.
 */
class ExperiencedImportTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";

    @Autowired
    private ExpApplicantRepository applicantRepository;
    @Autowired
    private ExpApplicantEducationRepository educationRepository;
    @Autowired
    private ExpApplicantMotivationRepository motivationRepository;
    @Autowired
    private ExpApplicantCertificateRepository certificateRepository;
    @Autowired
    private ExpImportRepository importRepository;
    @Autowired
    private ExpImportResultRepository resultRepository;
    @Autowired
    private ExpAttachmentRepository attachmentRepository;
    @Autowired
    private ExpImporter importer;
    @Autowired
    private ExpImports imports;
    @Autowired
    private ExperiencedSource source;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void onlyNewApplicantsAreStoredAndEveryReceivedApplicantGetsAResult() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        // 받은 불러오기는 지원자 줄에 남기지 않고(2026-12-15 import_id 없앰) 불러오기 결과의 NEW 줄로 찾는다
        Map<String, ExpImportResult> newRows = new HashMap<String, ExpImportResult>();
        for (ExpImportResult r : resultRepository.findAll()) {
            if ("NEW".equals(r.getResultCode()) && !r.isDeleted()) {
                assertThat(newRows.put(r.getApplicantNumber(), r)).isNull(); // 지원자마다 NEW 는 한 줄
            }
        }
        // 한 번 불러온 뒤에는 모두 우리 쪽에 있다. 지원자 정보는 칸마다 저장된다
        List<ExpApplicant> stored = applicantRepository.findByDeletedFalseOrderByApplicantNumberAsc();
        assertThat(stored).hasSize(24);
        Map<String, ExpApplicant> byId = new HashMap<String, ExpApplicant>();
        for (ExpApplicant a : stored) {
            byId.put(a.getApplicantNumber(), a);
            assertThat(a.getName()).isNotEmpty();
            assertThat(a.getApplyDepartmentName()).isNotEmpty();
            // JD 를 찾을 코드 넷(2026-12-18)
            assertThat(a.getDepartmentCode()).isNotEmpty();
            assertThat(a.getLargeJobCode()).isNotEmpty();
            assertThat(a.getMiddleJobCode()).isNotEmpty();
            assertThat(a.getSmallJobCode()).isNotEmpty();
            assertThat(a.getDataBaseAt()).isNotNull();
            // 받은 뒤로 고쳐진 적이 없는 줄만 본다: 다른 테스트가 먼저 받아 둔 지원자를 여기서 고치면 등록 · 수정 아이디가 달라진다(도는 순서에 기대지 않게. 2026-12-22)
            if (a.getCreatedAt().equals(a.getUpdatedAt())) {
                assertThat(a.getCreatedBy()).isEqualTo(a.getUpdatedBy());
            }
            // 유형은 서버가 학력 · 근무경력으로 정한다(견본은 넷 가운데 하나가 나오게 지어냈다)
            assertThat(a.getApplicantType()).isIn("PHD", "CAREER", "CAREER_PHD", "CAREER_MASTER");
            // 받은 불러오기의 결과에 새로 받음으로 남아 있다
            ExpImportResult received = newRows.get(a.getApplicantNumber());
            assertThat(received).isNotNull();
            assertThat(received.getResultCode()).isEqualTo("NEW");
            assertThat(received.getApplicantType()).isEqualTo(a.getApplicantType());
        }
        ExpApplicant next = byId.get("EX-2026-0005");
        ExpApplicantEducation edu = educationRepository.findById(new ExpApplicantSeqKey("EX-2026-0005", Integer.valueOf(1))).orElse(null);
        assertThat(edu).isNotNull();
        assertThat(edu.getEducationLevel()).isEqualTo("학사");
        assertThat(edu.getGraduationStatus()).isEqualTo("졸업");
        assertThat(edu.getAdmissionAt().toLocalTime().toString()).isEqualTo("00:00");
        // 어학자격은 받은 순번, 지원동기는 받은 순서대로 서버가 붙인 순번
        assertThat(certificateRepository.findById(new ExpApplicantSeqKey("EX-2026-0005", Integer.valueOf(1)))).isPresent();
        assertThat(motivationRepository.findById(new ExpApplicantSeqKey("EX-2026-0005", Integer.valueOf(1))).get().getItemName()).isEqualTo("지원 동기");
        assertThat(motivationRepository.findById(new ExpApplicantSeqKey("EX-2026-0005", Integer.valueOf(2))).get().getContent()).isNotEmpty();

        // 다시 불러온다: 이미 있는 지원자는 건너뛰고 정보를 다시 넣지 않는다
        java.time.LocalDateTime createdAt = next.getCreatedAt();
        JsonNode again = api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200).json;
        JsonNode last = again.get("lastSync");
        assertThat(last.get("applicants").asInt()).isEqualTo(24);
        assertThat(last.get("added").asInt()).isZero();
        assertThat(last.get("existing").asInt()).isEqualTo(24);
        assertThat(last.get("untyped").asInt()).isZero();
        assertThat(last.get("attachments").asInt()).isZero();
        assertThat(last.get("interviews").asInt()).isEqualTo(46);
        assertThat(last.get("by").asText()).isEqualTo("김서연");
        assertThat(again.get("applicantCount").asInt()).isEqualTo(24);
        assertThat(again.get("running").asBoolean()).isFalse();
        assertThat(again.get("lastFailure").isNull()).isTrue();
        // 2026-12-07 부터 응답의 results 에는 새로 받은 지원자만 싣는다(건너뛴 수는 lastSync.existing). 지원자별 결과는 그대로 남긴다
        assertThat(again.get("results").size()).isZero();
        assertThat(last.get("updated").asInt()).isZero();
        assertThat(again.get("lastScheduleSync").get("interviews").asInt()).isEqualTo(46);
        assertThat(again.get("lastScheduleSync").get("at").isNull()).isFalse();
        List<ExpImportResult> skipped = resultRepository.findByImportIdAndResultCodeAndDeletedFalseOrderByApplicantNumberAsc(
                last.get("importId").asText(), ExpImportResult.EXISTS);
        assertThat(skipped).hasSize(24);
        for (ExpImportResult r : skipped) {
            assertThat(r.getApplicantType()).isNull();
            assertThat(r.getApplicantName()).isNotEmpty();
        }
        ExpApplicant same = applicantRepository.findById("EX-2026-0005").get();
        assertThat(same.getCreatedAt()).isEqualTo(createdAt);
        assertThat(resultRepository.findById(new ExpImportResultKey(newRows.get("EX-2026-0005").getImportId(), "EX-2026-0005")).get().getResultCode()).isEqualTo("NEW");
        assertThat(applicantRepository.count()).isEqualTo(24);

        // 불러오기 기록: 성공으로 끝났고 수가 채워져 있다. 등록아이디는 누른 관리자의 사번
        ExpImport record = importRepository.findById(last.get("importId").asText()).get();
        assertThat(record.getId()).matches("EXI[0-9]{16}");
        assertThat(record.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(record.getFinishedAt()).isNotNull();
        assertThat(record.getCreatedBy()).isEqualTo("E1001");
        assertThat(record.getExistingApplicantCount()).isEqualTo(24);
        assertThat(record.getKind()).isEqualTo("APPLICANT");
        assertThat(record.getReceivedScheduleCount()).as("면접 일정은 따로 받는다").isNull();
        // 면접 일정 받기는 기록이 따로 남는다(2026-12-17)
        ExpImport schedule = importRepository.findById(again.get("lastScheduleSync").get("importId").asText()).get();
        assertThat(schedule.getKind()).isEqualTo("SCHEDULE");
        assertThat(schedule.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(schedule.getReceivedScheduleCount()).isEqualTo(46);
        assertThat(schedule.getScheduleAlertCount()).isZero();
        assertThat(schedule.getReceivedApplicantCount()).isNull();
    }

    /**
     * 수정된 지원자(2026-12-17): 받은 내용이 우리 DB 의 것과 하나라도 다르면(기준일이 그대로여도. 칸마다 직접 비교한다) 첨부파일 · 사전 리포트 · 질문을 모두 지우고
     * 새 지원자처럼 다시 만든다. 내용이 같으면 기준일이 바뀌어도 건너뛴다. 면접일이 지난 면접이 있는 지원자는 바꾸지 않는다.
     * 다른 테스트와 DB 를 같이 쓰므로 끝에 견본의 내용으로 되돌린다.
     */
    @Test
    void changedApplicantsAreWipedAndMadeAgainLikeNewOnes() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final String id = "EX-2026-0015"; // 견본에서 면접 일정이 없는 지원자
        final String past = "EX-2026-0001"; // 견본에서 지난 면접이 있는 지원자
        await("처음 만든 사전 리포트와 질문", settled(admin, id));
        ExpApplicant before = applicantRepository.findById(id).get();
        ExpApplicant pastBefore = applicantRepository.findById(past).get();
        int reportsBefore = count("ITV_EXP_PRE_RPT", id);
        long educationsBefore = educations(id);
        List<ExpAttachment> filesBefore = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(id);
        assertThat(live("ITV_EXP_PRE_RPT", id)).isEqualTo(1);
        try {
            // 1. 정보만 바뀌었다: 발굴경로 · 학력 한 줄 더함. 기준일(수정일)은 그대로다 — 내용으로 가른다
            Map<String, List<ObjectNode>> changed = source.fetchApplicants(null);
            ObjectNode row = find(changed.get(ExpKinds.APPLICANT), id);
            row.put("sourcing_channel", "수정된 경로");
            // JD 를 찾을 코드 넷도 고친 값으로 저장해야 다음 불러오기에서 다시 "수정됨"이 되지 않는다(2026-12-18)
            row.put("dept_code", "D999");
            row.put("large_job_code", "LJ9");
            row.put("middle_job_code", "MJ99");
            row.put("small_job_code", "SJ999");
            ObjectNode pastRow = find(changed.get(ExpKinds.APPLICANT), past);
            pastRow.put("sourcing_channel", "받지 않을 경로");
            ObjectNode extra = find(changed.get(ExpKinds.EDUCATION), id).deepCopy();
            extra.put("seq", 9);
            extra.put("edu_level", "수료 과정");
            extra.put("is_final_education", "N");
            extra.put("graduation_status", "수료");
            changed.get(ExpKinds.EDUCATION).add(extra);
            ExpImport first = imports.begin("E1001", ExpImport.KIND_APPLICANT);
            importer.runApplicants(first.getId(), changed, "E1001", "김서연", false);

            first = importRepository.findById(first.getId()).get();
            assertThat(first.getKind()).isEqualTo("APPLICANT");
            assertThat(first.getStatus()).isEqualTo("SUCCEEDED");
            assertThat(first.getNewApplicantCount()).isZero();
            assertThat(first.getUpdatedApplicantCount()).isEqualTo(1);
            assertThat(first.getExistingApplicantCount()).isEqualTo(23);
            assertThat(first.getNewAttachmentCount()).as("첨부파일을 모두 새로 받는다").isEqualTo(filesBefore.size());
            assertThat(first.getReceivedScheduleCount()).as("면접 일정은 따로 받는다").isNull();
            ExpImportResult result = resultRepository.findById(new ExpImportResultKey(first.getId(), id)).get();
            assertThat(result.getResultCode()).isEqualTo("UPDATED");
            assertThat(result.getApplicantType()).isEqualTo(before.getApplicantType());
            assertThat(resultRepository.findById(new ExpImportResultKey(first.getId(), past)).get().getResultCode()).as("면접일이 지난 지원자는 건너뛴다").isEqualTo("EXISTS");
            ExpApplicant after = applicantRepository.findById(id).get();
            assertThat(after.getSourcingChannel()).isEqualTo("수정된 경로");
            assertThat(new String[] { after.getDepartmentCode(), after.getLargeJobCode(), after.getMiddleJobCode(), after.getSmallJobCode() })
                    .containsExactly("D999", "LJ9", "MJ99", "SJ999");
            assertThat(after.getName()).isEqualTo(before.getName());
            assertThat(after.getCreatedAt()).as("처음 받은 때는 그대로").isEqualTo(before.getCreatedAt());
            assertThat(after.getUpdatedAt()).isAfter(before.getUpdatedAt());
            assertThat(after.getSourceUpdatedAt()).as("기준일은 그대로다").isEqualTo(before.getSourceUpdatedAt());
            assertThat(educations(id)).isEqualTo(educationsBefore + 1);
            assertThat(educationRepository.findById(new ExpApplicantSeqKey(id, Integer.valueOf(9))).get().getEducationLevel()).isEqualTo("수료 과정");
            assertThat(applicantRepository.findById(past).get().getSourcingChannel()).isEqualTo(pastBefore.getSourcingChannel());
            assertThat(applicantRepository.findById(past).get().getUpdatedAt()).isEqualTo(pastBefore.getUpdatedAt());
            // 앞의 첨부파일은 모두 지우고 새 줄로 넣는다(앞에 뽑은 글이 남지 않는다)
            List<ExpAttachment> filesAfter = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(id);
            assertThat(filesAfter).hasSize(filesBefore.size());
            for (ExpAttachment f : filesBefore) {
                assertThat(attachmentRepository.findById(f.getId()).get().isDeleted()).isTrue();
            }
            // 화면의 결과에는 수정된 지원자도 실린다
            JsonNode view = apiGet(admin, BASE + "/applicant-sync").expect(200).json;
            assertThat(view.get("lastSync").get("updated").asInt()).isEqualTo(1);
            assertThat(view.get("lastSync").get("added").asInt()).isZero();
            assertThat(view.get("results").size()).isEqualTo(1);
            assertThat(view.get("results").get(0).get("applicantId").asText()).isEqualTo(id);
            assertThat(view.get("results").get(0).get("result").asText()).isEqualTo("UPDATED");
            assertThat(view.get("lastScheduleSync").get("interviews").asInt()).isEqualTo(46);
            // 사전 리포트와 질문을 새 지원자처럼 처음부터 만든다: 앞의 것은 지워지고 새것 하나씩만 남는다
            await("지우고 새로 만든 사전 리포트와 질문", settled(admin, id));
            assertThat(count("ITV_EXP_PRE_RPT", id)).isEqualTo(reportsBefore + 1);
            assertThat(live("ITV_EXP_PRE_RPT", id)).isEqualTo(1);
            assertThat(latestCause("ITV_EXP_PRE_RPT", "PRE_RPT_ID", id)).isEqualTo("FIRST");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ITV_EXP_QST_MST WHERE APLCNT_NO = ? AND DEL_YN = 'N' AND PERSONA_ID IS NULL",
                    Integer.class, id)).as("면접 종류마다 기본 질문이 하나씩만 남는다").isEqualTo(2);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ITV_EXP_QST_MST WHERE APLCNT_NO = ? AND DEL_YN = 'N' AND REG_DT < ?",
                    Integer.class, id, java.sql.Timestamp.valueOf(after.getUpdatedAt()))).as("앞의 질문 묶음은 모두 지운다").isZero();

            // 2. 같은 내용을 다시 받는다. 기준일만 나중으로 바뀌었다: 내용이 같아 건너뛰고 다시 만들지 않는다
            int reportsNow = count("ITV_EXP_PRE_RPT", id);
            row.put("source_updated_at", Times.now().toString());
            ExpImport second = imports.begin("E1001", ExpImport.KIND_APPLICANT);
            importer.runApplicants(second.getId(), changed, "E1001", "김서연", false);
            second = importRepository.findById(second.getId()).get();
            assertThat(second.getUpdatedApplicantCount()).isZero();
            assertThat(second.getExistingApplicantCount()).isEqualTo(24);
            assertThat(count("ITV_EXP_PRE_RPT", id)).isEqualTo(reportsNow);

            // 3. 첨부파일 목록이 바뀌었다: 첫 파일은 크기가 달라지고, 새 파일이 하나 생겼다
            ObjectNode firstFile = find(changed.get(ExpKinds.ATTACHMENT), id);
            firstFile.put("file_size", firstFile.get("file_size").asLong() + 1);
            ObjectNode newFile = firstFile.deepCopy();
            newFile.put("seq", 8);
            newFile.put("file_key", id + "/" + filesBefore.get(0).getSequenceNumber());
            newFile.put("file_name", id + "_추가서류.pdf");
            changed.get(ExpKinds.ATTACHMENT).add(newFile);
            ExpImport third = imports.begin("E1001", ExpImport.KIND_APPLICANT);
            importer.runApplicants(third.getId(), changed, "E1001", "김서연", false);
            third = importRepository.findById(third.getId()).get();
            assertThat(third.getUpdatedApplicantCount()).isEqualTo(1);
            assertThat(third.getNewAttachmentCount()).isEqualTo(filesBefore.size() + 1);
            List<ExpAttachment> filesThird = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(id);
            assertThat(filesThird).hasSize(filesBefore.size() + 1);
            assertThat(filesThird.get(0).getId()).as("새 줄이다").isNotEqualTo(filesAfter.get(0).getId());
            assertThat(filesThird.get(0).getRound()).isEqualTo(1);
            assertThat(filesThird.get(0).getFileSize()).isEqualTo(filesBefore.get(0).getFileSize().longValue() + 1);
            await("첨부파일이 바뀌어 새로 만든 사전 리포트와 질문", settled(admin, id));
            assertThat(count("ITV_EXP_PRE_RPT", id)).isEqualTo(reportsNow + 1);
            assertThat(live("ITV_EXP_PRE_RPT", id)).isEqualTo(1);
        } finally {
            // 견본의 내용으로 되돌린다(내용이 달라 수정된 것으로 받는다)
            ExpImport back = imports.begin("E1001", ExpImport.KIND_APPLICANT);
            importer.runApplicants(back.getId(), source.fetchApplicants(null), "E1001", "김서연", false);
            await("되돌린 뒤의 사전 리포트와 질문", settled(admin, id));
        }
        ExpApplicant restored = applicantRepository.findById(id).get();
        assertThat(restored.getSourcingChannel()).isEqualTo(before.getSourcingChannel());
        assertThat(restored.getSmallJobCode()).isEqualTo(before.getSmallJobCode());
        assertThat(educations(id)).isEqualTo(educationsBefore);
        assertThat(attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(id)).hasSize(filesBefore.size());
        assertThat(applicantRepository.count()).isEqualTo(24);
    }

    /**
     * 비교는 내용만 본다: 뷰가 주는 줄의 순서와 기준일 · 데이터기준일만 다르면 수정이 아니다.
     * 받은 값은 자르지 않는다(2026-12-17 사용자 결정): 우리 칸보다 길면 저장하지 않고 어느 지원자의 어느 칸인지 알리며 멈춘다.
     */
    @Test
    void orderOnlyChangesAreSkippedAndTooLongValuesStopTheImport() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        final String id = "EX-2026-0016";

        Map<String, List<ObjectNode>> shuffled = source.fetchApplicants(null);
        for (String kind : new String[] { ExpKinds.EDUCATION, ExpKinds.WORK, ExpKinds.RESEARCH, ExpKinds.CERT, ExpKinds.ACTIVITY, ExpKinds.ATTACHMENT }) {
            java.util.Collections.reverse(shuffled.get(kind));
        }
        for (ObjectNode a : shuffled.get(ExpKinds.APPLICANT)) {
            a.put("source_updated_at", Times.now().toString());
            a.put("data_base_date", "2031-01-01");
        }
        ExpImport same = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        importer.runApplicants(same.getId(), shuffled, "E1001", "김서연", false);
        same = importRepository.findById(same.getId()).get();
        assertThat(same.getUpdatedApplicantCount()).as("순서 · 기준일만 다르다").isZero();
        assertThat(same.getExistingApplicantCount()).isEqualTo(24);

        String schoolBefore = educationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(
                java.util.Collections.singletonList(id)).get(0).getSchoolName();
        int reportsBefore = count("ITV_EXP_PRE_RPT", id);
        StringBuilder longName = new StringBuilder();
        while (longName.length() < 101) {
            longName.append("가");
        }
        Map<String, List<ObjectNode>> tooLong = source.fetchApplicants(null);
        find(tooLong.get(ExpKinds.EDUCATION), id).put("school_name", longName.toString());
        ExpImport stopped = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        try {
            importer.runApplicants(stopped.getId(), tooLong, "E1001", "김서연", false);
            org.assertj.core.api.Assertions.fail("칸보다 긴 값인데 멈추지 않았다");
        } catch (com.interview.common.ApiException e) {
            assertThat(e.getCode()).isEqualTo("EXP_VALUE_TOO_LONG");
            assertThat(e.getMessage()).contains(id).contains("school_name").contains("101자").contains("100자");
        } finally {
            imports.fail(stopped.getId(), "E1001", "테스트: 칸보다 긴 값");
        }
        assertThat(educationRepository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(
                java.util.Collections.singletonList(id)).get(0).getSchoolName()).as("잘린 값을 저장하지 않는다").isEqualTo(schoolBefore);
        assertThat(count("ITV_EXP_PRE_RPT", id)).as("지우지도 다시 만들지도 않는다").isEqualTo(reportsBefore);
        assertThat(applicantRepository.count()).isEqualTo(24);

        // JD 를 찾을 코드도 자르지 않는다(사업부 코드 120자. 2026-12-18)
        StringBuilder longCode = new StringBuilder();
        while (longCode.length() < 121) {
            longCode.append('D');
        }
        Map<String, List<ObjectNode>> longDept = source.fetchApplicants(null);
        find(longDept.get(ExpKinds.APPLICANT), id).put("dept_code", longCode.toString());
        ExpImport stoppedAgain = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        try {
            importer.runApplicants(stoppedAgain.getId(), longDept, "E1001", "김서연", false);
            org.assertj.core.api.Assertions.fail("사업부 코드가 칸보다 긴데 멈추지 않았다");
        } catch (com.interview.common.ApiException e) {
            assertThat(e.getCode()).isEqualTo("EXP_VALUE_TOO_LONG");
            assertThat(e.getMessage()).contains("dept_code").contains("121자").contains("120자");
        } finally {
            imports.fail(stoppedAgain.getId(), "E1001", "테스트: 칸보다 긴 사업부 코드");
        }
        assertThat(applicantRepository.findById(id).get().getDepartmentCode()).as("긴 값을 저장하지 않는다").isNotEqualTo(longCode.toString());

        // 채용담당자는 사내 USERS 에서 찾은 녹스아이디만 넣는다(2026-12-19 사용자 규칙). 없는 ID 는 저장하지 않고 멈춘다
        String recruiter = applicantRepository.findById(id).get().getRecruiterId();
        assertThat(recruiter).isNotEmpty();
        Map<String, List<ObjectNode>> unknown = source.fetchApplicants(null);
        find(unknown.get(ExpKinds.APPLICANT), id).put("recruiter_code", "NOBODY99");
        ExpImport stoppedThird = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        try {
            importer.runApplicants(stoppedThird.getId(), unknown, "E1001", "김서연", false);
            org.assertj.core.api.Assertions.fail("사내 인사 정보에 없는 채용담당자인데 멈추지 않았다");
        } catch (com.interview.common.ApiException e) {
            assertThat(e.getCode()).isEqualTo("EXP_RECRUITER_NOT_FOUND");
            assertThat(e.getMessage()).contains("지원자 " + id + " NOBODY99");
        } finally {
            imports.fail(stoppedThird.getId(), "E1001", "테스트: 없는 채용담당자");
        }
        assertThat(applicantRepository.findById(id).get().getRecruiterId()).isEqualTo(recruiter);
        // 대소문자만 다르게 온 ID 는 USERS 의 값으로 바꿔 보므로 "수정됨"이 되지 않고 저장된 값도 그대로다
        Map<String, List<ObjectNode>> lower = source.fetchApplicants(null);
        find(lower.get(ExpKinds.APPLICANT), id).put("recruiter_code", " " + recruiter.toLowerCase(java.util.Locale.ROOT) + " ");
        ExpImport cased = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        importer.runApplicants(cased.getId(), lower, "E1001", "김서연", false);
        assertThat(importRepository.findById(cased.getId()).get().getUpdatedApplicantCount()).isZero();
        assertThat(applicantRepository.findById(id).get().getRecruiterId()).isEqualTo(recruiter);
    }

    private static ObjectNode find(List<ObjectNode> rows, String applicantId) {
        for (ObjectNode r : rows) {
            if (applicantId.equals(r.path("applicant_id").asText())) {
                return r;
            }
        }
        throw new IllegalStateException(applicantId);
    }

    private int count(String table, String applicantId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE APLCNT_NO = ?", Integer.class, applicantId).intValue();
    }

    /** 지우지 않은 줄 수. */
    private int live(String table, String applicantId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE APLCNT_NO = ? AND DEL_YN = 'N'", Integer.class, applicantId).intValue();
    }

    private long educations(String applicantId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ITV_EXP_APLCNT_EDU WHERE APLCNT_NO = ?", Long.class, applicantId).longValue();
    }

    private String latestCause(String table, String key, String applicantId) {
        return jdbc.queryForList("SELECT CRT_CAUSE FROM " + table + " WHERE APLCNT_NO = ? ORDER BY REG_DT DESC, " + key + " DESC", String.class, applicantId).get(0);
    }

    /** 사전 리포트가 다 만들어졌고 두 면접 종류의 질문이 모두 정상이며 만드는 중인 것이 없다. */
    private java.util.concurrent.Callable<Boolean> settled(final String admin, final String applicantId) {
        return new java.util.concurrent.Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode d = apiGet(admin, BASE + "/applicants/" + applicantId).expect(200).json;
                if (!"SUCCEEDED".equals(d.get("briefInfo").get("status").asText())) {
                    return Boolean.FALSE;
                }
                for (JsonNode set : d.get("interviews")) {
                    if (!"OK".equals(set.get("status").asText())) {
                        return Boolean.FALSE;
                    }
                }
                return jdbc.queryForObject("SELECT COUNT(*) FROM ITV_EXP_QST_MST WHERE APLCNT_NO = ? AND GEN_RSLT IN ('RUNNING', 'RETRY')",
                        Integer.class, applicantId).intValue() == 0;
            }
        };
    }

    @Test
    void onlyOneImportRunsAtATime() throws Exception {
        String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        long before = importRepository.count();
        ExpImport running = new ExpImport();
        running.setStatus(ExpImport.RUNNING);
        running.stamp("E1001", Times.now());
        running = importRepository.saveAndFlush(running);
        try {
            assertThat(api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(409).json.get("code").asText()).isEqualTo("IMPORT_RUNNING");
            assertThat(importRepository.count()).isEqualTo(before + 1);
            assertThat(apiGet(admin, BASE + "/applicant-sync").expect(200).json.get("running").asBoolean()).isTrue();
            // 불러오던 서버가 멈춰 오래 남은 줄은 실패로 돌리고 새로 불러온다
            running.setCreatedAt(Times.now().minusMinutes(ExpImports.STALE_MINUTES + 1));
            importRepository.saveAndFlush(running);
            api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
            ExpImport stale = importRepository.findById(running.getId()).get();
            assertThat(stale.getStatus()).isEqualTo("FAILED");
            assertThat(stale.getFinishedAt()).isNotNull();
            assertThat(stale.getReceivedApplicantCount()).isNull();
        } finally {
            importRepository.deleteById(running.getId());
        }
    }

    /** 이 서버가 돌리고 있는 불러오기는 30분이 넘어도 멈춘 것으로 보지 않는다(2026-12-22). 끝난 뒤에 남은 줄만 시간으로 본다. */
    @Test
    void anImportThisServerIsRunningIsNeverTakenForStuck() {
        ExpImport mine = imports.begin("E1001", ExpImport.KIND_APPLICANT);
        ExpImport next = null;
        try {
            mine.setCreatedAt(Times.now().minusMinutes(ExpImports.STALE_MINUTES + 1));
            importRepository.saveAndFlush(mine);

            assertThatThrownBy(() -> imports.begin("E1001", ExpImport.KIND_APPLICANT)).isInstanceOf(ApiException.class)
                    .satisfies(e -> assertThat(((ApiException) e).getCode()).isEqualTo("IMPORT_RUNNING"));
            assertThat(importRepository.findById(mine.getId()).get().getStatus()).as("돌고 있는 줄은 그대로다").isEqualTo(ExpImport.RUNNING);

            // 이 서버에서 끝났는데 줄이 "불러오는 중"으로 남았으면(서버가 멈췄던 것과 같다) 앞과 같이 실패로 돌리고 새로 시작한다
            imports.finished(mine.getId());
            next = imports.begin("E1001", ExpImport.KIND_APPLICANT);
            assertThat(importRepository.findById(mine.getId()).get().getStatus()).isEqualTo(ExpImport.FAILED);
        } finally {
            imports.finished(mine.getId());
            importRepository.deleteById(mine.getId());
            if (next != null) {
                imports.finished(next.getId());
                importRepository.deleteById(next.getId());
            }
        }
    }
}
