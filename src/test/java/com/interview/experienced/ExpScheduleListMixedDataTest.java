package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.common.Times;
import com.interview.support.ListParity;

/**
 * 관리자 > 경력 > 면접 일정(조회 매퍼로 읽는다. ExpScheduleList)을 섞은 데이터에서 돌려 본다: 매퍼의 SQL 이 조건마다 실제로 돈다.
 * 검색어 · 날짜를 여러 가지로 바꾼다(없음, 오늘, 지난 날, 숨기는 지원자만 있는 날, 날짜 꼴이 아닌 글, 이름 · 지원자 ID 의 일부, % · _ · 역슬래시).
 * 옮길 때(2026-12-06)는 스냅숏으로 만든 옛 응답과 한 글자도 다르지 않음을 여기서 견주었다. 옛 구현은 지웠다.
 */
class ExpScheduleListMixedDataTest extends ExpMixedDataSupport {

    @Autowired
    private ExpScheduleList list;

    @Test
    void listsScheduleForEveryFilterOnMixedData() throws Exception {
        prepareMixedData();

        JsonNode whole = list.schedule(null, null);
        assertThat(whole.get("items").size()).isGreaterThan(100);
        assertThat(whole.get("unscheduled").size()).isGreaterThanOrEqualTo(0);
        // 견본에서 뽑은 검색어: 첫 줄의 지원자 이름의 한 글자, 지원자 ID 의 뒷부분(대문자로)
        String name = "";
        for (JsonNode item : whole.get("items")) {
            if (name.isEmpty()) {
                name = item.get("applicant").get("name").asText(); // 지원자 줄이 지워진 면접은 이름이 비어 있다
            }
        }
        assertThat(name).isNotEmpty();
        String id = whole.get("items").get(whole.get("items").size() / 2).get("applicant").get("applicantId").asText();
        String today = Times.today().toString();

        List<String[]> filters = new ArrayList<String[]>();
        filters.add(new String[] { null, null });
        filters.add(new String[] { "", "" });
        filters.add(new String[] { "  ", "  " });
        filters.add(new String[] { null, today });
        filters.add(new String[] { null, " " + today + " " });
        filters.add(new String[] { null, Times.today().minusDays(3).toString() });
        filters.add(new String[] { null, Times.today().plusDays(10).toString() });
        filters.add(new String[] { null, Times.today().minusDays(40).toString() }); // 숨기는 지원자의 면접만 있던 날
        filters.add(new String[] { null, "2020-01-01" }); // 면접이 없는 날
        filters.add(new String[] { null, "오늘" }); // 날짜 꼴이 아니다
        filters.add(new String[] { name.substring(0, 1), null });
        filters.add(new String[] { " " + name + " ", null });
        filters.add(new String[] { id.substring(3).toUpperCase(), null });
        filters.add(new String[] { id.toLowerCase(), today });
        filters.add(new String[] { "~1", null }); // 사본 1 · 10 · 11 · 12 의 지원자 ID
        filters.add(new String[] { "%", null }); // % 는 글자 그대로 찾는다(맞는 것이 없다)
        filters.add(new String[] { "_", null });
        filters.add(new String[] { "EX_2026", null });
        filters.add(new String[] { "\\", null });
        filters.add(new String[] { "없는이름", null });
        filters.add(new String[] { name.substring(0, 1), Times.today().minusDays(3).toString() });
        final String searchName = name;

        int withRows = 0;
        for (String[] f : filters) {
            JsonNode now = list.schedule(f[0], f[1]);
            String what = "경력 면접 일정 q=[" + f[0] + "] date=[" + f[1] + "]";
            withRows += now.get("items").size() > 0 ? 1 : 0;
            // 거른 것은 전체보다 많지 않다(total 은 날짜로 거르기 전의 수다)
            assertThat(now.get("items").size()).as(what).isLessThanOrEqualTo(whole.get("items").size());
            // 거르기와 상관없는 숫자는 그대로다
            assertThat(now.get("applicantCount")).as(what).isEqualTo(whole.get("applicantCount"));
        }
        // 줄이 나오는 경우와 안 나오는 경우가 모두 들어 있다
        assertThat(withRows).isGreaterThan(8).isLessThan(filters.size());
        // 숫자들이 비어 있지 않다
        assertThat(whole.get("total").asInt()).isEqualTo(whole.get("items").size());
        assertThat(whole.get("dayCount").asInt()).isGreaterThan(10);
        assertThat(whole.get("byType").size()).isGreaterThan(0);
        assertThat(whole.get("interviewerCount").asInt()).isGreaterThan(0);
        assertThat(whole.get("applicantCount").asInt()).isGreaterThan(50);
        assertThat(whole.get("lastSync").get("kept").asInt()).isGreaterThan(0);

        // 화면 경로도 같은 것을 준다
        String admin = login("E1001");
        ListParity.assertSame("화면 경로(전체)", whole, apiGet(admin, ADMIN_BASE + "/schedule").expect(200).json);
        ListParity.assertSame("화면 경로(검색어 · 날짜)", list.schedule(searchName, today),
                // 검색어는 인코딩하지 않고 넘긴다(MockMvc 의 주소 틀이 인코딩한다. 미리 인코딩하면 % 가 한 번 더 인코딩된다)
                apiGet(admin, ADMIN_BASE + "/schedule?q=" + searchName + "&date=" + today).expect(200).json);
    }
}
