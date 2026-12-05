package com.interview.newgrad;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.CurrentUser;

import lombok.RequiredArgsConstructor;

/** 면접위원 > 신입(API 명세의 "면접위원" 장. 제안): 내가 들어가는 조와 조 면접. 로그인한 사람의 사번으로 거른다. */
@RestController
@RequestMapping("/api/v1/me/new-grad")
@RequiredArgsConstructor
public class NewGradMyController {

    private final NewGradMyService service;

    @GetMapping("/groups")
    public ObjectNode groups(@AuthenticationPrincipal CurrentUser user) {
        return service.groups(user);
    }

    // ---- 시즌 · 면접 종류 · 조 코드로 가리는 경로(2026-12-05) ----

    @GetMapping("/seasons/{seasonId}/groups/{type}/{code}")
    public ObjectNode group(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @AuthenticationPrincipal CurrentUser user) {
        return service.group(seasonId, type, code, user);
    }

    @GetMapping("/seasons/{seasonId}/groups/{type}/{code}/applicants/{applicantNo}")
    public ObjectNode applicant(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @PathVariable String applicantNo, @AuthenticationPrincipal CurrentUser user) {
        return service.applicant(seasonId, type, code, applicantNo, user);
    }

    @PostMapping("/seasons/{seasonId}/groups/{type}/{code}/applicants/{applicantNo}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.regenerate(seasonId, type, code, applicantNo, body, user);
    }

    @PostMapping("/seasons/{seasonId}/groups/{type}/{code}/applicants/{applicantNo}/questions/reset")
    public ObjectNode reset(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.reset(seasonId, type, code, applicantNo, body, user);
    }

    // ---- 물었음 표시(2026-12-05. 면접위원마다 따로) ----

    @GetMapping("/seasons/{seasonId}/groups/{type}/{code}/asked")
    public ObjectNode asked(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @AuthenticationPrincipal CurrentUser user) {
        return service.asked(seasonId, type, code, user);
    }

    @PutMapping("/seasons/{seasonId}/groups/{type}/{code}/applicants/{applicantNo}/asked")
    public ObjectNode markAsked(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return service.markAsked(seasonId, type, code, applicantNo, body, user);
    }
}
