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
import com.interview.support.ApiTestSupport;

/**
 * 경력 사전 리포트 · 질문 만들기의 규칙(`docs/db-v2/20261204/experienced-db.md` 2절 9번 · 3.13 ~ 3.16절. 2026-12-05):
 * 첨부파일이 끝나면 사전 리포트를, 일정이 맞춰진 면접 종류의 질문을 만들고, 쓴 첨부파일을 남기고, 다시 추출하면 둘 다 다시 만든다(앞의 줄은 지난 줄로 남는다).
 * 가져오는 곳은 견본(FakeExperiencedSource)이다. 5번(EX-2026-0005)은 다음 평일 면접(첨부파일 정상)이다.
 */
class ExpGenerationTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/experienced";
    private static final String NEXT = "EX-2026-0005";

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
    private ExpQuestions questions;
    @Autowired
    private ExpGeneration generation;

    private List<ExpPreInterviewReport> reports() {
        return reportRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(NEXT));
    }

    private List<ExpQuestionSet> defaultSets() {
        List<ExpQuestionSet> out = new ArrayList<ExpQuestionSet>();
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(NEXT))) {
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
        assertThat(report.getContent().path("headline").asText()).isNotEmpty();
        assertThat(report.getContent().has("excluded")).isTrue();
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
            if ("JOB".equals(i.get("interviewType").asText())) {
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

        // 기본 질문은 그 면접 종류의 맞춘 일정에 이어진 면접의 질문으로도 옮겨 적는다(면접 방이 읽는다)
        JsonNode row = null;
        for (JsonNode x : apiGet(admin, BASE + "/schedule?q=" + NEXT).expect(200).json.get("items")) {
            if ("JOB".equals(x.get("interviewType").asText())) {
                row = x;
            }
        }
        final long interviewId = row.get("interviewId").asLong();
        await("면접의 질문으로 옮겨 적기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return questions.interviewQuestions(Long.valueOf(interviewId)).size() > 0;
            }
        });
        assertThat(questions.interviewQuestions(Long.valueOf(interviewId)).get(0).get("text").asText())
                .isEqualTo(questions.questions(firstJobId).get(0).get("text").asText());

        // 다시 불러와도 다시 만들지 않는다(첨부파일이 그대로다)
        final int reportsBefore = reports().size();
        final int setsBefore = defaultSets().size();
        api(HttpMethod.POST, admin, BASE + "/applicant-sync", null).expect(200);
        assertThat(reports()).hasSize(reportsBefore);
        assertThat(defaultSets()).hasSize(setsBefore);

        // 첨부파일을 다시 추출하면 사전 리포트와 기본 질문을 다시 만든다(까닭 ATTACHMENT_CHANGED). 앞의 줄은 지난 줄로 남는다
        int seq = files.get(0).getSequenceNumber().intValue();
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
        assertThat(newRound).isEqualTo(files.get(0).getRound().intValue() + 1);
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
}
