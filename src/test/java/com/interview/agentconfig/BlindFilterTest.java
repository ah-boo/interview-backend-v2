package com.interview.agentconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.interview.agentconfig.service.BlindFilter;

/** Agent 로 가는 지원자 자료의 블라인드(resources/blind_rules.yml). */
class BlindFilterTest {

    private final BlindFilter blind = new BlindFilter();

    private Object filtered(String text) {
        return blind.filter(Collections.<String, Object>singletonMap("글", text)).get("글");
    }

    @Test
    void forbiddenSentencesAreFoundAndJobTalkIsNot() {
        for (String text : new String[] { "결혼 계획이 있습니다.", "고향은 부산입니다.", "올해 나이가 서른입니다.", "부모님은 공무원이십니다.", "주말마다 교회에 갑니다.",
                "지지하는 정당이 있습니다.", "여자라서 힘들었습니다.", "95년생입니다.", "금속노조에 가입했습니다.", "평균체중보다 많이 나갑니다.",
                "나노조립 일을 하며 노조 활동도 했습니다." }) {
            assertThat(filtered(text)).as(text).isNull();
        }
        for (String text : new String[] { "가족 같은 분위기의 팀에서 일했습니다.", "참여자가 많은 프로젝트였습니다.", "지식재산권 관련 교육을 들었습니다.",
                "원인을 알아내는 데 이틀이 걸렸습니다.", "전세계 사용자를 대상으로 했습니다.", "나노조립 공정을 맡았습니다.", "사용모델과 해외모듈을 비교했습니다.",
                "액체중 입자를 셌습니다.", "공기혼합 비율과 미혼합 시료를 봤습니다.", "장비를 써 본적이 있습니다.", "지원자가 직접 설계했습니다.", "다국적 팀과 협업했습니다." }) {
            assertThat(filtered(text)).as(text).isEqualTo(text);
        }
    }

    @Test
    void onlyTheSentenceIsMasked() {
        assertThat(filtered("팀장으로 일했습니다. 결혼 후에도 계속 일할 생각입니다. 감사합니다.")).isEqualTo("팀장으로 일했습니다. [블라인드 처리됨] 감사합니다.");
        assertThat(filtered("아버지는 공무원이셨습니다. 어머니는 교사였습니다. 저는 펌웨어를 개발했습니다."))
                .isEqualTo("[블라인드 처리됨] 저는 펌웨어를 개발했습니다.");
    }

    @Test
    void forbiddenKeysAndValuesLeftWithOnlyTheMarkAreDropped() {
        Map<String, Object> profile = new LinkedHashMap<String, Object>();
        profile.put("성별", "여");
        profile.put("birthDate", "2001-03-02");
        profile.put("에세이", Arrays.<Object>asList("고향은 부산입니다.", "성실합니다."));
        profile.put("추가", Collections.singletonMap("메모", "부모님과 삽니다."));
        profile.put("자격", Collections.emptyList());
        profile.put("개월", Integer.valueOf(3));
        Map<String, Object> out = blind.filter(profile);
        assertThat(out.keySet()).containsExactly("에세이", "자격", "개월");
        assertThat(out.get("에세이")).isEqualTo(Collections.singletonList("성실합니다."));
        assertThat(profile).as("받은 것은 바꾸지 않는다").containsKey("성별");
    }
}
