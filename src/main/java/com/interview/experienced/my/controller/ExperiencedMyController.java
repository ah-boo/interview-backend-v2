package com.interview.experienced.my.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.experienced.my.service.ExperiencedMyService;

import lombok.RequiredArgsConstructor;

/** 면접위원 > 경력(API 명세의 "면접위원" 장. 제안): 내가 면접위원인 면접. 로그인한 사람의 사번으로 거른다. */
@RestController
@RequestMapping("/api/v1/me/experienced")
@RequiredArgsConstructor
public class ExperiencedMyController {

    private final ExperiencedMyService service;

    @GetMapping("/interviews")
    public ObjectNode interviews(@AuthenticationPrincipal CurrentUser user) {
        return service.interviews(user);
    }

    @GetMapping("/interviews/{id}")
    public ObjectNode interview(@PathVariable String id, @org.springframework.web.bind.annotation.RequestParam(required = false) String personaId,
            @AuthenticationPrincipal CurrentUser user) {
        return service.interview(id, personaId, user);
    }

    /** 면접 방에 "지금 있다"고 알리고 면접위원의 참석 · 접속 중을 받는다(API 명세 12.1. 2026-12-18). 화면이 들어올 때와 20초쯤마다 부른다. */
    @org.springframework.web.bind.annotation.PostMapping("/interviews/{id}/presence")
    public ObjectNode presence(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.presence(id, user);
    }

    /** 면접 종류 코드와 지원자 번호로 면접 키를 찾는다(API 명세 12.2. 2026-12-18. 화면 주소 /interviews/exp/{면접 종류 코드}/{지원자 번호}). */
    @GetMapping("/interview-key")
    public ObjectNode interviewKey(@org.springframework.web.bind.annotation.RequestParam(required = false) String interviewType,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String applicantId, @AuthenticationPrincipal CurrentUser user) {
        return service.interviewKey(interviewType, applicantId, user);
    }
}
