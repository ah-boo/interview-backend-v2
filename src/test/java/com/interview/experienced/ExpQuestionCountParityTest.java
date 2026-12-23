package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Chunks;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.generation.service.ExpQuestions;

/**
 * 지원자가 많을 때(묶음 ID 가 IN 한 번에 넘길 수보다 많을 때) 질문 묶음 · 질문 수 · 면접 방을 한 번에 읽는 길(2026-12-07.
 * ExperiencedApplicantQueryMapper.countMainsOfCurrentSets, ExpInterviewSessionRepository.findByDeletedFalse)이
 * 나눠 읽는 길과 같은 결과를 내는지 섞은 데이터에서 본다.
 */
class ExpQuestionCountParityTest extends ExpMixedDataSupport {

    @Autowired
    private ExpStore store;
    @Autowired
    private ExpQuestions questions;
    @Autowired
    private TransactionTemplate tx;

    @Test
    void readingAtOnceGivesTheSameSetsAsReadingInChunks() throws Exception {
        prepareMixedData();
        tx.execute(status -> {
            ExpStore.Snapshot states = store.stateSnapshot();
            List<String> ids = new ArrayList<String>();
            for (ObjectNode r : states.rows(ExpKinds.APPLICANT)) {
                ids.add(ExpStore.s(r, "applicant_id"));
            }
            assertThat(ids.size()).as("나눠 읽는 길을 타는 수").isLessThanOrEqualTo(Chunks.IN_LIMIT);
            ExpQuestions.Ctx chunked = questions.stateContext(states, ids);
            // 한 번에 읽는 길을 타게 없는 ID 를 더해 IN 한 번의 수를 넘긴다(없는 ID 는 결과에 영향이 없다)
            List<String> wideIds = new ArrayList<String>(ids);
            for (int i = 0; wideIds.size() <= Chunks.IN_LIMIT; i++) {
                wideIds.add("EX-NONE-" + i);
            }
            ExpQuestions.Ctx wide = questions.stateContext(states, wideIds);
            ExpQuestions.Ctx all = questions.context(store.snapshot());
            int counted = 0;
            for (ObjectNode r : states.rows(ExpKinds.APPLICANT)) {
                List<String> expected = briefs(chunked.setsOf(r));
                assertThat(briefs(wide.setsOf(r))).as(ExpStore.s(r, "applicant_id")).isEqualTo(expected);
                for (ExpQuestions.QSet set : chunked.setsOf(r)) {
                    counted += set.count;
                }
            }
            // 전체를 읽는 길(scope 없음)도 같은 질문 수다. 전체 읽기는 사전 리포트의 첨부파일 칸까지 채우므로 수와 상태만 견준다
            for (ObjectNode r : store.snapshot().rows(ExpKinds.APPLICANT)) {
                if (ids.contains(ExpStore.s(r, "applicant_id"))) {
                    assertThat(counts(all.setsOf(r))).as("전체 " + ExpStore.s(r, "applicant_id")).isEqualTo(counts(chunked.setsOf(r)));
                }
            }
            assertThat(counted).as("만든 질문이 있다(모두 0 이라 같은 것이 아니게)").isPositive();
            return null;
        });
    }

    private static List<String> counts(List<ExpQuestions.QSet> sets) {
        List<String> out = new ArrayList<String>();
        for (ExpQuestions.QSet set : sets) {
            out.add(set.agent.getId() + ":" + set.status + ":" + set.count);
        }
        return out;
    }

    private static List<String> briefs(List<ExpQuestions.QSet> sets) {
        List<String> out = new ArrayList<String>();
        for (ExpQuestions.QSet set : sets) {
            out.add(set.brief().toString());
        }
        return out;
    }
}
