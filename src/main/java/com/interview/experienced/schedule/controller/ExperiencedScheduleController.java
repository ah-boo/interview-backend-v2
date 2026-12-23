package com.interview.experienced.schedule.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;

import lombok.RequiredArgsConstructor;

/** 관리자 > 경력 > 면접 일정 · 면접 평가(AI 리포트)(API 명세의 "관리자 경력" 장). 모두 ADMIN 전용이다. */
@RestController
@RequestMapping("/api/v1/experienced")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ExperiencedScheduleController {

    private final ExperiencedScheduleService scheduleService;

    @GetMapping("/schedule")
    public ObjectNode schedule(@RequestParam(required = false) String q, @RequestParam(required = false) String date,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return scheduleService.schedule(q, date, from, to, page, size);
    }

    @GetMapping("/reports")
    public ObjectNode reports(@RequestParam(required = false) String q, @RequestParam(required = false) String state,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return scheduleService.reports(q, state, page, size);
    }

    @GetMapping("/reports/{interviewId}")
    public ObjectNode report(@PathVariable String interviewId) {
        return scheduleService.report(interviewId);
    }
}
