package com.interview.experienced;

import static com.interview.experienced.ExpStore.n;
import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import javax.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;
import com.interview.common.json.Json;

/**
 * 경력 지원자의 첨부파일에서 글자를 뽑고(추출기는 {@link AttachmentExtractor}), 파일마다의 결과를 화면의 모양으로 만든다.
 * 추출은 요청 스레드 밖에서 돈다: 접수하면 상태를 RUNNING 으로 두고, 요청이 끝난 뒤 따로 돌려 결과를 적는다.
 * (app.experienced.extract-async=false 면 접수한 자리에서 바로 돈다.)
 * 상태: OK(정상) · LOW(글자 적음) · FAILED(실패) · RUNNING(추출 중).
 */
@Component
class ExpAttachments {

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
        REASONS.put("LOCKED", "암호가 걸려 있어 열 수 없습니다. 채용 시스템에서 암호를 푼 파일로 바꾼 뒤 지원자 정보를 다시 가져와 주세요.");
        REASONS.put("UNSUPPORTED", "지원하지 않는 파일 형식입니다. 워드 · PPT · PDF · 이미지는 추출할 수 있습니다.");
        REASONS.put("MISSING", "원본 파일을 받지 못했습니다. 지원자 정보를 다시 가져와 주세요.");
        REASONS.put("ERROR", "글자를 뽑는 중 오류가 났습니다. 다시 추출해 주세요.");
        REASONS.put("INTERRUPTED", "서버가 다시 시작되어 추출이 중단됐습니다. 다시 추출해 주세요.");
    }

    private final ExpAttachmentRepository repository;
    private final ExperiencedSource source;
    private final AttachmentExtractor extractor;
    private final ExperiencedProperties props;
    private final TransactionTemplate tx;
    private final ExecutorService executor;

    ExpAttachments(ExpAttachmentRepository repository, ExperiencedSource source, AttachmentExtractor extractor,
            ExperiencedProperties props, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.source = source;
        this.extractor = extractor;
        this.props = props;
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

    /**
     * 추출 중(RUNNING)으로 오래 남은 것을 실패로 돌린다(다시 추출할 수 있게). {@link ExpExtractRecovery} 가 띄울 때와 그 뒤 주기적으로 부른다.
     * 시작한 지 app.experienced.extract-stuck-minutes 를 넘긴 것만 돌린다: 전에는 서버가 뜰 때 RUNNING 을 모두 돌려,
     * 다른 서버가 지금 추출하고 있는 것까지 실패가 됐다(2026-11-29 검토).
     */
    int failInterrupted() {
        final LocalDateTime before = Times.now().minusMinutes(props.getExtractStuckMinutes());
        Integer count = tx.execute(status -> {
            int n = 0;
            for (ExpAttachment a : repository.findByStatus("RUNNING")) {
                if (a.getStartedAt() != null && a.getStartedAt().isAfter(before)) {
                    continue;
                }
                a.setStatus("FAILED");
                a.setReasonCode("INTERRUPTED");
                a.setExtractedAt(Times.now());
                n++;
            }
            return Integer.valueOf(n);
        });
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

    /** 추출 결과 전부: "지원자 ID:순번" → 기록. */
    Map<String, ExpAttachment> all() {
        Map<String, ExpAttachment> map = new HashMap<String, ExpAttachment>();
        for (ExpAttachment a : repository.findAll()) {
            map.put(key(a.getApplicantId(), a.getSeq()), a);
        }
        return map;
    }

    /** 그 지원자의 추출 결과만: "지원자 ID:순번" → 기록. 지원자 한 명만 볼 때 쓴다. */
    Map<String, ExpAttachment> of(String applicantId) {
        Map<String, ExpAttachment> map = new HashMap<String, ExpAttachment>();
        for (ExpAttachment a : repository.findByApplicantId(applicantId)) {
            map.put(key(a.getApplicantId(), a.getSeq()), a);
        }
        return map;
    }

    void delete(ExpAttachment a) {
        repository.delete(a);
    }

    /**
     * 추출을 접수한다: 상태를 RUNNING 으로 두고, 요청이 끝난 뒤(트랜잭션이 끝난 뒤) 따로 돌린다.
     * manual: 화면의 "다시 추출"인가(횟수를 올리고 누른 사람을 적는다). 가져올 때의 추출은 횟수를 0으로 되돌린다.
     */
    ExpAttachment start(Map<String, ExpAttachment> records, String applicantId, int seq, String fileName, String by, boolean manual) {
        ExpAttachment a = records.get(key(applicantId, seq));
        if (a == null) {
            a = new ExpAttachment();
            a.setApplicantId(applicantId);
            a.setSeq(seq);
        }
        if (manual) {
            a.setRound(a.getRound() + 1);
            a.setReextractedBy(by);
        } else {
            a.setRound(0);
            a.setReextractedBy(null);
        }
        a.setStatus("RUNNING");
        a.setReasonCode(null);
        a.setMethod("IMAGE".equals(kindOf(fileName)) ? "OCR" : "TEXT");
        a.setStartedAt(Times.now());
        final ExpAttachment saved = repository.save(a);
        records.put(key(applicantId, seq), saved);
        if (!props.isExtractAsync()) {
            apply(saved, extract(applicantId, seq));
            return saved;
        }
        final Long id = saved.getId();
        final Runnable job = new Runnable() {
            @Override
            public void run() {
                runAsync(id);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.submit(job);
                }
            });
        } else {
            executor.submit(job);
        }
        return saved;
    }

    private void runAsync(final Long id) {
        try {
            final ExpAttachment found = repository.findById(id).orElse(null);
            if (found == null) {
                return;
            }
            // 추출(오래 걸릴 수 있다)은 트랜잭션 밖에서, 결과 저장만 짧은 트랜잭션으로
            final Outcome outcome = extract(found.getApplicantId(), found.getSeq());
            tx.execute(status -> {
                ExpAttachment a = repository.findById(id).orElse(null);
                if (a != null && "RUNNING".equals(a.getStatus())) {
                    apply(a, outcome);
                }
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("첨부파일 추출 결과를 저장하지 못했습니다: {}", id, e);
        }
    }

    private static final class Outcome {
        String status;
        String reasonCode;
        String method;
        String text = "";
    }

    private Outcome extract(String applicantId, int seq) {
        Outcome o = new Outcome();
        ExperiencedSource.AttachmentFile file;
        try {
            file = source.openAttachment(applicantId, seq);
        } catch (RuntimeException e) {
            file = null;
        }
        if (file == null) {
            o.status = "FAILED";
            o.reasonCode = "MISSING";
            return o;
        }
        String kind = kindOf(file.getFileName());
        o.method = "IMAGE".equals(kind) ? "OCR" : "TEXT";
        if ("OTHER".equals(kind)) {
            o.status = "FAILED";
            o.reasonCode = "UNSUPPORTED";
            return o;
        }
        AttachmentExtractor.Extracted result;
        try {
            result = extractor.extract(file, kind);
        } catch (RuntimeException e) {
            log.warn("첨부파일에서 글자를 뽑지 못했습니다: {} {}", applicantId, Integer.valueOf(seq), e);
            o.status = "FAILED";
            o.reasonCode = "ERROR";
            return o;
        }
        if (result.getMethod() != null) {
            o.method = result.getMethod();
        }
        if (!result.getFailCode().isEmpty()) {
            o.status = "FAILED";
            o.reasonCode = result.getFailCode();
            return o;
        }
        o.text = result.getText();
        if (chars(o.text) < props.getLowChars()) {
            o.status = "LOW";
            o.reasonCode = "OCR".equals(o.method) ? "LOW" : "SHORT";
        } else {
            o.status = "OK";
        }
        return o;
    }

    private static void apply(ExpAttachment a, Outcome o) {
        a.setStatus(o.status);
        a.setReasonCode(o.reasonCode);
        if (o.method != null) {
            a.setMethod(o.method);
        }
        a.setText(o.text);
        a.setExtractedAt(Times.now());
    }

    static int chars(String text) {
        return text == null ? 0 : text.replaceAll("\\s", "").length();
    }

    // ---- 화면의 모양 ----

    /**
     * 그 지원자의 첨부파일들(팝업의 첨부파일 탭).
     * locked: 면접일이 지난 지원자의 파일(다시 추출할 수 없다). issue: 글자 적음 · 실패인가. check: 확인이 필요한가(issue 이고 잠기지 않았다).
     */
    ArrayNode filesOf(ExpStore.Snapshot data, Map<String, ExpAttachment> records, String applicantId) {
        boolean locked = data.closed(applicantId);
        ArrayNode out = Json.array();
        for (ObjectNode row : data.of(ExpKinds.ATTACHMENT, applicantId)) {
            ExpAttachment a = records.get(key(applicantId, n(row, "seq")));
            String kind = kindOf(s(row, "file_name"));
            String status = a == null ? "FAILED" : a.getStatus();
            String reasonCode = a == null ? "MISSING" : a.getReasonCode() == null ? "" : a.getReasonCode();
            String text = a == null || a.getText() == null || "RUNNING".equals(status) || "FAILED".equals(status) ? "" : a.getText();
            boolean issue = "LOW".equals(status) || "FAILED".equals(status);
            ObjectNode f = out.addObject();
            f.put("seq", n(row, "seq"));
            f.put("docType", s(row, "doc_type"));
            f.put("fileName", s(row, "file_name"));
            f.put("fileSize", row.path("file_size").asLong(0));
            f.put("kind", kind);
            f.put("method", a != null && a.getMethod() != null ? a.getMethod() : "IMAGE".equals(kind) ? "OCR" : "TEXT");
            f.put("status", status);
            f.put("reason", REASONS.containsKey(reasonCode) ? REASONS.get(reasonCode) : "");
            f.put("text", text);
            f.put("chars", chars(text));
            f.put("check", issue && !locked);
            f.put("round", a == null ? 0 : a.getRound());
            f.put("reextractedBy", a == null || a.getReextractedBy() == null ? "" : a.getReextractedBy());
            LocalDateTime at = a == null || "RUNNING".equals(status) ? null : a.getExtractedAt();
            f.put("extractedAt", ExpViews.iso(at));
            f.put("locked", locked);
            f.put("issue", issue);
        }
        return out;
    }

    /**
     * 지원자 한 명의 첨부파일 요약(목록의 "첨부파일" 칸). state: NONE(첨부파일 없음) · RUNNING · CHECK · OK
     * locked: 면접일이 지나 다시 추출할 수 없다. 그때는 잘못 추출된 파일이 있어도 check 는 0이고 state 는 OK 다(issues 에 그 수가 남는다).
     */
    static ObjectNode brief(ArrayNode files) {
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
    static List<String[]> checkTargets(ArrayNode files) {
        List<String[]> out = new ArrayList<String[]>();
        for (JsonNode f : files) {
            if (f.path("check").asBoolean()) {
                out.add(new String[] { String.valueOf(f.path("seq").asInt()), f.path("fileName").asText("") });
            }
        }
        return out;
    }
}
