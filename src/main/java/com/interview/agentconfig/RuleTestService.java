package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.maxLen;
import static com.interview.agentconfig.Inputs.txt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.AgentClient;
import com.interview.agent.AgentException;
import com.interview.agent.dto.RuleTestDtos;
import com.interview.common.ApiException;

import lombok.RequiredArgsConstructor;

/**
 * 질문 유형의 대상 조건: 고를 수 있는 지원자 정보와 항목을 주고, 저장하기 전의 대상 조건 글을 실제 지원자 몇 명으로 판단해 본다.
 * 판단은 Agent 가 한다. 결과는 저장하지 않는다(화면이 테스트한 글만 질문 유형을 저장할 때 testedRule 로 보낸다).
 * 블라인드: Agent 로는 임시 키와, 대상 조건에서 고를 수 있는 항목의 값만 간다. 이름과 번호는 응답을 조립할 때만 쓴다.
 */
@Service
@RequiredArgsConstructor
public class RuleTestService {

    private static final String HIT = "HIT";
    private static final String MISS = "MISS";
    private static final String UNKNOWN = "UNKNOWN";
    /** Agent 로 보내는 값의 상한: 항목 하나의 값 수와 값 하나의 글자 수(에세이 · 첨부파일 같은 긴 글이 통째로 가지 않게). */
    private static final int VALUES_MAX = 20;
    private static final int VALUE_LENGTH_MAX = 500;

    private final Agents agents;
    private final List<RuleTestApplicants> applicantSources;
    private final AgentClient agentClient;
    private final AgentConfigProperties props;

    public List<AgentConfigDtos.ApplicantSourceDto> sources(String agentId) {
        return ApplicantSources.of(agents.get(agentId).getTrack());
    }

    /**
     * 트랜잭션을 걸지 않는다: Agent 호출이 느려도 DB 커넥션을 잡고 기다리지 않게(지원자 정보는 구현이 읽기 트랜잭션으로 읽어 온다).
     * body: { rule, seed(자리를 옮길 수. 0부터), extra[맨 앞에 넣을 번호. 끝자리만 적어도 된다] }.
     */
    public AgentConfigDtos.RuleTestDto test(String agentId, JsonNode body) {
        Agent agent = agents.get(agentId);
        String rule = txt(body, "rule");
        if (rule.isEmpty()) {
            throw invalid("대상 조건을 적어 주세요.");
        }
        maxLen(rule, QuestionPrepService.RULE_MAX, "대상 조건은");
        RuleTestApplicants.Loaded loaded = load(agent);
        List<RuleTestApplicants.Person> all = loaded == null ? new ArrayList<RuleTestApplicants.Person>() : loaded.people();
        if (all.isEmpty()) {
            throw ApiException.conflict("NO_APPLICANTS", "이 유형의 지원자가 아직 없어 테스트할 수 없습니다.");
        }

        // 뽑기: extra 의 번호를 맨 앞에, 그다음 seed 로 자리를 옮긴 곳부터 정해 둔 수만큼. 같은 사람은 한 번만.
        Map<String, RuleTestApplicants.Person> picked = new LinkedHashMap<String, RuleTestApplicants.Person>();
        JsonNode extra = Inputs.get(body, "extra");
        if (extra != null && extra.isArray()) {
            for (JsonNode node : extra) {
                String key = txt(node);
                if (!key.isEmpty()) {
                    RuleTestApplicants.Person hit = find(all, key);
                    if (hit == null) {
                        throw ApiException.notFound("APPLICANT_NOT_FOUND", "이 유형의 지원자 가운데 번호가 ‘" + key + "’인 사람이 없습니다.");
                    }
                    picked.put(hit.getId(), hit);
                }
            }
        }
        Long seedValue = Inputs.whole(Inputs.get(body, "seed"));
        long seed = seedValue == null ? 0 : Math.abs(seedValue.longValue());
        int start = (int) ((seed * 5) % all.size());
        for (int i = 0; i < all.size() && i < props.getRuleTestSize(); i++) {
            RuleTestApplicants.Person p = all.get((start + i) % all.size());
            if (!picked.containsKey(p.getId())) {
                picked.put(p.getId(), p);
            }
        }

        // 판단에 쓸 항목은 서버가 대상 조건 글에서 직접 읽는다. 글에 항목이 없으면 고를 수 있는 항목 전부.
        List<ApplicantSources.Token> tokens = ApplicantSources.tokens(rule, agent.getTrack());
        if (tokens.isEmpty()) {
            tokens = ApplicantSources.all(agent.getTrack());
        }
        Map<String, String> results = new HashMap<String, String>();
        Map<String, String> reasons = new HashMap<String, String>();
        Map<String, String> idByKey = new HashMap<String, String>();
        RuleTestDtos.Request request = new RuleTestDtos.Request(rule, agent.getTrack(), new ArrayList<RuleTestDtos.Applicant>());
        int no = 0;
        for (RuleTestApplicants.Person p : picked.values()) {
            List<RuleTestDtos.Value> data = new ArrayList<RuleTestDtos.Value>();
            for (ApplicantSources.Token token : tokens) {
                // 시스템 계산 값은 아직 계산하지 않는다(값이 비어 간다).
                List<String> values = token.isCalc() ? new ArrayList<String>() : cut(loaded.values(p.getId(), token.source, token.field));
                if (!values.isEmpty()) {
                    data.add(new RuleTestDtos.Value(token.sourceName, token.fieldName, values));
                }
            }
            if (data.isEmpty()) {
                results.put(p.getId(), UNKNOWN);
                reasons.put(p.getId(), "판단에 필요한 값이 비어 있음");
            } else {
                String key = String.valueOf(++no);
                idByKey.put(key, p.getId());
                request.getApplicants().add(new RuleTestDtos.Applicant(key, data));
            }
        }
        if (!request.getApplicants().isEmpty()) {
            RuleTestDtos.Response response;
            try {
                response = agentClient.ruleTest(request);
            } catch (AgentException e) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, e.getCode(), "대상 조건을 판단하지 못했습니다. 잠시 뒤에 다시 해 주세요.");
            }
            if (response != null && response.getItems() != null) {
                for (RuleTestDtos.Item item : response.getItems()) {
                    String id = item == null ? null : idByKey.get(item.getKey());
                    if (id != null && !results.containsKey(id)) {
                        results.put(id, HIT.equals(item.getResult()) ? HIT : MISS.equals(item.getResult()) ? MISS : UNKNOWN);
                        reasons.put(id, item.getReason() == null ? "" : item.getReason().trim());
                    }
                }
            }
        }
        List<AgentConfigDtos.RuleTestRow> rows = new ArrayList<AgentConfigDtos.RuleTestRow>();
        for (RuleTestApplicants.Person p : picked.values()) {
            String result = results.get(p.getId());
            rows.add(new AgentConfigDtos.RuleTestRow(p.getId(), p.getName(), result == null ? UNKNOWN : result,
                    result == null ? "판단 결과를 받지 못함" : reasons.get(p.getId())));
        }
        return new AgentConfigDtos.RuleTestDto(rows, all.size(), rule);
    }

    private RuleTestApplicants.Loaded load(Agent agent) {
        for (RuleTestApplicants source : applicantSources) {
            if (source.track() == agent.getTrack()) {
                return source.load(agent.getApplicantType());
            }
        }
        return null;
    }

    /** 번호가 같거나 그 글자로 끝나는 첫 지원자. */
    private static RuleTestApplicants.Person find(List<RuleTestApplicants.Person> all, String key) {
        for (RuleTestApplicants.Person p : all) {
            if (p.getId().equals(key)) {
                return p;
            }
        }
        for (RuleTestApplicants.Person p : all) {
            if (p.getId().endsWith(key)) {
                return p;
            }
        }
        return null;
    }

    private static List<String> cut(List<String> values) {
        List<String> out = new ArrayList<String>();
        for (String value : values) {
            if (out.size() < VALUES_MAX) {
                out.add(value.length() > VALUE_LENGTH_MAX ? value.substring(0, VALUE_LENGTH_MAX) + "…" : value);
            }
        }
        return out;
    }
}
