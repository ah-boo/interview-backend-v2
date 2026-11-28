package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.mail.MailDelivery;
import com.interview.mail.MailMessage;
import com.interview.mail.MailService;
import com.interview.mail.MailStatus;
import com.interview.report.ReportBasis;
import com.interview.report.ReportDto;
import com.interview.report.ReportSavedEvent;
import com.interview.report.ReportService;

import lombok.RequiredArgsConstructor;

/**
 * 경력 면접의 AI 리포트를 면접위원에게 메일로 보낸다(2026-11-28 사용자 결정).
 * - 경력 면접만 보낸다(채용 시스템에서 가져온 면접. 신입은 보내지 않는다).
 * - 면접이 끝난 뒤 다시 받아 적은 전사(사후 STT 보정본)로 만든 리포트(REFINED)가 저장되면 그때 한 번 보낸다.
 *   면접 직후의 초안 리포트(LIVE)로는 보내지 않는다.
 * - 받는 사람은 그 면접의 면접위원(가져온 일정의 사번 · 녹스 아이디)이다.
 * 실제 발송은 mail 패키지가 한다(app.mail.mode. off 면 접수하지 않는다).
 */
@Service
@RequiredArgsConstructor
public class ExperiencedMailService {

    private static final Logger log = LoggerFactory.getLogger(ExperiencedMailService.class);
    /** 메일을 보내지 않는 까닭: 메일을 보내는 설정이 꺼져 있다(app.mail.mode=off). */
    static final String MAIL_OFF = "MAIL_OFF";
    /** 메일을 보내지 않는 까닭: 리포트를 만들지 않는 면접이다. */
    static final String NO_REPORT = "NO_REPORT";

    private final ExpInterviewLinkRepository linkRepository;
    private final ExpStore store;
    private final ReportService reportService;
    private final MailService mailService;

    /** 리포트가 저장될 때마다 불린다(리포트 작업의 스레드). 여기서 난 오류는 리포트 작업을 실패로 만들지 않는다. */
    @EventListener
    public void onReportSaved(ReportSavedEvent event) {
        try {
            if (event.getBasis() == ReportBasis.REFINED && mailService.isEnabled()) {
                request(event.getInterviewId());
            }
        } catch (Exception e) {
            log.error("경력 면접의 리포트 메일을 접수하지 못했습니다 interviewId={}", event.getInterviewId(), e);
        }
    }

    /**
     * 그 면접의 면접위원에게 보낼 메일을 접수한다. 경력 면접이 아니거나 리포트가 없으면 0.
     *
     * @return 새로 접수한 수
     */
    public int request(Long interviewId) {
        ExpInterviewLink link = linkRepository.findByInterviewId(interviewId).orElse(null);
        if (link == null) {
            return 0;
        }
        ExpStore.Snapshot data = store.snapshot();
        ObjectNode row = null;
        for (ObjectNode r : data.rows(ExpKinds.INTERVIEW)) {
            if (link.getSourceInterviewId().equals(s(r, "interview_id"))) {
                row = r;
            }
        }
        ReportDto report = reportService.latest(interviewId);
        if (row == null || report == null || report.getContent() == null) {
            return 0;
        }
        String applicant = ExpViews.applicantRef(data, s(row, "applicant_id")).path("name").asText("");
        String subject = "[DSInterview] " + applicant + " 지원자 면접 AI 리포트";
        String body = body(applicant, row, report.getContent());
        List<MailMessage> messages = new ArrayList<MailMessage>();
        for (JsonNode v : row.path("interviewers")) {
            messages.add(new MailMessage(s(v, "employee_no"), s(v, "knox_id"), s(v, "name"), subject, body));
        }
        return mailService.request(interviewId, messages);
    }

    private static String body(String applicant, ObjectNode row, JsonNode content) {
        StringBuilder sb = new StringBuilder();
        sb.append(applicant).append(" 지원자 면접의 AI 리포트입니다.\n");
        sb.append("면접: ").append(s(row, "interview_date")).append(' ').append(s(row, "start_time")).append(" ~ ").append(s(row, "end_time"));
        if (!s(row, "room_name").isEmpty()) {
            sb.append(" · ").append(s(row, "room_name"));
        }
        sb.append("\n\n");
        if (!content.path("headline").asText("").isEmpty()) {
            sb.append(content.path("headline").asText("")).append("\n\n");
        }
        if (!content.path("overallComment").asText("").isEmpty()) {
            sb.append("[전체 의견]\n").append(content.path("overallComment").asText("")).append("\n\n");
        }
        for (JsonNode comp : content.path("competencies")) {
            sb.append("[").append(comp.path("name").asText("")).append("]\n").append(comp.path("assessment").asText("")).append('\n');
            JsonNode evidence = comp.path("evidence");
            if (evidence.isArray() && evidence.size() > 0) {
                sb.append("근거: ").append(evidence.get(0).asText("")).append('\n');
            }
            sb.append('\n');
        }
        sb.append("면접 뒤 다시 받아 적은 대화 내용으로 AI가 만든 참고 자료입니다. 점수나 등급을 매기지 않으며, 합격 여부는 면접위원이 판단합니다.\n");
        sb.append("같은 내용을 DSInterview 의 면접 후 화면에서도 볼 수 있습니다.\n");
        return sb.toString();
    }

    // ---- 화면에 주는 메일 상태(ExperiencedScheduleService · ExperiencedMyService 가 쓴다) ----

    /** 면접 번호 → (사번 → 발송 기록). */
    Map<Long, Map<String, MailDelivery>> deliveries(List<Long> interviewIds) {
        Map<Long, Map<String, MailDelivery>> out = new HashMap<Long, Map<String, MailDelivery>>();
        for (MailDelivery d : mailService.findByInterviewIds(interviewIds)) {
            if (!out.containsKey(d.getInterviewId())) {
                out.put(d.getInterviewId(), new HashMap<String, MailDelivery>());
            }
            out.get(d.getInterviewId()).put(d.getEmployeeNo(), d);
        }
        return out;
    }

    /**
     * 면접위원 한 명의 메일 상태(리포트 작업과 같은 모양: status, attempts, maxAttempts, doneAt, error, nextRetryAt, skipReason).
     * 발송 기록이 있으면 그 상태를, 없으면: 메일 설정이 꺼져 있으면 SKIPPED(MAIL_OFF), 리포트를 만들지 않는 면접이면 SKIPPED(NO_REPORT),
     * 그 밖에는 PENDING(다시 받아 적은 전사로 리포트가 만들어지기를 기다린다).
     */
    ObjectNode view(MailDelivery d, boolean reportSkipped) {
        if (d == null) {
            if (!mailService.isEnabled()) {
                return ExperiencedScheduleService.jobView("SKIPPED", 0, null, "", MAIL_OFF);
            }
            ObjectNode o = ExperiencedScheduleService.jobView(reportSkipped ? "SKIPPED" : "PENDING", 0, null, "", reportSkipped ? NO_REPORT : "");
            o.put("maxAttempts", mailService.maxAttempts());
            return o;
        }
        String status = d.getStatus() == MailStatus.SENDING ? "RUNNING" : d.getStatus().name();
        ObjectNode o = ExperiencedScheduleService.jobView(status, d.getAttempts(), ExpViews.iso(d.getSentAt()),
                d.getStatus() == MailStatus.SUCCEEDED || d.getErrorMessage() == null ? "" : d.getErrorMessage(), "");
        o.put("maxAttempts", mailService.maxAttempts());
        o.put("nextRetryAt", d.getStatus() == MailStatus.RETRY ? ExpViews.iso(d.getNextRetryAt()) : null);
        return o;
    }

    boolean enabled() {
        return mailService.isEnabled();
    }
}
