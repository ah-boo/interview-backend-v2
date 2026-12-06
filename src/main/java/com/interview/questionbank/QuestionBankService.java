package com.interview.questionbank;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.persistence.criteria.Predicate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.code.CodeService;
import com.interview.code.CommonCode;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 질문 은행(새 DB 구상 `question_bank`. `docs/db-v2/20261204/system-db.md` 3.3, API 명세 9.5).
 * 질문은 에이전트마다 둔다. 지우면 지움 표시하고, 지운 줄은 어디에도 보이지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionBankService {

    private final QuestionBankEntryRepository repository;
    private final BankAgentSource agentSource;
    private final CodeService codeService;

    /** 질문 은행의 분야를 고르는 코드 그룹(API 명세 9.5). */
    public static final String FIELD_GROUP = "QUESTION_BANK_FIELD";
    private static final int CATEGORY_MAX = 50;

    /** 분야로 고를 수 있는 값: 코드 그룹 QUESTION_BANK_FIELD 의 쓰는 코드(순서대로). */
    public List<CommonCode> fields() {
        return codeService.enabledCodes(FIELD_GROUP);
    }

    /** 분야 코드 → 이름(끈 코드도 이미 저장된 질문의 이름으로 쓴다). */
    public Map<String, String> fieldNames() {
        Map<String, String> names = new HashMap<String, String>();
        for (CommonCode c : codeService.codesOrEmpty(FIELD_GROUP)) {
            names.put(c.getCode(), c.getName());
        }
        return names;
    }

    /** 지우지 않은 질문을 조건으로 찾는다. 먼저 넣은 순서. */
    public List<QuestionBankEntry> search(final String jobCode, final String category, final String q, final String agentId) {
        Specification<QuestionBankEntry> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("deleted"), Boolean.FALSE));
            if (!isBlank(jobCode)) {
                predicates.add(cb.equal(root.get("jobField"), jobCode.trim()));
            }
            if (!isBlank(category)) {
                predicates.add(cb.equal(root.get("category"), category.trim()));
            }
            if (!isBlank(agentId)) {
                predicates.add(cb.equal(root.get("agentId"), agentId.trim()));
            }
            if (!isBlank(q)) {
                // 검색어의 % _ 는 글자 그대로 찾는다(2026-12-06 점검 L3. 전에는 q=% 가 모두를 돌려줬다)
                predicates.add(cb.like(root.<String>get("questionText"), "%" + likeLiteral(q.trim()) + "%", LIKE_ESCAPE));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, Sort.by("createdAt", "id"));
    }

    /** 면접 방 context 에 넘길 질문: 그 에이전트의 지우지 않은 질문, 먼저 넣은 순서로 limit 개까지. 에이전트가 없으면 없다. */
    public List<QuestionBankEntry> usableFor(String agentId, int limit) {
        if (agentId == null || limit <= 0) {
            return new ArrayList<QuestionBankEntry>();
        }
        return repository.findByAgentIdAndDeletedFalseOrderByCreatedAtAscIdAsc(agentId, PageRequest.of(0, limit));
    }

    /** 그 에이전트(면접 종류)의 지우지 않은 질문 수. agentconfig 가 면접 종류가 쓰인 곳을 셀 때 부른다. */
    public long countOfAgent(String agentId) {
        return repository.countByAgentIdAndDeletedFalse(agentId);
    }

    /** 에이전트 id → 지우지 않은 질문 수. 질문이 없는 에이전트는 들어 있지 않다. */
    public Map<String, Long> countsByAgent() {
        Map<String, Long> counts = new HashMap<String, Long>();
        for (Object[] row : repository.countGroupedByAgent()) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }

    /**
     * 질문 추가. 검사 순서(명세 9.5): 에이전트 없음 → 꺼진 에이전트 → 빈 질문 → 분야 → 분류 길이 → 같은 질문.
     * @param who 넣은 관리자의 사번(등록 · 수정아이디)
     */
    @Transactional
    public QuestionBankEntry add(QuestionBankDto request, String who) {
        BankAgent agent = isBlank(request.getAgentId()) ? null : agentSource.find(request.getAgentId().trim());
        if (agent == null) {
            throw ApiException.badRequest("BANK_AGENT", "에이전트를 골라 주세요.");
        }
        if (!agent.isUsable()) {
            throw ApiException.badRequest("BANK_AGENT_OFF", "면접 AI를 쓰는 에이전트만 고를 수 있습니다.");
        }
        if (isBlank(request.getText())) {
            throw ApiException.badRequest("BANK_TEXT", "질문을 적어 주세요.");
        }
        String field = request.getJobCode() == null ? "" : request.getJobCode().trim();
        boolean known = false;
        for (CommonCode c : fields()) {
            known = known || c.getCode().equals(field);
        }
        if (!known) {
            throw ApiException.badRequest("BANK_FIELD", "분야를 골라 주세요.");
        }
        String category = isBlank(request.getCategory()) ? null : request.getCategory().trim();
        if (category != null && category.length() > CATEGORY_MAX) {
            throw ApiException.badRequest("BANK_CATEGORY", "분류는 50자까지 적을 수 있습니다.");
        }
        String text = request.getText().trim();
        if (repository.existsByAgentIdAndQuestionTextAndDeletedFalse(agent.getId(), text)) {
            throw ApiException.conflict("BANK_QUESTION_EXISTS", "이 에이전트에 같은 질문이 이미 있습니다.");
        }
        QuestionBankEntry entry = new QuestionBankEntry();
        entry.setAgentId(agent.getId());
        entry.setJobField(field);
        entry.setCategory(category);
        entry.setQuestionText(text);
        entry.stamp(who, Times.now());
        return repository.save(entry);
    }

    /** 지움 표시한다. 없거나 이미 지운 질문은 404. */
    @Transactional
    public void delete(String id, String who) {
        QuestionBankEntry entry = id == null ? null : repository.findByIdAndDeletedFalse(id).orElse(null);
        if (entry == null) {
            throw ApiException.notFound("QUESTION_BANK_NOT_FOUND", "질문을 찾을 수 없습니다.");
        }
        LocalDateTime now = Times.now();
        entry.remove(who, now);
    }

    /** LIKE 의 이스케이프 글자. */
    static final char LIKE_ESCAPE = '\\';

    /** LIKE 에서 글자 그대로 찾도록 \ % _ 앞에 이스케이프 글자를 붙인다. */
    static String likeLiteral(String text) {
        StringBuilder out = new StringBuilder(text.length() + 4);
        for (char c : text.toCharArray()) {
            if (c == LIKE_ESCAPE || c == '%' || c == '_') {
                out.append(LIKE_ESCAPE);
            }
            out.append(c);
        }
        return out.toString();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
