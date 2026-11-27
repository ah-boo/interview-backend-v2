package com.interview.memo;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;

import lombok.RequiredArgsConstructor;

/** GET · PUT /api/v1/interviews/{id}/my-memo (API 명세의 "사용자와 권한 · 내 메모" 절. 제안) */
@RestController
@RequestMapping("/api/v1/interviews/{id}/my-memo")
@RequiredArgsConstructor
public class MyMemoController {

    private final MyMemoService memoService;

    @GetMapping
    public MyMemoDto get(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user) {
        return memoService.get(id, user);
    }

    @PutMapping
    public MyMemoDto save(@PathVariable Long id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return memoService.save(id, body, user);
    }
}
