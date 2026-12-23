package com.interview.newgrad.applicant.controller;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.applicant.service.NewGradApplicantService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 지원자 파일 · 지원자(API 명세의 "관리자 신입" 장). 모두 관리자만 쓴다.
 * 경로는 채용 시즌 아래다(`/new-grad/seasons/{seasonId}/…`). 시즌 없는 경로(`/new-grad/…`)는 기본 시즌으로 처리한다(옮기는 동안만. seasonId 가 null).
 */
@RestController
@RequestMapping({ "/api/v1/new-grad", "/api/v1/new-grad/seasons/{seasonId}" })
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradApplicantController {

    private final NewGradApplicantService applicantService;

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
}
