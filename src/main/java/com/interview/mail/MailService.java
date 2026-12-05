package com.interview.mail;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.common.Chunks;
import com.interview.common.Times;

/**
 * 메일 발송 기록(IV_MAIL_DELIVERY)과 보내기.
 * 보낼 메일을 접수(request)하면 기록만 남고, 주기적인 작업(MailPoller)이 runOnce() 로 하나씩 보낸다.
 * 실제로 보내는 일은 MailSender(app.mail.mode)가 한다. 보내는 동안에는 트랜잭션을 잡지 않는다.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final int ERROR_MAX = 900;

    private final MailDeliveryRepository repository;
    private final MailProperties props;
    private final List<MailSender> senders;
    private final TransactionTemplate tx;
    private final org.springframework.context.ApplicationEventPublisher events;

    public MailService(MailDeliveryRepository repository, MailProperties props, List<MailSender> senders,
            PlatformTransactionManager transactionManager, org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.repository = repository;
        this.props = props;
        this.senders = senders;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** 메일을 보내는 설정인가(app.mail.mode 가 off 가 아니다). */
    public boolean isEnabled() {
        return props.isEnabled();
    }

    public int maxAttempts() {
        return props.getMaxAttempts();
    }

    /**
     * 한 면접의 메일을 접수한다. 그 면접에서 이미 접수한 사람(사번)은 건너뛴다(한 번만 보낸다).
     * 받는 사람의 사내 메일 아이디가 없으면 보내지 못한 것(FAILED)으로 남긴다.
     *
     * @return 새로 접수한 수
     */
    @Transactional
    public int request(Long interviewId, List<MailMessage> messages) {
        Set<String> known = new HashSet<String>();
        for (MailDelivery d : repository.findByInterviewId(interviewId)) {
            known.add(d.getEmployeeNo());
        }
        LocalDateTime now = Times.now();
        int added = 0;
        for (MailMessage m : messages) {
            if (m.getEmployeeNo() == null || m.getEmployeeNo().isEmpty() || !known.add(m.getEmployeeNo())) {
                continue;
            }
            MailDelivery d = new MailDelivery();
            d.setInterviewId(interviewId);
            d.setEmployeeNo(m.getEmployeeNo());
            d.setRecipientId(m.getRecipientId());
            d.setRecipientName(m.getRecipientName());
            d.setSubject(m.getSubject());
            d.setBody(m.getBody());
            d.setCreatedAt(now);
            d.setUpdatedAt(now);
            if (m.getRecipientId() == null || m.getRecipientId().trim().isEmpty()) {
                d.setStatus(MailStatus.FAILED);
                d.setErrorMessage("받는 사람의 사내 메일 아이디가 없어 보내지 못했습니다.");
            } else {
                d.setStatus(MailStatus.PENDING);
            }
            repository.save(d);
            added++;
        }
        if (added > 0) {
            events.publishEvent(new MailDeliveryChangedEvent(interviewId));
        }
        return added;
    }

    @Transactional(readOnly = true)
    public List<MailDelivery> findByInterviewIds(Collection<Long> interviewIds) {
        List<MailDelivery> out = new ArrayList<MailDelivery>();
        for (List<Long> chunk : Chunks.of(interviewIds)) {
            out.addAll(repository.findByInterviewIdIn(chunk));
        }
        return out;
    }

    /**
     * 지금 보낼 메일을 모두 보낸다(기다리는 것, 다시 보낼 때가 된 것).
     *
     * @return 보내 본 수(성공과 실패를 합친 수)
     */
    public int runOnce() {
        if (!props.isEnabled()) {
            return 0;
        }
        LocalDateTime now = Times.now();
        List<Long> ids = repository.findDueIds(now, now.minusSeconds(props.getStuckSeconds()));
        int tried = 0;
        for (final Long id : ids) {
            final MailDelivery mine = claim(id, props.getStuckSeconds());
            if (mine == null) {
                continue;
            }
            // 잡으면서 시도 횟수가 하나 올랐다. 최대를 넘었으면 "보내는 중"에 멈춘 것이 이미 마지막 시도였다:
            // 한 번 더 보내지 않고 실패로 둔다(전에는 최대 횟수보다 한 번 더 나갔다. 2026-11-29 검토)
            if (mine.getAttempts() > props.getMaxAttempts()) {
                exhausted(id);
                events.publishEvent(new MailDeliveryChangedEvent(mine.getInterviewId()));
                continue;
            }
            tried++;
            String error = null;
            try {
                sender().send(new MailMessage(mine.getEmployeeNo(), mine.getRecipientId(), mine.getRecipientName(), mine.getSubject(),
                        mine.getBody()));
                // 어느 메일이 나갔는지는 면접 id 와 사번으로만 남긴다. 제목(지원자 이름이 들어 있다)은 로그에 남기지 않는다(2026-11-29 검토)
                log.info("메일을 보냈습니다 id={} interviewId={} 받는 사람 사번={}", id, mine.getInterviewId(), mine.getEmployeeNo());
            } catch (Exception e) {
                error = e.getMessage() == null || e.getMessage().isEmpty() ? e.getClass().getSimpleName() : e.getMessage();
                log.warn("메일을 보내지 못했습니다 id={} interviewId={} 시도={} : {}", id, mine.getInterviewId(), mine.getAttempts(), error);
            }
            finish(id, error);
            // 보낸 결과가 저장된 뒤에 알린다(여기에는 트랜잭션이 없다)
            events.publishEvent(new MailDeliveryChangedEvent(mine.getInterviewId()));
        }
        return tried;
    }

    /** 시도 횟수를 다 쓴 채 "보내는 중"으로 멈춰 있던 메일을 보내지 못한 것(FAILED)으로 둔다. */
    private void exhausted(final Long id) {
        tx.execute(new TransactionCallback<Void>() {
            @Override
            public Void doInTransaction(TransactionStatus status) {
                MailDelivery d = repository.findById(id).orElse(null);
                if (d == null) {
                    return null;
                }
                d.setStatus(MailStatus.FAILED);
                d.setAttempts(props.getMaxAttempts());
                d.setNextRetryAt(null);
                d.setUpdatedAt(Times.now());
                d.setErrorMessage("보내는 중에 서버가 멈췄고 시도 횟수를 모두 써서 보내지 못했습니다.");
                return null;
            }
        });
        log.warn("시도 횟수를 다 쓴 채 멈춰 있던 메일을 실패로 둡니다 id={}", id);
    }

    private MailSender sender() {
        for (MailSender s : senders) {
            if (s.mode().equalsIgnoreCase(props.getMode().trim())) {
                return s;
            }
        }
        throw new MailSendException("app.mail.mode=" + props.getMode() + " 에 맞는 메일 발송 구현이 없습니다.");
    }

    /** 메일 한 통을 "보내는 중"으로 잡는다. 지금 보낼 차례가 아니면(다른 서버가 먼저 잡았거나 이미 끝냈으면) null. */
    private MailDelivery claim(final Long id, final long stuckSeconds) {
        return tx.execute(new TransactionCallback<MailDelivery>() {
            @Override
            public MailDelivery doInTransaction(TransactionStatus status) {
                // 잡는 그 순간의 시각으로 다시 본다: 목록을 읽은 뒤 다른 서버가 잡았으면 "보내는 중"의 고친 시각이 새로워 조건에 맞지 않는다
                LocalDateTime now = Times.now();
                if (repository.claim(id, now, now.minusSeconds(stuckSeconds)) != 1) {
                    return null;
                }
                return repository.findById(id).orElse(null);
            }
        });
    }

    private void finish(final Long id, final String error) {
        tx.execute(new TransactionCallback<Void>() {
            @Override
            public Void doInTransaction(TransactionStatus status) {
                MailDelivery d = repository.findById(id).orElse(null);
                if (d == null) {
                    return null;
                }
                LocalDateTime now = Times.now();
                d.setUpdatedAt(now);
                if (error == null) {
                    d.setStatus(MailStatus.SUCCEEDED);
                    d.setSentAt(now);
                    d.setErrorMessage(null);
                    d.setNextRetryAt(null);
                } else {
                    d.setErrorMessage(error.length() > ERROR_MAX ? error.substring(0, ERROR_MAX) : error);
                    if (d.getAttempts() >= props.getMaxAttempts()) {
                        d.setStatus(MailStatus.FAILED);
                        d.setNextRetryAt(null);
                    } else {
                        d.setStatus(MailStatus.RETRY);
                        d.setNextRetryAt(now.plusSeconds(props.getRetryDelaySeconds()));
                    }
                }
                return null;
            }
        });
    }
}
