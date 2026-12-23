package com.interview.experienced.attachment.service;

import static com.interview.experienced.common.service.ExpStore.n;
import static com.interview.experienced.common.service.ExpStore.s;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import javax.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.dto.ExpApplicantStateRow;
import com.interview.experienced.attachment.entity.ExpAttachment;
import com.interview.experienced.attachment.repository.ExpAttachmentRepository;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExpViews;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.sync.service.ExpCompare;
import com.interview.experienced.sync.service.ExperiencedSource;

/**
 * 경력 지원자의 첨부파일: 목록을 넣고, 원본을 받아 파일 저장소에 두고({@link AttachmentStore}), 글자를 뽑고({@link AttachmentExtractor}),
 * 파일마다의 결과를 화면의 모양으로 만든다. 규칙은 `docs/db-v2/20261204/experienced-db.md` 2절 5번(2026-12-05).
 * - 목록은 새 지원자를 받을 때 WAITING(받기 전)으로 넣는다. 원본은 불러오기 트랜잭션이 끝난 뒤 하나씩 받는다.
 * - 받으면 RUNNING(추출 중) → 추출 결과 OK · LOW · FAILED. 받지 못하면 DOWNLOAD_FAILED.
 * - 다시 추출: 받은 원본이 있으면 그것으로 다시 뽑고, 없으면(받기 실패) 파일부터 다시 받는다. 회차 + 1, 누른 사람은 수정아이디에 남는다.
 * - 받기와 추출은 요청 스레드 밖에서 돈다(app.experienced.extract-async=false 면 접수한 자리에서 바로 돈다).
 * - 받기는 조건부 UPDATE 로 가져간 서버만 한다(받기를 시작한 때 `last_attempted_at` 을 적는다). 추출을 시작할 때도 그 칸을 적는다.
 *   받기 전인 채 오래 남은 줄(받던 서버가 멈췄다)은 주기 작업이 다시 가져가 받고, 추출 중인 채 오래 남은 줄은 실패로 돌린다(2절 11번).
 * - 가져오는 곳이 뽑아 둔 글(파일내용_원문)은 저장하지 않는다. 우리가 뽑은 글만 쓴다.
 */
@Component
public class ExpAttachments {

    private static final Logger log = LoggerFactory.getLogger(ExpAttachments.class);
    private static final Map<String, String> FILE_KINDS = new HashMap<String, String>();
    private static final Map<String, String> REASONS = new HashMap<String, String>();
    static {
        FILE_KINDS.put("docx", "WORD");
        FILE_KINDS.put("doc", "WORD");
        FILE_KINDS.put("pptx", "PPT");
        FILE_KINDS.put("ppt", "PPT");
        FILE_KINDS.put("pdf", "PDF");
        FILE_KINDS.put("jpg", "IMAGE");
        FILE_KINDS.put("jpeg", "IMAGE");
        FILE_KINDS.put("png", "IMAGE");
        REASONS.put("LOW", "이미지에서 글자를 거의 읽지 못했습니다. 해상도가 낮거나 기울어진 스캔일 수 있습니다.");
        REASONS.put("SHORT", "뽑힌 글자가 너무 적습니다. 내용이 그림으로만 되어 있을 수 있습니다.");
        REASONS.put("TIMEOUT", "추출 시간이 초과되어 글자를 뽑지 못했습니다.");
        REASONS.put("LOCKED", "암호가 걸려 있어 열 수 없습니다.");
        REASONS.put("UNSUPPORTED", "지원하지 않는 파일 형식입니다. 워드 · PPT · PDF · 이미지는 추출할 수 있습니다.");
        REASONS.put("MISSING", "원본 파일을 받지 못했습니다. 다시 추출하면 파일부터 다시 받습니다.");
        REASONS.put("ERROR", "글자를 뽑는 중 오류가 났습니다. 다시 추출해 주세요.");
        REASONS.put("INTERRUPTED", "서버가 다시 시작되어 중단됐습니다. 다시 추출해 주세요.");
    }

    private static final String KEPT = "다시 추출하지 못해 앞에 추출한 글을 그대로 둡니다. ";

    private final ExpAttachmentRepository repository;
    private final ExperiencedSource source;
    private final AttachmentExtractor extractor;
    private final AttachmentStore fileStore;
    private final ExpStore store;
    private final ExperiencedProperties props;
    private final ExpAutoGeneration autoGeneration;
    private final TransactionTemplate tx;
    private final ExecutorService executor;
    /** 이 서버에서 순서를 기다리는 것(첨부파일 ID#회차). */
    private final Set<String> queued = ConcurrentHashMap.newKeySet();

    ExpAttachments(ExpAttachmentRepository repository, ExperiencedSource source, AttachmentExtractor extractor, AttachmentStore fileStore,
            ExpStore store, ExperiencedProperties props, @Lazy ExpAutoGeneration autoGeneration,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.source = source;
        this.extractor = extractor;
        this.fileStore = fileStore;
        this.store = store;
        this.props = props;
        this.autoGeneration = autoGeneration;
        this.tx = new TransactionTemplate(transactionManager);
        this.executor = Executors.newFixedThreadPool(Math.max(1, props.getExtractThreads()), new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "exp-extract");
                t.setDaemon(true);
                return t;
            }
        });
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    static String reason(String code) {
        return REASONS.containsKey(code) ? REASONS.get(code) : "";
    }

    /**
     * 받기 전 · 추출 중으로 오래 남은 것을 치운다. {@link ExpExtractRecovery} 가 띄울 때와 그 뒤 주기적으로 부른다.
     * 받기 · 추출을 시작한 지(`last_attempted_at`. 아직 시작한 적이 없으면 마지막으로 고친 때) app.experienced.extract-stuck-minutes 를 넘긴 것만 본다:
     * 서버가 뜰 때 모두 돌리면 다른 서버가 지금 받고 있거나 추출하고 있는 것까지 건드린다(2026-11-29 검토).
     * - 추출을 시작한(RUNNING) 것은 추출 실패로 돌린다(화면에서 다시 추출할 수 있다). 앞에 뽑은 글이 있으면 그 글을 그대로 둔다(2026-12-16).
     * - 추출 순서를 기다리던 것(RUNNING 이고 시작한 적이 없다)은 다시 맡긴다(2026-12-16). 한꺼번에 많이 다시 추출하면 30분 넘게 기다릴 수 있다.
     * - 받기 전(WAITING)이고 받기를 시작한 적이 없는 것(`last_attempted_at` 이 비었다)은 다시 받는다: 받기를 접수한 서버가 멈추면 그 줄을 받을 곳이 없기 때문이다.
     *   가져가기는 조건부 UPDATE 라 서버 둘이 함께 받지 않는다({@link ExpAttachmentRepository#claim}).
     * - 받기 전(WAITING)인데 받기를 시작한 적이 있는 것(받다가 서버가 멈췄거나 결과를 적지 못했다)은 받기 실패(DOWNLOAD_FAILED)로 돌린다(2026-12-07).
     *   시도 횟수 칸이 없어, 다시 받게 두면 같은 까닭으로 끝없이 되풀이되고 그 지원자의 사전 리포트 · 질문이 만들어지지 않는다.
     *   화면에서 다시 추출하면 파일부터 다시 받는다.
     * 돌려주는 값: 실패로 돌린 수.
     */
    public int failInterrupted() {
        final LocalDateTime before = Times.now().minusMinutes(props.getExtractStuckMinutes());
        final Set<String> applicants = new LinkedHashSet<String>();
        final List<ExpAttachment> again = new ArrayList<ExpAttachment>();
        Integer count = tx.execute(status -> {
            int n = 0;
            for (ExpAttachment a : repository.findByStatusInAndDeletedFalse(Arrays.asList(ExpAttachment.WAITING, ExpAttachment.RUNNING))) {
                LocalDateTime started = a.getLastAttemptedAt() != null ? a.getLastAttemptedAt() : a.getUpdatedAt();
                if (started != null && started.isAfter(before)) {
                    continue;
                }
                if (a.getLastAttemptedAt() == null) {
                    again.add(a);
                    continue;
                }
                LocalDateTime now = Times.now();
                if (!keepText(a, reason("INTERRUPTED"), 1)) {
                    a.setStatus(ExpAttachment.WAITING.equals(a.getStatus()) ? ExpAttachment.DOWNLOAD_FAILED : ExpAttachment.FAILED);
                    a.setFailureReason(reason("INTERRUPTED"));
                }
                a.setExtractedAt(now);
                a.touch(a.getUpdatedBy(), now);
                applicants.add(a.getApplicantNumber());
                n++;
            }
            return Integer.valueOf(n);
        });
        for (String applicantId : applicants) {
            settled(applicantId, AuditedRow.SYSTEM);
        }
        if (!again.isEmpty()) {
            log.warn("시작하지 못하고 오래 남은 첨부파일 {}건을 다시 맡깁니다.", Integer.valueOf(again.size()));
        }
        for (ExpAttachment a : again) {
            submit(a.getId(), a.getRound().intValue());
        }
        return count == null ? 0 : count.intValue();
    }

    static String key(String applicantId, int seq) {
        return applicantId + ":" + seq;
    }

    static String kindOf(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        String ext = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase();
        return FILE_KINDS.containsKey(ext) ? FILE_KINDS.get(ext) : "OTHER";
    }

    /** 첨부파일 전부: "지원자 ID:순번" → 줄. */
    public Map<String, ExpAttachment> all() {
        return map(repository.findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc());
    }

    /** 그 지원자의 첨부파일만: "지원자 ID:순번" → 줄. 지원자 한 명만 볼 때 쓴다. */
    public Map<String, ExpAttachment> of(String applicantId) {
        return map(repository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(applicantId));
    }

    /** 그 지원자들의 첨부파일만: "지원자 ID:순번" → 줄. 목록의 한 쪽을 만들 때 쓴다. */
    public Map<String, ExpAttachment> of(java.util.Collection<String> applicantIds) {
        List<ExpAttachment> list = new ArrayList<ExpAttachment>();
        for (List<String> chunk : com.interview.common.Chunks.of(applicantIds)) {
            list.addAll(repository.findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(chunk));
        }
        return map(list);
    }

    private static Map<String, ExpAttachment> map(List<ExpAttachment> list) {
        Map<String, ExpAttachment> map = new HashMap<String, ExpAttachment>();
        for (ExpAttachment a : list) {
            map.put(key(a.getApplicantNumber(), a.getSequenceNumber().intValue()), a);
        }
        return map;
    }

    /**
     * 새로 받은 지원자의 첨부파일 목록을 넣는다(받기 전 WAITING, 회차 1). 원본 받기와 추출은 트랜잭션이 끝난 뒤 따로 돈다.
     * rows: 가져온 줄(applicant_id, seq, doc_type, file_name, file_size, file_key). 같은 지원자 안에서 순번이 겹치는 줄은 뒤의 것을 버린다.
     * who: 불러오기를 누른 관리자의 사번(작업이면 SYSTEM). 넣은 줄 수를 돌려준다.
     */
    public int add(List<ObjectNode> rows, String who, LocalDateTime now) {
        List<ExpAttachment> list = build(rows, who, now);
        for (ExpAttachment saved : repository.saveAll(list)) {
            submit(saved.getId(), saved.getRound().intValue());
        }
        return list.size();
    }

    /**
     * 다시 받은 첨부파일 목록이 우리 DB 의 그 지원자 것과 같은지(2026-12-17): 줄 수가 같고, 순번 순으로 순번 · 파일 키 · 문서 종류 · 파일명 · 크기가 모두 같다.
     * 저장할 때와 같은 변환을 거쳐 비교한다. 파일의 내용은 받기 전이라 보지 못한다(키 · 이름 · 크기가 같으면 같은 파일로 본다).
     */
    public boolean sameFiles(String applicantId, List<ObjectNode> rows) {
        List<ExpAttachment> ours = repository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(applicantId);
        List<ExpAttachment> theirs = build(rows == null ? new ArrayList<ObjectNode>() : rows, AuditedRow.SYSTEM, Times.now());
        java.util.Collections.sort(theirs, new java.util.Comparator<ExpAttachment>() {
            @Override
            public int compare(ExpAttachment x, ExpAttachment y) {
                return x.getSequenceNumber().compareTo(y.getSequenceNumber());
            }
        });
        if (ours.size() != theirs.size()) {
            return false;
        }
        for (int i = 0; i < ours.size(); i++) {
            ExpAttachment a = ours.get(i);
            ExpAttachment b = theirs.get(i);
            if (!a.getSequenceNumber().equals(b.getSequenceNumber()) || !ExpCompare.text(a.getSourceFileKey()).equals(ExpCompare.text(b.getSourceFileKey()))
                    || !ExpCompare.text(a.getDocumentType()).equals(ExpCompare.text(b.getDocumentType()))
                    || !ExpCompare.text(a.getFileName()).equals(ExpCompare.text(b.getFileName()))
                    || !ExpCompare.text(a.getFileSize()).equals(ExpCompare.text(b.getFileSize()))) {
                return false;
            }
        }
        return true;
    }

    /** 받은 첨부파일 목록의 줄을 저장할 모양으로 만든다(받기 전 WAITING). 순번이 없거나 겹친 줄은 뺀다. */
    private List<ExpAttachment> build(List<ObjectNode> rows, String who, LocalDateTime now) {
        Map<String, ExpAttachment> seen = new HashMap<String, ExpAttachment>();
        List<ExpAttachment> list = new ArrayList<ExpAttachment>();
        for (ObjectNode row : rows) {
            String applicantId = s(row, "applicant_id");
            int seq = n(row, "seq");
            if (applicantId.isEmpty() || seq <= 0 || seen.containsKey(key(applicantId, seq))) {
                continue;
            }
            String fileName = ExpRows.fit(row, "file_name", 255);
            String fileKey = ExpRows.fit(row, "file_key", 200);
            ExpAttachment a = new ExpAttachment();
            a.setApplicantNumber(applicantId);
            a.setSequenceNumber(Integer.valueOf(seq));
            a.setSourceFileKey(fileKey == null ? applicantId + "/" + seq : fileKey);
            a.setDocumentType(ExpRows.fit(row, "doc_type", 30));
            a.setFileName(fileName == null ? "-" : fileName);
            a.setFileSize(row.hasNonNull("file_size") ? Long.valueOf(row.path("file_size").asLong(0)) : null);
            a.setFileKind(kindOf(fileName));
            a.setStatus(ExpAttachment.WAITING);
            a.setRound(Integer.valueOf(1));
            a.stamp(who, now);
            seen.put(key(applicantId, seq), a);
            list.add(a);
        }
        return list;
    }

    /**
     * 수정된 지원자의 첨부파일을 모두 지운다(지움 표시. 2026-12-17). 그 뒤에 새로 받은 목록을 {@link #add} 로 처음처럼 넣는다:
     * 앞에 뽑은 글이 남지 않아, 바뀐 파일을 받지 못해도 옛 글이 새 파일의 글처럼 쓰이지 않는다. 받는 중 · 추출 중이던 것의 뒤늦은 결과는 지운 줄이라 버려진다.
     * 지운 줄 수를 돌려준다.
     */
    public int removeAll(String applicantId, String who, LocalDateTime now) {
        List<ExpAttachment> old = repository.findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(applicantId);
        for (ExpAttachment a : old) {
            if (a.isBusy()) {
                // 받는 중 · 추출 중이던 것은 실패로 닫고 회차를 올린다: 뒤늦게 끝난 작업이 회차가 달라 결과를 적지 못한다
                a.setStatus(ExpAttachment.FAILED);
                a.setFailureReason(reason("INTERRUPTED"));
                a.setRound(Integer.valueOf(a.getRound().intValue() + 1));
            }
            a.setDeleted(true);
            a.touch(who, now);
        }
        repository.saveAll(old);
        return old.size();
    }

    /**
     * 화면의 "다시 추출"을 접수한다: 회차 + 1, 누른 사람(사번)을 수정아이디에 남긴다.
     * 받은 원본이 있으면 추출 중(RUNNING)으로, 없으면(받기 실패) 받기 전(WAITING)으로 두고 파일부터 다시 받는다.
     */
    public ExpAttachment start(Map<String, ExpAttachment> records, String applicantId, int seq, String who) {
        ExpAttachment a = records.get(key(applicantId, seq));
        if (a == null) {
            return null;
        }
        a.setRound(Integer.valueOf(a.getRound().intValue() + 1));
        a.setStatus(a.getStoragePath() == null ? ExpAttachment.WAITING : ExpAttachment.RUNNING);
        // 시작한 때는 받기 · 추출을 실제로 시작할 때 적는다(2026-12-16. 접수한 때를 적으면 순서를 기다리다가 멈춘 것으로 몰린다)
        a.setLastAttemptedAt(null);
        a.setFailureReason(null);
        if (a.getText() == null) {
            a.setMethod("IMAGE".equals(a.getFileKind()) ? "OCR" : "TEXT");
        }
        a.touch(who, Times.now());
        final ExpAttachment saved = repository.save(a);
        records.put(key(applicantId, seq), saved);
        submit(saved.getId(), saved.getRound().intValue());
        return saved;
    }

    /** 받기 · 추출을 돌린다. 그 자리에서(extract-async=false), 아니면 트랜잭션이 끝난 뒤 다른 스레드에서. */
    private void submit(final String id, final int round) {
        if (!props.isExtractAsync()) {
            process(id, round);
            return;
        }
        final String ticket = id + "#" + round;
        final Runnable job = new Runnable() {
            @Override
            public void run() {
                queued.remove(ticket);
                try {
                    process(id, round);
                } catch (RuntimeException e) {
                    log.warn("첨부파일을 받거나 추출한 결과를 저장하지 못했습니다: {}", id, e);
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enqueue(ticket, job);
                }
            });
        } else {
            enqueue(ticket, job);
        }
    }

    /** 이미 이 서버의 순서에 있으면 또 넣지 않는다(오래 기다리는 것을 주기마다 다시 맡기기 때문이다). */
    private void enqueue(String ticket, Runnable job) {
        if (queued.add(ticket)) {
            executor.submit(job);
        }
    }

    /** 원본을 받지 못했거나 저장소에 두지 못했다: 받기 실패로 적고, 그 지원자의 파일이 모두 끝났으면 사전 리포트 · 질문으로 넘어간다. */
    private void downloadFailed(final ExpAttachment found, final int round) {
        tx.execute(status -> {
            ExpAttachment a = current(found.getId(), round);
            if (a != null) {
                LocalDateTime now = Times.now();
                // 앞에 뽑은 글이 있으면(저장소의 원본이 없어져 다시 받으려다 실패했다) 글과 저장 위치를 그대로 둔다
                if (!keepText(a, reason("MISSING"), 1)) {
                    a.setStatus(ExpAttachment.DOWNLOAD_FAILED);
                    a.setFailureReason(reason("MISSING"));
                    a.setStoragePath(null);
                }
                a.setExtractedAt(now);
                a.touch(a.getUpdatedBy(), now);
            }
            return null;
        });
        settled(found.getApplicantNumber(), found.getUpdatedBy());
    }

    /** 첨부파일 하나: (원본이 없으면) 받아서 저장소에 두고, 글자를 뽑아 결과를 적는다. 받기와 추출은 트랜잭션 밖에서, 저장만 짧은 트랜잭션으로. */
    private void process(final String id, final int round) {
        final ExpAttachment found = repository.findById(id).orElse(null);
        if (found == null || found.getRound().intValue() != round || !found.isBusy()) {
            return;
        }
        if (!claim(id, round)) {
            // 다른 서버(스레드)가 받거나 추출하고 있다
            return;
        }
        byte[] bytes = found.getStoragePath() == null ? null : fileStore.read(found.getStoragePath());
        String sampleText = null;
        if (bytes == null) {
            ExperiencedSource.AttachmentFile file;
            try {
                file = source.openAttachment(found.getSourceFileKey());
            } catch (RuntimeException e) {
                log.warn("첨부파일의 원본을 받지 못했습니다: {}", id, e);
                file = null;
            }
            if (file == null || file.getBytes() == null) {
                downloadFailed(found, round);
                return;
            }
            bytes = file.getBytes();
            sampleText = file.getSampleText();
            // 받은 원본을 저장소에 두지 못해도 받기 실패다(2026-12-07): 잡지 않으면 줄이 받기 전으로 남아 끝나지 않는다
            try {
                final String path = fileStore.put(id, found.getFileName(), bytes);
                tx.execute(status -> {
                    ExpAttachment a = current(id, round);
                    if (a != null) {
                        a.setStoragePath(path);
                        LocalDateTime now = Times.now();
                        a.setStatus(ExpAttachment.RUNNING);
                        a.setMethod("IMAGE".equals(a.getFileKind()) ? "OCR" : "TEXT");
                        a.setLastAttemptedAt(now);
                        a.touch(a.getUpdatedBy(), now);
                    }
                    return null;
                });
            } catch (RuntimeException e) {
                log.warn("첨부파일의 원본을 저장소에 두지 못했습니다: {}", id, e);
                downloadFailed(found, round);
                return;
            }
        }
        final Outcome outcome = extract(id, new ExperiencedSource.AttachmentFile(found.getFileName(), bytes, sampleText));
        tx.execute(status -> {
            ExpAttachment a = current(id, round);
            if (a != null && a.getStoragePath() != null) {
                apply(a, outcome);
            }
            return null;
        });
        settled(found.getApplicantNumber(), found.getUpdatedBy());
    }

    /**
     * 첨부파일 하나가 끝났다: 그 지원자의 첨부파일이 모두 끝났으면 사전 리포트 · 기본 질문을 만들기 시작한다({@link ExpAutoGeneration}).
     * 실패해도 추출 결과는 그대로다(로그만 남긴다).
     */
    private void settled(String applicantId, String who) {
        try {
            autoGeneration.attachmentsSettled(applicantId, who == null ? AuditedRow.SYSTEM : who);
        } catch (RuntimeException e) {
            log.warn("첨부파일이 끝난 뒤 사전 리포트 · 질문 만들기를 시작하지 못했습니다: {}", applicantId, e);
        }
    }

    /** 받기 전 · 추출 순서를 기다리는 줄을 가져간다. 다른 서버가 먼저 가져갔으면 false. */
    private boolean claim(final String id, final int round) {
        Boolean mine = tx.execute(status -> {
            LocalDateTime now = Times.now();
            if (repository.claim(id, Integer.valueOf(round), now, now.minusMinutes(props.getExtractStuckMinutes())) != 1) {
                return Boolean.FALSE;
            }
            // 같은 트랜잭션에서 이미 읽힌 줄이 있으면(extract-async=false) 그 줄의 옛 값이 방금 적은 때를 덮어쓰지 않게 맞춘다
            ExpAttachment a = repository.findById(id).orElse(null);
            if (a != null) {
                a.setLastAttemptedAt(now);
            }
            return Boolean.TRUE;
        });
        return Boolean.TRUE.equals(mine);
    }

    /** 그 회차로 아직 받는 중 · 추출 중인 줄. 그 사이에 다시 추출을 눌렀거나 끝났으면 null(뒤늦은 결과를 덮어쓰지 않는다). */
    private ExpAttachment current(String id, int round) {
        // 잠그고 읽는다: 불러오기가 이 줄을 지우는 중이면 끝날 때까지 기다린 뒤, 지워졌으면 결과를 버린다(2026-12-17)
        ExpAttachment a = repository.findLocked(id).orElse(null);
        return a != null && !a.isDeleted() && a.getRound().intValue() == round && a.isBusy() ? a : null;
    }

    private static final class Outcome {
        String status;
        String reasonCode;
        String method;
        String text = "";
    }

    private Outcome extract(String id, ExperiencedSource.AttachmentFile file) {
        Outcome o = new Outcome();
        String kind = kindOf(file.getFileName());
        o.method = "IMAGE".equals(kind) ? "OCR" : "TEXT";
        if ("OTHER".equals(kind)) {
            o.status = ExpAttachment.FAILED;
            o.reasonCode = "UNSUPPORTED";
            return o;
        }
        AttachmentExtractor.Extracted result;
        try {
            result = extractor.extract(file, kind);
        } catch (RuntimeException e) {
            log.warn("첨부파일에서 글자를 뽑지 못했습니다: {}", id, e);
            o.status = ExpAttachment.FAILED;
            o.reasonCode = "ERROR";
            return o;
        }
        if (result.getMethod() != null) {
            o.method = result.getMethod();
        }
        if (!result.getFailCode().isEmpty()) {
            o.status = ExpAttachment.FAILED;
            o.reasonCode = result.getFailCode();
            return o;
        }
        o.text = result.getText();
        if (chars(o.text) < props.getLowChars()) {
            o.status = ExpAttachment.LOW;
            o.reasonCode = "OCR".equals(o.method) ? "LOW" : "SHORT";
        } else {
            o.status = ExpAttachment.OK;
        }
        return o;
    }

    /**
     * 다시 추출한 결과가 앞만 못하면 앞에 뽑은 글을 그대로 두고 까닭만 적는다(2026-12-16). 그대로 두었으면 true.
     * minChars: 앞의 글이 이 글자 수보다 적으면 남길 것이 없다고 본다.
     */
    private boolean keepText(ExpAttachment a, String why, int minChars) {
        int before = chars(a.getText());
        if (before < Math.max(1, minChars)) {
            return false;
        }
        a.setStatus(before < props.getLowChars() ? ExpAttachment.LOW : ExpAttachment.OK);
        a.setFailureReason(KEPT + why);
        if (a.getTextRound() == null) {
            // 이 칸을 두기 전에 뽑은 글이다: 앞의 회차에 뽑은 것으로 적는다(비워 두면 회차가 늘어 글이 바뀐 것으로 보인다)
            a.setTextRound(Integer.valueOf(Math.max(1, a.getRound().intValue() - 1)));
        }
        return true;
    }

    private void apply(ExpAttachment a, Outcome o) {
        LocalDateTime now = Times.now();
        // 실패했으면 앞의 글이 있기만 하면, 글자가 적게 나왔으면 앞의 글이 정상이었을 때 그대로 둔다
        if (ExpAttachment.FAILED.equals(o.status) && keepText(a, why(o), 1)
                || ExpAttachment.LOW.equals(o.status) && keepText(a, why(o), props.getLowChars())) {
            a.setExtractedAt(now);
            a.touch(a.getUpdatedBy(), now);
            return;
        }
        a.setStatus(o.status);
        a.setFailureReason(o.reasonCode == null ? null : why(o));
        if (o.method != null) {
            a.setMethod(o.method);
        }
        String text = o.text == null || o.text.isEmpty() ? null : o.text;
        if (text == null) {
            a.setTextRound(null);
        } else if (!text.equals(a.getText())) {
            a.setTextRound(a.getRound());
        } else if (a.getTextRound() == null) {
            // 이 칸을 두기 전에 뽑은 글과 같다: 앞의 회차에 뽑은 것이다
            a.setTextRound(Integer.valueOf(Math.max(1, a.getRound().intValue() - 1)));
        }
        a.setText(text);
        a.setExtractedAt(now);
        a.touch(a.getUpdatedBy(), now);
    }

    private static String why(Outcome o) {
        String text = reason(o.reasonCode);
        return text.isEmpty() ? String.valueOf(o.reasonCode) : text;
    }

    public static int chars(String text) {
        return text == null ? 0 : text.replaceAll("\\s", "").length();
    }

    // ---- 화면의 모양 ----

    /**
     * 그 지원자의 첨부파일들(팝업의 첨부파일 탭), 순번 순.
     * status 는 화면이 쓰던 네 가지다: 받기 전은 RUNNING, 받기 실패는 FAILED 로 보인다. 여섯 가지 그대로는 extractionStatus 에 있다.
     * round 는 다시 추출한 횟수(회차 - 1), reextractedBy 는 다시 추출한 사람의 이름이다.
     * locked: 면접일이 지난 지원자의 파일(다시 추출할 수 없다). issue: 글자 적음 · 실패인가. check: 확인이 필요한가(issue 이고 잠기지 않았다).
     */
    public ArrayNode filesOf(ExpStore.Snapshot data, Map<String, ExpAttachment> records, String applicantId) {
        boolean locked = data.closed(applicantId);
        ArrayNode out = Json.array();
        for (ObjectNode row : data.of(ExpKinds.ATTACHMENT, applicantId)) {
            ExpAttachment a = records.get(key(applicantId, n(row, "seq")));
            if (a == null) {
                continue;
            }
            String raw = a.getStatus();
            String status = shownStatus(raw);
            boolean done = ExpAttachment.OK.equals(status) || ExpAttachment.LOW.equals(status);
            String text = done && a.getText() != null ? a.getText() : "";
            boolean issue = issueOf(status);
            int again = a.getRound().intValue() - 1;
            ObjectNode f = out.addObject();
            f.put("attachmentId", a.getId());
            f.put("seq", a.getSequenceNumber().intValue());
            f.put("docType", a.getDocumentType() == null ? "" : a.getDocumentType());
            f.put("fileName", a.getFileName());
            f.put("fileSize", a.getFileSize() == null ? 0L : a.getFileSize().longValue());
            f.put("kind", a.getFileKind());
            f.put("method", methodOf(a.getMethod(), a.getFileKind()));
            f.put("status", status);
            f.put("extractionStatus", raw);
            // 정상이어도 다시 추출이 실패해 앞의 글을 그대로 둔 까닭은 보인다(2026-12-16)
            f.put("reason", (issue || done) && a.getFailureReason() != null ? a.getFailureReason() : "");
            f.put("text", text);
            f.put("chars", chars(text));
            f.put("check", issue && !locked);
            f.put("round", again);
            f.put("reextractedBy", again > 0 ? store.nameOf(a.getUpdatedBy()) : "");
            f.put("extractedAt", ExpViews.iso(a.isBusy() ? null : a.getExtractedAt()));
            f.put("locked", locked);
            f.put("issue", issue);
        }
        return out;
    }

    /** 화면이 쓰는 네 가지 상태: 받기 전은 RUNNING, 받기 실패는 FAILED 로 보인다. */
    static String shownStatus(String raw) {
        return ExpAttachment.WAITING.equals(raw) ? ExpAttachment.RUNNING : ExpAttachment.DOWNLOAD_FAILED.equals(raw) ? ExpAttachment.FAILED : raw;
    }

    /** 글자 적음 · 실패인가(화면의 상태로). */
    static boolean issueOf(String status) {
        return ExpAttachment.LOW.equals(status) || ExpAttachment.FAILED.equals(status);
    }

    /** 추출 방법(아직 추출하지 않았으면 파일 종류로 짐작한다). */
    static String methodOf(String method, String fileKind) {
        return method != null ? method : "IMAGE".equals(fileKind) ? "OCR" : "TEXT";
    }

    /**
     * 지원자 한 명의 첨부파일의 상태만 든 줄들(순번 순으로 받는다. 2026-12-06): {@link #filesOf} 의 줄에서 요약({@link #brief})과 목록의 건수가 읽는 칸
     * (method · status · reason · check · locked · issue)만 있다. 뽑은 글을 읽지 않고 전체 지원자의 건수를 셀 때 쓴다.
     * locked: 그 지원자의 면접일이 지났는가.
     */
    public static ArrayNode stateFiles(boolean locked, List<ExpApplicantStateRow> rows) {
        ArrayNode out = Json.array();
        if (rows == null) {
            return out;
        }
        for (ExpApplicantStateRow a : rows) {
            String status = shownStatus(a.getExtractionStatus());
            boolean issue = issueOf(status);
            ObjectNode f = out.addObject();
            f.put("method", methodOf(a.getExtractionMethod(), a.getFileKind()));
            f.put("status", status);
            f.put("reason", issue && a.getFailureReason() != null ? a.getFailureReason() : "");
            f.put("check", issue && !locked);
            f.put("locked", locked);
            f.put("issue", issue);
        }
        return out;
    }

    /**
     * 지원자 한 명의 첨부파일 요약(목록의 "첨부파일" 칸). state: NONE(첨부파일 없음) · RUNNING · CHECK · OK
     * locked: 면접일이 지나 다시 추출할 수 없다. 그때는 잘못 추출된 파일이 있어도 check 는 0이고 state 는 OK 다(issues 에 그 수가 남는다).
     */
    public static ObjectNode brief(ArrayNode files) {
        int ok = 0;
        int low = 0;
        int failed = 0;
        int running = 0;
        int check = 0;
        boolean locked = false;
        String reason = "";
        for (JsonNode f : files) {
            String st = f.path("status").asText();
            if ("OK".equals(st)) {
                ok++;
            } else if ("LOW".equals(st)) {
                low++;
            } else if ("FAILED".equals(st)) {
                failed++;
            } else if ("RUNNING".equals(st)) {
                running++;
            }
            locked = locked || f.path("locked").asBoolean();
            if (f.path("check").asBoolean()) {
                check++;
            }
            if (reason.isEmpty() && f.path("issue").asBoolean()) {
                reason = f.path("reason").asText("");
            }
        }
        ObjectNode b = Json.object();
        b.put("total", files.size());
        b.put("ok", ok);
        b.put("low", low);
        b.put("failed", failed);
        b.put("running", running);
        b.put("locked", locked);
        b.put("issues", low + failed);
        b.put("check", check);
        b.put("state", files.size() == 0 ? "NONE" : running > 0 ? "RUNNING" : check > 0 ? "CHECK" : "OK");
        b.put("reason", reason);
        return b;
    }

    /** 확인이 필요한 파일의 [순번, 파일 이름]. */
    public static List<String[]> checkTargets(ArrayNode files) {
        List<String[]> out = new ArrayList<String[]>();
        for (JsonNode f : files) {
            if (f.path("check").asBoolean()) {
                out.add(new String[] { String.valueOf(f.path("seq").asInt()), f.path("fileName").asText("") });
            }
        }
        return out;
    }
}
