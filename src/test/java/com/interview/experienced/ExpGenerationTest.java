package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.attachment.service.AttachmentStore;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.dto.ExpCheckPoint;
import com.interview.experienced.generation.entity.ExpKindReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReport;
import com.interview.experienced.generation.entity.ExpPreInterviewReportAttachment;
import com.interview.experienced.generation.entity.ExpQuestion;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpKindReportRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportAttachmentRepository;
import com.interview.experienced.generation.repository.ExpPreInterviewReportRepository;
import com.interview.experienced.generation.repository.ExpQuestionRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.generation.service.ExpGeneration;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.support.ApiTestSupport;

/**
 * 경력 사전 리포트 · 질문 만들기의 규칙(`docs/db-v2/20261204/experienced-db.md` 2절 9번 · 3.13 ~ 3.16절. 2026-12-05):
 * 첨부파일이 끝나면 사전 리포트를, 일정이 맞춰진 면접 종류의 질문을 만들고, 쓴 첨부파일을 남기고, 다시 추출해 글이 달라지면 둘 다 다시 만든다(앞의 줄은 지난 줄로 남는다).
 * 가져오는 곳은 견본(FakeExperiencedSource)이다. 5번(EX-2026-0005)은 다음 평일 면접(첨부파일 정상)이다.
 * 이 테스트는 면접 종류마다 같은 만들기 규칙(리포트 → 면접 종류별 리포트 → 질문, 다시 만들기, 페르소나 묶음)을 두 면접 종류에서 본다.
 * 견본의 HR면접은 늘 같은 날 기술면접 뒤라 "HR면접은 기술면접 뒤에 만든다"(2026-12-21)를 켜 두면 HR면접 것이 생기지 않는다.
 * 그래서 여기서는 그 설정(app.experienced.hr-after-job)을 끄고 돈다. 기다림 · 앞 면접의 결과 싣기는 ExpHrAfterJobTest 가 본다.
 */
class ExpGenerationTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String NEXT = "EX-2026-0005";
    /** 면접 종류별 리포트 테스트의 지원자(면접이 앞으로 평일 3일 뒤. 다른 테스트가 보는 NEXT 의 다시 만든 횟수를 건드리지 않는다). */
    private static final String KIND_APPLICANT = "EX-2026-0007";
    /** 페르소나 묶음 테스트의 지원자(면접이 앞으로 평일 4일 뒤). */
    private static final String PERSONA_APPLICANT = "EX-2026-0008";

    /** 아래 도우미가 보는 지원자. 테스트마다 새 인스턴스라 다른 테스트에 번지지 않는다. */
    private String applicant = NEXT;

    @Autowired
    private ExpPreInterviewReportRepository reportRepository;
    @Autowired
    private ExpPreInterviewReportAttachmentRepository reportFileRepository;
    @Autowired
    private ExpQuestionSetRepository setRepository;
    @Autowired
    private ExpQuestionRepository questionRepository;
    @Autowired
    private ExpAttachmentRepository attachmentRepository;
    @Autowired
    private ExpGeneration generation;
    @Autowired
    private ExpAutoGeneration autoGeneration;
    @Autowired
    private AttachmentStore attachmentStore;
    @Autowired
    private ExpInterviewScheduleRepository scheduleRepository;
    @Autowired
    private ExpKindReportRepository kindRepository;
    @Autowired
    private ExperiencedProperties props;
    @Autowired
    private com.interview.agent.FakeAgentClient fakeAgent;

    @org.junit.jupiter.api.BeforeEach
    void makeBothKindsAtOnce() {
        props.setHrAfterJob(false);
    }

    @org.junit.jupiter.api.AfterEach
    void restoreHrAfterJob() {
        props.setHrAfterJob(true);
    }

    private List<ExpPreInterviewReport> reports() {
        return reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant));
    }

    private List<ExpQuestionSet> defaultSets() {
        List<ExpQuestionSet> out = new ArrayList<ExpQuestionSet>();
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant))) {
            if (s.isDefaultSet()) {
                out.add(s);
            }
        }
        return out;
    }

    private ExpPreInterviewReport currentReport() {
        for (ExpPreInterviewReport r : reports()) {
            if (r.isCurrent()) {
                return r;
            }
        }
        return null;
    }

    private boolean anyInFlight() {
        for (ExpPreInterviewReport r : reports()) {
            if (r.isInFlight()) {
                return true;
            }
        }
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant))) {
            if (k.isInFlight()) {
                return true;
            }
        }
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isInFlight()) {
                return true;
            }
        }
        return false;
    }

    @Test
    void reportAndQuestionsAreMadeFromSettledAttachmentsAndRemadeAfterReextract() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        await("사전 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return currentReport() != null && !anyInFlight() && !defaultSets().isEmpty();
            }
        });

        // 사전 리포트: 지원자마다 지금 쓰는 줄 하나. 만들 때의 첨부파일을 남긴다(쓴 파일은 USED 와 추출 회차)
        ExpPreInterviewReport report = currentReport();
        assertThat(report.getId()).matches("EPR[0-9]{16}");
        assertThat(report.getGenerationStatus()).isEqualTo("SUCCEEDED");
        // 공통 줄에는 내용이 없다(2026-12-30). 핵심 이력은 면접 종류별 줄이 새 Agent 로 만들어 가진다
        assertThat(report.getContent()).isNull();
        assertThat(report.getAiModelName()).isNull();
        assertThat(report.getGeneratedAt()).isNotNull();
        List<ExpAttachment> files = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(NEXT);
        assertThat(files).isNotEmpty();
        List<ExpPreInterviewReportAttachment> used = reportFileRepository
                .findByPreInterviewReportIdInAndDeletedFalse(Collections.singletonList(report.getId()));
        assertThat(used).hasSize(files.size());
        for (ExpPreInterviewReportAttachment row : used) {
            assertThat(row.getUsageStatus()).isEqualTo("USED");
            assertThat(row.getUsedExtractionRound()).isNotNull();
            assertThat(row.getFileName()).isNotEmpty();
        }
        assertThat(ExpGeneration.signature(files)).isEqualTo(ExpGeneration.signatureOf(used));

        // 기본 질문 묶음: 일정이 맞춰진 면접 종류마다 지금 쓰는 줄 하나. 사전 리포트로 만들었다
        // (다른 테스트가 이 지원자의 질문을 다시 만들었을 수 있어 지금 쓰는 줄만 본다)
        List<ExpQuestionSet> sets = new ArrayList<ExpQuestionSet>();
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent()) {
                sets.add(s);
            }
        }
        assertThat(sets).hasSize(2);
        ExpQuestionSet job = null;
        for (ExpQuestionSet s : sets) {
            assertThat(s.getId()).matches("EQS[0-9]{16}");
            assertThat(s.isDone()).isTrue();
            assertThat(s.getCreationCause()).isIn("FIRST", "MANUAL", "ATTACHMENT_CHANGED");
            assertThat(s.getPreInterviewReportId()).isNotNull();
            int mains = 0;
            for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(s.getId()))) {
                assertThat(q.getQuestionText()).isNotEmpty();
                if (q.getParentQuestionId() == null) {
                    mains++;
                }
            }
            assertThat(mains).isEqualTo(s.getTargetQuestionCount().intValue());
        }
        JsonNode detail = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json;
        for (JsonNode i : detail.get("interviews")) {
            if ("TECH".equals(i.get("interviewType").asText())) {
                for (ExpQuestionSet s : sets) {
                    if (s.getAgentId().equals(i.get("agent").get("id").asText())) {
                        job = s;
                    }
                }
            }
        }
        assertThat(job).isNotNull();
        final String firstJobId = job.getId();
        final String firstReportId = report.getId();

        // 다시 불러와도 다시 만들지 않는다(첨부파일이 그대로다)
        final int reportsBefore = reports().size();
        final int setsBefore = defaultSets().size();
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        assertThat(reports()).hasSize(reportsBefore);
        assertThat(defaultSets()).hasSize(setsBefore);

        // 다시 추출해도 글이 같으면 만들지 않는다(2026-12-16). 회차만 늘고 글의 회차는 그대로다
        int seq = files.get(0).getSequenceNumber().intValue();
        Integer textRound = attachmentRepository.findById(files.get(0).getId()).get().usedRound();
        api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/attachments/re-extract", "{\"seq\":" + seq + "}").expect(200);
        ExpAttachment same = attachmentRepository.findById(files.get(0).getId()).get();
        assertThat(same.getRound()).isEqualTo(files.get(0).getRound().intValue() + 1);
        assertThat(same.usedRound()).isEqualTo(textRound);
        assertThat(reports()).hasSize(reportsBefore);
        assertThat(defaultSets()).hasSize(setsBefore);

        // 글이 달라졌으면 사전 리포트와 기본 질문을 다시 만든다(까닭 ATTACHMENT_CHANGED). 앞의 줄은 지난 줄로 남는다
        changeText(same, "한 줄을 더했습니다.");
        api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/attachments/re-extract", "{\"seq\":" + seq + "}").expect(200);
        await("다시 추출 뒤의 사전 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                ExpPreInterviewReport now = currentReport();
                return now != null && !now.getId().equals(firstReportId) && !anyInFlight();
            }
        });
        ExpPreInterviewReport remade = currentReport();
        assertThat(remade.getCreationCause()).isEqualTo("ATTACHMENT_CHANGED");
        assertThat(reports()).hasSize(reportsBefore + 1);
        assertThat(reportRepository.findById(firstReportId).get().isCurrent()).isFalse();
        Integer newRound = attachmentRepository.findById(files.get(0).getId()).get().getRound();
        assertThat(newRound).isEqualTo(files.get(0).getRound().intValue() + 2);
        boolean second = false;
        for (ExpPreInterviewReportAttachment r : reportFileRepository
                .findByPreInterviewReportIdInAndDeletedFalse(Collections.singletonList(remade.getId()))) {
            second = second || (r.getAttachmentId().equals(files.get(0).getId()) && newRound.equals(r.getUsedExtractionRound()));
        }
        assertThat(second).as("다시 추출한 회차를 남긴다").isTrue();
        List<ExpQuestionSet> after = defaultSets();
        assertThat(after).hasSize(setsBefore + 2);
        int current = 0;
        for (ExpQuestionSet s : after) {
            if (s.isCurrent()) {
                current++;
                assertThat(s.getCreationCause()).isEqualTo("ATTACHMENT_CHANGED");
                assertThat(s.getPreInterviewReportId()).isEqualTo(remade.getId());
            }
        }
        assertThat(current).isEqualTo(2);
        assertThat(setRepository.findById(firstJobId).get().isCurrent()).isFalse();
        // 화면: 낡았다는 표시는 없다
        JsonNode view = apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json;
        assertThat(view.get("briefInfo").get("stale").asBoolean()).isFalse();
        for (JsonNode i : view.get("interviews")) {
            assertThat(i.get("status").asText()).isEqualTo("OK");
            assertThat(i.get("changedAttachments").size()).isZero();
        }
    }

    /** 저장소의 원본에 글을 더한다(견본 추출기는 원본의 글을 그대로 읽는다). */
    private void changeText(ExpAttachment a, String more) {
        attachmentStore.put(a.getId(), a.getFileName(), (a.getText() + "\n" + more).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void awaitSettled() throws Exception {
        await("사전 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return currentReport() != null && !anyInFlight();
            }
        });
    }

    /** 질문이 잠긴 면접 종류가 있으면(면접일이 지났다. 당일은 잠기지 않는다) 글이 달라져도 사전 리포트와 질문을 그대로 둔다(2026-12-16. BRIEF_LOCKED 와 같은 규칙). */
    @Test
    void nothingIsRemadeAfterTheInterviewDay() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        applicant = PERSONA_APPLICANT;
        awaitSettled();
        int reports = reports().size();
        int sets = defaultSets().size();
        ExpInterviewSchedule today = null;
        for (ExpInterviewSchedule s : scheduleRepository.findAll()) {
            if (PERSONA_APPLICANT.equals(s.getApplicantNumber()) && !s.isDeleted()) {
                today = s;
            }
        }
        LocalDateTime before = today.getStartAt();
        try {
            // 면접 종류 하나만 어제였다. 다른 하나는 아직 남았다
            today.setStartAt(Times.now().toLocalDate().minusDays(1).atTime(before.toLocalTime()));
            scheduleRepository.save(today);
            ExpAttachment file = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(PERSONA_APPLICANT).get(0);
            changeText(file, "면접일이 지난 뒤에 고친 글입니다.");
            api(HttpMethod.POST, admin, BASE + "/applicants/" + PERSONA_APPLICANT + "/attachments/re-extract",
                    "{\"seq\":" + file.getSequenceNumber() + "}").expect(200);
            assertThat(attachmentRepository.findById(file.getId()).get().getText()).contains("면접일이 지난 뒤에 고친 글");
            assertThat(reports()).hasSize(reports);
            assertThat(defaultSets()).hasSize(sets);
        } finally {
            today.setStartAt(before);
            scheduleRepository.save(today);
        }
        // 잠금이 풀리면(일정이 바뀌었다) 다음에 견줄 때 다시 만든다
        autoGeneration.generationSettled(PERSONA_APPLICANT);
        assertThat(reports()).hasSize(reports + 1);
        awaitSettled();
    }

    /** 만드는 사이에 추출이 끝나 옛 사전 리포트로 만든 질문이 남았으면, 만들기가 끝날 때 다시 만든다. 되풀이하지 않는다(2026-12-16). */
    @Test
    void questionsMadeFromAnOlderReportAreRemadeWhenGenerationSettles() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        applicant = KIND_APPLICANT;
        awaitSettled();
        String oldReport = currentReport().getId();
        ExpAttachment file = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(KIND_APPLICANT).get(0);
        changeText(file, "새로 읽은 글입니다.");
        api(HttpMethod.POST, admin, BASE + "/applicants/" + KIND_APPLICANT + "/attachments/re-extract",
                "{\"seq\":" + file.getSequenceNumber() + "}").expect(200);
        awaitSettled();
        String newReport = currentReport().getId();
        assertThat(newReport).isNotEqualTo(oldReport);
        // 질문 하나가 옛 사전 리포트로 만들어진 채 끝난 모습
        ExpQuestionSet stale = null;
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent()) {
                stale = s;
            }
        }
        stale.setPreInterviewReportId(oldReport);
        setRepository.save(stale);
        int reports = reports().size();
        int sets = defaultSets().size();

        autoGeneration.generationSettled(KIND_APPLICANT);
        awaitSettled();
        assertThat(reports()).as("사전 리포트는 이미 새것이다").hasSize(reports);
        assertThat(defaultSets()).as("그 질문만 다시 만든다").hasSize(sets + 1);
        assertThat(setRepository.findById(stale.getId()).get().isCurrent()).isFalse();
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent()) {
                assertThat(s.getPreInterviewReportId()).isEqualTo(newReport);
            }
        }
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(KIND_APPLICANT))) {
            if (k.isCurrent()) {
                assertThat(k.getPreInterviewReportId()).as("면접 종류별 리포트도 새 사전 리포트로 만든 것이다").isEqualTo(newReport);
            }
        }
        autoGeneration.generationSettled(KIND_APPLICANT);
        assertThat(defaultSets()).as("되풀이하지 않는다").hasSize(sets + 1);
    }

    @Test
    void failedGenerationWaitsForRetryAndStaleRowsAreFailed() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        await("사전 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return currentReport() != null && !anyInFlight() && !defaultSets().isEmpty();
            }
        });
        // 만드는 중인 채 오래된 줄(서버가 멈췄다)은 오류로 치고 다시 시도를 기다린다. 때가 되면 같은 줄로 다시 만든다
        ExpQuestionSet current = null;
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent()) {
                current = s;
            }
        }
        LocalDateTime now = Times.now();
        ExpQuestionSet stuck = new ExpQuestionSet();
        stuck.setApplicantNumber(NEXT);
        stuck.setAgentId(current.getAgentId());
        stuck.setTargetQuestionCount(current.getTargetQuestionCount());
        stuck.setCreationCause(ExpQuestionSet.CAUSE_ATTACHMENT_CHANGED);
        stuck.setLastAttemptedAt(now.minusHours(2));
        stuck.stamp("E1001", now);
        final String stuckId = setRepository.save(stuck).getId();
        // 가장 최근 줄이 만드는 중이면 화면의 상태는 RUNNING 이고, 앞의 지금 쓰는 줄의 질문은 그대로 보인다
        JsonNode running = null;
        for (JsonNode i : apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json.get("interviews")) {
            if (current.getAgentId().equals(i.get("agent").get("id").asText())) {
                running = i;
            }
        }
        assertThat(running.get("status").asText()).isEqualTo("RUNNING");
        assertThat(running.get("questions").size()).isGreaterThan(0);
        assertThat(api(HttpMethod.POST, admin, BASE + "/applicants/" + NEXT + "/questions/regenerate",
                "{\"interviewType\":\"" + running.get("interviewType").asText() + "\"}").expect(409).json.get("code").asText())
                        .isEqualTo("QUESTION_RUNNING");

        generation.sweep(now);
        ExpQuestionSet waiting = setRepository.findById(stuckId).get();
        assertThat(waiting.getGenerationResult()).isEqualTo("RETRY");
        assertThat(waiting.getNextAttemptAt()).isAfter(now);
        assertThat(waiting.getFailureReason()).contains("서버가 멈춰");
        assertThat(waiting.getAttemptCount()).isEqualTo(1);
        JsonNode retry = null;
        for (JsonNode i : apiGet(admin, BASE + "/applicants/" + NEXT).expect(200).json.get("interviews")) {
            if (current.getAgentId().equals(i.get("agent").get("id").asText())) {
                retry = i;
            }
        }
        assertThat(retry.get("status").asText()).isEqualTo("RETRY");
        assertThat(retry.get("nextRetryAt").isNull()).isFalse();

        // 다시 시도할 때가 되면 같은 줄을 다시 돌린다(시도 횟수 + 1). 다 만들면 그 줄이 지금 쓰는 줄이 된다
        generation.sweep(waiting.getNextAttemptAt().plusSeconds(1));
        await("다시 시도", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return setRepository.findById(stuckId).get().isDone();
            }
        });
        ExpQuestionSet done = setRepository.findById(stuckId).get();
        assertThat(done.getAttemptCount()).isEqualTo(2);
        assertThat(done.isCurrent()).isTrue();
        assertThat(setRepository.findById(current.getId()).get().isCurrent()).isFalse();
    }

    /**
     * 경력도 신입과 같은 순서로 만든다(2026-12-15 사용자 결정): 사전 리포트(공통 부분) → 면접 종류별 리포트(질문 유형마다 요약 + 확인할 점) → 질문.
     * 사전 리포트만 다시 만들면 공통 부분과 면접 종류별 리포트를 모두 새로 만들고, 그 뒤에 질문을 다시 만들면 확인할 점 하나에서 질문 하나를 만든다.
     */
    @Test
    void kindReportsAndCheckPointsAreMadeAndShown() throws Exception {
        applicant = KIND_APPLICANT;
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        await("사전 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return currentReport() != null && !anyInFlight() && !defaultSets().isEmpty();
            }
        });
        // 질문 유형이 있어야 요약 · 확인할 점이 생긴다(견본에는 질문 유형이 없다): 이 지원자의 면접 종류마다 둘씩 넣고 끝나면 지운다
        final String url = BASE + "/applicants/" + applicant;
        List<String[]> addedTypes = new ArrayList<String[]>();
        for (JsonNode i : apiGet(admin, url).expect(200).json.get("interviews")) {
            String agentId = i.get("agent").get("id").asText();
            for (String name : new String[] { "확인점 유형 가", "확인점 유형 나" }) {
                String id = api(HttpMethod.POST, admin, "/api/v1/agents/" + agentId + "/question-types",
                        "{\"name\":\"" + name + "\",\"description\":\"확인하려는 것\",\"criteria\":\"직접 한 일을 확인한다.\",\"target\":\"ALL\","
                                + "\"examples\":\"직접 맡은 일을 말씀해 주세요.\"}").expect(200).json.get("id").asText();
                addedTypes.add(new String[] { agentId, id });
            }
        }
        try {
            kindReportsAndCheckPoints(admin, url);
        } finally {
            for (String[] t : addedTypes) {
                api(HttpMethod.DELETE, admin, "/api/v1/agents/" + t[0] + "/question-types/" + t[1], null);
            }
        }
    }

    private void kindReportsAndCheckPoints(final String admin, final String url) throws Exception {
        // 사전 리포트만 다시 만들기: 공통 부분과 면접 종류마다의 리포트를 함께 만든다
        JsonNode started = api(HttpMethod.POST, admin, url + "/pre-interview-report/regenerate", "{}").expect(200).json;
        assertThat(started.get("briefInfo").get("status").asText()).isEqualTo("RUNNING");
        assertThat(api(HttpMethod.POST, admin, url + "/pre-interview-report/regenerate", "{}").expect(409).json.get("code").asText())
                .isEqualTo("BRIEF_RUNNING");
        await("사전 리포트와 면접 종류별 리포트", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !anyInFlight();
            }
        });
        JsonNode brief = apiGet(admin, url).expect(200).json;
        assertThat(brief.get("briefInfo").get("status").asText()).isEqualTo("SUCCEEDED");
        java.util.Set<String> kindIds = new java.util.HashSet<String>();
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant))) {
            if (k.isCurrent()) {
                kindIds.add(k.getId());
                assertThat(k.getId()).matches("EKR[0-9]{16}");
                assertThat(k.getCreationCause()).isEqualTo(ExpQuestionSet.CAUSE_MANUAL);
                assertThat(k.getPreInterviewReportId()).isEqualTo(currentReport().getId());
                assertThat(k.getPromptVersion()).isEqualTo(ExpGeneration.PROMPT_KIND);
                // 새 Agent 의 리포트(2026-12-24): 핵심 이력은 CARR_SUMM, 검증해야 할 내용은 CHK_PNT 에 있고 요약 칸은 비운다
                assertThat(k.getSummaryItems()).isNull();
                assertThat(k.getAiModelName()).isNull();
                assertThat(k.getCareerSummary().isArray()).isTrue();
                assertThat(k.getCareerSummary().get(0).get("title").asText()).isNotEmpty();
                assertThat(k.getCareerSummary().get(0).get("evidence").get(0).get("quote").asText()).isNotEmpty();
                assertThat(k.getCheckPoints().size()).isEqualTo(2);
                assertThat(k.getCheckPoints().get(0).get("questionTypeId").asText()).startsWith("QTP");
                assertThat(k.getCheckPoints().get(0).get("questionTypeName").asText()).isNotEmpty();
                assertThat(k.getCheckPoints().get(0).get("issue").asText()).isNotEmpty();
                // 앞의 질문 경로는 검증해야 할 내용을 확인할 점(제목 · 설명)으로 읽는다
                List<ExpCheckPoint> rows = ExpCheckPoint.of(k);
                assertThat(rows).hasSize(2);
                assertThat(rows.get(0).getQuestionTypeId()).startsWith("QTP");
                assertThat(rows.get(0).getTitle()).isEqualTo(k.getCheckPoints().get(0).get("issue").asText());
                assertThat(rows.get(0).getContent()).isEqualTo(k.getCheckPoints().get(0).get("reason").asText());
            }
        }
        assertThat(kindIds).hasSize(brief.get("interviews").size());
        // 공통 줄은 상태와 그때의 첨부파일만 적는다
        assertThat(currentReport().getPromptVersion()).isNull();
        assertThat(currentReport().getContent()).isNull();
        for (JsonNode i : brief.get("interviews")) {
            JsonNode kind = i.get("kindSummary");
            assertThat(kind.get("status").asText()).isEqualTo("SUCCEEDED");
            assertThat(kind.get("keyCareers").size()).isEqualTo(1);
            assertThat(kind.get("verificationItems").size()).isEqualTo(2);
            assertThat(kind.get("verificationItems").get(0).get("reason").asText()).isNotEmpty();
            assertThat(kind.get("career").isNull()).isTrue();
            assertThat(kind.get("items").size()).isEqualTo(2);
            assertThat(kind.get("items").get(0).get("checkPoint").get("title").asText()).isNotEmpty();
            // 질문은 그대로다: 앞의 리포트로 만든 질문이라 확인할 점이 없고, 사전 리포트를 따로 다시 만든 뒤의 질문이 아니다
            assertThat(i.get("briefChanged").asBoolean()).isTrue();
            assertThat(i.get("questions").get(0).get("checkPoint").isNull()).isTrue();
        }

        // 질문을 다시 만들면 새 Agent 가 질문 유형마다 하나씩 만든다(2026-12-24. 질문 유형이 둘이라 모자람). 확인할 점은 질문 유형으로 찾는다
        for (JsonNode i : brief.get("interviews")) {
            api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"" + i.get("interviewType").asText() + "\"}").expect(200);
        }
        await("새 Agent 가 만든 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !anyInFlight();
            }
        });
        JsonNode d = apiGet(admin, url).expect(200).json;
        for (JsonNode i : d.get("interviews")) {
            assertThat(i.get("status").asText()).isEqualTo("SHORT");
            assertThat(i.get("reason").asText()).as("최대 개수는 보이지 않는다").isEqualTo("AI가 질문을 2개만 만들었습니다.");
            assertThat(i.get("questions").size()).as("질문 유형마다 질문 하나").isEqualTo(2);
            assertThat(i.get("briefChanged").asBoolean()).isFalse();
            JsonNode item = i.get("kindSummary").get("items").get(0);
            JsonNode q = i.get("questions").get(0);
            assertThat(q.get("typeName").asText()).isEqualTo(item.get("questionTypeName").asText());
            assertThat(q.get("checkPoint").get("title").asText()).isEqualTo(item.get("checkPoint").get("title").asText());
            assertThat(q.get("fallback").asBoolean()).isFalse();
            // 첫 질문 지수 · 평가 가이드(한 문단) · 선정 근거가 있고, 예상 답변 유형은 새 Agent 에 없어 비어 있다(2026-12-24)
            assertThat(q.get("firstScore").asInt()).isEqualTo(90);
            assertThat(q.get("answerTypes").size()).isEqualTo(0);
            assertThat(q.get("guide").size()).isEqualTo(1);
            assertThat(q.get("rationale").asText()).isNotEmpty();
            assertThat(q.get("followUps").size()).isGreaterThan(0);
        }
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent()) {
                assertThat(kindIds).contains(s.getKindReportId());
                assertThat(s.getPromptVersion()).isEqualTo(ExpGeneration.PROMPT_NEW_QUESTIONS);
                assertThat(s.getAiModelName()).isNull();
                // 확인할 점은 따로 잇지 않고, 묶음의 리포트에서 질문 유형으로 찾는다(2026-12-15)
                List<ExpCheckPoint> points = ExpCheckPoint.of(kindRepository.findById(s.getKindReportId()).get());
                int linked = 0;
                for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(s.getId()))) {
                    if (q.getParentQuestionId() == null && !q.isFallback() && ExpCheckPoint.find(points, q.getQuestionTypeId()) != null) {
                        linked++;
                        assertThat(q.getFirstQuestionScore()).isNotNull();
                        assertThat(q.getEvaluationGuide()).isNotEmpty();
                        assertThat(q.getRationale()).isNotEmpty();
                    }
                }
                assertThat(linked).isEqualTo(2);
            }
        }
    }

    /** 그 면접 종류의 질문과 페르소나 칩이 모두 다 만들어졌다(READY). */
    private static boolean personasReady(JsonNode d) {
        for (JsonNode i : d.get("interviews")) {
            String status = i.get("status").asText();
            if (i.get("questions").size() == 0 || i.get("personas").size() == 0 || "RUNNING".equals(status) || "RETRY".equals(status)
                    || i.get("partialRunning").asBoolean()) {
                return false;
            }
            for (JsonNode p : i.get("personas")) {
                if (!"READY".equals(p.get("state").asText())) {
                    return false;
                }
            }
        }
        return true;
    }

    private static JsonNode jobOf(JsonNode d) {
        for (JsonNode i : d.get("interviews")) {
            if ("TECH".equals(i.get("interviewType").asText())) {
                return i;
            }
        }
        return null;
    }

    /**
     * 페르소나 묶음(E3. 2026-12-15 사용자 "경력도 신입과 동일한 구조"): 기본 질문은 페르소나 없이 만들고, 끝나면 페르소나마다 말투만 바꾼 묶음이 생겨
     * 칩(personaId)으로 본다. 고른 질문만 다시 만들면 나머지는 옮겨 적는다. 새로 켠 페르소나의 묶음은 불러오기 때 만든다.
     */
    @Test
    void personaSetsRestyleTheBaseAndAreFilledOnSync() throws Exception {
        applicant = PERSONA_APPLICANT;
        final String admin = login("E1001");
        final String url = BASE + "/applicants/" + applicant;
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        await("기본 질문과 페르소나 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return personasReady(apiGet(admin, url).expect(200).json);
            }
        });
        List<JsonNode> enabled = new ArrayList<JsonNode>();
        for (JsonNode p : apiGet(admin, "/api/v1/personas").expect(200).json.get("items")) {
            if (p.path("enabled").asBoolean()) {
                enabled.add(p);
            }
        }
        JsonNode base = jobOf(apiGet(admin, url).expect(200).json);
        assertThat(base.get("personas").size()).isEqualTo(enabled.size());
        assertThat(base.get("personaId").isNull()).isTrue();
        // 기본 질문은 페르소나 없이 만든다(가짜 Agent 는 페르소나가 오면 글 앞에 [이름] 을 붙인다)
        for (JsonNode q : base.get("questions")) {
            assertThat(q.get("text").asText()).doesNotStartWith("[");
            assertThat(q.get("defaultQuestionId").isNull()).isTrue();
        }
        for (ExpQuestionSet s : defaultSets()) {
            assertThat(s.getPersonaId()).as("기본 묶음은 페르소나 없이").isNull();
        }
        // 질문 스타일별 판은 기본 질문과 함께 온 것으로 바로 넣는다(2026-12-24. API 명세 18.5): 말투 바꾸기를 따로 부르지 않는다
        int styledSets = 0;
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant))) {
            if (s.isPersonaSet() && s.isCurrent()) {
                styledSets++;
                assertThat(s.getPromptVersion()).isEqualTo(ExpGeneration.PROMPT_NEW_QUESTIONS);
                assertThat(s.getAiModelName()).isNull();
            }
        }
        assertThat(styledSets).isGreaterThanOrEqualTo(enabled.size());
        JsonNode persona = enabled.get(1);
        final String pid = persona.get("id").asText();
        String mark = "[" + persona.get("name").asText() + "] ";
        JsonNode styled = jobOf(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
        assertThat(styled.get("personaId").asText()).isEqualTo(pid);
        assertThat(styled.get("personaStale").asBoolean()).isFalse();
        assertThat(styled.get("questions").size()).isEqualTo(base.get("questions").size());
        for (int k = 0; k < base.get("questions").size(); k++) {
            JsonNode b = base.get("questions").get(k);
            JsonNode q = styled.get("questions").get(k);
            assertThat(q.get("defaultQuestionId").asText()).as("짝인 기본 질문").isEqualTo(b.get("id").asText());
            assertThat(q.get("id").asText()).isNotEqualTo(b.get("id").asText());
            assertThat(q.get("text").asText()).isEqualTo(mark + b.get("text").asText());
            assertThat(q.get("followUps").size()).isEqualTo(b.get("followUps").size());
            assertThat(q.get("typeName").asText()).isEqualTo(b.get("typeName").asText());
        }
        // 페르소나 질문의 id 로는 고르지 못한다. 없는 페르소나는 404
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"TECH\",\"questionIds\":[\""
                + styled.get("questions").get(0).get("id").asText() + "\"]}").expect(409);
        apiGet(admin, url + "?personaId=PSN0000000000000000").expect(404);

        // 고른 질문만 다시 만들기: 새 기본 묶음의 페르소나 묶음은 고른 질문만 말투를 바꾸고 나머지는 앞 페르소나 묶음에서 옮겨 적는다
        final String picked = base.get("questions").get(0).get("id").asText();
        api(HttpMethod.POST, admin, url + "/questions/regenerate", "{\"interviewType\":\"TECH\",\"questionIds\":[\"" + picked + "\"]}").expect(200);
        await("고른 질문과 그 페르소나 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode x = apiGet(admin, url).expect(200).json;
                return !jobOf(x).get("questions").get(0).get("id").asText().equals(picked) && personasReady(x);
            }
        });
        JsonNode base2 = jobOf(apiGet(admin, url).expect(200).json);
        JsonNode styled2 = jobOf(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
        assertThat(styled2.get("personaStale").asBoolean()).isFalse();
        assertThat(styled2.get("questions").get(0).get("defaultQuestionId").asText()).isEqualTo(base2.get("questions").get(0).get("id").asText());
        assertThat(styled2.get("questions").get(0).get("text").asText()).isEqualTo(mark + base2.get("questions").get(0).get("text").asText());
        assertThat(styled2.get("questions").get(1).get("text").asText()).as("옮겨 적음").isEqualTo(styled.get("questions").get(1).get("text").asText());
        assertThat(styled2.get("questions").get(1).get("id").asText()).isNotEqualTo(styled.get("questions").get(1).get("id").asText());
        // 옮겨 적은 줄은 바탕 줄을 가리킨다(AI 가 실제로 만든 묶음은 이것을 따라가 찾는다. 2026-12-15 칸 generated_question_set_id 를 지웠다)
        ExpQuestion made = questionRepository.findById(base2.get("questions").get(0).get("id").asText()).get();
        ExpQuestion copied = questionRepository.findById(base2.get("questions").get(1).get("id").asText()).get();
        ExpQuestion origin = questionRepository.findById(base.get("questions").get(1).get("id").asText()).get();
        assertThat(made.getCopiedFromQuestionId()).isNull();
        assertThat(copied.getCopiedFromQuestionId()).isEqualTo(origin.getId());
        assertThat(origin.getQuestionSetId()).isNotEqualTo(copied.getQuestionSetId());
        // 다시 만든 질문은 새 Agent 의 것이다(2026-12-24. API 명세 18.5 regenerate_question): 유형 · 순서는 그대로, 선정 근거와 첫 질문 지수가 온다
        assertThat(base2.get("questions").get(0).get("text").asText()).startsWith("다시 만든 질문 ");
        assertThat(base2.get("questions").get(0).get("typeName").asText()).isEqualTo(base.get("questions").get(0).get("typeName").asText());
        assertThat(made.getRationale()).isNotNull();
        assertThat(made.getFirstQuestionScore()).isEqualTo(55);
        assertThat(setRepository.findById(made.getQuestionSetId()).get().getPromptVersion()).isEqualTo(ExpGeneration.PROMPT_NEW_QUESTIONS);
        com.interview.agent.dto.NewGradAgentDtos.ExistingRequest sent = null;
        for (Object r : fakeAgent.getRecorded()) {
            if (r instanceof com.interview.agent.dto.NewGradAgentDtos.ExistingRequest
                    && picked.equals(((com.interview.agent.dto.NewGradAgentDtos.ExistingRequest) r).getTargetQuestionId())) {
                sent = (com.interview.agent.dto.NewGradAgentDtos.ExistingRequest) r;
            }
        }
        assertThat(sent).as("새 Agent 에 대상 질문과 지금 질문 전체를 보낸다").isNotNull();
        assertThat(sent.getApplicantId()).isEqualTo(applicant);
        assertThat(sent.getInterviewType()).isEqualTo("JOB");
        assertThat(sent.getQuestions().size()).isEqualTo(base.get("questions").size());

        // 예상 꼬리질문 하나만 고르면(regenerate_follow_up) 그 꼬리질문만 바뀐다. 페르소나 묶음도 그 줄만 새 글이고 나머지는 옮겨 적는다
        final JsonNode second = base2.get("questions").get(1);
        api(HttpMethod.POST, admin, url + "/questions/regenerate",
                "{\"interviewType\":\"TECH\",\"questionIds\":[\"" + second.get("id").asText() + "#f0\"]}").expect(200);
        await("고른 예상 꼬리질문과 그 페르소나 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode x = apiGet(admin, url).expect(200).json;
                return !jobOf(x).get("questions").get(1).get("id").asText().equals(second.get("id").asText()) && personasReady(x);
            }
        });
        JsonNode base3 = jobOf(apiGet(admin, url).expect(200).json);
        JsonNode styled3 = jobOf(apiGet(admin, url + "?personaId=" + pid).expect(200).json);
        JsonNode second3 = base3.get("questions").get(1);
        assertThat(second3.get("text").asText()).as("질문은 그대로").isEqualTo(second.get("text").asText());
        assertThat(second3.get("followUps").get(0).asText()).startsWith("다시 만든 예상 꼬리질문 ");
        assertThat(second3.get("followUps").get(1).asText()).isEqualTo(second.get("followUps").get(1).asText());
        assertThat(styled3.get("personaStale").asBoolean()).isFalse();
        assertThat(styled3.get("questions").get(1).get("text").asText()).as("옮겨 적음").isEqualTo(styled2.get("questions").get(1).get("text").asText());
        assertThat(styled3.get("questions").get(1).get("followUps").get(0).asText()).isEqualTo(mark + second3.get("followUps").get(0).asText());
        assertThat(styled3.get("questions").get(1).get("followUps").get(1).asText())
                .isEqualTo(styled2.get("questions").get(1).get("followUps").get(1).asText());
        assertThat(styled3.get("questions").get(0).get("text").asText()).isEqualTo(styled2.get("questions").get(0).get("text").asText());

        // 새로 켠 페르소나: 불러오기 때 그 페르소나 묶음만 만든다. 지우면 칩에서 빠진다
        // 사용 중인 페르소나는 다섯까지다(2026-12-15). 다섯이 켜져 있으면 하나(pid 가 아닌 마지막 것)를 잠시 꺼 자리를 낸다
        String off = null;
        if (enabled.size() >= 5) {
            for (JsonNode e : enabled) {
                if (!e.get("id").asText().equals(pid)) {
                    off = e.get("id").asText();
                }
            }
            api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + off, "{\"enabled\":false}").expect(200);
        }
        final int addedAt = off == null ? enabled.size() : enabled.size() - 1;
        final String added = api(HttpMethod.POST, admin, "/api/v1/admin/personas",
                "{\"name\":\"새 경력 페르소나\",\"tone\":\"NAVY\",\"description\":\"사례를 끝까지 확인합니다.\",\"interviewStyle\":\"실제 사례를 묻는다.\"}")
                .expect(200).json.get("id").asText();
        try {
            assertThat(jobOf(apiGet(admin, url).expect(200).json).get("personas").get(addedAt).get("state").asText()).isEqualTo("NONE");
            api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
            await("새 페르소나 묶음", new Callable<Boolean>() {
                @Override
                public Boolean call() throws Exception {
                    return personasReady(apiGet(admin, url).expect(200).json);
                }
            });
            JsonNode fresh = jobOf(apiGet(admin, url + "?personaId=" + added).expect(200).json);
            assertThat(fresh.get("questions").get(0).get("text").asText()).startsWith("[새 경력 페르소나] ");
        } finally {
            api(HttpMethod.DELETE, admin, "/api/v1/admin/personas/" + added, null).expect(204);
            if (off != null) {
                api(HttpMethod.PATCH, admin, "/api/v1/admin/personas/" + off, "{\"enabled\":true}").expect(200);
            }
        }
        assertThat(jobOf(apiGet(admin, url).expect(200).json).get("personas").size()).isEqualTo(enabled.size());
    }

    /**
     * 면접 종류를 골라 "모두 다시 만들기"(2026-12-18 사용자 요청. API 명세 11.3): 그 면접 종류만 접수하고, 그 면접 종류의 리포트를 먼저 다시 만든 뒤
     * 새 리포트로 질문을 만든다. 공통 부분과 다른 면접 종류의 리포트 · 질문은 그대로다.
     */
    @Test
    void regenerateCheckTargetsOneInterviewKindAndRemakesItsReportFirst() throws Exception {
        final String admin = login("E1001");
        applicant = KIND_APPLICANT;
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        awaitSettled();
        awaitAllSettled();
        final String url = BASE + "/applicants/" + applicant;
        JsonNode interviews = apiGet(admin, url).expect(200).json.get("interviews");
        assertThat(interviews.size()).as("기술면접과 HR면접").isGreaterThanOrEqualTo(2);
        assertThat(interviews.get(0).get("interviewType").asText()).as("면접 종류의 순서는 기술(TECH) → HR(HR)이다").isEqualTo("TECH");
        assertThat(interviews.get(1).get("interviewType").asText()).isEqualTo("HR");
        String jobAgent = interviews.get(0).get("agent").get("id").asText();
        String otherAgent = interviews.get(1).get("agent").get("id").asText();
        JsonNode kinds = apiGet(admin, BASE + "/applicants?size=1").expect(200).json.get("interviewKinds");
        assertThat(kinds.get(0).get("interviewType").asText()).isEqualTo("TECH");
        assertThat(kinds.get(0).has("regenTargets")).isTrue();

        // 질문 묶음은 리포트의 확인할 점에서 질문을 만들었을 때 그 리포트를 적는다. 확인할 점은 질문 유형이 있어야 생기므로 기술면접에 둘 넣고 끝나면 지운다
        List<String> addedTypes = new ArrayList<String>();
        for (String name : new String[] { "종류검증 유형 가", "종류검증 유형 나" }) {
            addedTypes.add(api(HttpMethod.POST, admin, "/api/v1/agents/" + jobAgent + "/question-types",
                    "{\"name\":\"" + name + "\",\"description\":\"확인하려는 것\",\"criteria\":\"직접 한 일을 확인한다.\",\"target\":\"ALL\","
                            + "\"examples\":\"직접 맡은 일을 말씀해 주세요.\"}").expect(200).json.get("id").asText());
        }
        try {
            remakesTheKindReportFirst(admin, jobAgent, otherAgent);
        } finally {
            for (String id : addedTypes) {
                api(HttpMethod.DELETE, admin, "/api/v1/agents/" + jobAgent + "/question-types/" + id, null);
            }
        }
    }

    private void remakesTheKindReportFirst(String admin, String jobAgent, String otherAgent) throws Exception {
        // 기술면접의 질문을 "개수 부족"으로 바꿔 확인이 필요하게 만든다
        ExpQuestionSet jobSet = currentSetOf(jobAgent);
        String oldJobKind = currentKindOf(jobAgent).getId();
        String otherKind = currentKindOf(otherAgent).getId();
        String otherSet = currentSetOf(otherAgent).getId();
        String report = currentReport().getId();
        jobSet.setGenerationResult(ExpQuestionSet.SHORT);
        setRepository.save(jobSet);
        int jobTargets = find(apiGet(admin, BASE + "/applicants?size=1").expect(200).json.get("interviewKinds"), "TECH").get("regenTargets").asInt();
        assertThat(jobTargets).isGreaterThanOrEqualTo(1);

        assertThat(api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"interviewType\":\"NOPE\"}").expect(400).json.get("code").asText())
                .isEqualTo("VALIDATION");
        JsonNode accepted = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", "{\"interviewType\":\"TECH\"}").expect(200).json;
        assertThat(accepted.get("interviewType").asText()).isEqualTo("TECH");
        assertThat(accepted.get("applicants").asInt()).as("목록의 수와 같다").isEqualTo(jobTargets);
        assertThat(accepted.get("sets").asInt()).as("지원자마다 기술면접 하나만").isEqualTo(jobTargets);
        awaitSettled();
        awaitAllSettled();

        ExpKindReport newJobKind = currentKindOf(jobAgent);
        assertThat(newJobKind.getId()).as("기술면접의 리포트를 새로 만들었다").isNotEqualTo(oldJobKind);
        ExpQuestionSet newJobSet = currentSetOf(jobAgent);
        assertThat(newJobSet.getId()).isNotEqualTo(jobSet.getId());
        assertThat(newJobSet.getKindReportId()).as("질문은 새로 만든 리포트로 만들었다").isEqualTo(newJobKind.getId());
        assertThat(currentReport().getId()).as("공통 부분은 쓸 수 있어 그대로 쓴다").isEqualTo(report);
        assertThat(currentKindOf(otherAgent).getId()).as("HR면접의 리포트는 그대로다").isEqualTo(otherKind);
        assertThat(currentSetOf(otherAgent).getId()).as("HR면접의 질문은 그대로다").isEqualTo(otherSet);

        // 면접 종류를 고르지 않으면 앞과 같다: 쓸 수 있는 면접 종류의 리포트는 그대로 쓴다
        newJobSet.setGenerationResult(ExpQuestionSet.SHORT);
        setRepository.save(newJobSet);
        JsonNode all = api(HttpMethod.POST, admin, BASE + "/questions/regenerate-check", null).expect(200).json;
        assertThat(all.get("interviewType").isNull()).isTrue();
        awaitSettled();
        awaitAllSettled();
        assertThat(currentSetOf(jobAgent).getId()).isNotEqualTo(newJobSet.getId());
        assertThat(currentKindOf(jobAgent).getId()).as("고르지 않으면 리포트를 다시 만들지 않는다").isEqualTo(newJobKind.getId());

        // 지원자 한 명: 그냥 다시 만들면 리포트는 그대로, withReport 를 주면 그 면접 종류의 리포트부터 새로 만든다(정상이어도. 2026-12-30)
        String regenerate = BASE + "/applicants/" + applicant + "/questions/regenerate";
        api(HttpMethod.POST, admin, regenerate, "{\"interviewType\":\"TECH\"}").expect(200);
        awaitSettled();
        assertThat(currentKindOf(jobAgent).getId()).as("withReport 가 없으면 리포트는 그대로다").isEqualTo(newJobKind.getId());
        api(HttpMethod.POST, admin, regenerate, "{\"interviewType\":\"TECH\",\"withReport\":true}").expect(200);
        awaitSettled();
        assertThat(currentKindOf(jobAgent).getId()).as("리포트를 새로 만들었다").isNotEqualTo(newJobKind.getId());
        assertThat(currentSetOf(jobAgent).getKindReportId()).as("질문은 새 리포트로 만들었다").isEqualTo(currentKindOf(jobAgent).getId());
        assertThat(currentKindOf(otherAgent).getId()).as("HR면접의 리포트는 그대로다").isEqualTo(otherKind);

        // 사전 리포트가 없는 지원자 모두 만들기(2026-12-30): 기술면접의 리포트를 지우면 그 지원자가 잡히고, 리포트와 질문을 새로 만든다
        String missing = BASE + "/pre-interview-reports/regenerate-missing";
        assertThat(api(HttpMethod.POST, admin, missing, null).expect(400).json.get("code").asText()).isEqualTo("VALIDATION");
        int before = briefTargets(admin);
        ExpKindReport gone = currentKindOf(jobAgent);
        gone.setDeleted(true);
        kindRepository.save(gone);
        for (ExpKindReport r : kindRepository.findAll()) {
            if (r.getApplicantNumber().equals(applicant) && r.getAgentId().equals(jobAgent) && !r.isDeleted()) {
                r.setDeleted(true);
                kindRepository.save(r);
            }
        }
        int targets = briefTargets(admin);
        assertThat(targets).isEqualTo(before + 1);
        String setBefore = currentSetOf(jobAgent).getId();
        // 첨부파일을 추출하는 중이면 대상이 아니다(첨부파일 없이 만들고 또 만들지 않게. 2026-12-30 PR 검토)
        ExpAttachment file = attachmentRepository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(applicant).get(0);
        String fileStatus = file.getStatus();
        file.setStatus(ExpAttachment.RUNNING);
        attachmentRepository.save(file);
        assertThat(briefTargets(admin)).as("추출하는 중인 지원자는 뺀다").isEqualTo(before);
        assertThat(api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"TECH\"}").expect(409).json.get("code").asText()).isEqualTo("BRIEF_NOTHING");
        file = attachmentRepository.findById(file.getId()).get();
        file.setStatus(fileStatus);
        attachmentRepository.save(file);

        // 두 사람이 거의 같이 눌러도 한 번만 접수한다(2026-12-30 PR 검토)
        int kindRows = kindRowsOf(applicant, jobAgent);
        List<Result> both = together(2, new Callable<Result>() {
            @Override
            public Result call() throws Exception {
                return api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"TECH\"}");
            }
        });
        Result first = both.get(0).status == 200 ? both.get(0) : both.get(1);
        Result second = first == both.get(0) ? both.get(1) : both.get(0);
        assertThat(first.expect(200).json.get("applicants").asInt()).as("목록의 수와 같다").isEqualTo(targets);
        assertThat(second.expect(409).json.get("code").asText()).isEqualTo("BRIEF_NOTHING");
        assertThat(kindRowsOf(applicant, jobAgent)).as("리포트 줄은 하나만 늘었다").isEqualTo(kindRows + 1);
        awaitSettled();
        awaitAllSettled();
        assertThat(currentSetOf(jobAgent).getId()).as("질문도 새로 만들었다").isNotEqualTo(setBefore);
        assertThat(currentSetOf(jobAgent).getKindReportId()).isEqualTo(currentKindOf(jobAgent).getId());
        assertThat(currentKindOf(otherAgent).getId()).as("HR면접의 리포트는 그대로다").isEqualTo(otherKind);
        assertThat(briefTargets(admin)).isZero();
        assertThat(api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"TECH\"}").expect(409).json.get("code").asText()).isEqualTo("BRIEF_NOTHING");

        // 화면의 "전체 다시 만들기": 공통 부분부터 없는 지원자를 면접 종류마다 이어서 부른다. 앞의 것이 공통 부분을 만드는 중이어도 뒤의 면접 종류가 빠지지 않는다
        ExpPreInterviewReport common = currentReport();
        common.setDeleted(true);
        reportRepository.save(common);
        for (String agent : new String[] { jobAgent, otherAgent }) {
            ExpKindReport k = currentKindOf(agent);
            k.setDeleted(true);
            kindRepository.save(k);
        }
        String otherBefore = currentSetOf(otherAgent).getId();
        api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"TECH\"}").expect(200);
        // 공통 부분이 먼저 끝나면 서버가 HR면접도 스스로 접수한다(지운 리포트로 만든 질문을 바뀐 것으로 본다). 그때는 만들 지원자가 없다고 답한다. 어느 쪽이든 아래처럼 새로 만들어진다
        Result hr = api(HttpMethod.POST, admin, missing, "{\"interviewType\":\"HR\"}");
        if (hr.status != 200) {
            assertThat(hr.expect(409).json.get("code").asText()).isEqualTo("BRIEF_NOTHING");
        }
        awaitSettled();
        awaitAllSettled();
        assertThat(currentSetOf(otherAgent).getId()).as("HR면접도 새로 만들었다").isNotEqualTo(otherBefore);
        assertThat(currentSetOf(otherAgent).getKindReportId()).isEqualTo(currentKindOf(otherAgent).getId());
        assertThat(currentKindOf(jobAgent).getPreInterviewReportId()).as("공통 부분은 하나만 만들어 같이 쓴다").isEqualTo(currentReport().getId());
        assertThat(currentKindOf(otherAgent).getPreInterviewReportId()).isEqualTo(currentReport().getId());
    }

    private int kindRowsOf(String applicant, String agentId) {
        int n = 0;
        for (ExpKindReport k : kindRepository.findAll()) {
            if (applicant.equals(k.getApplicantNumber()) && agentId.equals(k.getAgentId())) {
                n++;
            }
        }
        return n;
    }

    /** 같은 요청을 동시에 보내고 답을 모두 받는다. */
    private static List<Result> together(int n, Callable<Result> call) throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(n);
        try {
            List<Result> out = new ArrayList<Result>();
            for (java.util.concurrent.Future<Result> f : pool.invokeAll(Collections.nCopies(n, call))) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    private int briefTargets(String admin) throws Exception {
        return find(apiGet(admin, BASE + "/applicants?size=1").expect(200).json.get("interviewKinds"), "TECH").get("briefTargets").asInt();
    }

    /** 모든 지원자의 면접 종류별 리포트 · 기본 질문 만들기가 끝날 때까지(한꺼번에 다시 만들기는 다른 지원자의 것도 접수한다). */
    private void awaitAllSettled() throws Exception {
        await("모든 지원자의 리포트와 질문", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                for (ExpKindReport k : kindRepository.findByDeletedFalse()) {
                    if (k.isInFlight()) {
                        return Boolean.FALSE;
                    }
                }
                for (ExpQuestionSet s : setRepository.findByDefaultQuestionSetIdIsNullAndDeletedFalse()) {
                    if (s.isInFlight()) {
                        return Boolean.FALSE;
                    }
                }
                return Boolean.TRUE;
            }
        });
    }

    private ExpQuestionSet currentSetOf(String agentId) {
        for (ExpQuestionSet s : defaultSets()) {
            if (s.isCurrent() && agentId.equals(s.getAgentId())) {
                return s;
            }
        }
        throw new AssertionError("지금 쓰는 질문 묶음이 없음: " + agentId);
    }

    private ExpKindReport currentKindOf(String agentId) {
        for (ExpKindReport k : kindRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(applicant))) {
            if (k.isCurrent() && agentId.equals(k.getAgentId())) {
                return k;
            }
        }
        throw new AssertionError("지금 쓰는 면접 종류별 리포트가 없음: " + agentId);
    }

    private static JsonNode find(JsonNode kinds, String interviewType) {
        for (JsonNode k : kinds) {
            if (interviewType.equals(k.path("interviewType").asText())) {
                return k;
            }
        }
        throw new AssertionError("면접 종류가 없음: " + interviewType);
    }
}
