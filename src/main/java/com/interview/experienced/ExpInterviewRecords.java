package com.interview.experienced;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.interview.agentconfig.AgentConfigDtos;
import com.interview.agentconfig.AgentConfigService;
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;
import com.interview.job.AiJobService;
import com.interview.job.JobDto;
import com.interview.job.JobStatus;
import com.interview.job.JobType;
import com.interview.mail.MailDelivery;
import com.interview.mail.MailService;
import com.interview.mail.MailStatus;
import com.interview.memo.MyMemo;
import com.interview.memo.MyMemoService;
import com.interview.question.Question;
import com.interview.question.QuestionService;
import com.interview.report.ReportDto;
import com.interview.report.ReportService;
import com.interview.room.FollowUp;
import com.interview.room.FollowUpOrigin;
import com.interview.room.Room;
import com.interview.room.RoomService;
import com.interview.room.RoomStatus;
import com.interview.room.SpeakerMethod;
import com.interview.room.TranscriptService;
import com.interview.room.Utterance;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

/**
 * 경력 면접 중 · 뒤의 기록을 새 표(`docs/db-v2/20261204/experienced-db.md` 18 ~ 26번)에 옮겨 적는다(2026-12-05).
 *
 * <p>면접 방 · 받아 적기 · 꼬리 질문 추천 · AI 리포트 작업 · 메일 발송은 지금 공통 기능(방 번호와 질문 번호가 숫자이고 화면과 Agent 가 그 번호를 쓴다)이 돌린다.
 * 그 기능이 바뀔 때마다 알림을 내고({@link ExpInterviewRecordListener}), 여기서 경력 면접(가져온 일정과 이어진 면접)의 것만 면접ID 로 새 표에 적는다.
 * <ul>
 * <li>면접 방(18) · 받아 적은 말(19) · 꼬리 질문 추천(20): 방이 바뀔 때(만듦 · 시작 · 끝 · 다시 받아 적음)와 채택할 때 옮겨 적는다.</li>
 * <li>채택(21): 채택을 누른 사람의 사번으로 남긴다. 메모(23): 내 메모를 저장할 때 함께 적는다.</li>
 * <li>AI 리포트(25) · 메일(26): 방이 끝나면 리포트 줄을 넣고, 리포트 작업 · 메일 발송의 상태가 바뀔 때마다 고친다. 화면은 이 두 표를 읽는다.</li>
 * </ul>
 * 알림을 놓친 것(서버가 멈춤)은 {@link #sweep()} 이 주기적으로 다시 맞춘다. 여기서 난 오류는 면접 방 · 작업의 일을 바꾸지 않는다(로그만 남긴다).
 * 서버 한 대 안에서는 한 번에 하나씩 돈다. 물었음 표시(22)는 면접위원마다 표시하는 기능이 아직 없어 넣지 않는다.
 */
@Component
public class ExpInterviewRecords {

    private static final Logger log = LoggerFactory.getLogger(ExpInterviewRecords.class);
    private static final String SYSTEM = AuditedRow.SYSTEM;
    private static final List<String> OPEN = Arrays.asList(ExpInterviewReport.PENDING, ExpInterviewReport.RUNNING, ExpInterviewReport.RETRY);
    /** 한 번에 다시 맞추는 면접 수. */
    static final int SWEEP_BATCH = 50;
    /** 끝나지 않은 채 이 날수를 넘긴 리포트 · 메일은 더 다시 보지 않는다. */
    static final int SWEEP_DAYS = 7;

    private final ExpInterviewLinkRepository linkRepository;
    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpFollowUpRecommendationRepository recommendationRepository;
    private final ExpFollowUpAdoptionRepository adoptionRepository;
    private final ExpInterviewerMemoRepository memoRepository;
    private final ExpInterviewReportRepository reportRepository;
    private final ExpMailDeliveryRepository mailRepository;
    private final ExpQuestionSetRepository setRepository;
    private final ExpQuestionRepository questionRepository;
    private final RoomService roomService;
    private final TranscriptService transcriptService;
    private final QuestionService questionService;
    private final MyMemoService memoService;
    private final AiJobService jobService;
    private final ReportService reportService;
    private final MailService mailService;
    private final UserService userService;
    private final AgentConfigService agentConfigService;
    private final TransactionTemplate tx;

    public ExpInterviewRecords(ExpInterviewLinkRepository linkRepository, ExpInterviewScheduleRepository scheduleRepository,
            ExpInterviewSessionRepository sessionRepository, ExpInterviewUtteranceRepository utteranceRepository,
            ExpFollowUpRecommendationRepository recommendationRepository, ExpFollowUpAdoptionRepository adoptionRepository,
            ExpInterviewerMemoRepository memoRepository, ExpInterviewReportRepository reportRepository, ExpMailDeliveryRepository mailRepository,
            ExpQuestionSetRepository setRepository, ExpQuestionRepository questionRepository, RoomService roomService,
            TranscriptService transcriptService, QuestionService questionService, MyMemoService memoService, AiJobService jobService,
            ReportService reportService, MailService mailService, UserService userService, AgentConfigService agentConfigService,
            PlatformTransactionManager transactionManager) {
        this.linkRepository = linkRepository;
        this.scheduleRepository = scheduleRepository;
        this.sessionRepository = sessionRepository;
        this.utteranceRepository = utteranceRepository;
        this.recommendationRepository = recommendationRepository;
        this.adoptionRepository = adoptionRepository;
        this.memoRepository = memoRepository;
        this.reportRepository = reportRepository;
        this.mailRepository = mailRepository;
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.roomService = roomService;
        this.transcriptService = transcriptService;
        this.questionService = questionService;
        this.memoService = memoService;
        this.jobService = jobService;
        this.reportService = reportService;
        this.mailService = mailService;
        this.userService = userService;
        this.agentConfigService = agentConfigService;
        // 알림은 앞의 트랜잭션이 끝난 뒤에 온다. 늘 새 트랜잭션에서 적는다
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---- 알림을 받는 곳 ----

    /** 면접 방이 바뀌었다: 방 · 받아 적은 말 · 추천을 옮겨 적고, 끝난 방이면 리포트 줄을 맞춘다. */
    public void roomChanged(final Long interviewId) {
        run("면접 방", interviewId, new Runnable() {
            @Override
            public void run() {
                syncRoom(interviewId);
            }
        });
    }

    /** 리포트 작업 · 메일 발송이 바뀌었다: 끝난 면접의 리포트 줄과 메일 줄을 맞춘다. */
    public void reportChanged(final Long interviewId) {
        run("AI 리포트", interviewId, new Runnable() {
            @Override
            public void run() {
                Linked linked = linked(interviewId);
                Room room = linked == null ? null : roomOf(interviewId);
                if (room != null && room.getStatus() == RoomStatus.ENDED) {
                    syncReport(linked, Times.now());
                }
            }
        });
    }

    /** 면접위원이 추천을 채택했다. */
    public void followUpUsed(final Long interviewId, final Long followUpId, final Long userId, final String method) {
        run("꼬리 질문 채택", interviewId, new Runnable() {
            @Override
            public void run() {
                ExpInterviewSession session = syncRoom(interviewId);
                String employeeNo = employeeNoOf(userId);
                Room room = session == null ? null : roomOf(interviewId);
                if (room == null || employeeNo == null) {
                    return;
                }
                List<FollowUp> legacy = roomService.followUpsOf(room.getId());
                List<ExpFollowUpRecommendation> made = recommendationRepository.findByInterviewSessionIdOrderByIdAsc(session.getId());
                for (int i = 0; i < legacy.size() && i < made.size(); i++) {
                    if (legacy.get(i).getId().equals(followUpId)) {
                        adopt(made.get(i).getId(), employeeNo, method);
                    }
                }
            }
        });
    }

    /** 내 메모를 저장했다. */
    public void memoSaved(final Long interviewId, final Long userId) {
        run("면접위원 메모", interviewId, new Runnable() {
            @Override
            public void run() {
                Linked linked = linked(interviewId);
                String employeeNo = employeeNoOf(userId);
                if (linked == null || employeeNo == null) {
                    return;
                }
                MyMemo memo = memoService.find(interviewId, userId);
                saveMemo(linked.schedule.getInterviewId(), employeeNo, memo == null ? null : memo.getMemo());
            }
        });
    }

    /**
     * 알림을 놓친 것을 다시 맞춘다: 방이 있는데 새 표에 방이 없는 면접, 끝났는데 리포트 줄이 없는 면접, 끝나지 않은 리포트 · 메일.
     *
     * @return 다시 본 면접 수
     */
    public int sweep() {
        Set<Long> rooms = new LinkedHashSet<Long>();
        rooms.addAll(linkRepository.findRoomsWithoutSession(PageRequest.of(0, SWEEP_BATCH)));
        rooms.addAll(linkRepository.findEndedWithoutReport(RoomStatus.ENDED, PageRequest.of(0, SWEEP_BATCH)));
        for (Long id : rooms) {
            roomChanged(id);
        }
        LocalDateTime since = Times.now().minusDays(SWEEP_DAYS);
        Set<String> open = new LinkedHashSet<String>();
        for (ExpInterviewReport r : reportRepository.findByReportStatusInAndDeletedFalse(OPEN)) {
            if (r.getCreatedAt().isAfter(since)) {
                open.add(r.getInterviewId());
            }
        }
        for (ExpMailDelivery m : mailRepository.findByDeliveryStatusInAndDeletedFalse(OPEN)) {
            if (m.getCreatedAt().isAfter(since)) {
                open.add(m.getInterviewId());
            }
        }
        int seen = rooms.size();
        for (String interviewKey : open) {
            ExpInterviewSchedule schedule = scheduleRepository.findById(interviewKey).orElse(null);
            ExpInterviewLink link = schedule == null ? null : linkRepository.findBySourceInterviewId(schedule.getScheduleNumber()).orElse(null);
            if (link != null && !rooms.contains(link.getInterviewId())) {
                reportChanged(link.getInterviewId());
                seen++;
            }
        }
        return seen;
    }

    /** 띄울 때 한 번: 새 메모 표가 비어 있으면 앞 판의 내 메모(IV_MY_MEMO) 가운데 경력 면접의 것을 옮긴다. 옮긴 수를 돌려준다. */
    public int moveMemos() {
        if (memoRepository.count() > 0) {
            return 0;
        }
        int moved = 0;
        for (ExpInterviewLink link : linkRepository.findAll()) {
            for (MyMemo memo : memoService.listOf(link.getInterviewId())) {
                if (memo.getMemo() != null && !memo.getMemo().isEmpty()) {
                    memoSaved(link.getInterviewId(), memo.getUserId());
                    moved++;
                }
            }
        }
        return moved;
    }

    private synchronized void run(String what, Long interviewId, final Runnable work) {
        try {
            tx.execute(new org.springframework.transaction.support.TransactionCallback<Void>() {
                @Override
                public Void doInTransaction(org.springframework.transaction.TransactionStatus status) {
                    work.run();
                    return null;
                }
            });
        } catch (RuntimeException e) {
            // 옮겨 적지 못해도 면접 방 · 작업은 그대로 간다. 다음 알림이나 sweep 이 다시 맞춘다
            log.warn("경력 면접의 기록({})을 새 표에 옮겨 적지 못했습니다 interviewId={} : {}", what, interviewId, e.toString());
        }
    }

    // ---- 면접과 일정 ----

    /** 경력 면접(가져온 일정과 이어진 면접)과 그 일정. */
    private static final class Linked {
        ExpInterviewLink link;
        ExpInterviewSchedule schedule;
    }

    private Linked linked(Long interviewId) {
        ExpInterviewLink link = linkRepository.findByInterviewId(interviewId).orElse(null);
        ExpInterviewSchedule schedule = link == null ? null : scheduleRepository.findByScheduleNumber(link.getSourceInterviewId()).orElse(null);
        if (schedule == null) {
            return null;
        }
        Linked out = new Linked();
        out.link = link;
        out.schedule = schedule;
        return out;
    }

    private Room roomOf(Long interviewId) {
        List<Room> rooms = roomService.findByInterviewIds(Collections.singletonList(interviewId));
        return rooms.isEmpty() ? null : rooms.get(0);
    }

    private String employeeNoOf(Long userId) {
        if (userId == null) {
            return null;
        }
        UserAccount user = userService.mapByIds(Collections.singletonList(userId)).get(userId);
        String no = user == null ? null : user.getEmployeeNo();
        return no == null || no.isEmpty() ? null : no;
    }

    // ---- 면접 방 · 받아 적은 말 · 추천 ----

    private ExpInterviewSession syncRoom(Long interviewId) {
        Linked linked = linked(interviewId);
        Room room = linked == null ? null : roomOf(interviewId);
        if (room == null) {
            return null;
        }
        LocalDateTime now = Times.now();
        String interviewKey = linked.schedule.getInterviewId();
        ExpInterviewSession session = sessionRepository.findFirstByInterviewIdAndDeletedFalse(interviewKey).orElse(null);
        boolean fresh = session == null;
        if (fresh) {
            session = new ExpInterviewSession();
            session.setInterviewId(interviewKey);
            session.stamp(SYSTEM, now);
        }
        String status = room.getStatus().name();
        String endedBy = employeeNoOf(room.getEndedByUserId());
        if (fresh || !status.equals(session.getSessionStatus()) || !Objects.equals(room.getStartedAt(), session.getStartedAt())
                || !Objects.equals(room.getEndedAt(), session.getEndedAt()) || !Objects.equals(endedBy, session.getEndedBy())
                || !Objects.equals(room.getPostSttModel(), session.getSpeechRecognitionModelName())) {
            session.setSessionStatus(status);
            session.setStartedAt(room.getStartedAt());
            session.setEndedAt(room.getEndedAt());
            session.setEndedBy(endedBy);
            session.setSpeechRecognitionModelName(room.getPostSttModel());
            if (!fresh) {
                session.touch(endedBy == null ? SYSTEM : endedBy, now);
            }
            session = sessionRepository.save(session);
        }
        if (room.getStatus() != RoomStatus.CREATED) {
            QuestionMap questions = questionMap(linked.schedule, interviewId);
            List<Utterance> lines = transcriptService.list(room.getId(), null);
            Map<Integer, String> utteranceIds = copyUtterances(session, lines, questions, now);
            copyRecommendations(session, room, lines, questions, utteranceIds, now);
        }
        if (room.getStatus() == RoomStatus.ENDED) {
            syncReport(linked, now);
        }
        return session;
    }

    /** 면접 방의 질문 번호(숫자) → 새 표의 질문 ID. 그 면접 종류의 지금 쓰는 기본 질문 묶음과 문장으로 맞춘다(옮겨 적은 질문이라 문장이 같다). */
    private static final class QuestionMap {
        final Map<Long, String> ids = new HashMap<Long, String>();
        /** 예상 꼬리 질문의 문장 → 질문 ID. */
        final Map<String, String> expected = new HashMap<String, String>();
    }

    private QuestionMap questionMap(ExpInterviewSchedule schedule, Long interviewId) {
        QuestionMap out = new QuestionMap();
        if (schedule.getAgentId() == null) {
            return out;
        }
        List<String> setIds = new ArrayList<String>();
        for (ExpQuestionSet set : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(schedule.getApplicantNumber()))) {
            if (set.isDefaultSet() && set.isCurrent() && schedule.getAgentId().equals(set.getAgentId())) {
                setIds.add(set.getId());
            }
        }
        if (setIds.isEmpty()) {
            return out;
        }
        Map<String, String> mains = new HashMap<String, String>();
        for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(setIds)) {
            (q.getParentQuestionId() == null ? mains : out.expected).put(q.getQuestionText(), q.getId());
        }
        for (Question q : questionService.list(interviewId)) {
            String id = QuestionService.isPredictedFollowUp(q) ? out.expected.get(q.getText()) : mains.get(q.getText());
            if (id != null) {
                out.ids.put(q.getId(), id);
            }
        }
        return out;
    }

    /** 받아 적은 말을 순번으로 맞춰 넣거나 고친다. 순번 → 새 표의 ID 를 돌려준다. */
    private Map<Integer, String> copyUtterances(ExpInterviewSession session, List<Utterance> lines, QuestionMap questions, LocalDateTime now) {
        Map<Integer, ExpInterviewUtterance> existing = new HashMap<Integer, ExpInterviewUtterance>();
        for (ExpInterviewUtterance e : utteranceRepository.findByInterviewSessionIdOrderBySequenceNumberAsc(session.getId())) {
            existing.put(e.getSequenceNumber(), e);
        }
        Map<Integer, String> ids = new HashMap<Integer, String>();
        Set<Integer> seen = new HashSet<Integer>();
        for (Utterance u : lines) {
            Integer seq = Integer.valueOf(u.getSeq());
            seen.add(seq);
            ExpInterviewUtterance e = existing.get(seq);
            boolean fresh = e == null;
            if (fresh) {
                e = new ExpInterviewUtterance();
                e.setInterviewSessionId(session.getId());
                e.setSequenceNumber(seq);
                e.stamp(SYSTEM, now);
            }
            String speaker = u.getSpeaker().name();
            String method = u.getSpeakerMethod() == null || u.getSpeakerMethod() == SpeakerMethod.NONE ? null : u.getSpeakerMethod().name();
            String raw = cut(u.getRawText(), 1000);
            String refined = cut(u.getRefinedText(), 1000);
            String questionId = u.getMatchedQuestionId() == null ? null : questions.ids.get(u.getMatchedQuestionId());
            if (fresh || e.isDeleted() || !speaker.equals(e.getSpeaker()) || !Objects.equals(method, e.getSpeakerMethod())
                    || !Objects.equals(raw, e.getRawText()) || !Objects.equals(refined, e.getRefinedText())
                    || !Objects.equals(u.getStartMs(), e.getStartOffsetMilliseconds()) || !Objects.equals(u.getEndMs(), e.getEndOffsetMilliseconds())
                    || !Objects.equals(questionId, e.getQuestionId())) {
                e.setSpeaker(speaker);
                e.setSpeakerMethod(method);
                e.setRawText(raw);
                e.setRefinedText(refined);
                e.setStartOffsetMilliseconds(u.getStartMs());
                e.setEndOffsetMilliseconds(u.getEndMs());
                e.setQuestionId(questionId);
                e.setDeleted(Boolean.FALSE);
                if (!fresh) {
                    e.touch(SYSTEM, now);
                }
                e = utteranceRepository.save(e);
            }
            ids.put(seq, e.getId());
        }
        // 다시 받아 적어 순번이 줄었으면 남는 줄은 지움 표시한다
        for (ExpInterviewUtterance e : existing.values()) {
            if (!seen.contains(e.getSequenceNumber()) && !e.isDeleted()) {
                e.remove(SYSTEM, now);
                utteranceRepository.save(e);
            }
        }
        return ids;
    }

    /** 꼬리 질문 후보는 더해지기만 한다. 넣은 순서가 같으므로 아직 옮겨 적지 않은 뒤쪽만 넣는다. */
    private void copyRecommendations(ExpInterviewSession session, Room room, List<Utterance> lines, QuestionMap questions,
            Map<Integer, String> utteranceIds, LocalDateTime now) {
        List<FollowUp> legacy = roomService.followUpsOf(room.getId());
        int have = recommendationRepository.findByInterviewSessionIdOrderByIdAsc(session.getId()).size();
        for (int i = have; i < legacy.size(); i++) {
            FollowUp f = legacy.get(i);
            ExpFollowUpRecommendation r = new ExpFollowUpRecommendation();
            r.setInterviewSessionId(session.getId());
            r.setUtteranceId(f.getBasedOnSeq() == null ? null : utteranceIds.get(f.getBasedOnSeq()));
            // 이어 묻는 질문: 그 말까지에서 마지막으로 물은 질문
            Long parent = null;
            if (f.getBasedOnSeq() != null) {
                for (Utterance u : lines) {
                    if (u.getSeq() > f.getBasedOnSeq().intValue()) {
                        break;
                    }
                    if (u.getMatchedQuestionId() != null) {
                        parent = u.getMatchedQuestionId();
                    }
                }
            }
            r.setQuestionId(parent == null ? null : questions.ids.get(parent));
            // 예상 꼬리 질문을 추천한 것은 그 질문을 가리킨다. 어느 질문인지 찾지 못하면 답변에서 만든 것으로 남긴다
            String prepared = f.getOrigin() == FollowUpOrigin.PREPARED ? questions.expected.get(f.getText()) : null;
            r.setOriginKind(prepared == null ? ExpFollowUpRecommendation.ANSWER : ExpFollowUpRecommendation.PREPARED);
            r.setPreparedQuestionId(prepared);
            r.setRecommendationText(cut(f.getText(), 1000));
            r.setRationale(cut(f.getRationale(), 500));
            r.setAgentRecommendationKey(cut(f.getClientId(), 50));
            r.stamp(SYSTEM, now);
            recommendationRepository.save(r);
        }
    }

    /** method: CLICK · SPOKEN(그 밖의 값 · null 은 CLICK). 이미 채택한 줄은 처음의 방법을 그대로 둔다. */
    private void adopt(String recommendationId, String employeeNo, String method) {
        LocalDateTime now = Times.now();
        ExpFollowUpAdoption a = adoptionRepository.findById(new ExpFollowUpAdoptionKey(recommendationId, employeeNo)).orElse(null);
        if (a == null) {
            a = new ExpFollowUpAdoption();
            a.setRecommendationId(recommendationId);
            a.setEmployeeNumber(employeeNo);
            a.setAdoptionMethod(ExpFollowUpAdoption.SPOKEN.equals(method) ? ExpFollowUpAdoption.SPOKEN : ExpFollowUpAdoption.CLICK);
            a.stamp(employeeNo, now);
            a.setFresh(true);
            adoptionRepository.save(a);
        } else if (a.isDeleted()) {
            a.setDeleted(Boolean.FALSE);
            a.touch(employeeNo, now);
            adoptionRepository.save(a);
        }
    }

    private void saveMemo(String interviewKey, String employeeNo, String text) {
        LocalDateTime now = Times.now();
        String memo = text == null || text.isEmpty() ? null : text;
        ExpInterviewerMemo row = memoRepository.findById(new ExpInterviewerMemoKey(interviewKey, employeeNo)).orElse(null);
        if (row == null) {
            row = new ExpInterviewerMemo();
            row.setInterviewId(interviewKey);
            row.setEmployeeNumber(employeeNo);
            row.setMemoText(memo);
            row.stamp(employeeNo, now);
            row.setFresh(true);
            memoRepository.save(row);
        } else if (!Objects.equals(memo, row.getMemoText()) || row.isDeleted()) {
            row.setMemoText(memo);
            row.setDeleted(Boolean.FALSE);
            row.touch(employeeNo, now);
            memoRepository.save(row);
        }
    }

    // ---- AI 리포트 · 메일 ----

    /**
     * 끝난 면접의 리포트 줄을 공통 리포트 작업의 상태에 맞춘다.
     * 리포트 작업이 있으면 그 상태를, 없으면: 면접 뒤의 앞 작업(AI 작업)이 실패했으면 FAILED, 돌고 있으면 PENDING.
     * 작업이 하나도 없으면: 에이전트가 없거나 꺼져 있거나 면접 AI 를 쓰지 않는 면접은 SKIPPED(까닭), 그 밖에는 PENDING.
     * 공통 작업은 스스로 다시 시도하지 않아 시도 횟수는 0 또는 1이고 RETRY 는 쓰이지 않는다.
     */
    private void syncReport(Linked linked, LocalDateTime now) {
        Long interviewId = linked.link.getInterviewId();
        String interviewKey = linked.schedule.getInterviewId();
        List<Long> one = Collections.singletonList(interviewId);
        List<JobDto> reports = jobService.latestPerInterview(one, JobType.REPORT);
        List<JobDto> evaluations = jobService.latestPerInterview(one, JobType.AI_EVALUATION);
        JobDto report = reports.isEmpty() ? null : reports.get(0);
        JobDto evaluation = evaluations.isEmpty() ? null : evaluations.get(0);
        ReportDto made = reportService.latest(interviewId);
        boolean hasContent = made != null && made.getContent() != null;

        String status;
        int attempts = 0;
        String failure = null;
        String skip = null;
        if (report != null) {
            status = report.getStatus().name();
            attempts = 1;
            if (report.getStatus() == JobStatus.FAILED) {
                failure = report.getErrorMessage() == null || report.getErrorMessage().isEmpty() ? "리포트를 만들지 못했습니다." : report.getErrorMessage();
            } else if (report.getStatus() != JobStatus.SUCCEEDED && hasContent && made.getGeneratedAt() != null) {
                // 작업이 "하는 중"으로 남아 있어도 그 작업이 시작한 뒤에 저장된 리포트가 있으면 만든 것이다(저장한 뒤에 작업의 상태가 바뀐다)
                OffsetDateTime from = report.getStartedAt() != null ? report.getStartedAt() : report.getCreatedAt();
                if (from != null && report.getStatus() == JobStatus.RUNNING && !made.getGeneratedAt().isBefore(from)) {
                    status = ExpInterviewReport.SUCCEEDED;
                }
            }
        } else if (evaluation != null) {
            if (evaluation.getStatus() == JobStatus.FAILED) {
                status = ExpInterviewReport.FAILED;
                attempts = 1;
                failure = "면접 뒤의 AI 작업이 실패해 리포트를 만들지 못했습니다."
                        + (evaluation.getErrorMessage() == null || evaluation.getErrorMessage().isEmpty() ? "" : " (" + evaluation.getErrorMessage() + ")");
            } else {
                status = ExpInterviewReport.PENDING;
            }
        } else {
            skip = skipReason(linked.schedule);
            status = skip == null ? ExpInterviewReport.PENDING : ExpInterviewReport.SKIPPED;
        }
        failure = cut(failure, 1000);
        boolean done = ExpInterviewReport.SUCCEEDED.equals(status) && hasContent;
        LocalDateTime generatedAt = hasContent && made.getGeneratedAt() != null ? Times.toLocal(made.getGeneratedAt()) : null;
        String model = hasContent ? cut(made.getModel(), 100) : null;

        ExpInterviewReport row = reportRepository.findById(interviewKey).orElse(null);
        boolean fresh = row == null;
        if (fresh) {
            row = new ExpInterviewReport();
            row.setInterviewId(interviewKey);
            row.stamp(SYSTEM, now);
            row.setFresh(true);
        }
        if (fresh || !status.equals(row.getReportStatus()) || attempts != row.getAttemptCount().intValue()
                || !Objects.equals(failure, row.getFailureReason()) || !Objects.equals(skip, row.getSkipReason())
                || !Objects.equals(generatedAt, row.getGeneratedAt()) || !Objects.equals(model, row.getAiModelName())) {
            row.setReportStatus(status);
            row.setAttemptCount(Integer.valueOf(attempts));
            row.setNextAttemptAt(null);
            row.setFailureReason(failure);
            row.setSkipReason(skip);
            if (hasContent) {
                row.setContent(made.getContent());
                row.setAiModelName(model);
                row.setGeneratedAt(generatedAt);
            }
            if (done) {
                int count = 0;
                for (Question q : questionService.list(interviewId)) {
                    count += q.isHidden() ? 0 : 1;
                }
                row.setReferencedQuestionCount(Integer.valueOf(count));
            }
            if (!fresh) {
                row.touch(SYSTEM, now);
            }
            reportRepository.save(row);
        }
        syncMails(interviewId, interviewKey, now);
    }

    /** 만들지 않는 까닭. 만드는 면접이면 null. */
    private String skipReason(ExpInterviewSchedule schedule) {
        AgentConfigDtos.AgentDto agent = null;
        if (schedule.getAgentId() != null) {
            try {
                agent = agentConfigService.get(schedule.getAgentId());
            } catch (RuntimeException e) {
                agent = null;
            }
        }
        return agent == null ? "NO_AGENT" : !agent.isEnabled() ? "AGENT_OFF" : !agent.isLiveEnabled() ? "LIVE_OFF" : null;
    }

    /** 그 면접의 발송 기록을 면접위원마다 한 줄로 맞춘다(리포트 줄이 있어야 한다). */
    private void syncMails(Long interviewId, String interviewKey, LocalDateTime now) {
        List<MailDelivery> sent = mailService.findByInterviewIds(Collections.singletonList(interviewId));
        if (sent.isEmpty()) {
            return;
        }
        Map<String, ExpMailDelivery> existing = new HashMap<String, ExpMailDelivery>();
        for (ExpMailDelivery m : mailRepository.findByInterviewIdIn(Collections.singletonList(interviewKey))) {
            existing.put(m.getEmployeeNumber(), m);
        }
        for (MailDelivery d : sent) {
            if (d.getEmployeeNo() == null || d.getEmployeeNo().length() > 30) {
                continue;
            }
            ExpMailDelivery m = existing.get(d.getEmployeeNo());
            boolean fresh = m == null;
            if (fresh) {
                m = new ExpMailDelivery();
                m.setInterviewId(interviewKey);
                m.setEmployeeNumber(d.getEmployeeNo());
                m.stamp(SYSTEM, now);
                m.setFresh(true);
            }
            String status = d.getStatus() == MailStatus.SENDING ? ExpInterviewReport.RUNNING : d.getStatus().name();
            LocalDateTime next = d.getStatus() == MailStatus.RETRY ? d.getNextRetryAt() : null;
            if (ExpInterviewReport.RETRY.equals(status) && next == null) {
                next = now;
            }
            String failure = d.getStatus() == MailStatus.SUCCEEDED ? null : cut(d.getErrorMessage(), 1000);
            Integer attempts = Integer.valueOf(d.getAttempts());
            String recipient = cut(d.getRecipientId(), 200);
            if (fresh || m.isDeleted() || !status.equals(m.getDeliveryStatus()) || !attempts.equals(m.getAttemptCount())
                    || !Objects.equals(next, m.getNextAttemptAt()) || !Objects.equals(failure, m.getFailureReason())
                    || !Objects.equals(d.getSentAt(), m.getSentAt()) || !Objects.equals(recipient, m.getRecipientEmail())) {
                m.setDeliveryStatus(status);
                m.setAttemptCount(attempts);
                m.setNextAttemptAt(next);
                m.setFailureReason(failure);
                m.setSentAt(d.getSentAt());
                m.setRecipientEmail(recipient);
                m.setDeleted(Boolean.FALSE);
                if (!fresh) {
                    m.touch(SYSTEM, now);
                }
                mailRepository.save(m);
            }
        }
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
