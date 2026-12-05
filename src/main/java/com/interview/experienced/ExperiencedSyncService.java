package com.interview.experienced;

import static com.interview.experienced.ExpStore.s;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.ApiException;
import com.interview.interview.Interview;
import com.interview.interview.InterviewStatus;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력: 지원자 정보 불러오기. 가져오는 곳({@link ExperiencedSource})에서 지원자 정보와 면접 일정을 받아 저장한다.
 * (받는 방식은 채용 시스템 DB 의 뷰를 조회하는 것으로 정했다. 뷰를 받기 전이라 가져오는 곳은 견본이다.)
 * - 불러오기 기록을 "불러오는 중"으로 먼저 남기고({@link ExpImports}), 본문은 한 트랜잭션으로 돈다({@link ExpImporter}).
 *   실패하면 본문이 바꾼 것은 모두 되돌아가고 기록만 실패로 남는다.
 * - 한 번에 하나만 돈다. 불러오는 중이면 409 IMPORT_RUNNING.
 * - 무엇을 어떻게 넣는지(새 지원자만 받기 · 유형 판정 · 결과 남기기)는 {@link ExpImporter} 에 있다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedSyncService {

    /** 면접위원 계정을 일정으로 만들 때 "누가 역할을 줬는가"에 남기는 값. */
    static final String ROLE_BY = "면접 일정";

    /** 이 서버 안에서 불러오기 시작(불러오는 중인지 보고 기록을 남기기)이 겹치지 않게 한다. */
    private static final Object BEGIN_LOCK = new Object();

    private final ExpStore store;
    private final ExperiencedSource source;
    private final ExpImports imports;
    private final ExpImporter importer;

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
        ExpImport record;
        synchronized (BEGIN_LOCK) {
            record = imports.begin(who);
        }
        try {
            Map<String, List<ObjectNode>> fetched;
            try {
                fetched = source.fetch();
            } catch (RuntimeException e) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "EXP_SOURCE_FAILED", "채용 시스템에서 지원자 정보를 가져오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.");
            }
            importer.run(record.getId(), fetched, who, byName, includeLocked);
        } catch (RuntimeException e) {
            imports.fail(record.getId(), who, e instanceof ApiException ? e.getMessage()
                    : "불러온 것을 저장하지 못했습니다(" + e.getClass().getSimpleName() + ").");
            throw e;
        }
        return importer.view();
    }

    static boolean started(Interview i) {
        return i.getStatus() == InterviewStatus.IN_PROGRESS || i.getStatus() == InterviewStatus.EVALUATING
                || i.getStatus() == InterviewStatus.DONE;
    }
}
