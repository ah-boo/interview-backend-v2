package com.interview.code;

import java.util.ArrayList;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.CurrentUser;
import com.interview.common.web.ListResponse;

import lombok.RequiredArgsConstructor;

/** API 명세 16장 코드 관리. 읽기(화면이 읽는 코드 전체 · 그룹 하나의 코드)는 로그인한 사용자 모두, 나머지는 관리자만. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CodeController {

    private final CodeService codeService;

    @GetMapping("/codes")
    public ListResponse<CodeDtos.ScreenGroupDto> screenCodes() {
        return ListResponse.of(codeService.screenCodes());
    }

    @GetMapping("/code-groups/{groupCode}/codes")
    public ListResponse<CodeDtos.CodeDto> codes(@PathVariable String groupCode) {
        List<CodeDtos.CodeDto> items = new ArrayList<CodeDtos.CodeDto>();
        for (CommonCode c : codeService.codes(groupCode)) {
            items.add(new CodeDtos.CodeDto(c));
        }
        return ListResponse.of(items);
    }

    @GetMapping("/admin/code-groups")
    @PreAuthorize("hasRole('ADMIN')")
    public ListResponse<CodeDtos.CodeGroupDto> groups() {
        return ListResponse.of(codeService.groups());
    }

    @PostMapping("/admin/code-groups")
    @PreAuthorize("hasRole('ADMIN')")
    public CodeDtos.CodeGroupDto addGroup(@RequestBody CodeDtos.GroupRequest request, @AuthenticationPrincipal CurrentUser user) {
        return codeService.addGroup(request, user);
    }

    @PostMapping("/admin/code-groups/{groupCode}/codes")
    @PreAuthorize("hasRole('ADMIN')")
    public CodeDtos.CodeGroupDto addCode(@PathVariable String groupCode, @RequestBody CodeDtos.CodeRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return codeService.addCode(groupCode, request, user);
    }

    @PutMapping("/admin/code-groups/{groupCode}/codes/order")
    @PreAuthorize("hasRole('ADMIN')")
    public CodeDtos.CodeGroupDto orderCodes(@PathVariable String groupCode, @RequestBody CodeDtos.OrderRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return codeService.orderCodes(groupCode, request, user);
    }

    @PatchMapping("/admin/code-groups/{groupCode}/codes/{code}")
    @PreAuthorize("hasRole('ADMIN')")
    public CodeDtos.CodeGroupDto patchCode(@PathVariable String groupCode, @PathVariable String code,
            @RequestBody CodeDtos.CodeRequest request, @AuthenticationPrincipal CurrentUser user) {
        return codeService.patchCode(groupCode, code, request, user);
    }
}
