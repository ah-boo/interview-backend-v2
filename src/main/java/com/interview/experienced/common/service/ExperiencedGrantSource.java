package com.interview.experienced.common.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.dto.Track;
import com.interview.experienced.common.dto.ExpLastInterviewRow;
import com.interview.experienced.common.mapper.ExperiencedGrantQueryMapper;
import com.interview.user.service.GrantSource;

/**
 * 경력 면접 일정에서 읽는 권한의 근거: 면접 일정의 면접위원(사번)과 그 면접의 날짜. 구분은 경력이다(2026-12-06. 옛 면접 배정 표 대신).
 * 지우지 않은 일정만 읽는다. 날짜가 없는 일정은 세지 않는다. 사람은 사번으로 알린다(우리 사용자 표에 없어도 된다).
 * app.experienced.grant-source=false 면 읽지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "grant-source", havingValue = "true", matchIfMissing = true)
public class ExperiencedGrantSource implements GrantSource {

    private final ExperiencedGrantQueryMapper queryMapper;

    public ExperiencedGrantSource(ExperiencedGrantQueryMapper queryMapper) {
        this.queryMapper = queryMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<LastInterview> lastInterviews() {
        // 사번마다 가장 늦은 면접 시각을 DB 에서 한 번에 읽는다(여러 표를 묶는 집계는 MyBatis 조회 매퍼. AGENTS.md 2.1절)
        List<LastInterview> result = new ArrayList<LastInterview>();
        for (ExpLastInterviewRow row : queryMapper.findLastInterviews()) {
            if (row.getUserId() != null && row.getLastAt() != null) {
                result.add(new LastInterview(row.getUserId(), Track.EXPERIENCED, row.getLastAt().toLocalDate()));
            }
        }
        return result;
    }
}
