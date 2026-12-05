package com.interview.agentconfig;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.web.ListResponse;

import lombok.RequiredArgsConstructor;

/**
 * 에이전트 관리(API 명세의 "에이전트 관리" 절. 제안). 에이전트 = 면접 종류 하나. 모두 관리자만 쓴다.
 * 요청 본문은 JsonNode 로 받아 서비스에서 검사한다({@link Inputs}).
 */
@RestController
@RequestMapping("/api/v1/agents")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AgentConfigController {

    private final AgentConfigService agentConfigService;
    private final QuestionPrepService prepService;
    private final FollowUpSettingService followUpService;
    private final ReportSettingService reportService;
    private final RuleTestService ruleTestService;

    @GetMapping
    public ListResponse<AgentConfigDtos.AgentDto> list() {
        return ListResponse.of(agentConfigService.list());
    }

    @GetMapping("/{id}")
    public AgentConfigDtos.AgentDto get(@PathVariable String id) {
        return agentConfigService.get(id);
    }

    @PostMapping
    public AgentConfigDtos.AgentDto create(@RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return agentConfigService.create(body, user);
    }

    @PatchMapping("/{id}")
    public AgentConfigDtos.AgentDto patch(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return agentConfigService.patch(id, body, user);
    }

    @DeleteMapping("/{id}")
    public AgentConfigDtos.Ok delete(@PathVariable String id, @AuthenticationPrincipal CurrentUser user) {
        agentConfigService.delete(id, user);
        return new AgentConfigDtos.Ok();
    }

    // ---- 질문 준비 ----

    @GetMapping("/{id}/question-types")
    public AgentConfigDtos.PrepDto questionTypes(@PathVariable String id) {
        return prepService.get(id);
    }

    @PutMapping("/{id}/question-ban")
    public AgentConfigDtos.PrepDto saveQuestionBan(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return prepService.saveBan(id, body, user);
    }

    @PutMapping("/{id}/question-setting")
    public AgentConfigDtos.PrepDto saveQuestionSetting(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return prepService.saveSetting(id, body, user);
    }

    @PostMapping("/{id}/question-types")
    public AgentConfigDtos.QuestionTypeDto addQuestionType(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return prepService.addType(id, body, user);
    }

    @PostMapping("/{id}/question-types/order")
    public AgentConfigDtos.PrepDto orderQuestionTypes(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return prepService.order(id, body, user);
    }

    /** 대상 조건에서 고를 수 있는 지원자 정보와 항목. */
    @GetMapping("/{id}/applicant-sources")
    public ListResponse<AgentConfigDtos.ApplicantSourceDto> applicantSources(@PathVariable String id) {
        return ListResponse.of(ruleTestService.sources(id));
    }

    /** 저장하기 전의 대상 조건 글을 실제 지원자 몇 명으로 판단해 본다. */
    @PostMapping("/{id}/question-types/test")
    public AgentConfigDtos.RuleTestDto testQuestionRule(@PathVariable String id, @RequestBody(required = false) JsonNode body) {
        return ruleTestService.test(id, body);
    }

    @GetMapping("/{id}/question-types/importable")
    public AgentConfigDtos.ImportableDto importableQuestionTypes(@PathVariable String id) {
        return prepService.importable(id);
    }

    @PostMapping("/{id}/question-types/import")
    public AgentConfigDtos.ImportDto importQuestionTypes(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return prepService.importTypes(id, body, user);
    }

    @PutMapping("/{id}/question-types/{questionTypeId}")
    public AgentConfigDtos.QuestionTypeDto saveQuestionType(@PathVariable String id, @PathVariable String questionTypeId,
            @RequestBody(required = false) JsonNode body, @AuthenticationPrincipal CurrentUser user) {
        return prepService.updateType(id, questionTypeId, body, user);
    }

    @DeleteMapping("/{id}/question-types/{questionTypeId}")
    public ResponseEntity<Void> deleteQuestionType(@PathVariable String id, @PathVariable String questionTypeId,
            @AuthenticationPrincipal CurrentUser user) {
        prepService.deleteType(id, questionTypeId, user);
        return ResponseEntity.noContent().build();
    }

    // ---- 꼬리 질문 추천 ----

    @GetMapping("/{id}/follow-up")
    public AgentConfigDtos.FollowUpDto followUp(@PathVariable String id) {
        return followUpService.get(id);
    }

    @GetMapping("/{id}/follow-up/default")
    public AgentConfigDtos.FollowUpDefaultDto followUpDefault(@PathVariable String id) {
        return followUpService.defaults(id);
    }

    @PutMapping("/{id}/follow-up")
    public AgentConfigDtos.FollowUpDto saveFollowUp(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return followUpService.save(id, body, user);
    }

    @PostMapping("/{id}/follow-up/test")
    public ListResponse<String> testFollowUp(@PathVariable String id, @RequestBody(required = false) JsonNode body) {
        return ListResponse.of(followUpService.test(id, body));
    }

    // ---- 리포트 작성 ----

    @GetMapping("/{id}/report")
    public AgentConfigDtos.ReportDto report(@PathVariable String id) {
        return reportService.get(id);
    }

    @GetMapping("/{id}/report/default")
    public AgentConfigDtos.ReportDefaultDto reportDefault(@PathVariable String id) {
        return reportService.defaults(id);
    }

    @PutMapping("/{id}/report")
    public AgentConfigDtos.ReportDto saveReport(@PathVariable String id, @RequestBody(required = false) JsonNode body,
            @AuthenticationPrincipal CurrentUser user) {
        return reportService.save(id, body, user);
    }
}
