package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.emptyToNull;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.limit;
import static com.interview.agentconfig.Inputs.nullToEmpty;
import static com.interview.agentconfig.Inputs.txt;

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
 * 저장한 적이 없는 면접 종류는 기본값({@link AgentConfigDefaults})을 쓴다.
 */
@Service
@RequiredArgsConstructor
public class FollowUpSettingService {

    /** 지침 · 금지 글의 글자 수 상한. 컬럼이 CLOB 이라 DB 는 막지 않으므로 여기서 막는다(2026-11-29 검토). */
    private static final int GUIDE_MAX = 4000;

    private final InterviewKinds kinds;
    private final FollowUpSettingRepository repository;
    private final AgentClient agentClient;
    private final AgentConfigProperties props;

    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDto get(Long kindId) {
        InterviewKind kind = kinds.get(kindId);
        return effective(kind, kinds.typeOf(kind).getTrack());
    }

    /**
     * 면접 한 건에 맞는 면접 종류의 꼬리 질문 설정(저장한 적이 없으면 기본값). 방 정보(context)를 만들 때 부른다.
     * 구분 · 유형 코드 · 면접 종류 코드로 면접 종류를 찾고, 맞는 것이 없으면 null.
     */
    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDto findFor(Track track, String typeCode, String kindCode) {
        InterviewKind kind = kinds.find(track, typeCode, kindCode);
        return kind == null ? null : effective(kind, track);
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.FollowUpDefaultDto defaults(Long kindId) {
        return defaults(kinds.typeOf(kinds.get(kindId)).getTrack());
    }

    @Transactional
    public AgentConfigDtos.FollowUpDto save(Long kindId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        String prompt = txt(body, "prompt");
        if (prompt.isEmpty()) {
            throw invalid("AI에게 주는 지침을 적어 주세요.");
        }
        // 2026-11-29 검토: 끝없이 긴 글이 저장돼 면접마다 Agent 로 가지 않게 상한을 둔다.
        limit(prompt, GUIDE_MAX, "AI에게 주는 지침");
        limit(txt(body, "ban"), GUIDE_MAX, "금지 질문");
        FollowUpSetting setting = repository.findByInterviewKindId(kind.getId()).orElse(null);
        if (setting == null) {
            setting = new FollowUpSetting();
            setting.setInterviewKindId(kind.getId());
        }
        setting.setPrompt(prompt);
        setting.setCount(count(Inputs.get(body, "count")));
        setting.setUsePersonaTone(!Boolean.FALSE.equals(Inputs.bool(body, "usePersonaTone")));
        setting.setBan(emptyToNull(txt(body, "ban")));
        setting.setUpdatedAt(Times.now());
        setting.setUpdatedBy(user.getName());
        repository.save(setting);
        return dto(setting);
    }

    /**
     * 저장하기 전의 값으로 꼬리 질문을 만들어 본다. 글은 Agent 가 만든다.
     * 트랜잭션을 걸지 않는다: Agent 호출이 느려도 DB 커넥션을 잡고 기다리지 않게.
     * Agent 로는 샘플 답변과 지침만 간다. 지원자 정보는 넣지 않는다.
     */
    public List<String> test(Long kindId, JsonNode body) {
        InterviewKind kind = kinds.get(kindId);
        if (!kind.isLiveEnabled()) {
            throw ApiException.conflict("LIVE_DISABLED", "면접 AI를 쓰지 않는 에이전트는 실시간 꼬리 질문이 없어 테스트할 수 없습니다.");
        }
        String answer = txt(body, "answer");
        if (answer.isEmpty()) {
            throw invalid("샘플 답변을 적어 주세요.");
        }
        JsonNode setting = Inputs.get(body, "setting");
        // 저장할 때와 같은 상한(2026-11-29 검토). 저장하지 않는 글도 Agent 로 가므로 같이 막는다.
        limit(txt(setting, "prompt"), GUIDE_MAX, "AI에게 주는 지침");
        limit(txt(setting, "ban"), GUIDE_MAX, "금지 질문");
        Track track = kinds.typeOf(kind).getTrack();
        int count = count(Inputs.get(setting, "count"));
        FollowUpTestDtos.Request request = new FollowUpTestDtos.Request(answer, txt(setting, "prompt"), count, txt(setting, "ban"),
                track, kind.getName());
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

    /** 다른 면접 종류의 지금 값(저장한 적이 없으면 그 기본값)을 복사한다. */
    @Transactional
    public void copy(InterviewKind from, Track track, InterviewKind to, CurrentUser user) {
        AgentConfigDtos.FollowUpDto source = effective(from, track);
        FollowUpSetting setting = new FollowUpSetting();
        setting.setInterviewKindId(to.getId());
        setting.setPrompt(source.getPrompt());
        setting.setCount(source.getCount());
        setting.setUsePersonaTone(source.isUsePersonaTone());
        setting.setBan(emptyToNull(source.getBan()));
        setting.setUpdatedAt(Times.now());
        setting.setUpdatedBy(user.getName());
        repository.save(setting);
    }

    @Transactional
    public void deleteAllOf(Long kindId) {
        FollowUpSetting setting = repository.findByInterviewKindId(kindId).orElse(null);
        if (setting != null) {
            repository.delete(setting);
        }
    }

    /** 한 번에 추천하는 수. 저장한 값이 없으면 기본값. */
    int countOf(FollowUpSetting setting) {
        return setting == null ? props.getFollowUpCount().getDefaultValue() : setting.getCount();
    }

    private AgentConfigDtos.FollowUpDto effective(InterviewKind kind, Track track) {
        FollowUpSetting setting = repository.findByInterviewKindId(kind.getId()).orElse(null);
        if (setting != null) {
            return dto(setting);
        }
        AgentConfigDtos.FollowUpDefaultDto d = defaults(track);
        return new AgentConfigDtos.FollowUpDto(d.getPrompt(), d.getCount(), d.isUsePersonaTone(), d.getBan(), null, null);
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

    private static AgentConfigDtos.FollowUpDto dto(FollowUpSetting s) {
        return new AgentConfigDtos.FollowUpDto(nullToEmpty(s.getPrompt()), s.getCount(), s.isUsePersonaTone(),
                nullToEmpty(s.getBan()), Times.toOffset(s.getUpdatedAt()), s.getUpdatedBy());
    }
}
