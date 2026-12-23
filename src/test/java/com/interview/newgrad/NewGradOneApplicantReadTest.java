package com.interview.newgrad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import java.util.Map;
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
import com.interview.newgrad.applicant.entity.NewGradApplicant;
import com.interview.newgrad.applicant.entity.NewGradApplicantBasic;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.service.NewGradQuestions;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.support.ApiTestSupport;
import com.interview.support.EntityLoads;

/**
 * 지원자 한 명을 볼 때는 그 지원자의 것만 읽는다(시즌 전체의 사전 리포트 · 질문 묶음을 읽지 않는다. 2026-11-29 검토).
 * 올린 파일은 종류마다 하나라 이 테스트가 필요한 파일을 스스로 올린다.
 */
class NewGradOneApplicantReadTest extends ApiTestSupport {

    @Autowired
    private NewGradStore rowStore;
    @Autowired
    private NewGradSeasons rowSeasons;
    private Map<String, List<ObjectNode>> rowsBefore;

    @BeforeEach
    void setAsideApplicantRows() {
        rowsBefore = NewGradTestRows.setAside(rowStore, rowSeasons);
    }

    @AfterEach
    void putApplicantRowsBack() {
        NewGradTestRows.putBack(rowStore, rowSeasons, rowsBefore);
    }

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
        // 두 지원자 모두 질문을 만들어 사전 리포트 · 질문 묶음 · 질문이 있게 한다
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
        assertThat(one.reportsOf("ON-0001").latest).as("그 지원자의 사전 리포트").isNotNull();
        assertThat(one.reportsOf("ON-0002").latest).as("다른 지원자의 것은 읽지 않는다").isNull();
        assertThat(all.reportsOf("ON-0002").latest).as("전체는 다른 지원자도 읽는다").isNotNull();

        // 결과는 전체를 읽었을 때와 같다
        ObjectNode row = data.of(NewGradKinds.APPLICANT, "ON-0001").get(0);
        assertThat(briefs(one.setsOf(row))).isNotEmpty().isEqualTo(briefs(all.setsOf(row)));
        // 시즌 전체의 질문 수는 묶음과 질문을 묶어 한 번에 센다(2026-12-07. NewGradQuestionQueryMapper): 한 명씩 센 것과 같다
        assertThat(one.setsOf(row).get(0).count).as("만든 질문이 있다").isPositive();
        NewGradStore.Snapshot narrow = store.scheduleSnapshot(rowSeasons.resolve(null));
        NewGradQuestions.Ctx states = questions.stateContext(narrow);
        assertThat(briefs(states.setsOf(narrow.of(NewGradKinds.APPLICANT, "ON-0001").get(0)))).isEqualTo(briefs(one.setsOf(row)));

        // 읽어 두지 않은 지원자를 "만들기 전"으로 보여 주지 않는다
        final ObjectNode other = data.of(NewGradKinds.APPLICANT, "ON-0002").get(0);
        assertThatThrownBy(new ThrowingCallable() {
            @Override
            public void call() {
                one.setsOf(other);
            }
        }).isInstanceOf(IllegalStateException.class);
    }

    @Autowired
    private javax.persistence.EntityManagerFactory entityManagerFactory;

    /**
     * 지원자 팝업 · 다시 만들기는 그 지원자의 지원자 정보만 DB 에서 읽는다(2026-12-07. 앞 판은 시즌 전체의 지원자 정보 8종을 읽고 한 명을 골랐다).
     * 읽은 양을 Hibernate 통계로 센다.
     */
    @Test
    void popupAndRegenerateReadOnlyThatApplicantsRows() throws Exception {
        final String admin = login("E1001");
        uploadTo(admin, BASE + "/applicant-files", "기본사항.xlsx", sheet(
                new String[] { "applicant_no", "name", "applicant_type", "apply_division", "job_category", "major_field", "final_education" },
                new String[][] { { "ON-1001", "한명셋", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" },
                        { "ON-1002", "한명넷", "OPEN", "가상사업부", "회로설계", "전기전자", "석사" },
                        { "ON-1003", "한명다섯", "OPEN", "가상사업부", "회로설계", "전기전자", "학사" } }),
                "table", "applicant").expect(200);
        assertThat(apiGet(admin, BASE + "/applicants").expect(200).json.get("total").asInt()).isEqualTo(3);

        final ObjectNode[] popup = new ObjectNode[1];
        EntityLoads loads = EntityLoads.during(entityManagerFactory, new Callable<Object>() {
            @Override
            public Object call() throws Exception {
                popup[0] = (ObjectNode) apiGet(admin, BASE + "/applicants/ON-1002").expect(200).json;
                return null;
            }
        });
        assertThat(popup[0].get("applicant").get("applicantNo").asText()).isEqualTo("ON-1002");
        assertThat(popup[0].get("applicant").get("name").asText()).isEqualTo("한명넷");
        assertThat(loads.of(NewGradApplicant.class)).as("지원자 표: 그 지원자 한 줄만 " + loads).isEqualTo(1L);
        assertThat(loads.of(NewGradApplicantBasic.class)).as("기본사항 표: 그 지원자 한 줄만 " + loads).isEqualTo(1L);

        // 다시 만들기도 그 지원자만 읽는다(만든 뒤의 모습을 돌려줄 때까지)
        loads = EntityLoads.during(entityManagerFactory, new Callable<Object>() {
            @Override
            public Object call() throws Exception {
                api(HttpMethod.POST, admin, BASE + "/applicants/ON-1003/questions/regenerate", "{}").expect(200);
                return null;
            }
        });
        assertThat(loads.of(NewGradApplicantBasic.class)).as("다시 만들기에서 읽은 기본사항 " + loads).isBetween(1L, 3L);
        await("질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return !"RUNNING".equals(apiGet(admin, BASE + "/applicants/ON-1003").expect(200).json.get("questionState").asText());
            }
        });
    }

    private static List<String> briefs(List<NewGradQuestions.QSet> sets) {
        List<String> out = new ArrayList<String>();
        for (NewGradQuestions.QSet set : sets) {
            out.add(set.brief().toString() + "#" + (set.current == null ? null : set.current.getId()));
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
