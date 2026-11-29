package com.interview.briefing;

import java.util.Collections;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.CurrentUser;
import com.interview.interview.InterviewAccess;
import com.interview.report.ReportService;

import lombok.RequiredArgsConstructor;

/** API 명세 2.6 의 사전 리포트(브리핑). */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BriefingController {

    private final BriefingService briefingService;
    private final ReportService reportService;
    private final InterviewAccess interviewAccess;

    /**
     * 배정된 면접관 또는 ADMIN. previousRoundChecks(같은 면접자의 바로 앞 차수 보고서에서 옮긴 확인 항목)는
     * 앞 차수에 배정되지 않은 면접관에게도 그대로 준다.
     */
    @GetMapping("/interviews/{id}/briefing")
    public BriefingDto get(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user) {
        interviewAccess.requireReadable(id, user);
        return briefingService.get(id, reportService.previousRoundChecks(id));
    }

    @PostMapping("/interviews/{id}/briefing/generate")
    public ResponseEntity<Map<String, Object>> generate(@PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body, @AuthenticationPrincipal CurrentUser user) {
        // target: ALL(기본) | SUMMARY(요약만) | QUESTIONS(질문만)
        BriefingTarget target = BriefingTarget.parse(body == null ? null : body.get("target"));
        Long jobId = briefingService.requestGenerate(id, user, target).getId();
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Collections.<String, Object>singletonMap("jobId", jobId));
    }
}
