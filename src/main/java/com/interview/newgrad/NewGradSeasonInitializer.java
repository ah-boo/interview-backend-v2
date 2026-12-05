package com.interview.newgrad;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AuditedRow;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 서버가 뜰 때 기본 채용 시즌을 맞춘다(옮기는 동안만. {@link NewGradSeasons}).
 * 1. 이름이 `app.new-grad.default-season-name` 인 시즌이 없으면 만든다.
 * 2. 앞 판이 올린 파일 통째(IV_NG_FILE)로 두었던 지원자 정보 8종이 남아 있으면 기본 시즌의 새 표로 옮기고 그 줄을 지운다.
 *    그 시즌 · 그 정보의 표에 이미 줄이 있으면 옮기지 않고 앞 판의 줄만 지운다. 옮긴 줄의 등록아이디는 SYSTEM 이다(앞 판은 사번이 아니라 이름을 남겼다).
 * 3. 앞 판의 면접 일정(IV_NG_FILE 의 일정 파일 두 줄과 IV_NG_GROUP 의 조 날짜)이 남아 있으면 기본 시즌의 인성 면접 일정으로 옮기고 지운다
 *    (앞 판은 면접 종류를 가리지 않았다). 기본 시즌에 이미 일정이 있으면 옮기지 않고 앞 판의 줄만 지운다.
 * 4. 앞 판의 질문(지원자 × 면접 종류마다 둔 면접의 브리핑 · 질문과 기록 IV_NG_QSET)이 남아 있으면 기본 시즌의 새 표
 *    (사전 리포트 · 질문 묶음 · 질문)로 옮기고 IV_NG_QSET 의 줄을 지운다({@link NewGradLegacyQuestionMigration}).
 * 견본 넣기({@link NewGradSeed}, 순서 110)보다 먼저 돈다.
 */
@Component
@Order(7)
@RequiredArgsConstructor
public class NewGradSeasonInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(NewGradSeasonInitializer.class);

    private final NewGradSeasons seasons;
    private final NewGradStore store;
    private final NewGradFileRepository fileRepository;
    private final NewGradGroupMetaRepository metaRepository;
    private final NewGradScheduleService scheduleService;
    private final NewGradLegacyQuestionMigration questionMigration;
    private final PlatformTransactionManager transactionManager;

    @Override
    public void run(ApplicationArguments args) {
        final String recruitmentId = new TransactionTemplate(transactionManager).execute(status -> seasons.ensureDefault().getId());
        // 정보마다 따로 옮긴다(줄을 지우면서 영속성 컨텍스트가 비워진다)
        for (final String[] table : NewGradKinds.APPLICANT_TABLES) {
            new TransactionTemplate(transactionManager).execute(status -> {
                move(recruitmentId, table[0]);
                return null;
            });
        }
        new TransactionTemplate(transactionManager).execute(status -> {
            moveSchedule(recruitmentId);
            return null;
        });
        new TransactionTemplate(transactionManager).execute(status -> {
            questionMigration.move(recruitmentId);
            return null;
        });
    }

    private void moveSchedule(String recruitmentId) {
        NewGradFile seats = fileRepository.findByKind(NewGradKinds.SCHEDULE_APPLICANT).orElse(null);
        NewGradFile members = fileRepository.findByKind(NewGradKinds.SCHEDULE_INTERVIEWER).orElse(null);
        List<NewGradGroupMeta> metas = metaRepository.findAll();
        if (seats == null && members == null && metas.isEmpty()) {
            return;
        }
        if (store.schedule().read(recruitmentId).isEmpty()) {
            Map<String, LocalDate> dates = new HashMap<String, LocalDate>();
            for (NewGradGroupMeta m : metas) {
                dates.put(m.getGroupCode(), m.getInterviewDate());
            }
            LocalDateTime at = seats != null && seats.getUploadedAt() != null ? seats.getUploadedAt()
                    : members != null && members.getUploadedAt() != null ? members.getUploadedAt() : Times.now();
            scheduleService.replaceKind(recruitmentId, NewGradKinds.DEFAULT_INTERVIEW_KIND, rowsOf(seats), rowsOf(members), dates, AuditedRow.SYSTEM, at);
            log.info("신입 면접 일정을 기본 채용 시즌의 새 표(인성 면접)로 옮겼습니다: 지원자 {}줄, 면접위원 {}줄", rowsOf(seats).size(), rowsOf(members).size());
        }
        if (seats != null) {
            fileRepository.deleteById(seats.getId());
        }
        if (members != null) {
            fileRepository.deleteById(members.getId());
        }
        metaRepository.deleteAllInBatch();
    }

    private static List<ObjectNode> rowsOf(NewGradFile file) {
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        if (file != null && file.getRows() != null && file.getRows().isArray()) {
            for (JsonNode r : file.getRows()) {
                if (r.isObject()) {
                    rows.add((ObjectNode) r.deepCopy());
                }
            }
        }
        return rows;
    }

    private void move(String recruitmentId, String kind) {
        NewGradFile old = fileRepository.findByKind(kind).orElse(null);
        if (old == null) {
            return;
        }
        List<ObjectNode> rows = new ArrayList<ObjectNode>();
        if (old.getRows() != null && old.getRows().isArray()) {
            for (JsonNode r : old.getRows()) {
                if (r.isObject() && !NewGradStore.s(r, "applicant_no").isEmpty()) {
                    rows.add((ObjectNode) r.deepCopy());
                }
            }
        }
        LocalDateTime at = old.getUploadedAt() == null ? Times.now() : old.getUploadedAt();
        int moved = 0;
        if (store.uploadOf(recruitmentId, kind) == null && !rows.isEmpty()) {
            if (NewGradKinds.APPLICANT.equals(kind)) {
                for (ObjectNode r : rows) {
                    r.put("applicant_type", NewGradTypes.of(r));
                    if (NewGradStore.s(r, "name").isEmpty()) {
                        r.put("name", NewGradStore.s(r, "applicant_no"));
                    }
                }
            }
            moved = store.replaceRows(recruitmentId, kind, null, rows, null, AuditedRow.SYSTEM, at);
            if (NewGradKinds.APPLICANT.equals(kind)) {
                seasons.uploaded(recruitmentId, true, AuditedRow.SYSTEM, at);
            }
        }
        fileRepository.deleteById(old.getId());
        log.info("신입 지원자 정보({})를 기본 채용 시즌의 새 표로 옮겼습니다: {}줄", NewGradKinds.tableName(kind), moved);
    }
}
