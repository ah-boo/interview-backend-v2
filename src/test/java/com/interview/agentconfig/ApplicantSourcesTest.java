package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.ApplicantMonths;
import com.interview.agentconfig.service.ApplicantSources;

/** 대상 조건에서 고르는 항목이 같은 이름으로 Agent 에 가는가, 시스템 계산 값이 맞는가(2026-12-16). */
class ApplicantSourcesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    /** 고를 수 있는 항목은 모두 프로필에 실린다. 이름 · 병역 · 학교명은 줄에 있어도 가지 않는다. */
    @Test
    void everySelectableFieldIsSentUnderTheSameName() {
        for (Track track : Track.values()) {
            List<AgentConfigDtos.ApplicantSourceDto> sources = ApplicantSources.of(track);
            Map<String, Integer> calc = new HashMap<String, Integer>();
            calc.put(ApplicantSources.CALC_GAP, 3);
            calc.put(ApplicantSources.CALC_SINCE_GRADUATION, 24);
            calc.put(ApplicantSources.CALC_CAREER, 40);
            Map<String, Object> profile = ApplicantSources.profile(track, key -> {
                ObjectNode row = new ObjectMapper().createObjectNode();
                for (AgentConfigDtos.ApplicantSourceDto s : sources) {
                    if (s.getKey().equals(key)) {
                        for (AgentConfigDtos.ApplicantFieldDto f : s.getFields()) {
                            row.put(f.getKey(), "값");
                        }
                    }
                }
                row.put("name", "홍길동");
                row.put("military_status", "군필");
                row.put("school_name", "가상대학교");
                return Collections.singletonList(row);
            }, calc);
            for (AgentConfigDtos.ApplicantSourceDto s : sources) {
                assertThat(s.isToAgent()).isTrue();
                Object value = profile.get(s.getName());
                Map<?, ?> row = (Map<?, ?>) (value instanceof List ? ((List<?>) value).get(0) : value);
                for (AgentConfigDtos.ApplicantFieldDto f : s.getFields()) {
                    assertThat(row.get(f.getName())).as(s.getName() + "." + f.getName()).isNotNull();
                }
                assertThat(row).hasSameSizeAs(s.getFields());
            }
            assertThat(profile.toString()).doesNotContain("홍길동").doesNotContain("군필").doesNotContain("가상대학교");
        }
    }

    /** AI 가 그대로 옮기는 값은 사람 말로 싣는다: 긴 개월 수 · 0("없음") · Y · N (2026-12-29. 전에는 Agent 호출부가 했다). */
    @Test
    void monthsAndYesNoAreSentInPlainWords() {
        ObjectNode work = new ObjectMapper().createObjectNode();
        work.put("company_name", "가상전자").put("is_employed", "N").put("is_main_career", "Y");
        ObjectNode edu = new ObjectMapper().createObjectNode();
        edu.put("graduation_status", "졸업").put("is_final_education", "n");
        Map<String, Integer> calc = new HashMap<String, Integer>();
        calc.put(ApplicantSources.CALC_CAREER, 140);
        calc.put(ApplicantSources.CALC_SINCE_GRADUATION, 24);
        calc.put(ApplicantSources.CALC_GAP, 0);
        Map<String, Object> profile = ApplicantSources.profile(Track.EXPERIENCED, key -> "exp_work_career".equals(key)
                ? Collections.singletonList(work) : "exp_education".equals(key) ? Collections.singletonList(edu) : Collections.<ObjectNode>emptyList(), calc);
        assertThat(profile.toString()).isEqualTo("{학력=[{최종학력=아니오, 졸업여부=졸업}], 근무경력=[{기업명=가상전자, 재직여부=퇴사, 대표경력=예}], "
                + "시스템 계산={총 경력(개월)=11년 8개월, 최대 공백 기간(개월)=없음, 졸업 후 경과(개월)=2년}}");
        calc.put(ApplicantSources.CALC_CAREER, 11);
        assertThat(ApplicantSources.profile(Track.EXPERIENCED, key -> Collections.<ObjectNode>emptyList(), calc).toString())
                .isEqualTo("{시스템 계산={총 경력(개월)=11, 최대 공백 기간(개월)=없음, 졸업 후 경과(개월)=2년}}");
    }

    /** 처음 넣는 질문 유형의 글에 적힌 「지원자 정보.항목」은 모두 고를 수 있는 항목이다. */
    @Test
    void seededRulesUseKnownFieldsOnly() throws Exception {
        JsonNode seed = new ObjectMapper().readTree(new InputStreamReader(
                getClass().getResourceAsStream("/seed/question-types.json"), StandardCharsets.UTF_8));
        Pattern token = Pattern.compile("「([^」.]+)\\.([^」]+)」");
        int seen = 0;
        for (JsonNode rule : seed.findValues("rule")) {
            Matcher m = token.matcher(rule.asText());
            while (m.find()) {
                seen++;
                assertThat(ApplicantSources.tokens(m.group(), Track.NEW_GRAD).size()
                        + ApplicantSources.tokens(m.group(), Track.EXPERIENCED).size()).as(m.group()).isGreaterThan(0);
            }
        }
        assertThat(seen).isGreaterThan(50);
    }

    @Test
    void emptyValuesAndZeroScoresAreLeftOut() {
        ObjectNode row = new ObjectMapper().createObjectNode();
        row.put("cert_name", "정보처리기사").put("cert_grade", " ").put("score", 0).putNull("acquired_date");
        Map<String, Object> profile = ApplicantSources.profile(Track.NEW_GRAD,
                key -> "applicant_certificate".equals(key) ? Collections.singletonList(row) : Collections.<ObjectNode>emptyList(),
                new HashMap<String, Integer>());
        assertThat(profile).containsOnlyKeys("어학및자격사항");
        assertThat(profile.toString()).isEqualTo("{어학및자격사항=[{자격종류=정보처리기사}]}");
    }

    @Test
    void militaryServiceIsNotAGap() {
        // 휴학하지 않고 졸업 뒤 군 복무를 한 사람: 복무를 빼면 24개월 공백으로 보인다
        ApplicantMonths m = months().education("2014-03", "2018-02", "졸업").military("군필", "2018-03", "2020-02")
                .work("2020-06", "", true);
        assertThat(m.maxGap()).isEqualTo(3);
        assertThat(m.sinceGraduation()).isEqualTo(106);
        assertThat(months().education("2014-03-02", "2018-02-20", "졸업").military("군필", "2018-03 ~ 2020-02")
                .work("2020-06-01", "2021-01-31", false).maxGap()).isEqualTo(3);
        // 다녀왔는데 기간을 모르면 공백도 모른다. 비대상이면 그대로 센다
        assertThat(months().education("2014-03", "2018-02", "졸업").military("군필", "").maxGap()).isNull();
        assertThat(months().education("2014-03", "2018-02", "졸업").military("비대상", "").work("2018-05", "", true).maxGap()).isEqualTo(2);
    }

    @Test
    void gapIsCountedBetweenPeriodsOnly() {
        assertThat(months().maxGap()).isNull();
        assertThat(months().education("2014-03", "2018-02", "졸업").maxGap()).as("마지막 기간 뒤는 세지 않는다").isEqualTo(0);
        // 겹치는 기간은 이어서 본다
        assertThat(months().work("2018-01", "2022-12", false).work("2019-01", "2019-06", false).work("2023-01", "", true).maxGap()).isEqualTo(0);
        // 고등학교처럼 입학을 모르는 가장 이른 학력은 쓸 수 있고, 뒤의 학력이면 알 수 없다
        assertThat(months().education("", "2014-02", "졸업").education("2014-03", "2018-02", "졸업").maxGap()).isEqualTo(0);
        assertThat(months().education("2010-03", "2014-02", "졸업").education("", "2020-02", "졸업").maxGap()).isNull();
        assertThat(months().work("", "2020-02", false).maxGap()).isNull();
    }

    @Test
    void monthsSinceGraduation() {
        assertThat(months().education("2023-03", "2027-02", "졸업예정").sinceGraduation()).isEqualTo(0);
        assertThat(months().education("2016-03", "2020-02", "졸업").education("2025-03", "", "재학").sinceGraduation()).isEqualTo(0);
        assertThat(months().education("2016-03", "2020-02", "중퇴").sinceGraduation()).isNull();
        assertThat(months().education("", "", "졸업").sinceGraduation()).isNull();
        assertThat(months().education("2020-03", "202602", "졸업").sinceGraduation()).isEqualTo(10);
    }

    private static ApplicantMonths months() {
        return new ApplicantMonths(TODAY);
    }
}
