package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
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
            assertThat(a.getDataBaseAt()).isNotNull();
            assertThat(a.getCreatedBy()).isEqualTo(a.getUpdatedBy());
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
        assertThat(record.getScheduleAlertCount()).isZero();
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
}
