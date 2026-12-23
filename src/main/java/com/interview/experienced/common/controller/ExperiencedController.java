package com.interview.experienced.common.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.experienced.applicant.service.ExperiencedApplicantService;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;
import com.interview.experienced.sync.service.ExperiencedSyncService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력(API 명세의 "관리자 경력" 장). 모두 ADMIN 전용이다.
 * 지원자 정보 가져오기 · 지원자와 질문 · 첨부파일 추출 · 면접 일정 · 면접 평가(AI 리포트).
 */
@RestController
@RequestMapping("/api/v1/experienced")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ExperiencedController {

    private final ExperiencedSyncService syncService;
    private final ExperiencedApplicantService applicantService;
    private final ExperiencedScheduleService scheduleService;

    @GetMapping("/applicant-sync")
    public ObjectNode applicantSync() {
        return syncService.view();
    }

    @PostMapping("/applicant-sync")
    public ObjectNode runApplicantSync(@AuthenticationPrincipal CurrentUser user) {
        return syncService.sync(user.getEmployeeNo(), user.getName());
    }

    @GetMapping("/applicants")
    public ObjectNode applicants(@RequestParam(required = false) String q, @RequestParam(required = false) String applicantType,
            @RequestParam(required = false) String applyDeptName, @RequestParam(required = false) String briefState,
            @RequestParam(required = false) String questionState, @RequestParam(required = false) String needsCheck,
            @RequestParam(required = false) String interviewType, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return applicantService.list(q, applicantType, applyDeptName, briefState, questionState, needsCheck, interviewType, page, size);
    }

    @GetMapping("/applicants/{applicantId}")
    public ObjectNode applicant(@PathVariable String applicantId, @RequestParam(required = false) String personaId) {
        return applicantService.detail(applicantId, personaId);
    }

    /** 사전 리포트만 다시 만든다(질문은 그대로. 2026-12-09). */
    @PostMapping("/applicants/{applicantId}/pre-interview-report/regenerate")
    public ObjectNode regenerateBrief(@PathVariable String applicantId, @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerateBrief(applicantId, user);
    }

    @PostMapping("/applicants/{applicantId}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable String applicantId, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        // questionIds 가 있으면 고른 질문만(요청 안에서 만든다. 2026-12-06)
        if (!ExperiencedApplicantService.questionIds(body).isEmpty()) {
            return applicantService.regeneratePicked(applicantId, body, user);
        }
        return applicantService.regenerate(applicantId, body, user);
    }

    /** body { interviewType? }(2026-12-18): 주면 그 면접 종류만 다시 만든다(그 면접 종류의 리포트부터). 없으면 확인이 필요한 것 모두. */
    @PostMapping("/questions/regenerate-check")
    public ObjectNode regenerateCheck(@RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerateCheck(body, user);
    }

    @PostMapping("/applicants/{applicantId}/attachments/re-extract")
    public ObjectNode reextract(@PathVariable String applicantId, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return applicantService.reextract(applicantId, body, user);
    }

    @PostMapping("/attachments/re-extract-check")
    public ObjectNode reextractCheck(@AuthenticationPrincipal CurrentUser user) {
        return applicantService.reextractCheck(user);
    }

    @GetMapping("/schedule")
    public ObjectNode schedule(@RequestParam(required = false) String q, @RequestParam(required = false) String date,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return scheduleService.schedule(q, date, from, to, page, size);
    }

    @GetMapping("/reports")
    public ObjectNode reports(@RequestParam(required = false) String q, @RequestParam(required = false) String state,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return scheduleService.reports(q, state, page, size);
    }

    @GetMapping("/reports/{interviewId}")
    public ObjectNode report(@PathVariable String interviewId) {
        return scheduleService.report(interviewId);
    }
}
