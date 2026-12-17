package com.interview.agentconfig;

import java.util.ArrayList;
import java.util.List;


/**
 * 에이전트 관리의 정해 둔 값: 처음 넣는 면접 종류, 새 면접 종류의 설정을 채우는 꼬리 질문 · 리포트 기본값의 글.
 * 유형은 여기에 두지 않고 enum `ApplicantType` 에서 읽는다({@link Agents#types()}).
 * 기본값은 DB 에 두지 않고 여기에 둔다(`agent-db.md` 2절 11번). 설치할 때 넣는 처음 값도 같은 값이다.
 * 글은 프런트엔드 모의 데이터(src/mocks/data.js 의 agents, followUpDefault, reportDefault)와 같다.
 */
final class AgentConfigDefaults {

    /** 견본 면접 종류의 코드. 리포트 항목의 기본값이 이 코드에 따라 다르다. */
    static final String KIND_PERSONALITY = "PERSONALITY";
    static final String KIND_JOB = "JOB";

    static final String FOLLOW_UP_PROMPT = "답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.";
    /** 경력만 금지 질문(면접 중)의 예시가 들어 있다. */
    static final String FOLLOW_UP_BAN_EXPERIENCED = "전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.";

    static final String REPORT_PROMPT = "점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.";
    static final boolean REPORT_INCLUDE_GOOD = true;
    static final boolean REPORT_INCLUDE_BAD = true;
    static final boolean REPORT_INCLUDE_QUOTE = true;
    static final boolean REPORT_INCLUDE_UNKNOWN = false;

    private AgentConfigDefaults() {
    }

    /**
     * 처음 면접 종류 둘의 이름. 구분마다 다르다: 신입은 인성 면접 · 직무 면접, 경력은 HR면접 · 기술면접(2026-12-17 고객 요청. 코드는 그대로다).
     * 모르는 코드면 코드 그대로. 관리자가 고친 이름은 에이전트에 있으므로, 에이전트가 있으면 그 이름을 쓴다.
     */
    static String kindName(Track track, String kindCode) {
        boolean experienced = track == Track.EXPERIENCED;
        if (KIND_JOB.equals(kindCode)) {
            return experienced ? "기술면접" : "직무 면접";
        }
        if (KIND_PERSONALITY.equals(kindCode)) {
            return experienced ? "HR면접" : "인성 면접";
        }
        return kindCode;
    }

    static String followUpBan(Track track) {
        return track == Track.EXPERIENCED ? FOLLOW_UP_BAN_EXPERIENCED : "";
    }

    /**
     * 리포트 항목의 기본값: { 이름, 기준 }. 경력의 기술면접 / 신입의 직무 면접 / 경력의 그 밖 / 신입의 그 밖.
     * 경력은 글로벌인재포털의 평가 항목이다(목업 2026-12-03 결정. 면접위원이 이 항목마다 평가를 적던 것은 2026-12-16 에 없앴다).
     * 2026-12-09 목업(76ff600)의 경력 견본으로 바꿨다: 이름은 사용자가 알려 준 그대로, 기준 글은 목업이 붙인 그대로.
     * 사내 DB 는 통째로 다시 만들어 이 값으로 새로 넣는다(2026-12-15. 예전 변경 SQL 은 지웠다).
     */
    static List<String[]> reportItems(Track track, String kindCode) {
        List<String[]> items = new ArrayList<String[]>();
        if (KIND_JOB.equals(kindCode) && track == Track.EXPERIENCED) {
            items.add(new String[] { "보유 역량 및 업무 경험 및 성과", "보유한 역량과 업무 경험, 성과를 구체적인 사례와 결과로 설명하는가" });
            items.add(new String[] { "보유기술/자격증/외국어", "직무에 필요한 기술 · 자격증 · 외국어를 실제로 쓴 수준이 확인되는가" });
            items.add(new String[] { "조직적응", "새 조직의 방식에 맞추고 구성원과 함께 일한 경험이 있는가" });
            items.add(new String[] { "종합의견", "기술면접 전체를 종합한 의견" });
        } else if (KIND_JOB.equals(kindCode)) {
            items.add(new String[] { "직무 역량", "직무 지식과 경험을 구체적 사례로 설명하는가" });
            items.add(new String[] { "문제 해결", "문제의 원인을 파악하고 해결한 과정이 논리적인가" });
            items.add(new String[] { "협업과 소통", "함께 일하는 상황에서 본인의 역할과 행동이 드러나는가" });
        } else if (track == Track.EXPERIENCED) {
            items.add(new String[] { "직무 및 경력에 대한 이해", "지원한 직무를 정확히 알고 자신의 경력과 이어서 설명하는가" });
            items.add(new String[] { "성격/문화적 적합성/열정/소통", "성격과 일하는 방식이 조직과 맞고, 일에 대한 열정과 소통하는 방식이 드러나는가" });
            items.add(new String[] { "지식/경험/창의성", "가진 지식과 경험을 새로운 문제에 자기 방식으로 적용한 사례가 있는가" });
            items.add(new String[] { "종합의견", "HR면접 전체를 종합한 의견" });
        } else {
            items.add(new String[] { "협업과 소통", "갈등 상황에서 본인의 역할과 행동이 드러나는가" });
            items.add(new String[] { "태도와 책임감", "맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가" });
            items.add(new String[] { "가치관", "중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가" });
        }
        return items;
    }

    /** 처음 넣는 에이전트: 유형마다 둘(신입 인성 면접 · 직무 면접, 경력 HR면접 · 기술면접. 유형 일곱이면 열넷). 면접 AI 사용 여부는 신입 N · 경력 Y, 사용 여부는 모두 Y. */
    static List<Agent> agents(Agents.Types types) {
        List<Agent> list = new ArrayList<Agent>();
        for (String typeCode : types.codes()) {
            Track track = types.trackOf(typeCode);
            if (track != null) {
                list.add(agent(track, typeCode, KIND_PERSONALITY, kindName(track, KIND_PERSONALITY)));
                list.add(agent(track, typeCode, KIND_JOB, kindName(track, KIND_JOB)));
            }
        }
        return list;
    }

    /** 넣는 차례(인성 → 직무)가 유형 안의 순서다(에이전트 ID 순). */
    private static Agent agent(Track track, String typeCode, String code, String name) {
        Agent a = new Agent();
        a.setTrack(track);
        a.setApplicantType(typeCode);
        a.setCode(code);
        a.setName(name);
        a.setLiveEnabled(Boolean.valueOf(track == Track.EXPERIENCED));
        a.setEnabled(Boolean.TRUE);
        return a;
    }
}
