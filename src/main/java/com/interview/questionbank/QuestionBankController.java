package com.interview.questionbank;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.interview.auth.CurrentUser;
import com.interview.code.CommonCode;
import com.interview.common.web.ListResponse;

import lombok.RequiredArgsConstructor;

/** API 명세 2.9 질문 은행. */
@RestController
@RequestMapping("/api/v1/question-bank")
@RequiredArgsConstructor
public class QuestionBankController {

    private final QuestionBankService service;

    @GetMapping
    public ListResponse<QuestionBankDto> search(@RequestParam(required = false) String jobCode,
            @RequestParam(required = false) String category, @RequestParam(required = false) String q,
            @RequestParam(required = false) String agentId) {
        List<QuestionBankDto> items = new ArrayList<QuestionBankDto>();
        Map<String, String> names = service.fieldNames();
        for (QuestionBankItem item : service.search(jobCode, category, q, agentId)) {
            items.add(named(QuestionBankDto.from(item), names));
        }
        return ListResponse.of(items);
    }

    /** 분야로 고를 수 있는 값 { items: [{ code, name }] }(코드 그룹 QUESTION_BANK_FIELD). 로그인한 사용자 모두. */
    @GetMapping("/fields")
    public ListResponse<Map<String, String>> fields() {
        List<Map<String, String>> items = new ArrayList<Map<String, String>>();
        for (CommonCode c : service.fields()) {
            Map<String, String> o = new LinkedHashMap<String, String>();
            o.put("code", c.getCode());
            o.put("name", c.getName());
            items.add(o);
        }
        return ListResponse.of(items);
    }

    private static QuestionBankDto named(QuestionBankDto dto, Map<String, String> names) {
        String code = dto.getJobCode();
        dto.setJobName(code == null ? null : names.containsKey(code) ? names.get(code) : code);
        return dto;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public QuestionBankDto add(@Valid @RequestBody QuestionBankDto request) {
        return named(QuestionBankDto.from(service.add(request)), service.fieldNames());
    }

    /** 면접에서 쓴 질문을 은행에 담는다. 그 면접에 배정된 면접관과 관리자. */
    @PostMapping("/from-question/{questionId}")
    public QuestionBankDto saveFromQuestion(@PathVariable Long questionId,
            @Valid @RequestBody(required = false) SaveFromQuestionRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return named(QuestionBankDto.from(service.saveFromQuestion(questionId, request, user)), service.fieldNames());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
