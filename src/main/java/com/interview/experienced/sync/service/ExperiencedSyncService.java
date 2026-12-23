package com.interview.experienced.sync.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.generation.service.ExpAutoGeneration;
import com.interview.experienced.sync.entity.ExpImport;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력: 지원자 정보 불러오기. 가져오는 곳({@link ExperiencedSource})에서 지원자 정보와 면접 일정을 받아 저장한다.
 * (받는 방식은 채용 시스템 DB 의 뷰를 조회하는 것으로 정했다. 뷰를 받기 전이라 가져오는 곳은 견본이다.)
 * - 불러오기 기록을 "불러오는 중"으로 먼저 남기고({@link ExpImports}), 본문은 한 트랜잭션으로 돈다({@link ExpImporter}).
 *   실패하면 본문이 바꾼 것은 모두 되돌아가고 기록만 실패로 남는다.
 * - 한 번에 하나만 돈다. 불러오는 중이면 409 IMPORT_RUNNING.
 * - 무엇을 어떻게 넣는지(새로 받기 · 수정된 지원자 바꾸기 · 유형 판정 · 결과 남기기)는 {@link ExpImporter} 에 있다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedSyncService {

    /** 이 서버 안에서 불러오기 시작(불러오는 중인지 보고 기록을 남기기)이 겹치지 않게 한다. */
    private static final Object BEGIN_LOCK = new Object();

    private final ExpStore store;
    private final ExperiencedSource source;
    private final ExpImports imports;
    private final ExpImporter importer;
    private final ExperiencedProperties props;
    private final ExpAutoGeneration autoGeneration;

    /** 가져온 지원자 정보의 상태: 정보마다 건수, 마지막으로 불러온 기록과 결과, 지원자 수. */
    public ObjectNode view() {
        return importer.view();
    }

    public boolean everSynced() {
        return store.anySync();
    }

    /** who: 불러오기를 누른 관리자의 사번. byName: 그 사람의 이름. */
    public ObjectNode sync(String who, String byName) {
        return sync(who, byName, false);
    }

    /**
     * includeLocked: 면접일이 오늘이거나 지나 잠긴 것도, 아직 만든 적이 없으면 질문 만들기를 접수한다.
     * 화면의 불러오기는 false 다. local 견본(ExperiencedSeed)만 true 로 불러, 오늘 · 지난 면접에도 볼 질문이 있게 한다.
     */
    public ObjectNode sync(String who, String byName, boolean includeLocked) {
        // 지원자 정보 받기와 면접 일정 받기는 따로 돈다(2026-12-17): 기록도 따로 남고, 앞의 것이 실패해도 뒤의 것은 돈다
        RuntimeException failed = null;
        // HR면접 것은 면접 일정을 받은 뒤에 본다(2026-12-21. 기술면접을 기다릴지는 일정을 알아야 가른다. ExpAutoGeneration)
        autoGeneration.holdForSchedules(true);
        try {
            try {
                syncApplicants(who, byName, includeLocked);
            } catch (ApiException e) {
                if ("IMPORT_RUNNING".equals(e.getCode())) {
                    throw e;
                }
                failed = e;
            } catch (RuntimeException e) {
                failed = e;
            }
            try {
                // 견본(includeLocked)은 지난 면접도 보이게 모두 받는다
                syncSchedules(who, includeLocked ? LocalDate.of(2000, 1, 1) : Times.today().minusDays(Math.max(0, props.getSchedulePastDays())));
            } catch (RuntimeException e) {
                failed = failed == null ? e : failed;
            }
        } finally {
            autoGeneration.holdForSchedules(false);
        }
        try {
            autoGeneration.schedulesSettled(who, includeLocked);
        } catch (RuntimeException e) {
            failed = failed == null ? e : failed;
        }
        if (failed != null) {
            throw failed;
        }
        return importer.view();
    }

    /**
     * 지원자 정보 받기: 채용 시스템에서 기준일(수정일이 있으면 수정일, 없으면 등록일)이 읽는 범위({@link #since}) 안인 지원자를 모두 읽어
     * 우리 쪽과 내용을 비교한다. 없는 지원자는 새로 받고, 내용이 하나라도 다른 지원자는 지우고 새로 만든다({@link ExpImporter#runApplicants}).
     */
    void syncApplicants(String who, String byName, boolean includeLocked) {
        ExpImport record;
        synchronized (BEGIN_LOCK) {
            record = imports.begin(who, ExpImport.KIND_APPLICANT);
        }
        try {
            Map<String, List<ObjectNode>> fetched;
            try {
                fetched = source.fetchApplicants(since());
            } catch (RuntimeException e) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "EXP_SOURCE_FAILED", "채용 시스템에서 지원자 정보를 가져오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.");
            }
            importer.runApplicants(record.getId(), fetched, who, byName, includeLocked);
        } catch (RuntimeException e) {
            imports.fail(record.getId(), who, e instanceof ApiException ? e.getMessage()
                    : "불러온 것을 저장하지 못했습니다(" + e.getClass().getSimpleName() + ").");
            throw e;
        } finally {
            imports.finished(record.getId());
        }
    }

    /**
     * 지원자 정보를 읽는 범위의 시작(2026-12-17 사용자 결정): 처음(성공한 지원자 정보 받기가 없다)에는 1년 전(initial-window-days),
     * 그 뒤에는 지금에서 7일 전(sync-window-days). 마지막 성공이 그보다 오래됐으면(서버가 오래 멈췄다) 그 성공을 시작한 때부터 읽어 빈틈이 없게 한다.
     */
    java.time.LocalDateTime since() {
        java.time.LocalDateTime now = Times.now();
        ExpImport last = store.lastImport();
        if (last == null) {
            return now.minusDays(Math.max(1, props.getInitialWindowDays()));
        }
        java.time.LocalDateTime week = now.minusDays(Math.max(1, props.getSyncWindowDays()));
        return last.getCreatedAt().isBefore(week) ? last.getCreatedAt() : week;
    }

    /**
     * 면접 일정 받기: 채용 시스템에서 면접일이 from(받는 날. app.experienced.schedule-past-days 로 앞당길 수 있다)이거나 그 뒤인 일정을 읽어 우리 쪽과 견준다. 없는 일정은 넣고 바뀐 일정은 고치고,
     * 면접위원도 견주어 빠진 사람은 지우고 새 사람은 넣는다. 지원자와 잇는다({@link ExpImporter#runSchedules}).
     */
    void syncSchedules(String who, LocalDate from) {
        ExpImport record;
        synchronized (BEGIN_LOCK) {
            record = imports.begin(who, ExpImport.KIND_SCHEDULE);
        }
        try {
            List<ObjectNode> fetched;
            try {
                fetched = source.fetchInterviews(from);
            } catch (RuntimeException e) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "EXP_SOURCE_FAILED", "채용 시스템에서 면접 일정을 가져오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.");
            }
            importer.runSchedules(record.getId(), fetched, who);
        } catch (RuntimeException e) {
            imports.fail(record.getId(), who, e instanceof ApiException ? e.getMessage()
                    : "불러온 면접 일정을 저장하지 못했습니다(" + e.getClass().getSimpleName() + ").");
            throw e;
        } finally {
            imports.finished(record.getId());
        }
    }
}
