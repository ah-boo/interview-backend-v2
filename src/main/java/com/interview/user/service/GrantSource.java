package com.interview.user.service;

import java.time.LocalDate;
import java.util.List;

import com.interview.agentconfig.dto.Track;

import lombok.Getter;

/**
 * 면접위원 권한의 근거: "누가 어느 구분에서 언제까지 면접을 맡았는가"를 알려 주는 곳의 교체 지점.
 * 구현이 여럿이면 {@link GrantService} 가 모두 읽어 사람 · 구분별로 가장 늦은 날을 쓴다(구분마다 권한 줄 하나. {@link PermissionService}).
 * - newgrad.common.service.NewGradGrantSource: 신입 평가위원조의 면접위원과 그 조의 면접일. app.new-grad.grant-source=true
 * - experienced.common.service.ExperiencedGrantSource: 경력 면접 일정의 면접위원과 면접일. app.experienced.grant-source=true
 * 사람은 사번으로 가리킨다(우리 사용자 표에 없어도 된다).
 */
public interface GrantSource {

    /** 사람 · 구분마다 한 줄. 같은 사람 · 구분이 여러 줄이어도 된다(가장 늦은 날을 쓴다). */
    List<LastInterview> lastInterviews();

    /** 면접위원(사번)이 그 구분에서 맡은 마지막 면접일. */
    @Getter
    class LastInterview {

        private final String employeeNo;
        private final Track track;
        private final LocalDate lastDate;

        public LastInterview(String employeeNo, Track track, LocalDate lastDate) {
            this.employeeNo = employeeNo;
            this.track = track;
            this.lastDate = lastDate;
        }
    }
}
