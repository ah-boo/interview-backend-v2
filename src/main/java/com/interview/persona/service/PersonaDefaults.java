package com.interview.persona.service;

import java.util.ArrayList;
import java.util.List;

import com.interview.common.Times;
import com.interview.persona.entity.Persona;

/**
 * 견본 페르소나 다섯 가지(API 명세 2.12). 표가 비어 있을 때 이 순서로 넣는다.
 * 글은 새 DB 구상의 처음 값(`docs/db-v2/20261204/persona-db.sql`)과 프런트엔드 모의 데이터(src/mocks/data.js 의 personas)와 같다.
 * 색은 배지 색 코드다(NAVY · GREEN · GRAY. 설계의 처음 값과 같다).
 */
final class PersonaDefaults {

    private PersonaDefaults() {
    }

    static List<Persona> create() {
        List<Persona> list = new ArrayList<Persona>();
        list.add(persona("전통형", "NAVY", "MEDIUM", "이력서 순서대로 학력, 경력, 자격을 차례로 확인합니다.",
                "질문 유형이 정한 질문을 표준 문장 그대로 묻고, 답변에서 기간 · 수치 · 역할 중 빠진 사실만 짧게 다시 묻는다.",
                lines("답변이 모호하면 기간, 수치, 역할 중 빠진 것을 하나만 묻는다.", "성과가 과해 보이면 이력서 내용과 다르면 그 차이만 짧게 확인한다.",
                        "답변이 충분하면 다음 이력 항목으로 넘어간다."),
                "모든 지원자에게 같은 표현으로 묻는다."));
        list.add(persona("행동 탐색형", "GREEN", "LONG", "\"~했던 경험을 말해 주세요\"로 실제 사례를 끝까지 파고듭니다.",
                "질문 주제를 실제로 있었던 사례로 바꿔 묻고, 상황 · 과제 · 행동 · 결과 중 빠진 단계를 다시 묻는다.",
                lines("답변이 모호하면 \"우리\"나 \"열심히\"가 나오면 본인이 한 행동을 다시 묻는다.", "성과가 과해 보이면 성과 숫자가 크면 본인 기여분이 얼마인지 나눠서 묻는다.",
                        "답변이 충분하면 결과에서 배운 점이나 다음에 바꿀 점을 묻는다."),
                "가정이 아니라 실제로 있었던 일만 묻는다."));
        list.add(persona("상황 가정형", "GRAY", "MEDIUM", "질문 주제를 입사 후 겪을 만한 상황으로 바꿔 어떻게 할지 묻습니다.",
                "질문 주제를 입사 후 생길 법한 가정 상황으로 바꿔 묻고, 조건을 바꿔도 판단 기준이 유지되는지 확인한다.",
                lines("답변이 모호하면 같은 상황에서 가장 먼저 할 행동을 묻는다.", "성과가 과해 보이면 시간, 자원, 사람 중 하나를 줄여 다시 묻는다.",
                        "답변이 충분하면 다른 사람이 반대하면 어떻게 할지 묻는다."),
                "정답이 정해진 상황은 만들지 않는다."));
        list.add(persona("기술 심층형", "NAVY", "MEDIUM", "질문 주제는 그대로 두고, 답변의 근거와 판단 기준을 한 단계씩 더 파고듭니다.",
                "답변의 근거를 구체적인 사례, 수치, 판단 기준으로 한 단계씩 더 파고들고, 다른 선택지와 비교한 이유를 묻는다.",
                lines("답변이 모호하면 무엇을 근거로 그렇게 판단했는지 구체적인 사례를 묻는다.", "성과가 과해 보이면 수치가 나오면 어떻게 측정했는지 묻는다.",
                        "답변이 충분하면 다른 선택지와 비교해 그 선택을 한 이유를 묻는다."),
                "질문 유형의 주제를 벗어나 기술 지식 시험으로 바꾸지 않는다."));
        list.add(persona("컬처핏형", "GREEN", "MEDIUM", "일하는 방식과 가치관이 조직과 맞는지 대화하듯 확인합니다.",
                "질문 주제에서 지원자가 중요하게 본 가치와 동기를 묻고, 그 가치가 일하는 방식으로 어떻게 이어지는지 다시 묻는다.",
                lines("답변이 모호하면 왜 그 선택을 했는지 이유를 묻는다.", "성과가 과해 보이면 성과보다 과정에서 중요했던 점을 묻는다.",
                        "답변이 충분하면 우리 조직에서 같은 상황이면 어떨지 묻는다."),
                "종교, 가족 관계, 사생활은 묻지 않는다. 특정 성향을 정답으로 보지 않는다."));
        return list;
    }

    private static String lines(String a, String b, String c) {
        return a + "\n" + b + "\n" + c;
    }

    private static Persona persona(String name, String tone, String questionLength, String description, String interviewStyle,
            String followUpGuide, String guard) {
        Persona p = new Persona();
        p.setName(name);
        p.setTone(tone);
        p.setQuestionLength(questionLength);
        p.setDescription(description);
        p.setInterviewStyle(interviewStyle);
        p.setFollowUpGuide(followUpGuide);
        p.setGuard(guard);
        p.setEnabled(true);
        p.setDeleted(false);
        p.setCreatedBy(Persona.SYSTEM);
        p.setCreatedAt(Times.now());
        p.setUpdatedBy(p.getCreatedBy());
        p.setUpdatedAt(p.getCreatedAt());
        return p;
    }
}
