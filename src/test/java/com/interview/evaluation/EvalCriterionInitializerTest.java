package com.interview.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.interview.InterviewType;
import com.interview.recruitment.Track;
import com.interview.support.ApiTestSupport;

/**
 * 평가 항목의 처음 값(2026-11-29 검토 27번): 표가 비어 있으면 파일의 항목을 넣고, 이미 있으면 건드리지 않는다.
 * 전에는 local 의 가짜 데이터 넣기만 평가 항목을 넣어 dev · prod 에서는 0건이었다.
 */
class EvalCriterionInitializerTest extends ApiTestSupport {

    @Autowired
    private EvalCriterionInitializer initializer;
    @Autowired
    private EvalCriterionRepository criterionRepository;

    @Test
    void fileIsReadIntoRowsInOrder() {
        List<EvalCriterion> rows = initializer.read();
        assertThat(rows).hasSize(16);
        EvalCriterion first = rows.get(0);
        assertThat(first.getTrack()).isEqualTo(Track.NEW_GRAD);
        assertThat(first.getInterviewType()).isEqualTo(InterviewType.JOB);
        assertThat(first.getCode()).isEqualTo("PROBLEM_SOLVING");
        assertThat(first.getMaxScore()).isEqualTo(5);
        assertThat(first.getOrderNo()).isEqualTo(1);
        assertThat(rows.get(3).getOrderNo()).as("묶음 안에서 적은 순서").isEqualTo(4);
        assertThat(rows.get(4).getOrderNo()).as("다음 묶음은 다시 1부터").isEqualTo(1);
    }

    @Test
    void criteriaAreThereAfterStartAndNotInsertedTwice() {
        // 서버가 뜰 때 넣었다: 구분 · 면접 유형마다 항목이 있다
        for (Track track : Track.values()) {
            for (InterviewType type : InterviewType.values()) {
                assertThat(criterionRepository.findByTrackAndInterviewTypeOrderByOrderNoAsc(track, type)).as(track + " " + type).isNotEmpty();
            }
        }
        long before = criterionRepository.count();
        assertThat(initializer.insertDefaultsIfEmpty()).as("이미 있으면 넣지 않는다").isZero();
        assertThat(criterionRepository.count()).isEqualTo(before);
    }
}
