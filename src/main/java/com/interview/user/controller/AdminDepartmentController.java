package com.interview.user.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.dto.CurrentUser;
import com.interview.common.web.ListResponse;
import com.interview.user.service.AdminUserService;

import lombok.RequiredArgsConstructor;

/** 시스템 관리 > 사용자와 권한 > 부서(API 명세 8장. 2026-12-06): 부서 찾기, 관리자 부서 빼기. 부서 추가는 POST /admin/users 의 departmentCode. 관리자만. */
@RestController
@RequestMapping("/api/v1/admin/departments")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDepartmentController {

    private final AdminUserService adminUserService;

    @GetMapping
    public ListResponse<Map<String, Object>> search(@RequestParam(required = false) String q) {
        return ListResponse.of(adminUserService.departments(q));
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Void> remove(@PathVariable String code, @AuthenticationPrincipal CurrentUser user) {
        adminUserService.removeDepartment(code, user);
        return ResponseEntity.noContent().build();
    }
}
