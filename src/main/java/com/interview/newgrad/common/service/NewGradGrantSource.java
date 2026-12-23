package com.interview.newgrad.common.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.dto.Track;
import com.interview.newgrad.common.dto.NewGradLastInterviewRow;
import com.interview.newgrad.common.mapper.NewGradGrantQueryMapper;
import com.interview.user.service.GrantSource;

import lombok.RequiredArgsConstructor;

/**
 * 신입 면접 일정에서 읽는 권한의 근거: 평가위원조에 든 면접위원(사번)과 그 조의 면접일. 구분은 신입이다.
 * 지우지 않은 채용 시즌의 조를 읽는다(두 면접 종류 모두). 시즌을 마감했는지는 보지 않는다(2026-12-23).
 * 날짜가 없는 조는 세지 않는다. 사람은 사번으로 알린다(우리 사용자 표에 없어도 된다).
 * app.new-grad.grant-source=false 면 읽지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.new-grad", name = "grant-source", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NewGradGrantSource implements GrantSource {

    private final NewGradGrantQueryMapper queryMapper;

    @Override
    @Transactional(readOnly = true)
    public List<LastInterview> lastInterviews() {
        // 사번마다 가장 늦은 면접 시각을 DB 에서 한 번에 읽는다(여러 표를 묶는 집계는 MyBatis 조회 매퍼. AGENTS.md 2.1절)
        List<LastInterview> result = new ArrayList<LastInterview>();
        for (NewGradLastInterviewRow row : queryMapper.findLastInterviews()) {
            if (row.getUserId() != null && row.getLastAt() != null) {
                result.add(new LastInterview(row.getUserId(), Track.NEW_GRAD, row.getLastAt().toLocalDate()));
            }
        }
        return result;
    }
}
