package com.interview.newgrad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.interview.Interview;
import com.interview.support.ApiTestSupport;

/**
 * 지원자 한 명을 볼 때는 그 지원자의 것만 읽는다(채용 전체의 면접자 · 면접을 읽지 않는다. 2026-11-29 검토).
 * 올린 파일은 종류마다 하나라 이 테스트가 필요한 파일을 스스로 올린다.
 */
class NewGradOneApplicantReadTest extends ApiTestSupport {

    private static final String BASE = "/api/v1/new-grad";

    @Autowired
    private NewGradStore store;
    @Autowired
    private NewGradQuestions questions;

    @Test
    void contextOfOneApplicantHoldsOnlyThatApplicantAndGivesTheSameResult() throws Exception {
        final String admin = login("E1001");
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" },
                new String[][] { { "ON-0001", "한명하나", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "ON-0002", "한명둘", "OPEN", "가상사업부", "회로설계", "전기전자", "석사" } }),
                "table", "applicant").expect(200);
        // 두 지원자 모두 질문을 만들어 면접 · 브리핑 · 질문이 있게 한다
        api(HttpMethod.POST, admin, BASE + "/applicants/ON-0001/questions/regenerate", "{}").expect(200);
        api(HttpMethod.POST, admin, BASE + "/applicants/ON-0002/questions/regenerate", "{}").expect(200);
        await("질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !"RUNNING".equals(apiGet(admin, BASE + "/applicants/ON-0001").expect(200).json.get("questionState").asText())
                        && !"RUNNING".equals(apiGet(admin, BASE + "/applicants/ON-0002").expect(200).json.get("questionState").asText());
            }
        });

        NewGradStore.Snapshot data = store.snapshot();
        final NewGradQuestions.Ctx one = questions.context(data, Collections.singletonList("ON-0001"));
        NewGradQuestions.Ctx all = questions.context(data);

        // 한 명의 것만 들어 있다
        assertThat(one.candidateByNo.keySet()).containsExactly("ON-0001");
        Long candidateId = one.candidateByNo.get("ON-0001").getId();
        assertThat(one.interviewsByCandidate.keySet()).containsExactly(candidateId);
        List<Long> interviewIds = new ArrayList<Long>();
        for (Interview i : one.interviewsByCandidate.get(candidateId)) {
            interviewIds.add(i.getId());
        }
        assertThat(interviewIds).isNotEmpty();
        assertThat(one.briefings.keySet()).isSubsetOf(interviewIds);
        assertThat(one.counts.keySet()).isSubsetOf(interviewIds);
        assertThat(one.records.keySet()).isSubsetOf(interviewIds);
        assertThat(all.candidateByNo.size()).as("전체는 다른 지원자도 읽는다").isGreaterThan(1);
        assertThat(all.interviewsByCandidate.size()).isGreaterThan(1);

        // 결과는 전체를 읽었을 때와 같다
        ObjectNode row = data.of(NewGradKinds.APPLICANT, "ON-0001").get(0);
        assertThat(briefs(one.setsOf(row))).isNotEmpty().isEqualTo(briefs(all.setsOf(row)));

        // 읽어 두지 않은 지원자를 "만들기 전"으로 보여 주지 않는다
        final ObjectNode other = data.of(NewGradKinds.APPLICANT, "ON-0002").get(0);
        assertThatThrownBy(new ThrowingCallable() {
            @Override
            public void call() {
                one.setsOf(other);
            }
        }).isInstanceOf(IllegalStateException.class);
    }

    private static List<String> briefs(List<NewGradQuestions.QSet> sets) {
        List<String> out = new ArrayList<String>();
        for (NewGradQuestions.QSet set : sets) {
            out.add(set.brief().toString() + "#" + (set.interview == null ? null : set.interview.getId()));
        }
        return out;
    }

    private static byte[] sheet(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    row.createCell(i).setCellValue(rows[r][i]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
