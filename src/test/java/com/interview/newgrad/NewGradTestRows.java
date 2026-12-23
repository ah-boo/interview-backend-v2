package com.interview.newgrad;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.schedule.service.NewGradScheduleStore;
import com.interview.newgrad.season.service.NewGradSeasons;

/**
 * 테스트끼리 기본 채용 시즌의 지원자 줄(새 표 9개)과 면접 일정 줄(표 셋)이 섞이지 않게 한다: 테스트 앞에서 치워 두고 끝나면 되돌린다.
 * 올리기는 "파일에 든 유형의 줄만" 바꾸므로, 앞 테스트가 남긴 다른 유형의 줄이 있으면 수를 세는 검사가 흔들린다.
 */
final class NewGradTestRows {

    /** 치워 둔 면접 일정(면접 종류 → 일정). 테스트는 하나씩 돌므로 한 벌만 둔다. */
    private static Map<String, NewGradScheduleStore.Kind> schedule = new LinkedHashMap<String, NewGradScheduleStore.Kind>();

    private NewGradTestRows() {
    }

    /** 기본 시즌의 지원자 줄을 모두 읽어 두고 지운다. 돌려준 것을 {@link #putBack} 에 준다. */
    static Map<String, List<ObjectNode>> setAside(NewGradStore store, NewGradSeasons seasons) {
        String recruitmentId = seasons.ensureDefault().getId();
        NewGradStore.Snapshot data = store.snapshot();
        Map<String, List<ObjectNode>> before = new LinkedHashMap<String, List<ObjectNode>>();
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            List<ObjectNode> rows = new ArrayList<ObjectNode>();
            for (ObjectNode r : data.rows(t[0])) {
                rows.add(r.deepCopy());
            }
            before.put(t[0], rows);
        }
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            store.replaceRows(recruitmentId, t[0], null, new ArrayList<ObjectNode>(), null, AuditedRow.SYSTEM, Times.now());
        }
        schedule = new LinkedHashMap<String, NewGradScheduleStore.Kind>();
        for (String[] k : NewGradKinds.INTERVIEW_KINDS) {
            schedule.put(k[0], NewGradScheduleStore.Kind.of(data.schedule(), recruitmentId, k[0]));
            store.schedule().save(recruitmentId, k[0], new NewGradScheduleStore.Kind(), AuditedRow.SYSTEM, Times.now());
        }
        return before;
    }

    /** 테스트가 넣은 줄을 지우고 치워 둔 줄을 되돌린다. */
    static void putBack(NewGradStore store, NewGradSeasons seasons, Map<String, List<ObjectNode>> before) {
        String recruitmentId = seasons.ensureDefault().getId();
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            List<ObjectNode> rows = before == null ? null : before.get(t[0]);
            store.replaceRows(recruitmentId, t[0], null, rows == null ? new ArrayList<ObjectNode>() : rows, null, AuditedRow.SYSTEM, Times.now());
        }
        for (String[] k : NewGradKinds.INTERVIEW_KINDS) {
            NewGradScheduleStore.Kind kind = schedule.get(k[0]);
            store.schedule().save(recruitmentId, k[0], kind == null ? new NewGradScheduleStore.Kind() : kind, AuditedRow.SYSTEM, Times.now());
        }
    }
}
