package com.interview.experienced;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.interview.job.AiJobChangedEvent;
import com.interview.job.JobType;
import com.interview.mail.MailDeliveryChangedEvent;
import com.interview.memo.MyMemoSavedEvent;
import com.interview.report.ReportSavedEvent;
import com.interview.room.FollowUpUsedEvent;
import com.interview.room.RoomChangedEvent;

import lombok.RequiredArgsConstructor;

/**
 * 공통 기능(면접 방 · 내 메모 · AI 작업 · 리포트 · 메일)의 알림을 듣고 경력 면접의 기록을 새 표에 옮겨 적게 한다({@link ExpInterviewRecords}).
 * 알림을 낸 트랜잭션이 끝난 뒤에(커밋된 뒤에) 듣는다. 트랜잭션 밖에서 낸 알림은 바로 듣는다.
 * 놓친 것은 주기적으로 다시 맞춘다(`app.experienced.records.poll-millis`. 기본 30초).
 */
@Component
@RequiredArgsConstructor
public class ExpInterviewRecordListener {

    private final ExpInterviewRecords records;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRoom(RoomChangedEvent event) {
        records.roomChanged(event.getInterviewId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onFollowUp(FollowUpUsedEvent event) {
        records.followUpUsed(event.getInterviewId(), event.getFollowUpId(), event.getUserId(), event.getMethod());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMemo(MyMemoSavedEvent event) {
        records.memoSaved(event.getInterviewId(), event.getUserId());
    }

    /** 면접 뒤의 AI 작업과 리포트 작업만 본다(사전 리포트 작업은 경력의 리포트 줄과 상관없다). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJob(AiJobChangedEvent event) {
        if (event.getInterviewId() != null && (event.getType() == JobType.REPORT || event.getType() == JobType.AI_EVALUATION)) {
            records.reportChanged(event.getInterviewId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReportSaved(ReportSavedEvent event) {
        records.reportChanged(event.getInterviewId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMail(MailDeliveryChangedEvent event) {
        records.reportChanged(event.getInterviewId());
    }

    @Scheduled(initialDelayString = "${app.experienced.records.poll-millis:30000}", fixedDelayString = "${app.experienced.records.poll-millis:30000}")
    public void poll() {
        records.sweep();
    }
}
