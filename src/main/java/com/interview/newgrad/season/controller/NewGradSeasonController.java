package com.interview.newgrad.season.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.applicant.controller.NewGradApplicantController;
import com.interview.newgrad.schedule.controller.NewGradScheduleController;
import com.interview.newgrad.season.service.NewGradSeasonService;

import lombok.RequiredArgsConstructor;

/** 관리자 > 신입 > 채용 시즌(API 명세 10.4). 관리자만 쓴다. 시즌 안의 지원자 · 일정 경로는 {@link NewGradApplicantController} · {@link NewGradScheduleController} 에 있다. */
@RestController
@RequestMapping("/api/v1/new-grad/seasons")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradSeasonController {

    private final NewGradSeasonService service;

    @GetMapping
    public ObjectNode list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ObjectNode create(@RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.create(body, user);
    }

    @GetMapping("/{seasonId}")
    public ObjectNode get(@PathVariable String seasonId) {
        return service.get(seasonId);
    }

    @PostMapping("/{seasonId}/close")
    public ObjectNode close(@PathVariable String seasonId, @AuthenticationPrincipal CurrentUser user) {
        return service.close(seasonId, user);
    }

    @DeleteMapping("/{seasonId}")
    public ObjectNode delete(@PathVariable String seasonId, @AuthenticationPrincipal CurrentUser user) {
        return service.delete(seasonId, user);
    }
}
