package com.interview.experienced;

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
    public ObjectNode interview(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.interview(id, user);
    }

    @PostMapping("/interviews/{id}/questions/regenerate")
    public ObjectNode regenerate(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return service.regenerate(id, body, user);
    }

    @org.springframework.web.bind.annotation.PutMapping("/interviews/{id}/evaluation")
    public ObjectNode evaluate(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return service.evaluate(id, body, user);
    }

    @PostMapping("/interviews/{id}/questions/reset")
    public ObjectNode reset(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        return service.reset(id, user);
    }
}
