package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import com.interview.common.Times;
import com.interview.mail.MailDelivery;
import com.interview.mail.MailDeliveryRepository;
import com.interview.mail.MailProperties;
import com.interview.mail.MailStatus;
import com.interview.report.Report;
import com.interview.report.ReportBasis;
import com.interview.report.ReportDetail;
import com.interview.report.ReportRepository;
import com.interview.support.ApiTestSupport;

/**
 * 메일 접수가 빠진 경력 면접을 다시 찾는다(2026-11-29 검토).
 * 다시 받아 적은 전사로 만든 리포트(REFINED)가 저장된 뒤 접수가 한 번 실패하면 다시 시도하는 곳이 없어 면접 평가가 계속 "진행 중"이었다.
 * 주기적인 작업이 "REFINED 리포트는 있는데 발송 기록이 하나도 없는 경력 면접"을 찾아 다시 접수한다.
 * 다른 테스트의 면접을 건드리지 않게, 실제 면접과 겹치지 않는 번호로 넣고 그 리포트의 저장 시각 둘레만 찾는다.
 */
class ExperiencedMailRecoveryTest extends ApiTestSupport {

    @Autowired
    private ExperiencedMailService service;
    @Autowired
    private ExpInterviewLinkRepository linkRepository;
    @Autowired
    private ReportRepository reportRepository;
    @Autowired
    private MailDeliveryRepository deliveryRepository;
    @Autowired
    private MailProperties props;

    private final long interviewId = 992000000L + System.nanoTime() % 1000000L;
    private Long linkId;
    private Long reportId;
    private Long deliveryId;

    @AfterEach
    void cleanUp() {
        props.setMode(MailProperties.OFF);
        if (deliveryId != null) {
            deliveryRepository.deleteById(deliveryId);
        }
        if (reportId != null) {
            reportRepository.deleteById(reportId);
        }
        if (linkId != null) {
            linkRepository.deleteById(linkId);
        }
    }

    private void link() {
        ExpInterviewLink link = new ExpInterviewLink();
        link.setSourceInterviewId("T-MISS-" + interviewId);
        link.setInterviewId(Long.valueOf(interviewId));
        link.setApplicantId("T-MISS");
        linkId = linkRepository.save(link).getId();
    }

    private void report(ReportBasis basis, LocalDateTime generatedAt) {
        Report r = new Report();
        r.setInterviewId(Long.valueOf(interviewId));
        r.setVersion(1);
        r.setBasis(basis);
        r.setDetail(ReportDetail.DETAILED);
        r.setGeneratedAt(generatedAt);
        reportId = reportRepository.save(r).getId();
    }

    private List<Long> missing(LocalDateTime at) {
        return linkRepository.findInterviewIdsMissingMail(ReportBasis.REFINED, at.minusSeconds(1), at.plusSeconds(1), PageRequest.of(0, 20));
    }

    @Test
    void interviewWithRefinedReportAndNoMailIsFoundUntilMailIsRequested() {
        LocalDateTime at = Times.now().minusHours(20);
        link();
        report(ReportBasis.REFINED, at);

        assertThat(missing(at)).contains(Long.valueOf(interviewId));
        // 리포트가 저장된 때가 찾는 범위 밖이면 찾지 않는다(오래된 면접, 방금 저장된 리포트)
        assertThat(missing(at.minusHours(1))).doesNotContain(Long.valueOf(interviewId));

        // 발송 기록이 하나라도 생기면 더는 찾지 않는다(한 번만 접수한다)
        MailDelivery d = new MailDelivery();
        d.setInterviewId(Long.valueOf(interviewId));
        d.setEmployeeNo("T-MISS");
        d.setRecipientId("t-miss");
        d.setSubject("테스트 메일");
        d.setBody("본문");
        d.setStatus(MailStatus.SUCCEEDED);
        d.setAttempts(1);
        d.setCreatedAt(Times.now());
        d.setUpdatedAt(Times.now());
        deliveryId = deliveryRepository.save(d).getId();

        assertThat(missing(at)).doesNotContain(Long.valueOf(interviewId));
    }

    @Test
    void draftReportIsNotFound() {
        LocalDateTime at = Times.now().minusHours(20);
        link();
        report(ReportBasis.LIVE, at);

        assertThat(missing(at)).doesNotContain(Long.valueOf(interviewId));
    }

    @Test
    void nothingIsRequestedWhileMailIsOff() {
        LocalDateTime at = Times.now().minusHours(20);
        link();
        report(ReportBasis.REFINED, at);

        // 메일이 꺼져 있으면(기본) 아무것도 하지 않는다
        assertThat(service.requestMissing(at.minusSeconds(1), at.plusSeconds(1))).isZero();
        assertThat(deliveryRepository.findByInterviewId(Long.valueOf(interviewId))).isEmpty();

        // 메일을 켜면 다시 접수하러 간다. 이 면접은 가져온 면접 일정에 없어 받는 사람이 없다: 오류 없이 0이다
        props.setMode("log");
        assertThat(service.requestMissing(at.minusSeconds(1), at.plusSeconds(1))).isZero();
        assertThat(deliveryRepository.findByInterviewId(Long.valueOf(interviewId))).isEmpty();
    }
}
