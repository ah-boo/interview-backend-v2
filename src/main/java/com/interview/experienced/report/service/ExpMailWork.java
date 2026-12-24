package com.interview.experienced.report.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.report.entity.ExpInterviewReport;
import com.interview.experienced.report.entity.ExpMailDelivery;
import com.interview.experienced.report.entity.ExpMailDeliveryKey;
import com.interview.experienced.report.repository.ExpInterviewReportRepository;
import com.interview.experienced.report.repository.ExpMailDeliveryRepository;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;
import com.interview.mail.MailMessage;
import com.interview.mail.MailProperties;
import com.interview.mail.MailSendException;
import com.interview.mail.MailSender;
import com.interview.user.service.PersonDirectory;

/**
 * 경력 면접의 AI 리포트를 면접위원에게 메일로 보낸다(2026-11-28 사용자 결정. 2026-12-06 부터 새 표 `ITV_EXP_MAIL_SEND` 가 원본이다).
 * <ul>
 * <li>면접 뒤 다시 받아 적은 말로 만든 리포트(REFINED)가 저장되면 그 면접의 면접위원마다 한 줄(PENDING)을 넣는다. 다시 받아 적은 말이 오지 않는다고 Agent 가 알리면 초안(LIVE)으로 보낸다(2026-12-24. requestIfNone). 그 밖에는 면접 직후의 초안(LIVE)으로는 보내지 않는다.</li>
 * <li>가져가기는 조건을 단 고치기다(PENDING · 기다림이 지난 RETRY → RUNNING). 실패하면 app.mail.max-attempts 번까지 retry-delay-seconds 뒤에 다시 보낸다.</li>
 * <li>받는 사람은 일정의 면접위원(사번 · 녹스 아이디). 메일 주소는 보낼 때마다 사내 사람 정보에서 읽어({@link PersonDirectory}) 그 주소로 보내고
 * 발송 줄의 recipient_email 에 남긴다(새 DB 구상 3.26). 주소가 없으면 그 까닭으로 실패한 것으로 보고 다시 시도한다. 제목 · 본문은 보낼 때 리포트에서 만든다(표에 두지 않는다).</li>
 * <li>실제 발송은 {@link MailSender}(app.mail.mode). off 면 줄을 넣지 않는다.</li>
 * </ul>
 */
@Component
public class ExpMailWork {

    private static final Logger log = LoggerFactory.getLogger(ExpMailWork.class);
    private static final String SYSTEM = AuditedRow.SYSTEM;
    /** 메일을 보내지 않는 까닭: 메일을 보내는 설정이 꺼져 있다(app.mail.mode=off). */
    public static final String MAIL_OFF = "MAIL_OFF";
    /** 메일을 보내지 않는 까닭: 리포트를 만들지 않는 면접이다. */
    static final String NO_REPORT = "NO_REPORT";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final ExpMailDeliveryRepository mailRepository;
    private final ExpInterviewReportRepository reportRepository;
    private final ExpInterviewScheduleInterviewerRepository interviewerRepository;
    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpApplicantRepository applicantRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final PersonDirectory people;
    private final MailProperties props;
    private final List<MailSender> senders;
    private final TransactionTemplate tx;

    public ExpMailWork(ExpMailDeliveryRepository mailRepository, ExpInterviewReportRepository reportRepository,
            ExpInterviewScheduleInterviewerRepository interviewerRepository, ExpInterviewScheduleRepository scheduleRepository,
            ExpApplicantRepository applicantRepository, ExpInterviewSessionRepository sessionRepository,
            PersonDirectory people, MailProperties props,
            List<MailSender> senders, PlatformTransactionManager transactionManager) {
        this.mailRepository = mailRepository;
        this.reportRepository = reportRepository;
        this.interviewerRepository = interviewerRepository;
        this.scheduleRepository = scheduleRepository;
        this.applicantRepository = applicantRepository;
        this.sessionRepository = sessionRepository;
        this.people = people;
        this.props = props;
        this.senders = senders;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public boolean enabled() {
        return props.isEnabled();
    }

    /** 그 면접의 면접위원마다 메일 줄을 넣는다(이미 있으면 다시 PENDING 으로). 메일 설정이 꺼져 있으면 0. 부르는 쪽의 트랜잭션 안. */
    public int request(String interviewKey) {
        if (!props.isEnabled()) {
            return 0;
        }
        LocalDateTime now = Times.now();
        int added = 0;
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(interviewKey)) {
            ExpMailDelivery d = mailRepository.findById(new ExpMailDeliveryKey(interviewKey, m.getUserId())).orElse(null);
            if (d == null) {
                d = new ExpMailDelivery();
                d.setInterviewId(interviewKey);
                d.setUserId(m.getUserId());
                d.stamp(SYSTEM, now);
                d.setFresh(true);
            } else {
                d.setDeleted(Boolean.FALSE);
                d.touch(SYSTEM, now);
            }
            d.setDeliveryStatus(ExpInterviewReport.PENDING);
            d.setRecipientEmail(null); // 보낼 때 사내 사람 정보에서 읽어 남긴다
            d.setAttemptCount(Integer.valueOf(0));
            d.setNextAttemptAt(null);
            d.setFailureReason(null);
            d.setSentAt(null);
            mailRepository.save(d);
            added++;
        }
        return added;
    }

    /** 메일 줄이 하나도 없을 때만 넣는다(같은 알림이 두 번 와도 이미 보낸 메일을 다시 보내지 않게). 부르는 쪽의 트랜잭션 안. */
    public int requestIfNone(String interviewKey) {
        return mailRepository.existsByInterviewId(interviewKey) ? 0 : request(interviewKey);
    }

    /** 도는 때는 scheduler.Schedules 에 적혀 있다. */
    public void poll() {
        if (props.isPollEnabled()) {
            try {
                runOnce();
            } catch (RuntimeException e) {
                log.warn("메일을 보내는 주기 작업이 실패했습니다 : {}", e.toString());
            }
        }
    }

    /** 보낼 때가 된 메일을 보낸다. 돌려주는 값: 보내 본 수. */
    public int runOnce() {
        if (!props.isEnabled()) {
            return 0;
        }
        final LocalDateTime start = Times.now();
        for (final ExpMailDelivery d : mailRepository.findByDeliveryStatusAndLastAttemptedAtLessThanAndDeletedFalse(ExpInterviewReport.RUNNING,
                start.minusSeconds(props.getStuckSeconds()))) {
            finish(d.getInterviewId(), d.getUserId(), null, "보내는 중에 서버가 멈췄습니다.");
        }
        int tried = 0;
        for (ExpMailDelivery d : mailRepository.findClaimable(start)) {
            final String key = d.getInterviewId();
            final String no = d.getUserId();
            Integer claimed = tx.execute(status -> Integer.valueOf(mailRepository.claim(key, no, Times.now())));
            if (claimed == null || claimed.intValue() != 1) {
                continue;
            }
            tried++;
            String error = null;
            String email = null;
            try {
                email = people.findStored(no).map(PersonDirectory.Person::getEmail).map(String::trim).filter(x -> !x.isEmpty()).orElse(null);
                if (email == null) {
                    throw new MailSendException("받는 사람의 메일 주소가 없습니다(사내 사람 정보).");
                }
                sender().send(message(key, no, email));
                log.info("메일을 보냈습니다 interviewId={} 받는 사람 사번={}", key, no);
            } catch (Exception e) {
                error = e.getMessage() == null || e.getMessage().isEmpty() ? e.getClass().getSimpleName() : e.getMessage();
                log.warn("메일을 보내지 못했습니다 interviewId={} 사번={} : {}", key, no, error);
            }
            finish(key, no, email, error);
        }
        return tried;
    }

    /** 보낸 결과를 남긴다. email 은 이번에 읽은 받는 사람 주소(읽지 못했으면 null. 그때는 앞의 값을 그대로 둔다). */
    private void finish(final String key, final String no, final String email, final String error) {
        tx.execute(status -> {
            ExpMailDelivery d = mailRepository.findById(new ExpMailDeliveryKey(key, no)).orElse(null);
            if (d == null) {
                return null;
            }
            LocalDateTime now = Times.now();
            if (email != null) {
                d.setRecipientEmail(cut(email, 200));
            }
            if (error == null) {
                d.setDeliveryStatus(ExpInterviewReport.SUCCEEDED);
                d.setSentAt(now);
                d.setFailureReason(null);
                d.setNextAttemptAt(null);
            } else {
                d.setFailureReason(cut(error, 1000));
                if (d.getAttemptCount().intValue() >= props.getMaxAttempts()) {
                    d.setDeliveryStatus(ExpInterviewReport.FAILED);
                    d.setNextAttemptAt(null);
                } else {
                    d.setDeliveryStatus(ExpInterviewReport.RETRY);
                    d.setNextAttemptAt(now.plusSeconds(props.getRetryDelaySeconds()));
                }
            }
            d.touch(SYSTEM, now);
            mailRepository.save(d);
            return null;
        });
    }

    private MailSender sender() {
        for (MailSender s : senders) {
            if (s.mode().equalsIgnoreCase(props.getMode().trim())) {
                return s;
            }
        }
        throw new MailSendException("app.mail.mode=" + props.getMode() + " 에 맞는 메일 발송 구현이 없습니다.");
    }

    /** 보낼 메일: 받는 사람(사번 · 녹스 아이디 · 메일 주소 · 이름)과 리포트로 만든 제목 · 본문. 녹스 아이디는 지금 일정의 면접위원 줄에서 읽는다. */
    private MailMessage message(String key, String employeeNo, String email) {
        String knoxId = null;
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(key)) {
            if (employeeNo.equals(m.getUserId())) {
                knoxId = m.getUserId(); // 사용자 ID 가 녹스아이디다(2026-12-19)
            }
        }
        ExpInterviewSchedule s = scheduleRepository.findById(key).orElse(null);
        ExpInterviewReport report = reportRepository.findById(key).orElse(null);
        if (s == null || report == null || report.getContent() == null) {
            throw new MailSendException("보낼 리포트가 없습니다.");
        }
        ExpApplicant a = applicantRepository.findById(s.getApplicantNumber()).orElse(null);
        String applicant = a == null || a.getName() == null ? "" : a.getName();
        String name = people.nameOf(employeeNo);
        String subject = "[DSInterview] " + applicant + " 지원자 면접 AI 리포트";
        // 리포트를 만든 글: 다시 받아 적은 말이 들어온 방이면 그 말, 아니면 면접 중에 받아 적은 말(ExpReportWork 와 같은 기준)
        ExpInterviewSession room = sessionRepository.findFirstByInterviewIdAndDeletedFalse(key).orElse(null);
        boolean refined = room != null && room.getSpeechRecognitionModelName() != null;
        return new MailMessage(employeeNo, knoxId, email, name == null ? "" : name, subject, body(applicant, s, report.getContent(), refined));
    }

    /** refined: 면접 뒤 다시 받아 적은 말로 만든 리포트인가. 아니면 면접 중에 받아 적은 말로 만든 것이라고 적는다(2026-12-24). */
    public static String body(String applicant, ExpInterviewSchedule s, JsonNode content, boolean refined) {
        StringBuilder sb = new StringBuilder();
        sb.append(applicant).append(" 지원자 면접의 AI 리포트입니다.\n");
        if (s.getStartAt() != null) {
            sb.append("면접: ").append(DAY.format(s.getStartAt())).append(' ').append(HM.format(s.getStartAt()));
            if (s.getEndAt() != null) {
                sb.append(" ~ ").append(HM.format(s.getEndAt()));
            }
            if (s.getPlaceName() != null && !s.getPlaceName().isEmpty()) {
                sb.append(" · ").append(s.getPlaceName());
            }
            sb.append("\n");
        }
        sb.append("\n");
        if (!content.path("headline").asText("").isEmpty()) {
            sb.append(content.path("headline").asText("")).append("\n\n");
        }
        if (!content.path("overallComment").asText("").isEmpty()) {
            sb.append("[전체 의견]\n").append(content.path("overallComment").asText("")).append("\n\n");
        }
        if (content.path("checkResults").size() > 0) {
            sb.append("[핵심 검증사항 확인 결과]\n");
            for (JsonNode r : content.path("checkResults")) {
                String status = r.path("status").asText("");
                sb.append("- ").append("CONFIRMED".equals(status) ? "확인됨" : "PARTIAL".equals(status) ? "일부 확인" : "확인 안 됨")
                        .append(" · ").append(r.path("title").asText("")).append(": ").append(r.path("finding").asText("")).append('\n');
            }
            sb.append('\n');
        }
        for (JsonNode comp : content.path("competencies")) {
            // 리포트 항목마다: 잘 드러난 부분, 미흡했던 부분, 판단할 수 없는 까닭(리포트 작성에서 끈 것은 비어 있다. 2026-12-25)
            sb.append("[").append(comp.path("name").asText("")).append("]\n");
            line(sb, "", comp.path("assessment").asText(""));
            line(sb, "미흡: ", comp.path("weakness").asText(""));
            line(sb, "확인 안 됨: ", comp.path("undetermined").asText(""));
            JsonNode evidence = comp.path("evidence");
            if (evidence.isArray() && evidence.size() > 0) {
                sb.append("근거: ").append(evidence.get(0).asText("")).append('\n');
            }
            sb.append('\n');
        }
        sb.append(refined ? "면접 뒤 다시 받아 적은 대화 내용으로" : "면접 중에 받아 적은 대화 내용으로(면접 뒤 다시 받아 적지 못했습니다)")
                .append(" AI가 만든 참고 자료입니다. 점수나 등급을 매기지 않으며, 합격 여부는 면접위원이 판단합니다.\n");
        sb.append("같은 내용을 DSInterview 의 면접 후 화면에서도 볼 수 있습니다.\n");
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, String text) {
        if (!text.isEmpty()) {
            sb.append(label).append(text).append('\n');
        }
    }

    /**
     * 면접위원 한 명의 메일 상태(리포트와 같은 모양: status, attempts, maxAttempts, doneAt, error, nextRetryAt, skipReason).
     * 줄이 없으면: 메일 설정이 꺼져 있으면 SKIPPED(MAIL_OFF), 리포트를 만들지 않는 면접이면 SKIPPED(NO_REPORT), 그 밖에는 PENDING.
     */
    public ObjectNode view(ExpMailDelivery d, boolean reportSkipped) {
        if (d == null || d.isDeleted()) {
            String reason = !props.isEnabled() ? MAIL_OFF : reportSkipped ? NO_REPORT : "";
            ObjectNode o = ExperiencedScheduleService.jobView(reason.isEmpty() ? "PENDING" : "SKIPPED", 0, null, "", reason);
            o.put("maxAttempts", props.getMaxAttempts());
            return o;
        }
        String status = d.getDeliveryStatus();
        ObjectNode o = ExperiencedScheduleService.jobView(status, d.getAttemptCount().intValue(), ExpViews.iso(d.getSentAt()),
                ExpInterviewReport.SUCCEEDED.equals(status) || d.getFailureReason() == null ? "" : d.getFailureReason(), "");
        o.put("maxAttempts", props.getMaxAttempts());
        o.put("nextRetryAt", ExpInterviewReport.RETRY.equals(status) ? ExpViews.iso(d.getNextAttemptAt()) : null);
        return o;
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
