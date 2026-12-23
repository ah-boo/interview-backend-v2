package com.interview.systemstatus.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.interview.systemstatus.dto.AiModelDtos;
import com.interview.systemstatus.service.AiModelService;

import lombok.RequiredArgsConstructor;

/** 시스템 관리 > AI 모델(보기 전용. API 명세 13장, 제안). 관리자만 쓴다. */
@RestController
@RequestMapping("/api/v1/admin/models")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AiModelController {

    private final AiModelService aiModelService;

    @GetMapping
    public AiModelDtos.Models models() {
        return aiModelService.models();
    }
}
