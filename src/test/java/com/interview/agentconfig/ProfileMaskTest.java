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
        assertThat(mask("성명: 홍 길 동 / 홍길동은 가상대학교를 졸업했다")).isEqualTo("성명: [지원자] / [지원자]은 [학교]를 졸업했다");
        assertThat(mask("가상대 전자공학과, 가상대학원 석사")).isEqualTo("[학교] 전자공학과, [학교] 석사");
        assertThat(mask("학력에 없는 다른대학교와 예시고등학교, Example National University")).isEqualTo("학력에 없는 [학교]와 [학교], [학교]");
        assertThat(mask("University of Example 교환학생")).isEqualTo("[학교] 교환학생");
        assertThat(mask("가상과학기술원 연구실")).isEqualTo("[학교] 연구실");
        assertThat(mask("a.b@example.com 010-0000-0000 000000-0000000")).isEqualTo("[연락처] [연락처] [연락처]");
    }

    @Test
    void otherTextStaysAsItIs() {
        String text = "가상대표와 협의해 2020-03 ~ 2022-02 동안 수율 98.5% 를 달성. 산학협력 대학교육 과제, 도면번호 12345678";
        assertThat(mask(text)).isEqualTo(text);
        assertThat(ProfileMask.mask(Collections.<String, Object>singletonMap("시스템 계산", Collections.singletonMap("총 경력(개월)", 40)), "",
                Collections.<String>emptyList()).toString()).isEqualTo("{시스템 계산={총 경력(개월)=40}}");
    }

    private static String mask(String text) {
        Map<String, Object> profile = new LinkedHashMap<String, Object>();
        profile.put("첨부파일", Collections.singletonList(Collections.singletonMap("내용", text)));
        String out = ProfileMask.mask(profile, "홍길동", Arrays.asList("가상대학교", "가상과학기술원", "")).toString();
        return out.substring("{첨부파일=[{내용=".length(), out.length() - "}]}".length());
    }
}
