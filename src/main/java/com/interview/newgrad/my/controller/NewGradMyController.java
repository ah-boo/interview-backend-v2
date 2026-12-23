package com.interview.newgrad.my.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.my.service.NewGradMyService;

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

    /** 조 면접 화면에 들어왔다: 면접일이면 내 참석을 남긴다(2026-12-17). */
    @PostMapping("/seasons/{seasonId}/groups/{type}/{code}/enter")
    public ResponseEntity<Void> enter(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @AuthenticationPrincipal CurrentUser user) {
        service.enter(seasonId, type, code, user);
        return ResponseEntity.noContent().build();
    }

    /** 조 면접 화면에 "지금 있다"고 알리고 그 조 면접위원의 참석 · 접속 중을 받는다(API 명세 12.1. 2026-12-18). 화면이 들어올 때와 20초쯤마다 부른다. */
    @PostMapping("/seasons/{seasonId}/groups/{type}/{code}/presence")
    public ObjectNode presence(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @AuthenticationPrincipal CurrentUser user) {
        return service.presence(seasonId, type, code, user);
    }

    @GetMapping("/seasons/{seasonId}/groups/{type}/{code}/applicants/{applicantNo}")
    public ObjectNode applicant(@PathVariable String seasonId, @PathVariable String type, @PathVariable String code,
            @PathVariable String applicantNo, @RequestParam(required = false) String personaId, @AuthenticationPrincipal CurrentUser user) {
        return service.applicant(seasonId, type, code, applicantNo, personaId, user);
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
