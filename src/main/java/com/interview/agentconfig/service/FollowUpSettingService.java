package com.interview.agentconfig.service;

import static com.interview.agentconfig.service.Inputs.emptyToNull;
import static com.interview.agentconfig.service.Inputs.invalid;
import static com.interview.agentconfig.service.Inputs.maxLen;
import static com.interview.agentconfig.service.Inputs.nullToEmpty;
import static com.interview.agentconfig.service.Inputs.txt;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.entity.FollowUpSetting;
import com.interview.agentconfig.repository.FollowUpSettingRepository;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.TextLines;
import com.interview.common.Times;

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
    private final AgentConfigProperties props;

    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDto get(String agentId) {
        return dto(setting(agents.get(agentId).getId()));
    }

    /** Agent 가 면접 방을 열 때 읽어 가는 꼬리 질문 지침(API 명세 18.6). 맞는 에이전트가 없으면 null. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.FollowUpGuideline lookup(Track track, String typeCode, String kindCode) {
        Agent agent = agents.find(track, typeCode, kindCode);
        if (agent == null) {
            return null;
        }
        FollowUpSetting s = setting(agent.getId());
        return new AgentLookupDtos.FollowUpGuideline(nullToEmpty(s.getPrompt()), s.getCount(), TextLines.split(s.getBan()));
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
        setting.setBan(emptyToNull(txt(body, "ban")));
        setting.touch(Agents.who(user), Times.now());
        return dto(setting);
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
            setting.setBan(emptyToNull(d.getBan()));
            setting.stamp(AuditedRow.SYSTEM, Times.now());
        } else {
            FollowUpSetting source = setting(from.getId());
            setting.setPrompt(source.getPrompt());
            setting.setCount(source.getCount());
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
                props.getFollowUpCount().getDefaultValue(), AgentConfigDefaults.followUpBan(track));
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
        return new AgentConfigDtos.FollowUpDto(nullToEmpty(s.getPrompt()), s.getCount(), nullToEmpty(s.getBan()),
                s.isUntouched() ? null : Times.toOffset(s.getUpdatedAt()), agents.names().of(s.getUpdatedBy()));
    }
}
