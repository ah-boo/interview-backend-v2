package com.interview.experienced;

import java.util.List;
import java.util.Map;

/**
 * 채용 시스템의 뷰를 읽는 조회 매퍼(app.experienced.source=view). SQL 은 `resources/recruit-view/ExperiencedViewQueryMapper.xml` 에 있다.
 * 우리 DB 가 아니라 채용 시스템의 DB 를 읽는다. 그래서 다른 조회 매퍼와 다르다(AGENTS.md 2.1절의 "채용 시스템 뷰 매퍼"):
 * - `@Mapper` 를 붙이지 않는다(붙이면 우리 DB 의 매퍼로 등록된다). {@link ExperiencedViewDb} 가 뷰 전용 연결로 따로 만든다.
 * - 줄을 `…Row` 가 아니라 Map 으로 받는다. 열 이름(`AS` 뒤)이 곧 가져온 줄의 칸 이름이라, 실제 뷰의 칸이 달라도 XML 만 고치면 된다.
 * 열 이름은 {@link ExperiencedSource} 의 칸 이름(snake_case)이다. 대소문자는 가리지 않는다(읽는 쪽이 소문자로 바꾼다).
 */
public interface ExperiencedViewQueryMapper {

    List<Map<String, Object>> applicants();

    List<Map<String, Object>> educations();

    List<Map<String, Object>> workCareers();

    List<Map<String, Object>> researchCareers();

    List<Map<String, Object>> languageCerts();

    List<Map<String, Object>> activities();

    List<Map<String, Object>> motivations();

    /** 첨부파일의 목록(원본은 {@link ExperiencedFileApiClient} 가 파일 키로 하나씩 받는다). */
    List<Map<String, Object>> attachments();

    /** 면접 일정(면접 하나에 한 줄). */
    List<Map<String, Object>> interviews();

    /** 면접 일정의 면접위원(면접 하나에 여러 줄. interview_id 로 잇는다). */
    List<Map<String, Object>> interviewers();
}
