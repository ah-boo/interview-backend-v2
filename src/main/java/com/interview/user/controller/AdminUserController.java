package com.interview.user.controller;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.web.ListResponse;
import com.interview.user.dto.UserView;
import com.interview.user.service.AdminUserService;

import lombok.RequiredArgsConstructor;

/** 시스템 관리 > 사용자와 권한(API 명세의 "사용자와 권한 · 내 메모" 절. 제안). 모두 관리자만 쓴다. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    public ListResponse<Object> list(@AuthenticationPrincipal CurrentUser user) {
        return ListResponse.of(adminUserService.list(user));
    }

    @GetMapping("/lookup")
    public Map<String, Object> lookup(@RequestParam(required = false) String employeeNo) {
        return adminUserService.lookup(employeeNo);
    }

    @PostMapping
    public Object add(@RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return adminUserService.add(body, user);
    }

    @PatchMapping("/{employeeNo}")
    public UserView changeRole(@PathVariable String employeeNo, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return adminUserService.changeRole(employeeNo, body, user);
    }
}
