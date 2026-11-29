package com.interview.briefing;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/** 시스템 관리 > 시스템 상태의 "저녁 자동 생성" 칸이 읽는다(제안. 2026-11-29). 관리자만 쓴다. */
@RestController
@RequestMapping("/api/v1/admin/night-batch")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BriefingNightController {

    private final BriefingNightBatch nightBatch;

    @GetMapping
    public ObjectNode status() {
        return nightBatch.status(Times.now());
    }
}
