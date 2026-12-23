package com.interview.experienced.sync.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.interview.experienced.sync.service.ExperiencedFileApiClient;
import com.interview.experienced.sync.service.ExperiencedSource;
import com.interview.experienced.sync.service.ExperiencedViewDb;

/**
 * 채용 시스템의 뷰를 읽는 조회 매퍼(app.experienced.source=view). SQL 은 `resources/recruit-view/ExperiencedViewQueryMapper.xml` 에 있다.
 * 우리 DB 가 아니라 채용 시스템의 DB 를 읽는다. 그래서 다른 조회 매퍼와 다르다(AGENTS.md 2.1절의 "채용 시스템 뷰 매퍼"):
 * - `@Mapper` 를 붙이지 않는다(붙이면 우리 DB 의 매퍼로 등록된다). {@link ExperiencedViewDb} 가 뷰 전용 연결로 따로 만든다.
 * - 줄을 `…Row` 가 아니라 Map 으로 받는다. 열 이름(`AS` 뒤)이 곧 가져온 줄의 칸 이름이라, 실제 뷰의 칸이 달라도 XML 만 고치면 된다.
 * 열 이름은 {@link ExperiencedSource} 의 칸 이름(snake_case)이다. 대소문자는 가리지 않는다(읽는 쪽이 소문자로 바꾼다).
 */
public interface ExperiencedViewQueryMapper {

    /** since: 기준일(수정일이 있으면 수정일, 없으면 등록일)이 이때이거나 그 뒤인 지원자만. 아래 일곱 조회도 그 지원자의 줄만 준다(2026-12-17). */

    List<Map<String, Object>> applicants(@Param("since") LocalDateTime since);

    List<Map<String, Object>> educations(@Param("since") LocalDateTime since);

    List<Map<String, Object>> workCareers(@Param("since") LocalDateTime since);

    List<Map<String, Object>> researchCareers(@Param("since") LocalDateTime since);

    List<Map<String, Object>> languageCerts(@Param("since") LocalDateTime since);

    List<Map<String, Object>> activities(@Param("since") LocalDateTime since);

    List<Map<String, Object>> motivations(@Param("since") LocalDateTime since);

    /** 첨부파일의 목록(원본은 {@link ExperiencedFileApiClient} 가 파일 키로 하나씩 받는다). */
    List<Map<String, Object>> attachments(@Param("since") LocalDateTime since);

    /** 면접 일정(면접 하나에 한 줄). from: 면접일이 이 날이거나 그 뒤인 것만(fromText 는 같은 날의 `YYYY-MM-DD` 글자. 면접일 칸이 글자일 때 XML 에서 쓴다). */
    List<Map<String, Object>> interviews(@Param("from") LocalDate from, @Param("fromText") String fromText);

    /** 면접 하나의 면접위원(여러 줄). 받은 면접 일정을 하나씩 돌며 그 면접 키로 부른다(2026-12-17). */
    List<Map<String, Object>> interviewers(@Param("interviewId") String interviewId);
}
