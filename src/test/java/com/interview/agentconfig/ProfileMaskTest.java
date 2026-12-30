package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.service.ProfileMask;

/** Agent 로 가는 글에서 이름 · 학교명 · 연락처를 가린다(2026-12-23). */
class ProfileMaskTest {

    @Test
    void namesAndSchoolsAndContactsAreHidden() {
        assertThat(mask("성명: 홍 길 동 / 홍길동은 가상대학교를 졸업했다")).isEqualTo("성명: 지원자 / 지원자은 학교를 졸업했다");
        assertThat(mask("가상대 전자공학과, 가상대학원 석사")).isEqualTo("학교 전자공학과, 학교 석사");
        assertThat(mask("학력에 없는 다른대학교와 예시고등학교, Example National University")).isEqualTo("학력에 없는 학교와 학교, 학교");
        assertThat(mask("University of Example 교환학생")).isEqualTo("학교 교환학생");
        assertThat(mask("가상과학기술원 연구실")).isEqualTo("학교 연구실");
        assertThat(mask("메일 a.b@example.com 전화 010-0000-0000 번호 000000-0000000")).isEqualTo("메일 연락처 전화 연락처 번호 연락처");
    }

    @Test
    void otherTextStaysAsItIs() {
        String text = "가상대표와 협의해 2020-03 ~ 2022-02 동안 수율 98.5% 를 달성. 산학협력 대학교육 과제, 도면번호 12345678";
        assertThat(mask(text)).isEqualTo(text);
        assertThat(ProfileMask.mask(Collections.<String, Object>singletonMap("시스템 계산", Collections.singletonMap("총 경력(개월)", 40)), "",
                Collections.<String>emptyList()).toString()).isEqualTo("{시스템 계산={총 경력(개월)=40}}");
    }

    /** 붙여 쓰거나 띄어 쓴 이름은 가리고, 이름과 글자만 겹치는 말은 두고 간다. */
    @Test
    void namesAreHiddenWithoutBreakingOtherWords() {
        assertThat(mask("성명홍길동 이력서홍길동.pdf 저는홍길동입니다 홍 길동 성명홍 길 동")).isEqualTo("성명지원자 이력서지원자.pdf 저는지원자입니다 지원자 성명지원자");
        assertThat(mask("공정 이상 현상을 이상현이 분석", "이상현")).isEqualTo("공정 이상 현상을 지원자이 분석");
        assertThat(mask("AI를 이용해 만든 이용의 과제, 성명이용", "이용")).isEqualTo("AI를 이용해 만든 지원자의 과제, 성명지원자");
        assertThat(mask("남궁 민수와 남궁민수", "남궁민수")).isEqualTo("지원자와 지원자");
        assertThat(mask("Ann Lee led Planning", "Ann Lee")).isEqualTo("지원자 led Planning");
        assertThat(mask("Planning by Ann", "Ann")).isEqualTo("Planning by 지원자");
    }

    @Test
    void phoneNumbersAreHiddenInEveryShape() {
        for (String phone : new String[] { "010-1234-5678", "01012345678", "010 - 1234 - 5678", "010) 1234-5678", "010\u20131234\u20135678", "010.1234.5678",
                "+82 10-1234-5678", "+82 (0)10-1234-5678", "02)123-4567", "02-123-4567", "031 123 4567", "0505-123-4567" }) {
            assertThat(mask("전화 " + phone + " 끝")).as(phone).doesNotContainPattern("\\d{3}").contains("연락처");
        }
        String text = "LOT 0123456789, 2019-02 2020-2021, 03.2021-2022, 두께 0.02 1234 5678";
        assertThat(mask(text)).isEqualTo(text);
    }

    /** 가리고 나니 가린 말만 남은 항목은 싣지 않는다: AI 가 "'학교'로만 적혀 있다"고 지원자 탓으로 쓴다(2026-12-29). */
    @Test
    void valuesThatAreOnlyMasksAreLeftOut() {
        Map<String, Object> award = new java.util.LinkedHashMap<String, Object>();
        award.put("수상명", "우수상");
        award.put("수상단체", "가상대학교");
        award.put("수상상세설명", "가상대학교 경진대회");
        award.put("연락", "a.b@example.com / 010-0000-0000");
        award.put("소속", "학교");
        assertThat(ProfileMask.mask(Collections.<String, Object>singletonMap("수상경력", Collections.singletonList(award)), "",
                Collections.singletonList("가상대학교")).toString()).isEqualTo("{수상경력=[{수상명=우수상, 수상상세설명=학교 경진대회, 소속=학교}]}");
    }

    /** 부호가 붙은 가린 말도 빼고, 그래서 비게 된 줄 · 묶음도 싣지 않는다(2026-12-29 검토). 목록 안의 글자 값도 같다. */
    @Test
    void rowsAndGroupsLeftEmptyAreLeftOut() {
        Map<String, Object> profile = new LinkedHashMap<String, Object>();
        profile.put("기본사항", Collections.singletonMap("주요활동사항", "(가상대학교)"));
        profile.put("연구경력", Arrays.asList(Collections.singletonMap("연구기관", "가상대학교."),
                new LinkedHashMap<String, Object>(Collections.singletonMap("연구제목", "식각 연구"))));
        profile.put("강점", Arrays.asList("가상대학교", "분석"));
        profile.put("빈 묶음", new LinkedHashMap<String, Object>());
        assertThat(ProfileMask.mask(profile, "", Collections.singletonList("가상대학교")).toString())
                .isEqualTo("{연구경력=[{연구제목=식각 연구}], 강점=[분석], 빈 묶음={}}");
    }

    @Test
    void knownSchoolsAreHiddenAsWholeWords() {
        assertThat(mask("가상 대학교와 가상 과학기술원")).isEqualTo("학교와 학교");
        assertThat(ProfileMask.mask(Collections.<String, Object>singletonMap("글", "LIMIT · SUBMIT · MIT 졸업"), "", Collections.singletonList("MIT")).get("글"))
                .isEqualTo("LIMIT · SUBMIT · 학교 졸업");
    }

    /** 띄어쓰기 없는 긴 글(파일에서 잘못 뽑힌 글)에도 멈추지 않는다. 고치기 전에는 4만 자에 10초가 걸렸다. */
    @Test
    void longTextWithoutSpacesIsQuick() {
        char[] text = new char[40000];
        Arrays.fill(text, 'A');
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(3), () -> mask(new String(text)));
    }

    private static String mask(String text) {
        return mask(text, "홍길동");
    }

    private static String mask(String text, String name) {
        Map<String, Object> profile = new LinkedHashMap<String, Object>();
        profile.put("첨부파일", Collections.singletonList(Collections.singletonMap("내용", text)));
        String out = ProfileMask.mask(profile, name, Arrays.asList("가상대학교", "가상과학기술원", "")).toString();
        return out.substring("{첨부파일=[{내용=".length(), out.length() - "}]}".length());
    }
}
