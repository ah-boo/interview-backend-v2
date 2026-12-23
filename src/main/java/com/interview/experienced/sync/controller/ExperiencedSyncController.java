package com.interview.experienced.sync.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.experienced.sync.service.ExperiencedSyncService;

import lombok.RequiredArgsConstructor;

/** 관리자 > 경력 > 지원자 정보 가져오기(API 명세의 "관리자 경력" 장). 모두 ADMIN 전용이다. */
@RestController
@RequestMapping("/api/v1/experienced")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ExperiencedSyncController {

    private final ExperiencedSyncService syncService;

    @GetMapping("/applicant-sync")
    public ObjectNode applicantSync() {
        return syncService.view();
    }

    @PostMapping("/applicant-sync")
    public ObjectNode runApplicantSync(@AuthenticationPrincipal CurrentUser user) {
        return syncService.sync(user.getEmployeeNo(), user.getName());
    }
}
