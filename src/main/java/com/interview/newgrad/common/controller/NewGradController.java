package com.interview.newgrad.common.controller;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.generation.service.NewGradBriefFill;
import com.interview.newgrad.schedule.service.NewGradScheduleService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입(API 명세의 "관리자 신입" 장. 제안): 지원자 파일 · 지원자와 질문 · 면접 일정. 모두 관리자만 쓴다.
 * 경로는 채용 시즌 아래다(`/new-grad/seasons/{seasonId}/…`). 시즌 없는 경로(`/new-grad/…`)는 기본 시즌으로 처리한다(옮기는 동안만. seasonId 가 null).
 * 질문 만들기 · 예약 · 질문 엑셀도 채용 시즌마다 따로다.
 */
@RestController
@RequestMapping({ "/api/v1/new-grad", "/api/v1/new-grad/seasons/{seasonId}" })
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradController {

    private final NewGradApplicantService applicantService;
    private final NewGradScheduleService scheduleService;
    private final NewGradBriefFill briefFill;

    // ---- 지원자 파일 · 지원자와 질문 ----

    @GetMapping("/applicant-files")
    public ObjectNode applicantFiles(@PathVariable(required = false) String seasonId) {
        return applicantService.files(seasonId);
    }

    @PostMapping(value = "/applicant-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ObjectNode uploadApplicantFile(@PathVariable(required = false) String seasonId, @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "table", required = false) String table, @AuthenticationPrincipal CurrentUser user) {
        return applicantService.upload(seasonId, table, file, user);
    }

    @GetMapping("/applicants")
    public ObjectNode applicants(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String q, @RequestParam(required = false) String applicantType,
            @RequestParam(required = false) String applyDivision, @RequestParam(required = false) String jobCategory,
            @RequestParam(required = false) String majorField, @RequestParam(required = false) String briefState,
            @RequestParam(required = false) String questionState, @RequestParam(required = false) String interviewType,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return applicantService.list(seasonId, q, applicantType, applyDivision, jobCategory, majorField, briefState, questionState, interviewType, page, size);
    }

    @GetMapping("/applicants/{applicantNo}")
    public ObjectNode applicant(@PathVariable(required = false) String seasonId, @PathVariable String applicantNo,
            @RequestParam(required = false) String personaId) {
        return applicantService.detail(seasonId, applicantNo, personaId);
    }

    @PostMapping("/applicants/{applicantNo}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable(required = false) String seasonId, @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        // questionIds 가 있으면 고른 질문만(요청 안에서 만든다. 2026-12-06)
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

    // ---- 면접 일정(채용 시즌 · 면접 종류마다. interviewType 을 주지 않으면 임원면접) ----

    @GetMapping("/schedule-files")
    public ObjectNode scheduleFiles(@PathVariable(required = false) String seasonId) {
        return scheduleService.files(seasonId);
    }

    /** 일정 파일 올리기. 같은 면접 종류 · 같은 파일 종류의 파일을 여러 개("file" 을 여러 번) 함께 받아 합쳐 넣는다(2026-12-21). */
    @PostMapping(value = "/schedule-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ObjectNode uploadScheduleFile(@PathVariable(required = false) String seasonId, @RequestPart(value = "file", required = false) List<MultipartFile> file,
            @RequestParam(value = "kind", required = false) String kind, @RequestParam(value = "interviewType", required = false) String interviewType,
            @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.upload(seasonId, kind, interviewType, file, user);
    }

    @GetMapping("/schedule")
    public ObjectNode schedule(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String interviewType) {
        return scheduleService.schedule(seasonId, interviewType);
    }

    @GetMapping("/schedule/members")
    public ObjectNode scheduleMembers(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String q,
            @RequestParam(required = false) String groupCode, @RequestParam(required = false) String interviewType) {
        return scheduleService.members(seasonId, q, groupCode, interviewType);
    }

    @GetMapping("/schedule/applicants")
    public ObjectNode scheduleApplicants(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String q,
            @RequestParam(required = false) String interviewType) {
        return scheduleService.applicants(seasonId, q, interviewType);
    }

    /** 조는 면접 종류 + 조 코드로 가린다. */
    @PutMapping("/schedule/groups/{interviewType}/{code}")
    public ObjectNode saveGroup(@PathVariable(required = false) String seasonId, @PathVariable String interviewType, @PathVariable String code,
            @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.saveGroup(seasonId, interviewType, code, body, user);
    }

    /** 앞 판의 경로(면접 종류 없음): 임원면접의 조로 본다. 프런트가 새 경로로 바뀌면 없앤다. */
    @PutMapping("/schedule/groups/{code}")
    public ObjectNode saveGroup(@PathVariable(required = false) String seasonId, @PathVariable String code, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.saveGroup(seasonId, null, code, body, user);
    }

    @GetMapping("/schedule/export")
    public ObjectNode scheduleExport(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String date,
            @RequestParam(required = false) String interviewType) {
        return scheduleService.export(seasonId, date, interviewType);
    }
}
