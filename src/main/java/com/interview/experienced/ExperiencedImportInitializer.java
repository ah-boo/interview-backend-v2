package com.interview.experienced;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 띄울 때 한 번: 앞 판이 JSON 으로 저장한 경력 지원자 정보(IV_EX_TABLE)가 있고 새 표가 비어 있으면 새 표로 옮긴다({@link ExpImporter#migrateOld}, 첨부파일 목록은 {@link ExpImporter#migrateOldAttachments}).
 * 앞 판의 사전 리포트 · 질문(면접의 브리핑 · 질문)도 새 표가 비어 있으면 옮긴다({@link ExpLegacyQuestionMigration}).
 * 면접 방 · AI 리포트 · 메일 · 내 메모는 새 표에 없는 것을 옮겨 적는다({@link ExpInterviewRecords}).
 * 경력 견본(ExperiencedSeed, 순서 120)보다 먼저 돈다. 옮길 것이 없으면 아무것도 하지 않는다.
 */
@Component
@Order(115)
@RequiredArgsConstructor
public class ExperiencedImportInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ExperiencedImportInitializer.class);

    private final ExpImporter importer;
    private final ExpLegacyQuestionMigration questionMigration;
    private final ExpInterviewRecords records;

    @Override
    public void run(ApplicationArguments args) {
        int moved = importer.migrateOld();
        if (moved > 0) {
            log.info("앞 판의 경력 지원자 정보를 새 표로 옮겼습니다. 지원자 {}명.", Integer.valueOf(moved));
        }
        int schedules = importer.migrateOldSchedules();
        if (schedules > 0) {
            log.info("앞 판의 경력 면접 일정을 새 표로 옮겼습니다. 면접 일정 {}건.", Integer.valueOf(schedules));
        }
        int files = importer.migrateOldAttachments();
        if (files > 0) {
            log.info("앞 판의 경력 첨부파일 목록을 새 표로 옮겼습니다. 첨부파일 {}개(원본을 다시 받아 추출합니다).", Integer.valueOf(files));
        }
        int[] questions = questionMigration.move();
        if (questions[0] > 0 || questions[1] > 0) {
            log.info("앞 판의 경력 사전 리포트 · 질문을 새 표로 옮겼습니다. 사전 리포트 {}건, 질문 묶음 {}건.", Integer.valueOf(questions[0]),
                    Integer.valueOf(questions[1]));
        }
        // 앞 판의 면접 방 · AI 리포트 · 메일 · 내 메모: 새 표에 없는 것을 옮겨 적는다(많으면 나머지는 주기적으로 이어서 옮긴다)
        int rooms = records.sweep();
        int memos = records.moveMemos();
        if (rooms > 0 || memos > 0) {
            log.info("경력 면접의 기록을 새 표에 맞췄습니다. 면접 {}건, 메모 {}건.", Integer.valueOf(rooms), Integer.valueOf(memos));
        }
    }
}
