package com.interview.newgrad;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.RuleTestApplicants;
import com.interview.agentconfig.Track;

import lombok.RequiredArgsConstructor;

/**
 * 에이전트 관리의 대상 조건 테스트에 신입 지원자를 준다(올린 지원자 정보 파일에서 읽는다).
 * 지원자 정보의 키는 표의 이름, 항목의 키는 칸의 이름이다(agentconfig 의 지원자 정보 목록과 같다).
 */
@Component
@RequiredArgsConstructor
class NewGradRuleTestApplicants implements RuleTestApplicants {

    private final NewGradStore store;

    @Override
    public Track track() {
        return Track.NEW_GRAD;
    }

    @Override
    @Transactional(readOnly = true)
    public Loaded load(final String typeCode) {
        final NewGradStore.Snapshot data = store.snapshot();
        final List<Person> people = new ArrayList<Person>();
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            if (NewGradCandidates.typeCode(row).equals(typeCode)) {
                people.add(new Person(NewGradStore.s(row, "applicant_no"), NewGradStore.s(row, "name")));
            }
        }
        return new Loaded() {
            @Override
            public List<Person> people() {
                return people;
            }

            @Override
            public List<String> values(String id, String sourceKey, String fieldKey) {
                List<String> values = new ArrayList<String>();
                List<ObjectNode> rows = data.byApplicant(sourceKey).get(id);
                if (rows != null) {
                    for (ObjectNode row : rows) {
                        String value = NewGradStore.s(row, fieldKey);
                        if (!value.isEmpty()) {
                            values.add(value);
                        }
                    }
                }
                return values;
            }
        };
    }
}
