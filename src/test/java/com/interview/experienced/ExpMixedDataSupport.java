package com.interview.experienced;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.support.ApiTestSupport;
import com.interview.support.DataMultiplier;

/**
 * 경력 목록을 섞은 데이터에서 돌려 보는 테스트의 공통 바탕: 견본을 가져와 불리고 여러 경우를 섞는다(계획 3절).
 * 섞는 것: 지난 면접 · 오늘 뒤의 면접 · 숨기는 지원자 · 지운 일정 · 지운 지원자 · 지운 면접위원 줄 · 유형이 없는 지원자 · 끝 시각이 없는 일정 ·
 * 끝난 면접과 진행 중인 면접 · AI 리포트 작업의 여러 상태. 모두 사본에만 만든다(원본은 다른 테스트가 쓴다). 끝나면 사본을 지운다.
 * 면접일은 사본마다 흩어져(DataMultiplier.spreadExperiencedDates) 사본 1 · 2 · 11 · 12 는 30일이 지나 숨기는 지원자가 되고 3 ~ 10 은 보인다.
 */
abstract class ExpMixedDataSupport extends ApiTestSupport {

    protected static final String ADMIN_BASE = "/api/v1/experienced";
    /** 다른 테스트가 만든 방이 복제되어 이미 있는 면접은 건너뛴다. */
    private static final String NO_ROOM = " AND NOT EXISTS (SELECT 1 FROM ITV_EXP_INTV_SESS R WHERE R.INTV_ID = S.INTV_ID)";

    @Autowired
    protected DataMultiplier multiplier;
    @Autowired
    protected JdbcTemplate jdbc;

    @org.junit.jupiter.api.AfterEach
    void removeCopies() {
        multiplier.removeCopies();
    }

    /** 견본을 가져와 사본 12개씩으로 불리고 섞는다. */
    protected void prepareMixedData() throws Exception {
        final String admin = login("E1001");
        api(HttpMethod.POST, admin, ADMIN_BASE + "/applicant-sync", null).expect(200);
        await("가져올 때 접수한 질문 만들기", new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                JsonNode items = apiGet(admin, ADMIN_BASE + "/applicants?size=200").expect(200).json.get("items");
                for (JsonNode item : items) {
                    if ("RUNNING".equals(item.path("questionState").asText())) {
                        return Boolean.FALSE;
                    }
                }
                return items.size() > 0;
            }
        });

        // 위의 기다림만으로는 모자라다: 사전 리포트를 만드는 동안에는 질문 묶음 줄이 아직 없어 "만드는 중"으로 보이지 않는다.
        // 리포트 · 묶음 어느 쪽에도 만드는 중인 줄이 없고 줄 수가 1초 동안 그대로일 때까지 기다린다(만드는 중인 줄을 복제하면 견주는 도중에 상태가 바뀐다)
        final long[] seen = { -1L, 0L };
        await("질문 만들기가 모두 끝남", new Callable<Boolean>() {
            @Override
            public Boolean call() {
                long running = count("ITV_EXP_PRE_RPT WHERE GEN_STAT = 'RUNNING'")
                        + count("ITV_EXP_QST_MST WHERE GEN_RSLT = 'RUNNING'");
                long rows = count("ITV_EXP_PRE_RPT") * 100000L + count("ITV_EXP_QST_MST");
                seen[1] = running == 0 && rows == seen[0] ? seen[1] + 1 : 0;
                seen[0] = rows;
                return seen[1] >= 10 ? Boolean.TRUE : Boolean.FALSE;
            }
        });

        // 불린다: 사본 12개씩. 면접일을 흩고(지난 면접 · 숨기는 지원자가 생긴다) 일부를 지운다
        multiplier.multiplyExperienced(12);
        multiplier.spreadExperiencedDates();
        multiplier.markSomeExperiencedDeleted(5);
        // 끝난 면접 · 진행 중인 면접을 사본에만 만든다(원본의 오늘 면접은 다른 테스트가 방을 여는 데 쓰므로 건드리지 않는다).
        // 방 ID 는 사본의 면접 키에서 머리글자만 바꾼 것(ERM9…)이라 사본 지우기가 함께 지운다
        String audit = "'N', 'SYSTEM', CURRENT_TIMESTAMP, 'SYSTEM', CURRENT_TIMESTAMP";
        jdbc.update("INSERT INTO ITV_EXP_INTV_SESS (INTV_SESS_ID, INTV_ID, SESS_STAT, STRT_DT, STRT_ID, END_DT, END_ID,"
                + " DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT)"
                + " SELECT 'ERM' || SUBSTR(INTV_ID, 4), INTV_ID, 'ENDED', STRT_DT, 'K1001', DATEADD(MINUTE, 47, STRT_DT), 'K1001', " + audit
                + " FROM ITV_EXP_INTV_SCHD S WHERE (REGEXP_LIKE(INTV_ID, '^EIV9000000(1|2|3|4|6|7|8|9)')"
                + " OR REGEXP_LIKE(INTV_ID, '^EIV900000(10|12)'))" + NO_ROOM);
        jdbc.update("INSERT INTO ITV_EXP_INTV_SESS (INTV_SESS_ID, INTV_ID, SESS_STAT, STRT_DT, STRT_ID,"
                + " DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT)"
                + " SELECT 'ERM' || SUBSTR(INTV_ID, 4), INTV_ID, 'LIVE', STRT_DT, 'K1001', " + audit
                + " FROM ITV_EXP_INTV_SCHD S WHERE REGEXP_LIKE(INTV_ID, '^EIV900000(11)')" + NO_ROOM);
        // 끝난 면접의 AI 리포트 작업 줄(기다림). 사본 12 는 줄 없이 둔다(줄이 없을 때의 모양을 본다)
        jdbc.update("INSERT INTO ITV_EXP_INTV_RPT (INTV_ID, RPT_STAT, ATMPT_CNT, DEL_YN, REG_ID, REG_DT, UPD_ID, UPD_DT)"
                + " SELECT INTV_ID, 'PENDING', 0, " + audit + " FROM ITV_EXP_INTV_SCHD S"
                + " WHERE (REGEXP_LIKE(INTV_ID, '^EIV9000000(1|2|3|4|6|7|8|9)') OR REGEXP_LIKE(INTV_ID, '^EIV900000(10)'))"
                + " AND NOT EXISTS (SELECT 1 FROM ITV_EXP_INTV_RPT P WHERE P.INTV_ID = S.INTV_ID)");
        // 더 섞는다(사본에만): 지원자 줄만 지운 것, 면접위원 줄을 지운 것, 유형이 없는 지원자, 끝 시각이 없는 일정, 리포트 작업의 여러 상태
        jdbc.update("UPDATE ITV_EXP_APLCNT_MST SET DEL_YN = 'Y' WHERE APLCNT_NO LIKE '%~7'");
        jdbc.update("UPDATE ITV_EXP_INTV_SCHD_INTVR SET DEL_YN = 'Y' WHERE INTV_ID LIKE '___90000004%'"
                + " AND USR_ID = (SELECT MIN(USR_ID) FROM ITV_EXP_INTV_SCHD_INTVR)");
        // 사본 2 는 숨는 지원자다: 유형이 없어도 숨기는 것을 조회 SQL 과 자바가 같게 하는지 본다(2026-12-29)
        jdbc.update("UPDATE ITV_EXP_APLCNT_MST SET APLCNT_TYPE = NULL WHERE APLCNT_NO LIKE '%~8' OR APLCNT_NO LIKE '%~2'");
        jdbc.update("UPDATE ITV_EXP_INTV_SCHD SET END_DT = NULL WHERE APLCNT_NO LIKE '%~9'");
        jdbc.update("UPDATE ITV_EXP_INTV_RPT SET RPT_STAT = 'FAILED', FAIL_RSN = '  모델이 응답하지 않았습니다  ', NEXT_ATMPT_DT = NULL,"
                + " ATMPT_CNT = 3 WHERE INTV_ID LIKE '___90000001%' OR INTV_ID LIKE '___90000004%'");
        jdbc.update("UPDATE ITV_EXP_INTV_RPT SET RPT_STAT = 'RETRY', NEXT_ATMPT_DT = REG_DT, ATMPT_CNT = 1"
                + " WHERE INTV_ID LIKE '___90000002%' OR INTV_ID LIKE '___90000008%'");
        jdbc.update("UPDATE ITV_EXP_INTV_RPT SET RPT_STAT = 'SUCCEEDED', GEN_DT = REG_DT, NEXT_ATMPT_DT = NULL, ATMPT_CNT = 2"
                + " WHERE INTV_ID LIKE '___90000003%'");
        jdbc.update("UPDATE ITV_EXP_INTV_RPT SET DEL_YN = 'Y' WHERE INTV_ID LIKE '___90000006%'");
        jdbc.update("UPDATE ITV_EXP_INTV_RPT SET RPT_STAT = 'SKIPPED', SKIP_RSN = 'LIVE_OFF' WHERE INTV_ID LIKE '___90000009%'");
        // 방이 지워진 면접은 시작 전으로 보인다
        jdbc.update("UPDATE ITV_EXP_INTV_SESS SET DEL_YN = 'Y' WHERE INTV_ID LIKE '___90000007%'");
        // 섞인 것이 실제로 있는지(빈 목록만 보고 통과하지 않게)
        assertThat(count("ITV_EXP_INTV_SESS WHERE SESS_STAT = 'ENDED'")).isGreaterThan(12);
        assertThat(count("ITV_EXP_INTV_SCHD WHERE STRT_DT < DATEADD(DAY, -31, CURRENT_TIMESTAMP)")).isGreaterThan(0);
        assertThat(count("ITV_EXP_INTV_SCHD WHERE DEL_YN = 'Y'")).isGreaterThan(0);
        assertThat(count("ITV_EXP_APLCNT_MST A WHERE A.DEL_YN = 'N' AND A.APLCNT_TYPE IS NULL AND (SELECT MAX(S.STRT_DT)"
                + " FROM ITV_EXP_INTV_SCHD S WHERE S.APLCNT_NO = A.APLCNT_NO AND S.DEL_YN = 'N' AND S.MATCH_STAT = 'MATCHED')"
                + " < DATEADD(DAY, -31, CURRENT_TIMESTAMP)")).as("유형이 없으면서 숨는 지원자").isGreaterThan(0);
    }

    protected long count(String fromWhere) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + fromWhere, Long.class).longValue();
    }
}
