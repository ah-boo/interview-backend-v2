package com.interview.newgrad.schedule.controller;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.newgrad.schedule.service.NewGradScheduleService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 면접 일정(API 명세의 "관리자 신입" 장). 채용 시즌 · 면접 종류마다이고, interviewType 을 주지 않으면 임원면접이다. 모두 관리자만 쓴다.
 * 경로는 채용 시즌 아래다(`/new-grad/seasons/{seasonId}/…`). 시즌 없는 경로(`/new-grad/…`)는 기본 시즌으로 처리한다(옮기는 동안만. seasonId 가 null).
 */
@RestController
@RequestMapping({ "/api/v1/new-grad", "/api/v1/new-grad/seasons/{seasonId}" })
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class NewGradScheduleController {

    private final NewGradScheduleService scheduleService;

    @GetMapping("/schedule-files")
    public ObjectNode scheduleFiles(@PathVariable(required = false) String seasonId) {
        return scheduleService.files(seasonId);
    }

    /** 일정 파일 올리기. 같은 면접 종류 · 같은 파일 종류의 파일을 여러 개("file" 을 여러 번) 함께 받아 합쳐 넣는다(2026-12-21). */
    @PostMapping(value = "/schedule-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ObjectNode uploadScheduleFile(@PathVariable(required = false) String seasonId, @RequestPart(value = "file", required = false) List<MultipartFile> file,
            @RequestParam(value = "kind", required = false) String kind, @RequestParam(value = "interviewType", required = false) String interviewType,
            @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.upload(seasonId, kind, interviewType, file, user);
    }

    @GetMapping("/schedule")
    public ObjectNode schedule(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String interviewType) {
        return scheduleService.schedule(seasonId, interviewType);
    }

    @GetMapping("/schedule/members")
    public ObjectNode scheduleMembers(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String q,
            @RequestParam(required = false) String groupCode, @RequestParam(required = false) String interviewType) {
        return scheduleService.members(seasonId, q, groupCode, interviewType);
    }

    @GetMapping("/schedule/applicants")
    public ObjectNode scheduleApplicants(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String q,
            @RequestParam(required = false) String interviewType) {
        return scheduleService.applicants(seasonId, q, interviewType);
    }

    /** 조는 면접 종류 + 조 코드로 가린다. */
    @PutMapping("/schedule/groups/{interviewType}/{code}")
    public ObjectNode saveGroup(@PathVariable(required = false) String seasonId, @PathVariable String interviewType, @PathVariable String code,
            @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.saveGroup(seasonId, interviewType, code, body, user);
    }

    /** 앞 판의 경로(면접 종류 없음): 임원면접의 조로 본다. 프런트가 새 경로로 바뀌면 없앤다. */
    @PutMapping("/schedule/groups/{code}")
    public ObjectNode saveGroup(@PathVariable(required = false) String seasonId, @PathVariable String code, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return scheduleService.saveGroup(seasonId, null, code, body, user);
    }

    @GetMapping("/schedule/export")
    public ObjectNode scheduleExport(@PathVariable(required = false) String seasonId, @RequestParam(required = false) String date,
            @RequestParam(required = false) String interviewType) {
        return scheduleService.export(seasonId, date, interviewType);
    }
}
