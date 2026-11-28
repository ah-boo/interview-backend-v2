package com.interview.user;

import java.time.LocalDate;
import java.util.List;

import com.interview.recruitment.Track;

import lombok.Getter;

/**
 * 면접위원 권한의 근거: "누가 어느 구분에서 언제까지 면접을 맡았는가"를 알려 주는 곳의 교체 지점.
 * 구현이 여럿이면 {@link GrantService} 가 모두 읽어 사람 · 구분별로 가장 늦은 날을 쓴다.
 * - {@link InterviewGrantSource}: 기존 면접(IV_INTERVIEW)과 배정된 면접위원. app.grant.interview-source=true
 * - newgrad.NewGradGrantSource: 신입 평가위원조의 면접위원과 그 조의 면접일. app.new-grad.grant-source=true
 * - 새 목업의 경력 면접 일정은 아직 이 백엔드에 저장하지 않는다. 생기면 이 인터페이스의 구현(새 클래스 + 설정값)을 더한다.
 *   일정에만 있고 사용자로는 없는 사람을 사용자로 더하는 일은 일정을 받는 쪽이 먼저 한다(여기서는 사용자 id 로만 가리킨다).
 */
public interface GrantSource {

    /** 사람 · 구분마다 한 줄. 같은 사람 · 구분이 여러 줄이어도 된다(가장 늦은 날을 쓴다). */
    List<LastInterview> lastInterviews();

    /** 면접위원(사용자 id)이 그 구분에서 맡은 마지막 면접일. */
    @Getter
    class LastInterview {

        private final Long userId;
        private final Track track;
        private final LocalDate lastDate;

        public LastInterview(Long userId, Track track, LocalDate lastDate) {
            this.userId = userId;
            this.track = track;
            this.lastDate = lastDate;
        }
    }
}
