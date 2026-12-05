package com.interview.agentconfig;

import java.util.List;

import com.interview.recruitment.Track;

/**
 * 대상 조건 테스트에 쓸 실제 지원자를 주는 문. 구현은 지원자 정보의 주인(newgrad, experienced)에 있다.
 * 그 패키지들이 이 패키지의 service 를 부르므로, 반대 방향의 호출은 이 인터페이스로 끊는다.
 */
public interface RuleTestApplicants {

    /** 맡는 구분. */
    Track track();

    /** 그 유형의 지원자를 지금 저장된 지원자 정보에서 읽는다. */
    Loaded load(String typeCode);

    /** 읽어 둔 지원자들. 요청 하나 동안만 쓴다. */
    interface Loaded {

        /** 그 유형의 지원자, 저장된 순서대로. */
        List<Person> people();

        /** 그 지원자의 그 지원자 정보(표의 키) · 항목(칸의 키)의 값들. 빈 값은 뺀다. 여러 줄이면 여러 개다. */
        List<String> values(String id, String sourceKey, String fieldKey);
    }

    /** 지원자 한 명: 번호(신입 접수번호 · 경력 지원자ID)와 이름. 관리자 화면에만 보이고 Agent 로는 가지 않는다. */
    final class Person {
        private final String id;
        private final String name;

        public Person(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }
}
