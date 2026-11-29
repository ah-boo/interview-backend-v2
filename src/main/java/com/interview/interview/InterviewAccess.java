package com.interview.interview;

import java.util.HashSet;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;

import lombok.RequiredArgsConstructor;

/**
 * 면접 단위 권한 규칙: 면접관은 자신이 배정된 면접의 방·평가·질문만 읽고 쓸 수 있다. ADMIN 은 전부.
 * 쓰기 엔드포인트의 서비스는 처음에 requireWritable 을, 조회 엔드포인트는 requireReadable 을 부른다.
 * 면접자 조회는 그 면접자의 면접 가운데 하나에라도 배정돼 있으면 된다(requireCandidateReadable).
 * 서버 안에서 다른 기능이 읽을 때(AI 작업, 메일, /me/** 의 조립)는 이 검사를 거치지 않는다.
 */
@Component
@RequiredArgsConstructor
public class InterviewAccess {

    private final InterviewRepository interviewRepository;
    private final InterviewAssigneeRepository assigneeRepository;

    public Interview requireExisting(Long interviewId) {
        return interviewRepository.findById(interviewId)
                .orElseThrow(() -> ApiException.notFound("INTERVIEW_NOT_FOUND", "면접을 찾을 수 없습니다."));
    }

    public Interview requireWritable(Long interviewId, CurrentUser user) {
        Interview interview = requireExisting(interviewId);
        if (!user.isAdmin() && !assigneeRepository.existsByInterviewIdAndUserId(interviewId, user.getId())) {
            throw ApiException.forbidden("배정된 면접이 아닙니다.");
        }
        return interview;
    }

    /** 조회: 없는 면접이면 404, 배정되지 않은 면접관이면 403. */
    public Interview requireReadable(Long interviewId, CurrentUser user) {
        Interview interview = requireExisting(interviewId);
        if (!user.isAdmin() && !assigneeRepository.existsByInterviewIdAndUserId(interviewId, user.getId())) {
            throw ApiException.forbidden("배정된 면접이 아닙니다.");
        }
        return interview;
    }

    /** 면접자 조회: 그 면접자의 면접 가운데 하나에라도 배정된 면접관과 ADMIN. 면접자가 있는지는 부르는 쪽이 먼저 본다. */
    public void requireCandidateReadable(Long candidateId, CurrentUser user) {
        if (!user.isAdmin() && assigneeRepository.countByUserIdAndCandidateId(user.getId(), candidateId) == 0) {
            throw ApiException.forbidden("배정된 면접의 면접자가 아닙니다.");
        }
    }

    /** 한 채용에서 이 사용자가 면접 하나에라도 배정된 면접자의 id(면접자 목록을 면접관의 것으로 좁힐 때 쓴다). */
    public Set<Long> assignedCandidateIds(Long recruitmentId, Long userId) {
        return new HashSet<Long>(assigneeRepository.findCandidateIdsByUserIdAndRecruitmentId(userId, recruitmentId));
    }

    public boolean isAssigned(Long interviewId, Long userId) {
        return assigneeRepository.existsByInterviewIdAndUserId(interviewId, userId);
    }
}
