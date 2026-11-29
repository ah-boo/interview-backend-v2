package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.emptyToNull;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.limit;
import static com.interview.agentconfig.Inputs.nullToEmpty;
import static com.interview.agentconfig.Inputs.txt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 리포트 작성: 면접이 끝난 뒤 AI 가 리포트를 쓸 때 따르는 기준(리포트 항목, 항목마다 정리할 내용, 지침).
 * 저장한 적이 없는 면접 종류는 구분과 면접 종류에 맞는 기본값({@link AgentConfigDefaults})을 쓴다.
 */
@Service
@RequiredArgsConstructor
public class ReportSettingService {

    private static final int NAME_MAX = 100;
    private static final int DESCRIPTION_MAX = 1000;
    /** 리포트 작성 지침의 글자 수 상한과 리포트 항목 수 상한. DB 는 막지 않으므로 여기서 막는다(2026-11-29 검토). */
    private static final int GUIDE_MAX = 4000;
    private static final int ITEMS_MAX = 30;

    private final InterviewKinds kinds;
    private final ReportSettingRepository repository;
    private final ReportItemRepository itemRepository;

    @Transactional(readOnly = true)
    public AgentConfigDtos.ReportDto get(Long kindId) {
        InterviewKind kind = kinds.get(kindId);
        return effective(kind, kinds.typeOf(kind).getTrack());
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.ReportDefaultDto defaults(Long kindId) {
        InterviewKind kind = kinds.get(kindId);
        return defaults(kind, kinds.typeOf(kind).getTrack());
    }

    @Transactional
    public AgentConfigDtos.ReportDto save(Long kindId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        List<AgentConfigDtos.ReportItemDto> items = new ArrayList<AgentConfigDtos.ReportItemDto>();
        JsonNode itemsNode = Inputs.get(body, "items");
        boolean named = itemsNode != null && itemsNode.isArray() && itemsNode.size() > 0;
        Set<String> names = new HashSet<String>();
        if (named) {
            for (JsonNode node : itemsNode) {
                String name = txt(node, "name");
                named = named && !name.isEmpty();
                names.add(name);
                items.add(new AgentConfigDtos.ReportItemDto(name, txt(node, "description")));
            }
        }
        if (!named) {
            throw invalid("리포트 항목의 이름을 채워 주세요.");
        }
        if (names.size() != items.size()) {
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
        // 2026-11-29 검토: 항목 수와 지침 글에 상한을 둔다(끝없이 긴 설정이 저장돼 리포트마다 Agent 로 가지 않게).
        if (items.size() > ITEMS_MAX) {
            throw invalid("리포트 항목은 " + ITEMS_MAX + "개까지 둘 수 있습니다.");
        }
        limit(prompt, GUIDE_MAX, "리포트 작성 지침");
        // DB 컬럼 길이
        for (AgentConfigDtos.ReportItemDto item : items) {
            limit(item.getName(), NAME_MAX, "리포트 항목 이름");
            limit(item.getDescription(), DESCRIPTION_MAX, "리포트 항목의 기준");
        }

        ReportSetting setting = repository.findByInterviewKindId(kind.getId()).orElse(null);
        if (setting == null) {
            setting = new ReportSetting();
            setting.setInterviewKindId(kind.getId());
        } else {
            itemRepository.deleteAll(itemRepository.findByReportSettingIdOrderBySortNoAscIdAsc(setting.getId()));
        }
        setting.setIncludeGood(good);
        setting.setIncludeBad(bad);
        setting.setIncludeQuote(quote);
        setting.setIncludeUnknown(unknown);
        setting.setPrompt(prompt);
        setting.setUpdatedAt(Times.now());
        setting.setUpdatedBy(user.getName());
        repository.save(setting);
        saveItems(setting.getId(), items);
        return new AgentConfigDtos.ReportDto(items, new AgentConfigDtos.Include(good, bad, quote, unknown), prompt,
                Times.toOffset(setting.getUpdatedAt()), setting.getUpdatedBy());
    }

    /** 다른 면접 종류의 지금 값(저장한 적이 없으면 그 기본값)을 항목까지 새 ID 로 복사한다. */
    @Transactional
    public void copy(InterviewKind from, Track track, InterviewKind to, CurrentUser user) {
        AgentConfigDtos.ReportDto source = effective(from, track);
        ReportSetting setting = new ReportSetting();
        setting.setInterviewKindId(to.getId());
        setting.setIncludeGood(source.getInclude().isGood());
        setting.setIncludeBad(source.getInclude().isBad());
        setting.setIncludeQuote(source.getInclude().isQuote());
        setting.setIncludeUnknown(source.getInclude().isUnknown());
        setting.setPrompt(source.getPrompt());
        setting.setUpdatedAt(Times.now());
        setting.setUpdatedBy(user.getName());
        repository.save(setting);
        saveItems(setting.getId(), source.getItems());
    }

    @Transactional
    public void deleteAllOf(Long kindId) {
        ReportSetting setting = repository.findByInterviewKindId(kindId).orElse(null);
        if (setting != null) {
            itemRepository.deleteAll(itemRepository.findByReportSettingIdOrderBySortNoAscIdAsc(setting.getId()));
            repository.delete(setting);
        }
    }

    /** 저장한 적이 없는 면접 종류의 리포트 항목 수(기본값의 항목 수). */
    int defaultItemCount(InterviewKind kind, Track track) {
        return AgentConfigDefaults.reportItems(track, kind.getCode()).size();
    }

    private void saveItems(Long settingId, List<AgentConfigDtos.ReportItemDto> items) {
        int sortNo = 0;
        for (AgentConfigDtos.ReportItemDto dto : items) {
            ReportItem item = new ReportItem();
            item.setReportSettingId(settingId);
            item.setName(dto.getName());
            item.setDescription(emptyToNull(dto.getDescription()));
            item.setSortNo(++sortNo);
            itemRepository.save(item);
        }
    }

    private AgentConfigDtos.ReportDto effective(InterviewKind kind, Track track) {
        ReportSetting setting = repository.findByInterviewKindId(kind.getId()).orElse(null);
        if (setting == null) {
            AgentConfigDtos.ReportDefaultDto d = defaults(kind, track);
            return new AgentConfigDtos.ReportDto(d.getItems(), d.getInclude(), d.getPrompt(), null, null);
        }
        List<AgentConfigDtos.ReportItemDto> items = new ArrayList<AgentConfigDtos.ReportItemDto>();
        for (ReportItem item : itemRepository.findByReportSettingIdOrderBySortNoAscIdAsc(setting.getId())) {
            items.add(new AgentConfigDtos.ReportItemDto(item.getName(), nullToEmpty(item.getDescription())));
        }
        return new AgentConfigDtos.ReportDto(items, new AgentConfigDtos.Include(setting.isIncludeGood(), setting.isIncludeBad(),
                setting.isIncludeQuote(), setting.isIncludeUnknown()), nullToEmpty(setting.getPrompt()),
                Times.toOffset(setting.getUpdatedAt()), setting.getUpdatedBy());
    }

    private static AgentConfigDtos.ReportDefaultDto defaults(InterviewKind kind, Track track) {
        List<AgentConfigDtos.ReportItemDto> items = new ArrayList<AgentConfigDtos.ReportItemDto>();
        for (String[] item : AgentConfigDefaults.reportItems(track, kind.getCode())) {
            items.add(new AgentConfigDtos.ReportItemDto(item[0], item[1]));
        }
        return new AgentConfigDtos.ReportDefaultDto(items,
                new AgentConfigDtos.Include(AgentConfigDefaults.REPORT_INCLUDE_GOOD, AgentConfigDefaults.REPORT_INCLUDE_BAD,
                        AgentConfigDefaults.REPORT_INCLUDE_QUOTE, AgentConfigDefaults.REPORT_INCLUDE_UNKNOWN),
                AgentConfigDefaults.REPORT_PROMPT);
    }
}
