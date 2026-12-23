package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.json.Json;
import com.interview.experienced.applicant.entity.ExpApplicant;
import com.interview.experienced.common.service.ExpRows;
import com.interview.experienced.sync.service.ExpCompare;

/** 경력 지원자의 JD 를 찾을 코드 넷(2026-12-18): 뷰에서 받아 저장하고, 하나만 바뀌어도 수정된 지원자로 본다. */
class ExpApplicantJdCodesTest {

    @Test
    void codesAreStoredAndAnyChangeCountsAsAnUpdate() {
        ObjectNode r = Json.object();
        r.put("applicant_id", "EX-T-0001");
        r.put("name", "견본");
        r.put("dept_code", "D110");
        r.put("large_job_code", "LJ1");
        r.put("middle_job_code", "MJ11");
        r.put("small_job_code", "SJ111");
        ExpApplicant before = ExpRows.applicant(r);
        assertThat(before.getDepartmentCode()).isEqualTo("D110");
        assertThat(before.getLargeJobCode()).isEqualTo("LJ1");
        assertThat(before.getMiddleJobCode()).isEqualTo("MJ11");
        assertThat(before.getSmallJobCode()).isEqualTo("SJ111");
        // 화면 · AI 로 가는 줄에는 넣지 않는다
        assertThat(ExpRows.row(before).has("dept_code")).isFalse();

        String same = ExpCompare.content(ExpRows.applicant(r.deepCopy()), ExpCompare.APPLICANT_SKIP);
        assertThat(ExpCompare.content(before, ExpCompare.APPLICANT_SKIP)).isEqualTo(same);
        for (String code : new String[] { "dept_code", "large_job_code", "middle_job_code", "small_job_code" }) {
            ObjectNode changed = r.deepCopy();
            changed.put(code, "OTHER");
            assertThat(ExpCompare.content(ExpRows.applicant(changed), ExpCompare.APPLICANT_SKIP)).as(code).isNotEqualTo(same);
        }
        // 비어 있으면 비워 둔다
        ObjectNode empty = r.deepCopy();
        empty.remove("small_job_code");
        assertThat(ExpRows.applicant(empty).getSmallJobCode()).isNull();
    }
}
