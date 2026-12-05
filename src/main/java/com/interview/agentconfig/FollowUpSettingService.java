package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.emptyToNull;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.maxLen;
import static com.interview.agentconfig.Inputs.nullToEmpty;
import static com.interview.agentconfig.Inputs.txt;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.AgentClient;
import com.interview.agent.AgentException;
import com.interview.agent.dto.FollowUpTestDtos;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 꼬리 질문 추천: 면접 중 지원자의 답변을 듣고 AI 가 실시간 꼬리 질문을 만들 때 따르는 지침.
 * 에이전트마다 한 줄이 반드시 있다(에이전트를 만들 때 기본값 {@link AgentConfigDefaults} 이나 복사한 값으로 채운다).
 * 서버가 기본값으로 채우고 사람이 저장한 적 없는 줄은 응답의 updatedAt · updatedBy 가 null 이다.
 */
@Service
@RequiredArgsConstructor
public class FollowUpSettingService {

    /** 지침(CLOB)의 글자 수 상한. DB 는 막지 않으므로 여기서 막는다. */
    private static final int GUIDE_MAX = 4000;
    /** 금지 질문 칸의 길이. */
    private static final int BAN_MAX = 1000;

    private final Agents agents;
    private final FollowUpSettingRepository repository;
    private final AgentClient agentClient;
    private final AgentConfigProperties props;

    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDto get(String agentId) {
        return dto(setting(agents.get(agentId).getId()));
    }

    /**
     * 면접 한 건에 맞는 에이전트의 꼬리 질문 설정. 방 정보(context)를 만들 때 부른다.
     * 구분 · 유형 코드 · 면접 종류 코드로 에이전트를 찾고, 맞는 것이 없으면 null.
     */
    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDto findFor(Track track, String typeCode, String kindCode) {
        Agent agent = agents.find(track, typeCode, kindCode);
        return agent == null ? null : dto(setting(agent.getId()));
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDefaultDto defaults(String agentId) {
        return defaults(agents.get(agentId).getTrack());
    }

    @Transactional
    public AgentConfigDtos.FollowUpDto save(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        String prompt = txt(body, "prompt");
        if (prompt.isEmpty()) {
            throw invalid("AI에게 주는 지침을 적어 주세요.");
        }
        maxLen(prompt, GUIDE_MAX, "AI에게 주는 지침은");
        maxLen(txt(body, "ban"), BAN_MAX, "금지 질문은");
        FollowUpSetting setting = setting(agent.getId());
        setting.setPrompt(prompt);
        setting.setCount(count(Inputs.get(body, "count")));
        setting.setUsePersonaTone(Boolean.valueOf(!Boolean.FALSE.equals(Inputs.bool(body, "usePersonaTone"))));
        setting.setBan(emptyToNull(txt(body, "ban")));
        setting.touch(Agents.who(user), Times.now());
        return dto(setting);
    }

    /**
     * 저장하기 전의 값으로 꼬리 질문을 만들어 본다. 글은 Agent 가 만든다.
     * 트랜잭션을 걸지 않는다: Agent 호출이 느려도 DB 커넥션을 잡고 기다리지 않게.
     * Agent 로는 샘플 답변과 지침만 간다. 지원자 정보는 넣지 않는다.
     */
    public List<String> test(String agentId, JsonNode body) {
        Agent agent = agents.get(agentId);
        if (!agent.isLiveEnabled()) {
            throw ApiException.conflict("LIVE_DISABLED", "면접 AI를 쓰지 않는 에이전트는 실시간 꼬리 질문이 없어 테스트할 수 없습니다.");
        }
        String answer = txt(body, "answer");
        if (answer.isEmpty()) {
            throw invalid("샘플 답변을 적어 주세요.");
        }
        JsonNode setting = Inputs.get(body, "setting");
        // 저장할 때와 같은 상한. 저장하지 않는 글도 Agent 로 가므로 같이 막는다.
        maxLen(txt(setting, "prompt"), GUIDE_MAX, "AI에게 주는 지침은");
        maxLen(txt(setting, "ban"), BAN_MAX, "금지 질문은");
        int count = count(Inputs.get(setting, "count"));
        FollowUpTestDtos.Request request = new FollowUpTestDtos.Request(answer, txt(setting, "prompt"), count, txt(setting, "ban"),
                agent.getTrack(), agent.getName());
        FollowUpTestDtos.Response response;
        try {
            response = agentClient.followUpTest(request);
        } catch (AgentException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, e.getCode(), "꼬리 질문을 만들지 못했습니다. 잠시 뒤에 다시 해 주세요.");
        }
        List<String> items = new ArrayList<String>();
        if (response != null && response.getItems() != null) {
            for (String item : response.getItems()) {
                if (item != null && items.size() < count) {
                    items.add(item);
                }
            }
        }
        return items;
    }

    /**
     * 새 에이전트의 꼬리 질문 추천 줄을 만든다. from 이 있으면 그 에이전트의 지금 값을 복사하고(저장한 사람은 복사한 관리자),
     * 없으면 기본값으로 채운다(등록아이디 SYSTEM = 저장한 적 없음).
     */
    @Transactional
    public void createFor(Agent to, Agent from, CurrentUser user) {
        FollowUpSetting setting = new FollowUpSetting();
        setting.setAgentId(to.getId());
        if (from == null) {
            AgentConfigDtos.FollowUpDefaultDto d = defaults(to.getTrack());
            setting.setPrompt(d.getPrompt());
            setting.setCount(d.getCount());
            setting.setUsePersonaTone(Boolean.valueOf(d.isUsePersonaTone()));
            setting.setBan(emptyToNull(d.getBan()));
            setting.stamp(AuditedRow.SYSTEM, Times.now());
        } else {
            FollowUpSetting source = setting(from.getId());
            setting.setPrompt(source.getPrompt());
            setting.setCount(source.getCount());
            setting.setUsePersonaTone(Boolean.valueOf(source.isUsePersonaTone()));
            setting.setBan(source.getBan());
            setting.stamp(Agents.who(user), Times.now());
        }
        repository.save(setting);
    }

    /** 에이전트를 지울 때 그 줄을 지움 표시한다. */
    @Transactional
    public void removeOf(String agentId, String who, LocalDateTime now) {
        setting(agentId).remove(who, now);
    }

    private FollowUpSetting setting(String agentId) {
        FollowUpSetting setting = repository.findById(agentId).orElse(null);
        if (setting == null) {
            throw new IllegalStateException("에이전트 " + agentId + " 의 꼬리 질문 추천 줄이 없습니다.");
        }
        return setting;
    }

    private AgentConfigDtos.FollowUpDefaultDto defaults(Track track) {
        return new AgentConfigDtos.FollowUpDefaultDto(AgentConfigDefaults.FOLLOW_UP_PROMPT,
                props.getFollowUpCount().getDefaultValue(), AgentConfigDefaults.FOLLOW_UP_USE_PERSONA_TONE,
                AgentConfigDefaults.followUpBan(track));
    }

    /** 개수를 범위 안으로 맞춘다. 숫자가 아니거나 0 이면 가장 작은 값. */
    private int count(JsonNode node) {
        AgentConfigProperties.Range range = props.getFollowUpCount();
        long value = 0;
        if (node != null && node.isNumber()) {
            value = (long) node.doubleValue();
        } else if (Inputs.whole(node) != null) {
            value = Inputs.whole(node).longValue();
        }
        return value == 0 ? range.getMin() : range.clamp(value);
    }

    /** 사람이 저장한 적 없는 줄(수정아이디 SYSTEM)은 updatedAt · updatedBy 가 null 이다. */
    private AgentConfigDtos.FollowUpDto dto(FollowUpSetting s) {
        return new AgentConfigDtos.FollowUpDto(nullToEmpty(s.getPrompt()), s.getCount(), s.isUsePersonaTone(), nullToEmpty(s.getBan()),
                s.isUntouched() ? null : Times.toOffset(s.getUpdatedAt()), agents.names().of(s.getUpdatedBy()));
    }
}
