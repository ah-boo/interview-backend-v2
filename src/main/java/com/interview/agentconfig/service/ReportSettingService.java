package com.interview.agentconfig.service;

import static com.interview.agentconfig.service.Inputs.emptyToNull;
import static com.interview.agentconfig.service.Inputs.invalid;
import static com.interview.agentconfig.service.Inputs.maxLen;
import static com.interview.agentconfig.service.Inputs.nullToEmpty;
import static com.interview.agentconfig.service.Inputs.txt;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.entity.ReportItem;
import com.interview.agentconfig.entity.ReportSetting;
import com.interview.agentconfig.repository.ReportItemRepository;
import com.interview.agentconfig.repository.ReportSettingRepository;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 리포트 작성: 면접이 끝난 뒤 AI 가 리포트를 쓸 때 따르는 기준(리포트 항목, 항목마다 정리할 내용, 지침).
 * 에이전트마다 설정 한 줄과 항목 여러 줄이 반드시 있다(에이전트를 만들 때 기본값 {@link AgentConfigDefaults} 이나 복사한 값으로 채운다).
 * 리포트 항목은 ID 를 주고받는다: 경력 면접 평가가 항목 ID 를 가리키므로 모두 지우고 다시 넣지 않는다.
 */
@Service
@RequiredArgsConstructor
public class ReportSettingService {

    private static final int NAME_MAX = 100;
    private static final int DESCRIPTION_MAX = 500;
    /** 리포트 작성 지침(CLOB)의 글자 수 상한과 리포트 항목 수 상한. DB 는 막지 않으므로 여기서 막는다. */
    private static final int GUIDE_MAX = 4000;
    private static final int ITEMS_MAX = 30;

    private final Agents agents;
    private final ReportSettingRepository repository;
    private final ReportItemRepository itemRepository;

    @Transactional(readOnly = true)
    public AgentConfigDtos.ReportDto get(String agentId) {
        Agent agent = agents.get(agentId);
        return dto(setting(agent.getId()), itemsOf(agent.getId()));
    }

    /** Agent 가 읽어 가는 리포트 작성 설정(API 명세 18.6). 맞는 에이전트가 없으면 null. 고친 사람과 때는 싣지 않는다. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.ReportGuideline lookup(Track track, String typeCode, String kindCode) {
        Agent agent = agents.find(track, typeCode, kindCode);
        if (agent == null) {
            return null;
        }
        AgentConfigDtos.ReportDefaultDto setting = content(setting(agent.getId()), itemsOf(agent.getId()));
        List<AgentLookupDtos.ReportItem> items = new ArrayList<AgentLookupDtos.ReportItem>();
        for (AgentConfigDtos.ReportItemDto item : setting.getItems()) {
            items.add(new AgentLookupDtos.ReportItem(item.getName(), nullToEmpty(item.getDescription())));
        }
        List<String> include = new ArrayList<String>();
        AgentConfigDtos.Include on = setting.getInclude();
        if (on.isGood()) {
            include.add("잘한 점");
        }
        if (on.isBad()) {
            include.add("미흡한 점");
        }
        if (on.isQuote()) {
            include.add("답변 인용");
        }
        if (on.isUnknown()) {
            include.add("판단 불가");
        }
        return new AgentLookupDtos.ReportGuideline(items, include, nullToEmpty(setting.getPrompt()));
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.ReportDefaultDto defaults(String agentId) {
        Agent agent = agents.get(agentId);
        List<AgentConfigDtos.ReportItemDto> items = new ArrayList<AgentConfigDtos.ReportItemDto>();
        for (String[] item : AgentConfigDefaults.reportItems(agent.getTrack(), agent.getCode())) {
            items.add(new AgentConfigDtos.ReportItemDto(null, item[0], item[1]));
        }
        return new AgentConfigDtos.ReportDefaultDto(items,
                new AgentConfigDtos.Include(AgentConfigDefaults.REPORT_INCLUDE_GOOD, AgentConfigDefaults.REPORT_INCLUDE_BAD,
                        AgentConfigDefaults.REPORT_INCLUDE_QUOTE, AgentConfigDefaults.REPORT_INCLUDE_UNKNOWN),
                AgentConfigDefaults.REPORT_PROMPT);
    }

    /**
     * 탭 전체를 한 번에 저장한다. 항목은 보낸 순서가 리포트에 나오는 순서다.
     * 이 에이전트에 있던 id 면 그 줄을 고치고, id 가 없거나 모르는 id 면(다른 에이전트의 것 · 기본값 · 두 번 보낸 id) 새 줄, 보내지 않은 줄은 지움 표시한다.
     * <br>이름 유니크 인덱스(지우지 않은 줄에서 에이전트 + 이름)는 문장 끝이 아니라 줄마다 검사한다. 두 항목의 이름을 맞바꾸거나 지운 항목의 이름을
     * 다른 항목에 줘도 걸리지 않게 `agent-db.md` 2절 10번의 순서로 저장한다: 설정 줄 잠금 → 지움 표시 → 임시 이름(그 줄의 ID) → 최종 값과 새 줄.
     */
    @Transactional
    public AgentConfigDtos.ReportDto save(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        JsonNode itemsNode = Inputs.get(body, "items");
        boolean named = itemsNode != null && itemsNode.isArray() && itemsNode.size() > 0;
        Set<String> names = new HashSet<String>();
        int size = 0;
        if (named) {
            for (JsonNode node : itemsNode) {
                String name = txt(node, "name");
                named = named && !name.isEmpty();
                names.add(name);
                size++;
            }
        }
        if (!named) {
            throw invalid("리포트 항목의 이름을 채워 주세요.");
        }
        for (JsonNode node : itemsNode) {
            maxLen(txt(node, "name"), NAME_MAX, "리포트 항목 이름은");
            maxLen(txt(node, "description"), DESCRIPTION_MAX, "리포트 항목의 기준은");
        }
        if (names.size() != size) {
            throw ApiException.conflict("REPORT_ITEM_EXISTS", "같은 이름의 리포트 항목이 있습니다.");
        }
        JsonNode include = Inputs.get(body, "include");
        boolean good = Boolean.TRUE.equals(Inputs.bool(include, "good"));
        boolean bad = Boolean.TRUE.equals(Inputs.bool(include, "bad"));
        boolean quote = Boolean.TRUE.equals(Inputs.bool(include, "quote"));
        boolean unknown = Boolean.TRUE.equals(Inputs.bool(include, "unknown"));
        if (!good && !bad && !quote && !unknown) {
            throw invalid("리포트 항목마다 정리할 내용을 하나 이상 골라 주세요.");
        }
        String prompt = txt(body, "prompt");
        if (prompt.isEmpty()) {
            throw invalid("리포트 작성 지침을 적어 주세요.");
        }
        if (size > ITEMS_MAX) {
            throw invalid("리포트 항목은 " + ITEMS_MAX + "개까지 둘 수 있습니다.");
        }
        maxLen(prompt, GUIDE_MAX, "리포트 작성 지침은");

        String who = Agents.who(user);
        LocalDateTime now = Times.now();
        // 0. 같은 에이전트의 리포트 작성을 두 사람이 동시에 저장하지 않게 설정 줄을 잠근다.
        ReportSetting setting = repository.findWithLockByAgentId(agent.getId()).orElse(null);
        if (setting == null) {
            throw new IllegalStateException("에이전트 " + agent.getId() + " 의 리포트 작성 줄이 없습니다.");
        }
        Map<String, ReportItem> had = new HashMap<String, ReportItem>();
        for (ReportItem item : itemsOf(agent.getId())) {
            had.put(item.getId(), item);
        }
        // 보낸 줄마다 고칠 줄을 짝짓는다. remove: 같은 id 를 두 번 보내면 둘째부터는 새 줄이 된다.
        List<ReportItem> kept = new ArrayList<ReportItem>();
        for (JsonNode node : itemsNode) {
            kept.add(had.remove(txt(node, "id")));
        }
        // 1. 보내지 않은 줄을 지움 표시한다.
        for (ReportItem gone : had.values()) {
            gone.remove(who, now);
        }
        itemRepository.flush();
        // 2. 이름이 바뀌는 줄의 이름을 잠시 그 줄의 ID 로 바꾼다(ID 는 겹치지 않는다).
        int index = 0;
        for (JsonNode node : itemsNode) {
            ReportItem item = kept.get(index++);
            if (item != null && !item.getName().equals(txt(node, "name"))) {
                item.setName(item.getId());
            }
        }
        itemRepository.flush();
        // 3. 고치는 줄에 최종 이름 · 순서 · 기준을 넣고 새 줄을 넣는다.
        List<ReportItem> saved = new ArrayList<ReportItem>();
        int sortOrder = 0;
        for (JsonNode node : itemsNode) {
            ReportItem item = kept.get(sortOrder);
            if (item == null) {
                item = new ReportItem();
                item.setAgentId(agent.getId());
                item.stamp(who, now);
            } else {
                item.touch(who, now);
            }
            item.setSortOrder(++sortOrder);
            item.setName(txt(node, "name"));
            item.setDescription(emptyToNull(txt(node, "description")));
            saved.add(itemRepository.save(item));
        }
        itemRepository.flush();
        setting.setIncludeGood(Boolean.valueOf(good));
        setting.setIncludeBad(Boolean.valueOf(bad));
        setting.setIncludeQuote(Boolean.valueOf(quote));
        setting.setIncludeUnknown(Boolean.valueOf(unknown));
        setting.setPrompt(prompt);
        setting.touch(who, now);
        return dto(setting, saved);
    }

    /**
     * 새 에이전트의 리포트 작성 줄과 항목을 만든다. from 이 있으면 그 에이전트의 지금 값을 항목까지 새 ID 로 복사하고(저장한 사람은 복사한 관리자),
     * 없으면 구분과 면접 종류에 맞는 기본값으로 채운다(등록아이디 SYSTEM = 저장한 적 없음).
     */
    @Transactional
    public void createFor(Agent to, Agent from, CurrentUser user) {
        LocalDateTime now = Times.now();
        String who = from == null ? AuditedRow.SYSTEM : Agents.who(user);
        ReportSetting setting = new ReportSetting();
        setting.setAgentId(to.getId());
        List<String[]> items = new ArrayList<String[]>();
        if (from == null) {
            setting.setIncludeGood(Boolean.valueOf(AgentConfigDefaults.REPORT_INCLUDE_GOOD));
            setting.setIncludeBad(Boolean.valueOf(AgentConfigDefaults.REPORT_INCLUDE_BAD));
            setting.setIncludeQuote(Boolean.valueOf(AgentConfigDefaults.REPORT_INCLUDE_QUOTE));
            setting.setIncludeUnknown(Boolean.valueOf(AgentConfigDefaults.REPORT_INCLUDE_UNKNOWN));
            setting.setPrompt(AgentConfigDefaults.REPORT_PROMPT);
            items.addAll(AgentConfigDefaults.reportItems(to.getTrack(), to.getCode()));
        } else {
            ReportSetting source = setting(from.getId());
            setting.setIncludeGood(Boolean.valueOf(source.isIncludeGood()));
            setting.setIncludeBad(Boolean.valueOf(source.isIncludeBad()));
            setting.setIncludeQuote(Boolean.valueOf(source.isIncludeQuote()));
            setting.setIncludeUnknown(Boolean.valueOf(source.isIncludeUnknown()));
            setting.setPrompt(source.getPrompt());
            for (ReportItem item : itemsOf(from.getId())) {
                items.add(new String[] { item.getName(), item.getDescription() });
            }
        }
        setting.stamp(who, now);
        repository.save(setting);
        int sortOrder = 0;
        for (String[] source : items) {
            ReportItem item = new ReportItem();
            item.setAgentId(to.getId());
            item.setSortOrder(++sortOrder);
            item.setName(source[0]);
            item.setDescription(emptyToNull(source[1]));
            item.stamp(who, now);
            itemRepository.save(item);
        }
    }

    /** 에이전트를 지울 때 그 줄과 항목을 지움 표시한다. */
    @Transactional
    public void removeAllOf(String agentId, String who, LocalDateTime now) {
        for (ReportItem item : itemsOf(agentId)) {
            item.remove(who, now);
        }
        setting(agentId).remove(who, now);
    }

    private List<ReportItem> itemsOf(String agentId) {
        return itemRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(agentId);
    }

    private ReportSetting setting(String agentId) {
        ReportSetting setting = repository.findById(agentId).orElse(null);
        if (setting == null) {
            throw new IllegalStateException("에이전트 " + agentId + " 의 리포트 작성 줄이 없습니다.");
        }
        return setting;
    }

    /** 사람이 저장한 적 없는 줄(수정아이디 SYSTEM)은 updatedAt · updatedBy 가 null 이다. */
    private AgentConfigDtos.ReportDto dto(ReportSetting setting, List<ReportItem> rows) {
        AgentConfigDtos.ReportDefaultDto c = content(setting, rows);
        return new AgentConfigDtos.ReportDto(c.getItems(), c.getInclude(), c.getPrompt(),
                setting.isUntouched() ? null : Times.toOffset(setting.getUpdatedAt()), agents.names().of(setting.getUpdatedBy()));
    }

    private AgentConfigDtos.ReportDefaultDto content(ReportSetting setting, List<ReportItem> rows) {
        List<AgentConfigDtos.ReportItemDto> items = new ArrayList<AgentConfigDtos.ReportItemDto>();
        for (ReportItem item : rows) {
            items.add(new AgentConfigDtos.ReportItemDto(item.getId(), item.getName(), nullToEmpty(item.getDescription())));
        }
        return new AgentConfigDtos.ReportDefaultDto(items, new AgentConfigDtos.Include(setting.isIncludeGood(), setting.isIncludeBad(),
                setting.isIncludeQuote(), setting.isIncludeUnknown()), nullToEmpty(setting.getPrompt()));
    }
}
