package com.interview.newgrad;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    @GetMapping("/groups/{code}")
    public ObjectNode group(@PathVariable String code, @AuthenticationPrincipal CurrentUser user) {
        return service.group(code, user);
    }

    @GetMapping("/groups/{code}/applicants/{applicantNo}")
    public ObjectNode applicant(@PathVariable String code, @PathVariable String applicantNo, @AuthenticationPrincipal CurrentUser user) {
        return service.applicant(code, applicantNo, user);
    }

    @PostMapping("/groups/{code}/applicants/{applicantNo}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable String code, @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return service.regenerate(code, applicantNo, body, user);
    }

    @PostMapping("/groups/{code}/applicants/{applicantNo}/questions/reset")
    public ObjectNode reset(@PathVariable String code, @PathVariable String applicantNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return service.reset(code, applicantNo, body, user);
    }
}
