package com.interview.newgrad.generation.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.generation.service.NewGradBriefFill;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 사전 리포트 · 질문 만들기, 예약, 질문 엑셀(API 명세의 "관리자 신입" 장). 채용 시즌마다 따로다. 모두 관리자만 쓴다.
 * 경로는 채용 시즌 아래다(`/new-grad/seasons/{seasonId}/…`). 시즌 없는 경로(`/new-grad/…`)는 기본 시즌으로 처리한다(옮기는 동안만. seasonId 가 null).
 */
@RestController
@RequestMapping({ "/api/v1/new-grad", "/api/v1/new-grad/seasons/{seasonId}" })
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradQuestionController {

    private final NewGradApplicantService applicantService;
    private final NewGradBriefFill briefFill;

    @PostMapping("/applicants/{applicantNo}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable(required = false) String seasonId, @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        // questionIds 가 있으면 고른 질문만(접수만 하고 기다리지 않는다. 2026-12-09)
        if (!NewGradApplicantService.questionIds(body).isEmpty()) {
            return applicantService.regeneratePicked(seasonId, applicantNo, body, user);
        }
        return applicantService.regenerate(seasonId, applicantNo, body, user);
    }

    /** 사전 리포트만 다시 만든다(질문은 그대로. 2026-12-09). */
    @PostMapping("/applicants/{applicantNo}/pre-interview-report/regenerate")
    public ObjectNode regenerateBrief(@PathVariable(required = false) String seasonId, @PathVariable String applicantNo,
            @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerateBrief(seasonId, applicantNo, user);
    }

    /**
     * 사전 리포트가 미생성 · 실패인 지원자 모두: 사전 리포트를 만들고 이어서 질문을 다시 만든다(2026-12-16). 한 명씩 차례로 접수한다.
     * body { interviewType? }(2026-12-18): 주면 그 면접 종류의 리포트 · 질문만 만든다.
     */
    @PostMapping("/pre-interview-reports/regenerate-missing")
    public ObjectNode regenerateMissingBriefs(@PathVariable(required = false) String seasonId, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return briefFill.request(seasonId, body, user);
    }

    /** body { startAt?: "HH:mm", interviewType? }. startAt 이 없으면 지금부터 차례로 접수하고, 있으면 그 시각으로 예약한다. interviewType 을 주면 그 면접 종류만(2026-12-18). */
    @PostMapping("/questions/regenerate-check")
    public ObjectNode regenerateCheck(@PathVariable(required = false) String seasonId, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerateCheck(seasonId, body, user);
    }

    @GetMapping("/questions/regenerate-plan")
    public ObjectNode regeneratePlan(@PathVariable(required = false) String seasonId) {
        return applicantService.regenPlanView(seasonId);
    }

    @DeleteMapping("/questions/regenerate-plan")
    public org.springframework.http.ResponseEntity<Void> cancelRegeneratePlan(@PathVariable(required = false) String seasonId,
            @RequestParam(required = false) String interviewType) {
        applicantService.cancelRegenPlan(seasonId, interviewType);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @GetMapping("/questions/export")
    public ObjectNode questionExport(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String interviewTypes,
            @RequestParam(required = false) String followUps, @RequestParam(required = false) String date,
            @RequestParam(required = false) String countOnly) {
        return applicantService.questionExport(seasonId, interviewTypes, followUps, date, countOnly);
    }
}
