package com.interview.agentconfig;

import java.util.ArrayList;
import java.util.List;

import com.interview.recruitment.Track;

/**
 * 에이전트 관리의 정해 둔 값: 처음 넣는 유형 · 면접 종류와, 저장한 적 없는 면접 종류가 쓰는 꼬리 질문 · 리포트 기본값의 글.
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

    /** 리포트 항목의 기본값: { 이름, 기준 }. 직무 면접 / 경력의 그 밖 / 신입의 그 밖. */
    static List<String[]> reportItems(Track track, String kindCode) {
        List<String[]> items = new ArrayList<String[]>();
        if (KIND_JOB.equals(kindCode)) {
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

    /** 처음 넣는 유형 일곱 가지. 이 순서로 넣는다. */
    static List<RecruitType> recruitTypes() {
        List<RecruitType> list = new ArrayList<RecruitType>();
        list.add(type(Track.NEW_GRAD, "OPEN", "공채", 1));
        list.add(type(Track.NEW_GRAD, "INTERN", "인턴", 2));
        list.add(type(Track.NEW_GRAD, "SCHOLARSHIP", "장학생", 3));
        list.add(type(Track.EXPERIENCED, "PHD", "신입박사", 1));
        list.add(type(Track.EXPERIENCED, "CAREER", "기업경력", 2));
        list.add(type(Track.EXPERIENCED, "CAREER_PHD", "기업경력+박사", 3));
        list.add(type(Track.EXPERIENCED, "CAREER_MASTER", "기업경력+석사", 4));
        return list;
    }

    /** 유형마다 처음 넣는 면접 종류 둘: 인성 면접, 직무 면접. 면접 AI 사용 여부는 신입 N · 경력 Y, 사용 여부는 모두 Y. */
    static List<InterviewKind> interviewKinds(RecruitType type) {
        List<InterviewKind> list = new ArrayList<InterviewKind>();
        list.add(kind(type, KIND_PERSONALITY, "인성 면접", 1));
        list.add(kind(type, KIND_JOB, "직무 면접", 2));
        return list;
    }

    private static RecruitType type(Track track, String code, String name, int sortNo) {
        RecruitType t = new RecruitType();
        t.setTrack(track);
        t.setCode(code);
        t.setName(name);
        t.setSortNo(sortNo);
        t.setEnabled(true);
        return t;
    }

    private static InterviewKind kind(RecruitType type, String code, String name, int sortNo) {
        InterviewKind k = new InterviewKind();
        k.setRecruitTypeId(type.getId());
        k.setCode(code);
        k.setName(name);
        k.setSortNo(sortNo);
        k.setLiveEnabled(type.getTrack() == Track.EXPERIENCED);
        k.setEnabled(true);
        k.setEverUsed(true);
        return k;
    }
}
