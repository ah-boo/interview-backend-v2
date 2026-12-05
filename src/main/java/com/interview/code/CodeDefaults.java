package com.interview.code;

import java.util.ArrayList;
import java.util.List;

import com.interview.common.Times;

/**
 * 서버가 처음 넣는 코드. 지금은 "배지 색" 그룹 하나다(2026-12-04 사용자 결정: 실제로 코드에서 읽는 것만 넣는다).
 * 나머지 그룹은 그 값을 쓰는 표를 새 DB 설계로 옮길 때 함께 넣는다.
 * 색의 이름과 RGB 는 프런트엔드 모의 데이터(src/mocks/codes.js)와 같다.
 */
final class CodeDefaults {

    private CodeDefaults() {
    }

    static CodeGroup badgeColorGroup() {
        CodeGroup g = new CodeGroup();
        g.setGroupCode(CodeService.BADGE_COLOR);
        g.setName("배지 색");
        g.setDescription("페르소나 이름 배지의 색입니다. 페르소나를 추가 · 수정할 때 고릅니다. "
                + "추가 내용 1에는 밝은 화면의 색(RGB), 2에는 어두운 화면의 색(RGB)을 적습니다(예: 20 40 160).");
        g.setSortOrder(1);
        g.setCreatedAt(Times.now());
        return g;
    }

    static List<CommonCode> badgeColors() {
        List<CommonCode> list = new ArrayList<CommonCode>();
        add(list, "NAVY", "남색", "20 40 160", "116 148 255");
        add(list, "GREEN", "초록", "4 133 96", "52 199 148");
        add(list, "GRAY", "회색", "139 149 161", "112 117 128");
        add(list, "TEAL", "청록", "13 128 140", "45 190 200");
        add(list, "SKY", "하늘", "2 132 199", "56 189 248");
        add(list, "VIOLET", "보라", "109 40 217", "167 139 250");
        add(list, "PLUM", "자주", "147 51 160", "214 120 220");
        add(list, "OLIVE", "올리브", "101 120 20", "170 190 70");
        add(list, "BROWN", "갈색", "120 80 50", "196 150 110");
        add(list, "SLATE", "청회색", "71 85 105", "148 163 184");
        return list;
    }

    private static void add(List<CommonCode> list, String code, String name, String light, String dark) {
        CommonCode c = new CommonCode();
        c.setGroupCode(CodeService.BADGE_COLOR);
        c.setCode(code);
        c.setName(name);
        c.setExtra1(light);
        c.setExtra2(dark);
        c.setSortOrder(list.size() + 1);
        c.setEnabled(true);
        c.setCreatedAt(Times.now());
        list.add(c);
    }
}
