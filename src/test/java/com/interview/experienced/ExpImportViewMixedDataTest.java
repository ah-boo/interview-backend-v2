package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;

/**
 * 관리자 > 경력의 불러오기 카드(GET /experienced/applicant-sync)의 수를 SQL 로 센 것이(2026-12-07. ExperiencedApplicantQueryMapper.countImportView)
 * 채용 전체를 읽어 센 것(앞 판의 방법: ExpStore.Snapshot)과 같은지 섞은 데이터에서 본다.
 * 섞인 것: 지운 줄, 지원자 줄만 지운 것(일정은 남는다), 유형이 없는 지원자, 지난 면접 · 숨기는 지원자.
 */
class ExpImportViewMixedDataTest extends ExpMixedDataSupport {

    @Autowired
    private ExpStore store;

    @Test
    void countsAreTheSameAsReadingEveryRow() throws Exception {
        prepareMixedData();
        String admin = login("E1001");
        JsonNode view = apiGet(admin, ADMIN_BASE + "/applicant-sync").expect(200).json;

        // 앞 판의 방법으로 센다
        ExpStore.Snapshot data = store.snapshot();
        for (JsonNode item : view.get("items")) {
            String table = item.get("table").asText();
            assertThat(item.get("rows").asInt()).as(table).isEqualTo(data.rows(table).size());
        }
        assertThat(view.get("applicantCount").asInt()).isEqualTo(data.rows(ExpKinds.APPLICANT).size());
        int untyped = 0;
        int kept = 0;
        for (ObjectNode r : data.rows(ExpKinds.APPLICANT)) {
            if (ExpStore.s(r, "applicant_type").isEmpty()) {
                untyped++;
            }
            if (data.closed(ExpStore.s(r, "applicant_id"))) {
                kept++;
            }
        }
        assertThat(view.get("untypedCount").asInt()).isEqualTo(untyped);
        assertThat(view.get("hiddenCount").asInt()).isEqualTo(data.hidden().size());
        assertThat(view.get("lastSync").get("kept").asInt()).isEqualTo(kept);

        // 섞인 것이 수에 실제로 드러난다(모두 0 이라 같은 것이 아니게)
        assertThat(view.get("hiddenCount").asInt()).isPositive();
        assertThat(view.get("untypedCount").asInt()).isPositive();
        assertThat(kept).isPositive();
    }
}
