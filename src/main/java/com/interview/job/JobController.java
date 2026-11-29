package com.interview.job;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.CurrentUser;
import com.interview.common.web.ListResponse;
import com.interview.interview.InterviewAccess;

import lombok.RequiredArgsConstructor;

/** API 명세 2.8 의 작업 조회. (JD 수정 PUT /jobs/{id} 와 뜻이 섞이지 않게 /ai-jobs 를 쓴다.) */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class JobController {

    private final AiJobService jobService;
    private final InterviewAccess interviewAccess;

    /** 작업 한 건. 그 작업의 면접에 배정된 면접관 또는 ADMIN. */
    @GetMapping("/ai-jobs/{jobId}")
    public JobDto get(@PathVariable Long jobId, @AuthenticationPrincipal CurrentUser user) {
        JobDto job = jobService.get(jobId);
        if (!user.isAdmin()) {
            interviewAccess.requireReadable(job.getInterviewId(), user);
        }
        return job;
    }

    @GetMapping("/interviews/{id}/jobs")
    public ListResponse<JobDto> listByInterview(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user) {
        interviewAccess.requireReadable(id, user);
        return ListResponse.of(jobService.listByInterview(id));
    }
}
