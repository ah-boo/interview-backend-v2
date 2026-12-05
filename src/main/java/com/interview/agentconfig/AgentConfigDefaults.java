package com.interview.agentconfig;

import java.util.ArrayList;
import java.util.List;

import com.interview.recruitment.Track;

/**
 * 에이전트 관리의 정해 둔 값: 처음 넣는 면접 종류, 새 면접 종류의 설정을 채우는 꼬리 질문 · 리포트 기본값의 글.
 * 유형은 여기에 두지 않고 코드 그룹 `APPLICANT_TYPE` 에서 읽는다({@link Agents#types()}).
 * 기본값은 DB 에 두지 않고 여기에 둔다(`agent-db.md` 2절 11번). 설치할 때 넣는 처음 값도 같은 값이다.
 * 글은 프런트엔드 모의 데이터(src/mocks/data.js 의 agents, followUpDefault, reportDefault)와 같다.
 */
final class AgentConfigDefaults {

    /** 견본 면접 종류의 코드. 리포트 항목의 기본값이 이 코드에 따라 다르다. */
    static final String KIND_PERSONALITY = "PERSONALITY";
    static final String KIND_JOB = "JOB";

    static final String FOLLOW_UP_PROMPT = "답변에서 구체적이지 않은 부분을 찾아 사실과 본인의 역할을 확인하는 질문을 만든다.";
    static final boolean FOLLOW_UP_USE_PERSONA_TONE = true;
    /** 경력만 금지 질문(면접 중)의 예시가 들어 있다. */
    static final String FOLLOW_UP_BAN_EXPERIENCED = "전 직장의 영업 비밀에 해당하는 내용은 묻지 않는다.";

    static final String REPORT_PROMPT = "점수나 등급은 매기지 않는다. 리포트 항목마다 잘 드러난 부분과 미흡했던 부분을 서술하고 근거가 된 답변을 인용한다. 합격 여부 판단은 쓰지 않는다.";
    static final boolean REPORT_INCLUDE_GOOD = true;
    static final boolean REPORT_INCLUDE_BAD = true;
    static final boolean REPORT_INCLUDE_QUOTE = true;
    static final boolean REPORT_INCLUDE_UNKNOWN = false;

    private AgentConfigDefaults() {
    }

    static String followUpBan(Track track) {
        return track == Track.EXPERIENCED ? FOLLOW_UP_BAN_EXPERIENCED : "";
    }

    /**
     * 리포트 항목의 기본값: { 이름, 기준 }. 경력의 직무 면접 / 신입의 직무 면접 / 경력의 그 밖 / 신입의 그 밖.
     * 경력 직무 면접은 글로벌인재포털의 평가 항목이다(목업 2026-12-03 결정. 경력 면접위원이 면접 후에 이 항목마다 평가를 적는다).
     */
    static List<String[]> reportItems(Track track, String kindCode) {
        List<String[]> items = new ArrayList<String[]>();
        if (KIND_JOB.equals(kindCode) && track == Track.EXPERIENCED) {
            items.add(new String[] { "Job Description", "공고의 직무 내용과 지원자의 경력 · 경험이 맞는가" });
            items.add(new String[] { "보유역량 FIT", "업무 경험/성과, 전문지식" });
        } else if (KIND_JOB.equals(kindCode)) {
            items.add(new String[] { "직무 역량", "직무 지식과 경험을 구체적 사례로 설명하는가" });
            items.add(new String[] { "문제 해결", "문제의 원인을 파악하고 해결한 과정이 논리적인가" });
            items.add(new String[] { "협업과 소통", "함께 일하는 상황에서 본인의 역할과 행동이 드러나는가" });
        } else if (track == Track.EXPERIENCED) {
            items.add(new String[] { "협업과 소통", "이해관계가 다른 상대와 일할 때 본인의 역할과 행동이 드러나는가" });
            items.add(new String[] { "이직 동기", "회사를 옮긴 기준이 일관되고 이번 지원과 이어지는가" });
            items.add(new String[] { "조직 적응", "새 조직의 방식에 맞추고 필요한 변화를 제안한 경험이 있는가" });
        } else {
            items.add(new String[] { "협업과 소통", "갈등 상황에서 본인의 역할과 행동이 드러나는가" });
            items.add(new String[] { "태도와 책임감", "맡은 일을 끝까지 해내고 결과에 책임지는 모습이 보이는가" });
            items.add(new String[] { "가치관", "중요하게 여기는 원칙이 실제 선택과 행동으로 이어졌는가" });
        }
        return items;
    }

    /** 처음 넣는 에이전트: 유형마다 인성 면접 · 직무 면접(유형 일곱이면 열넷). 면접 AI 사용 여부는 신입 N · 경력 Y, 사용 여부는 모두 Y. */
    static List<Agent> agents(Agents.Types types) {
        List<Agent> list = new ArrayList<Agent>();
        for (String typeCode : types.codes()) {
            Track track = types.trackOf(typeCode);
            if (track != null) {
                list.add(agent(track, typeCode, KIND_PERSONALITY, "인성 면접", 1));
                list.add(agent(track, typeCode, KIND_JOB, "직무 면접", 2));
            }
        }
        return list;
    }

    private static Agent agent(Track track, String typeCode, String code, String name, int sortOrder) {
        Agent a = new Agent();
        a.setTrack(track);
        a.setApplicantType(typeCode);
        a.setCode(code);
        a.setName(name);
        a.setSortOrder(sortOrder);
        a.setLiveEnabled(Boolean.valueOf(track == Track.EXPERIENCED));
        a.setEnabled(Boolean.TRUE);
        a.setEverUsed(Boolean.TRUE);
        return a;
    }
}
