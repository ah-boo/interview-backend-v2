package com.interview.questionbank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.persistence.criteria.Predicate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.auth.CurrentUser;
import com.interview.candidate.CandidateService;
import com.interview.code.CodeService;
import com.interview.code.CommonCode;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.interview.Interview;
import com.interview.interview.InterviewAccess;
import com.interview.interview.InterviewType;
import com.interview.question.Question;
import com.interview.question.QuestionService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionBankService {

    private final QuestionBankRepository repository;
    private final QuestionService questionService;
    private final InterviewAccess interviewAccess;
    private final CandidateService candidateService;
    private final BankAgentSource agentSource;
    private final CodeService codeService;

    /** 질문 은행의 분야를 고르는 코드 그룹(2026-12-06. API 명세 9.5). */
    public static final String FIELD_GROUP = "QUESTION_BANK_FIELD";
    private static final int CATEGORY_MAX = 50;

    /** 분야로 고를 수 있는 값: 코드 그룹 QUESTION_BANK_FIELD 의 쓰는 코드(순서대로). */
    @Transactional(readOnly = true)
    public List<CommonCode> fields() {
        return codeService.enabledCodes(FIELD_GROUP);
    }

    /** 분야 코드 → 이름(끈 코드도 이미 저장된 질문의 이름으로 쓴다). */
    @Transactional(readOnly = true)
    public Map<String, String> fieldNames() {
        Map<String, String> names = new HashMap<String, String>();
        for (CommonCode c : codeService.codesOrEmpty(FIELD_GROUP)) {
            names.put(c.getCode(), c.getName());
        }
        return names;
    }

    public List<QuestionBankItem> search(final String jobCode, final String category, final String q, final String agentId) {
        Specification<QuestionBankItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            if (!isBlank(jobCode)) {
                predicates.add(cb.equal(root.get("jobCode"), jobCode.trim()));
            }
            if (!isBlank(category)) {
                predicates.add(cb.equal(root.get("category"), category.trim()));
            }
            if (agentId != null) {
                predicates.add(cb.equal(root.get("agentId"), agentId));
            }
            if (!isBlank(q)) {
                predicates.add(cb.like(root.<String>get("text"), "%" + q.trim() + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, Sort.by("id"));
    }

    /**
     * 브리핑·방 context 에 넘길 질문 은행(그 직무·유형 + 공통).
     * 에이전트에 단 질문 가운데 면접 유형이 없는 것(코드가 JOB · PERSONALITY 가 아닌 에이전트)은 주지 않는다(2026-11-29 검토).
     */
    public List<QuestionBankItem> usableFor(String jobCode, InterviewType type, int limit) {
        return repository.findUsable(jobCode, type, PageRequest.of(0, limit));
    }

    /** 그 에이전트(면접 종류)에 달린 질문 수. agentconfig 가 면접 종류가 쓰인 곳을 셀 때 부른다. */
    public long countOfAgent(String agentId) {
        return repository.countByAgentId(agentId);
    }

    /** 에이전트 id → 달린 질문 수. 질문이 없는 에이전트는 들어 있지 않다. */
    public Map<String, Long> countsByAgent() {
        Map<String, Long> counts = new HashMap<String, Long>();
        for (Object[] row : repository.countGroupedByAgent()) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }

    /**
     * 질문 추가. agentId 를 보내면 그 에이전트에 달고 면접 유형을 그 에이전트의 면접 종류 코드로 채운다
     * (코드가 JOB · PERSONALITY 가 아니면 null). 검사 순서: 없는 에이전트 → 꺼진 에이전트 → 빈 질문.
     * agentId 를 보내지 않으면 예전 그대로다(보낸 interviewType 을 그대로 넣는다).
     */
    @Transactional
    public QuestionBankItem add(QuestionBankDto request) {
        QuestionBankItem item = new QuestionBankItem();
        if (request.getAgentId() != null) {
            BankAgent agent = agentSource.find(request.getAgentId());
            if (agent == null) {
                throw ApiException.badRequest("BANK_AGENT", "에이전트를 골라 주세요.");
            }
            if (!agent.isUsable()) {
                throw ApiException.badRequest("BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");
            }
            if (isBlank(request.getText())) {
                throw ApiException.badRequest("BANK_TEXT", "질문을 적어 주세요.");
            }
            // 분야는 코드에서 꼭 고르고, 분류는 50자까지(2026-12-06. agentId 를 보낼 때만 본다)
            boolean field = false;
            for (CommonCode c : fields()) {
                field = field || c.getCode().equals(request.getJobCode() == null ? "" : request.getJobCode().trim());
            }
            if (!field) {
                throw ApiException.badRequest("BANK_FIELD", "분야를 골라 주세요.");
            }
            if (request.getCategory() != null && request.getCategory().trim().length() > CATEGORY_MAX) {
                throw ApiException.badRequest("BANK_CATEGORY", "분류는 50자까지 적을 수 있습니다.");
            }
            item.setAgentId(agent.getId());
            item.setInterviewType(interviewTypeOf(agent.getCode()));
        } else {
            if (isBlank(request.getText())) {
                // 예전에 @NotBlank 가 주던 응답과 같은 모양으로 답한다.
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "입력값이 올바르지 않습니다.",
                        Collections.<String, Object>singletonMap("text", "질문 내용은 필수입니다."));
            }
            item.setInterviewType(request.getInterviewType());
        }
        item.setJobCode(isBlank(request.getJobCode()) ? null : request.getJobCode().trim());
        item.setCategory(isBlank(request.getCategory()) ? null : request.getCategory().trim());
        item.setText(request.getText().trim());
        item.setSampleAnswer(request.getSampleAnswer());
        item.setCreatedAt(Times.now());
        return repository.save(item);
    }

    /**
     * 면접에서 쓴 질문(채택한 꼬리질문, 직접 추가한 질문 등)을 은행에 담는다. 그 면접에 배정된 면접관과 관리자가 할 수 있다.
     * 직무는 면접자의 지원 직무, 면접 유형은 그 면접의 유형으로 넣는다. 같은 직무에 같은 글이 이미 있으면 새로 만들지 않고 그것을 돌려준다.
     */
    @Transactional
    public QuestionBankItem saveFromQuestion(Long questionId, SaveFromQuestionRequest request, CurrentUser user) {
        Question question = questionService.get(questionId);
        Interview interview = interviewAccess.requireWritable(question.getInterviewId(), user);
        String jobCode = candidateService.get(interview.getCandidateId()).getJobCode();
        String text = request == null || isBlank(request.getText()) ? question.getText() : request.getText();
        text = text.trim();
        if (text.length() > 1000) {
            text = text.substring(0, 1000);
        }
        List<QuestionBankItem> same = repository.findByJobCodeAndText(jobCode, text);
        if (!same.isEmpty()) {
            return same.get(0);
        }
        String category = request == null || isBlank(request.getCategory()) ? question.getCategory() : request.getCategory();
        QuestionBankItem item = new QuestionBankItem();
        item.setJobCode(jobCode);
        item.setInterviewType(interview.getType());
        item.setCategory(isBlank(category) ? null : category.trim());
        item.setText(text);
        item.setCreatedAt(Times.now());
        return repository.save(item);
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw ApiException.notFound("QUESTION_BANK_NOT_FOUND", "질문을 찾을 수 없습니다.");
        }
        repository.deleteById(id);
    }

    /** 면접 종류 코드가 면접 유형(JOB, PERSONALITY)의 이름이면 그 값, 아니면 null. */
    private static InterviewType interviewTypeOf(String code) {
        for (InterviewType type : InterviewType.values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
