package com.interview.newgrad;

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

import lombok.RequiredArgsConstructor;

/** 관리자 > 신입(API 명세의 "관리자 신입" 장. 제안): 지원자 파일 · 지원자와 질문 · 면접 일정. 모두 관리자만 쓴다. */
@RestController
@RequestMapping("/api/v1/new-grad")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradController {

    private final NewGradApplicantService applicantService;
    private final NewGradScheduleService scheduleService;

    // ---- 지원자 파일 · 지원자와 질문 ----

    @GetMapping("/applicant-files")
    public ObjectNode applicantFiles() {
        return applicantService.files();
    }

    @PostMapping(value = "/applicant-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ObjectNode uploadApplicantFile(@RequestPart(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "table", required = false) String table,
            @RequestParam(value = "applicantType", required = false) String applicantType, @AuthenticationPrincipal CurrentUser user) {
        return applicantService.upload(table, applicantType, file, user);
    }

    @GetMapping("/applicants")
    public ObjectNode applicants(@RequestParam(required = false) String q, @RequestParam(required = false) String applicantType,
            @RequestParam(required = false) String questionState, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return applicantService.list(q, applicantType, questionState, page, size);
    }

    @GetMapping("/applicants/{applicantNo}")
    public ObjectNode applicant(@PathVariable String applicantNo) {
        return applicantService.detail(applicantNo);
    }

    @PostMapping("/applicants/{applicantNo}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable String applicantNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerate(applicantNo, body, user);
    }

    /** body { startAt?: "HH:mm" }. startAt 이 없으면 지금 모두 접수하고, 있으면 그 시각으로 예약한다. */
    @PostMapping("/questions/regenerate-check")
    public ObjectNode regenerateCheck(@RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return applicantService.regenerateCheck(body, user);
    }

    @GetMapping("/questions/regenerate-plan")
    public ObjectNode regeneratePlan() {
        return applicantService.regenPlanView();
    }

    @DeleteMapping("/questions/regenerate-plan")
    public org.springframework.http.ResponseEntity<Void> cancelRegeneratePlan() {
        applicantService.cancelRegenPlan();
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @GetMapping("/questions/export")
    public ObjectNode questionExport(@RequestParam(required = false) String interviewTypes,
            @RequestParam(required = false) String followUps, @RequestParam(required = false) String date,
            @RequestParam(required = false) String countOnly) {
        return applicantService.questionExport(interviewTypes, followUps, date, countOnly);
    }

    // ---- 면접 일정 ----

    @GetMapping("/schedule-files")
    public ObjectNode scheduleFiles() {
        return scheduleService.files();
    }

    @PostMapping(value = "/schedule-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ObjectNode uploadScheduleFile(@RequestPart(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "kind", required = false) String kind,
            @RequestParam(value = "applicantType", required = false) String applicantType, @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.upload(kind, applicantType, file, user);
    }

    @GetMapping("/schedule")
    public ObjectNode schedule() {
        return scheduleService.schedule();
    }

    @GetMapping("/schedule/members")
    public ObjectNode scheduleMembers(@RequestParam(required = false) String q, @RequestParam(required = false) String groupCode) {
        return scheduleService.members(q, groupCode);
    }

    @GetMapping("/schedule/applicants")
    public ObjectNode scheduleApplicants(@RequestParam(required = false) String q) {
        return scheduleService.applicants(q);
    }

    @PutMapping("/schedule/groups/{code}")
    public ObjectNode saveGroup(@PathVariable String code, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.saveGroup(code, body, user);
    }

    @GetMapping("/schedule/export")
    public ObjectNode scheduleExport(@RequestParam(required = false) String date) {
        return scheduleService.export(date);
    }
}
