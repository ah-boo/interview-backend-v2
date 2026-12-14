package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.emptyToNull;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.maxLen;
import static com.interview.agentconfig.Inputs.nullToEmpty;
import static com.interview.agentconfig.Inputs.txt;
import static com.interview.agentconfig.Inputs.whole;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agent.dto.AgentDtos;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 질문 준비: 에이전트마다 가지는 질문 유형(우선순위 순), 공통 금지 질문, 질문 생성 설정.
 * 설정은 저장한 뒤에 만드는 질문부터 쓰인다. 이미 만든 질문은 질문 표에 저장되어 있어 바뀌지 않는다.
 * 표는 새 DB 구상(`docs/db-v2/20261204/agent-db.md`)을 따른다: 지우면 지움 표시, 글 길이는 칸의 길이.
 */
@Service
@RequiredArgsConstructor
public class QuestionPrepService {

    /** 글 칸의 길이(DB 칸의 길이와 같다. 넘으면 400 TEXT_TOO_LONG). */
    static final int NAME_MAX = 100;
    static final int DESCRIPTION_MAX = 500;
    static final int RULE_MAX = 1000;
    static final int EXAMPLES_MAX = 1000;
    static final int FALLBACK_MAX = 500;
    static final int BAN_MAX = 1000;
    static final int PURPOSE_MAX = 200;
    static final int GROUP_MAX = 50;
    /** 긴 글(CLOB)의 상한. DB 는 막지 않으므로 여기서 막는다(끝없이 긴 글이 저장돼 요청마다 Agent 로 가지 않게). */
    static final int GUIDE_MAX = 4000;

    private static final String IMPORTED = " (가져옴)";
    /** 앞서 가져오며 붙은 꼬리: " (가져옴)", " (가져옴 2)" … */
    private static final String IMPORTED_TAIL = "( \\(가져옴( \\d+)?\\))+$";

    private final Agents agents;
    private final AgentRepository agentRepository;
    private final QuestionGenerationSettingRepository settingRepository;
    private final QuestionTypeRepository typeRepository;
    private final AgentConfigProperties props;

    @Transactional(readOnly = true)
    public AgentConfigDtos.PrepDto get(String agentId) {
        return view(agents.get(agentId));
    }

    /**
     * 면접 한 건에 맞는 에이전트의 질문 유형(사용 중인 것만, 우선순위 순)과 공통 금지 질문. 사전 리포트 요청(4.1)을 만들 때 부른다.
     * 구분 · 유형 코드 · 면접 종류 코드로 에이전트를 찾는다(꼬리 질문 설정을 찾는 것과 같다).
     * 맞는 에이전트가 없거나, 사용 중인 질문 유형도 공통 금지 질문도 없으면 null(요청에 싣지 않는다).
     */
    /**
     * 그 에이전트의 질문 유형 ID → 순위(priority_rank). 만든 질문에 "우선순위 n"으로 남길 값이다(2026-12-14 순위 묶음:
     * 같은 순위의 유형은 같은 수. 목록 위치가 아니다).
     */
    @Transactional(readOnly = true)
    public Map<String, Integer> ranksOf(String agentId) {
        Map<String, Integer> ranks = new HashMap<String, Integer>();
        for (QuestionType t : typesOf(agentId)) {
            ranks.put(t.getId(), Integer.valueOf(t.getRank()));
        }
        return ranks;
    }

    @Transactional(readOnly = true)
    public AgentDtos.QuestionSettingPart findFor(Track track, String typeCode, String kindCode) {
        Agent agent = agents.find(track, typeCode, kindCode);
        if (agent == null) {
            return null;
        }
        List<AgentDtos.QuestionTypePart> types = new ArrayList<AgentDtos.QuestionTypePart>();
        for (QuestionType type : typesOf(agent.getId())) {
            if (type.isEnabled()) {
                AgentDtos.QuestionTypePart part = new AgentDtos.QuestionTypePart(type.getName(), nullToEmpty(type.getDescription()),
                        nullToEmpty(type.getCriteria()), type.getTarget(), nullToEmpty(type.getRule()), type.getUnsure(),
                        nullToEmpty(type.getExamples()), nullToEmpty(type.getFallback()), nullToEmpty(type.getBan()));
                // 2026-12-14: 확인하려는 것 · 순위 묶음 · 모자랄 때만(API 명세 4.1)
                part.setPurpose(nullToEmpty(type.getPurpose()));
                part.setRank(Integer.valueOf(type.getRank()));
                part.setGroup(nullToEmpty(type.getGroupName()));
                part.setOnlyFill(Boolean.valueOf(type.isFillOnly()));
                types.add(part);
            }
        }
        String ban = nullToEmpty(setting(agent.getId()).getBan());
        if (types.isEmpty() && ban.isEmpty()) {
            return null;
        }
        return new AgentDtos.QuestionSettingPart(ban, types);
    }

    @Transactional
    public AgentConfigDtos.PrepDto saveBan(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        String ban = maxLen(txt(body, "ban"), BAN_MAX, "공통 금지 질문은");
        LocalDateTime now = Times.now();
        QuestionGenerationSetting setting = setting(agent.getId());
        setting.setBan(emptyToNull(ban));
        setting.touch(Agents.who(user), now);
        return view(agent);
    }

    @Transactional
    public AgentConfigDtos.PrepDto saveSetting(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        AgentConfigProperties.Range questions = props.getMaxQuestions();
        AgentConfigProperties.Range followUps = props.getMaxFollowUps();
        Long maxQuestions = whole(Inputs.get(body, "maxQuestions"));
        Long maxFollowUps = whole(Inputs.get(body, "maxFollowUps"));
        if (maxQuestions == null || maxFollowUps == null || !questions.contains(maxQuestions.longValue())
                || !followUps.contains(maxFollowUps.longValue())) {
            throw invalid("질문은 " + questions.getMin() + "~" + questions.getMax() + "개, 예상 꼬리 질문은 " + followUps.getMin() + "~"
                    + followUps.getMax() + "개 사이에서 정해 주세요.");
        }
        LocalDateTime now = Times.now();
        QuestionGenerationSetting setting = setting(agent.getId());
        setting.setMaxQuestions(maxQuestions.intValue());
        setting.setMaxFollowUps(maxFollowUps.intValue());
        setting.touch(Agents.who(user), now);
        return view(agent);
    }

    /** 질문 유형을 맨 아래, 순위도 맨 아래 하나 더로 더한다(2026-12-14 순위 묶음). */
    @Transactional
    public AgentConfigDtos.QuestionTypeDto addType(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        List<QuestionType> others = typesOf(agent.getId());
        check(body, others);
        QuestionType type = new QuestionType();
        type.setAgentId(agent.getId());
        type.setSortOrder(others.isEmpty() ? 1 : others.get(others.size() - 1).getSortOrder() + 1);
        type.setRank(lastRank(others) + 1);
        apply(type, body);
        type.stamp(Agents.who(user), Times.now());
        typeRepository.save(type);
        return typeDto(type, agents.names());
    }

    private static int lastRank(List<QuestionType> types) {
        int rank = 0;
        for (QuestionType t : types) {
            rank = Math.max(rank, t.getRank());
        }
        return rank;
    }

    @Transactional
    public AgentConfigDtos.QuestionTypeDto updateType(String agentId, String typeId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        QuestionType type = type(agent.getId(), typeId);
        List<QuestionType> others = new ArrayList<QuestionType>();
        for (QuestionType other : typesOf(agent.getId())) {
            if (!other.getId().equals(type.getId())) {
                others.add(other);
            }
        }
        check(body, others);
        apply(type, body);
        LocalDateTime now = Times.now();
        type.touch(Agents.who(user), now);
        // 묶음 이름은 같은 순위의 줄이 같은 값이다: 고친 줄의 이름을 같은 순위의 다른 줄에도 적는다
        for (QuestionType other : others) {
            if (other.getRank() == type.getRank() && !equalsText(other.getGroupName(), type.getGroupName())) {
                other.setGroupName(type.getGroupName());
                other.touch(Agents.who(user), now);
            }
        }
        return typeDto(type, agents.names());
    }

    /** 지움 표시한다(이미 만든 질문이 이 ID 를 계속 가리킨다). 남은 것의 순서와 순위를 1부터 빈틈없이 다시 매긴다(묶음은 그대로). */
    @Transactional
    public void deleteType(String agentId, String typeId, CurrentUser user) {
        Agent agent = agents.get(agentId);
        QuestionType type = type(agent.getId(), typeId);
        LocalDateTime now = Times.now();
        type.remove(Agents.who(user), now);
        List<QuestionType> rest = new ArrayList<QuestionType>();
        for (QuestionType other : typesOf(agent.getId())) {
            if (!other.getId().equals(type.getId())) {
                rest.add(other);
            }
        }
        renumber(rest, Agents.who(user), now);
    }

    /** 순서를 1부터 다시 매기고, 순위를 차례는 그대로 둔 채 빈틈없이(1, 2, …) 다시 매긴다. */
    private static void renumber(List<QuestionType> types, String who, LocalDateTime now) {
        int order = 0;
        int rank = 0;
        int prev = Integer.MIN_VALUE;
        for (QuestionType t : types) {
            if (t.getRank() != prev) {
                rank++;
                prev = t.getRank();
            }
            if (t.getSortOrder() != ++order || t.getRank() != rank) {
                t.setSortOrder(order);
                t.setRank(rank);
                t.touch(who, now);
            }
        }
    }

    private static boolean equalsText(String a, String b) {
        return nullToEmpty(a).equals(nullToEmpty(b));
    }

    /**
     * 순서 · 순위 저장. ids 는 그 에이전트의 질문 유형 전체를 새 순서로 적은 것이어야 한다. ranks({ id: 순위 })는 첫 줄 1, 다음 줄은 앞과 같거나 하나 크게.
     * 보내지 않으면 한 줄에 한 순위. 같은 순위의 묶음 이름은 묶음의 첫(비어 있지 않은) 값으로 맞춘다(2026-12-14).
     */
    @Transactional
    public AgentConfigDtos.PrepDto order(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        List<QuestionType> types = typesOf(agent.getId());
        final List<String> ids = new ArrayList<String>();
        JsonNode idsNode = Inputs.get(body, "ids");
        if (idsNode != null && idsNode.isArray()) {
            for (JsonNode node : idsNode) {
                ids.add(txt(node));
            }
        }
        boolean same = ids.size() == types.size();
        for (QuestionType type : types) {
            same = same && ids.contains(type.getId());
        }
        if (!same) {
            throw invalid("질문 유형 순서를 다시 확인해 주세요.");
        }
        JsonNode ranksNode = Inputs.get(body, "ranks");
        int[] ranks = new int[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            if (ranksNode == null || ranksNode.isNull()) {
                ranks[i] = i + 1;
                continue;
            }
            JsonNode r = ranksNode.isObject() ? ranksNode.get(ids.get(i)) : null;
            Long v = r == null ? null : whole(r);
            int prev = i == 0 ? 0 : ranks[i - 1];
            if (v == null || (i == 0 && v.longValue() != 1) || (i > 0 && (v.longValue() < prev || v.longValue() > prev + 1))) {
                throw invalid("질문 유형의 순위를 다시 확인해 주세요.");
            }
            ranks[i] = v.intValue();
        }
        LocalDateTime now = Times.now();
        String who = Agents.who(user);
        List<QuestionType> ordered = new ArrayList<QuestionType>(types);
        Collections.sort(ordered, new Comparator<QuestionType>() {
            @Override
            public int compare(QuestionType a, QuestionType b) {
                return Integer.compare(ids.indexOf(a.getId()), ids.indexOf(b.getId()));
            }
        });
        Map<Integer, String> groupOfRank = new HashMap<Integer, String>();
        for (int i = 0; i < ordered.size(); i++) {
            String g = nullToEmpty(ordered.get(i).getGroupName());
            if (!g.isEmpty() && !groupOfRank.containsKey(Integer.valueOf(ranks[i]))) {
                groupOfRank.put(Integer.valueOf(ranks[i]), g);
            }
        }
        for (int i = 0; i < ordered.size(); i++) {
            QuestionType type = ordered.get(i);
            String group = groupOfRank.get(Integer.valueOf(ranks[i]));
            if (type.getSortOrder() != i + 1 || type.getRank() != ranks[i] || !equalsText(type.getGroupName(), group)) {
                type.setSortOrder(i + 1);
                type.setRank(ranks[i]);
                type.setGroupName(group);
                type.touch(who, now);
            }
        }
        // 순서 저장끼리 부딪침을 생성 설정 줄로 가린다(12/14 DB 설계 agent.md 3절 10)
        setting(agent.getId()).touch(who, now);
        typeRepository.flush();
        return view(agent);
    }

    /** 가져올 수 있는 질문 유형: 같은 구분의 다른 면접 종류(다른 유형 포함)에 있는 것. 같은 구분이면 지원자 정보가 같다. */
    @Transactional(readOnly = true)
    public AgentConfigDtos.ImportableDto importable(String agentId) {
        Agent agent = agents.get(agentId);
        List<AgentConfigDtos.ImportGroup> groups = new ArrayList<AgentConfigDtos.ImportGroup>();
        Agents.Types types = agents.types();
        for (Agent other : importSources(agent)) {
            List<AgentConfigDtos.ImportItem> items = new ArrayList<AgentConfigDtos.ImportItem>();
            for (QuestionType q : typesOf(other.getId())) {
                items.add(new AgentConfigDtos.ImportItem(q.getId(), q.getName(), nullToEmpty(q.getDescription()), q.getTarget(),
                        nullToEmpty(q.getRule())));
            }
            if (!items.isEmpty()) {
                groups.add(new AgentConfigDtos.ImportGroup(other.getId(),
                        types.name(other.getApplicantType()) + " · " + other.getName(), items));
            }
        }
        return new AgentConfigDtos.ImportableDto(groups);
    }

    /**
     * 고른 질문 유형을 새 ID 로 우선순위 맨 아래에 복사한다. 원래 줄과 잇지 않는다.
     * 같은 이름이 있으면 " (가져옴)", 그래도 있으면 " (가져옴 2)" … 를 붙인다(앞서 붙은 것은 떼고 붙이며, 이름 길이를 넘으면 앞 이름을 줄인다).
     * 마지막으로 테스트한 글은 비운다(다른 유형의 지원자로 테스트한 글일 수 있다).
     */
    @Transactional
    public AgentConfigDtos.ImportDto importTypes(String agentId, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(agentId);
        JsonNode picks = Inputs.get(body, "items");
        if (picks == null || !picks.isArray() || picks.size() == 0) {
            throw invalid("가져올 질문 유형을 골라 주세요.");
        }
        Set<String> sourceIds = new HashSet<String>();
        for (Agent other : importSources(agent)) {
            sourceIds.add(other.getId());
        }
        List<QuestionType> found = new ArrayList<QuestionType>();
        for (JsonNode pick : picks) {
            QuestionType item = typeRepository.findById(txt(pick, "id")).orElse(null);
            if (item == null || item.isDeleted() || !item.getAgentId().equals(txt(pick, "agentId"))
                    || !sourceIds.contains(item.getAgentId())) {
                throw ApiException.notFound("QUESTION_TYPE_NOT_FOUND", "가져올 질문 유형을 찾을 수 없습니다.");
            }
            found.add(item);
        }
        List<QuestionType> mine = typesOf(agent.getId());
        Set<String> names = new HashSet<String>();
        for (QuestionType q : mine) {
            names.add(q.getName());
        }
        int order = mine.isEmpty() ? 0 : mine.get(mine.size() - 1).getSortOrder();
        int rank = lastRank(mine);
        LocalDateTime now = Times.now();
        for (QuestionType item : found) {
            String base = item.getName().replaceAll(IMPORTED_TAIL, "");
            String name = base;
            for (int n = 1; names.contains(name); n++) {
                String tag = n == 1 ? IMPORTED : " (가져옴 " + n + ")";
                name = base.substring(0, Math.min(base.length(), NAME_MAX - tag.length())) + tag;
            }
            names.add(name);
            QuestionType copy = copyOf(item, agent.getId(), ++order, ++rank);
            copy.setName(name);
            copy.setTestedRule(null);
            copy.setGroupName(null);
            copy.stamp(Agents.who(user), now);
            typeRepository.save(copy);
        }
        typeRepository.flush();
        return new AgentConfigDtos.ImportDto(view(agent), found.size());
    }

    /**
     * 새 에이전트의 질문 준비 줄을 만든다. from 이 있으면 그 에이전트의 질문 유형(새 ID) · 질문 생성 설정 · 공통 금지 질문을 복사하고,
     * 없으면 처음 값(app.agent-config.*)으로 채운다(질문 유형은 빈 채). 서버가 처음 값으로 채운 줄의 등록아이디는 SYSTEM 이다.
     */
    @Transactional
    public void createFor(Agent to, Agent from, CurrentUser user) {
        LocalDateTime now = Times.now();
        QuestionGenerationSetting target = new QuestionGenerationSetting();
        target.setAgentId(to.getId());
        if (from == null) {
            target.setMaxQuestions(props.getMaxQuestions().getDefaultValue());
            target.setMaxFollowUps(props.getMaxFollowUps().getDefaultValue());
            target.stamp(AuditedRow.SYSTEM, now);
            settingRepository.save(target);
            return;
        }
        String who = Agents.who(user);
        QuestionGenerationSetting source = setting(from.getId());
        target.setMaxQuestions(source.getMaxQuestions());
        target.setMaxFollowUps(source.getMaxFollowUps());
        target.setBan(source.getBan());
        target.stamp(who, now);
        settingRepository.save(target);
        int order = 0;
        for (QuestionType t : typesOf(from.getId())) {
            // 복사하면 순위 묶음 · 묶음 이름도 그대로 옮긴다
            QuestionType copy = copyOf(t, to.getId(), ++order, t.getRank());
            copy.setGroupName(t.getGroupName());
            copy.stamp(who, now);
            typeRepository.save(copy);
        }
    }

    /** 에이전트를 지울 때 그 질문 준비 줄과 질문 유형을 지움 표시한다. */
    @Transactional
    public void removeAllOf(String agentId, String who, LocalDateTime now) {
        for (QuestionType type : typesOf(agentId)) {
            type.remove(who, now);
        }
        setting(agentId).remove(who, now);
    }

    private AgentConfigDtos.PrepDto view(Agent agent) {
        Agents.Names names = agents.names();
        QuestionGenerationSetting setting = setting(agent.getId());
        List<AgentConfigDtos.QuestionTypeDto> items = new ArrayList<AgentConfigDtos.QuestionTypeDto>();
        for (QuestionType type : typesOf(agent.getId())) {
            items.add(typeDto(type, names));
        }
        // 생성 설정 · 공통 금지 질문의 마지막 저장은 줄 하나의 수정아이디 · 수정일이다(2026-12-14)
        OffsetDateTime savedAt = setting.isUntouched() ? null : Times.toOffset(setting.getUpdatedAt());
        String savedBy = setting.isUntouched() ? null : names.of(setting.getUpdatedBy());
        AgentConfigDtos.PrepSetting settingDto = new AgentConfigDtos.PrepSetting(setting.getMaxQuestions(), setting.getMaxFollowUps(),
                savedAt, savedBy);
        AgentConfigDtos.Limits limits = new AgentConfigDtos.Limits(
                new AgentConfigDtos.Limit(props.getMaxQuestions().getMin(), props.getMaxQuestions().getMax()),
                new AgentConfigDtos.Limit(props.getMaxFollowUps().getMin(), props.getMaxFollowUps().getMax()));
        return new AgentConfigDtos.PrepDto(nullToEmpty(setting.getBan()), savedAt, savedBy, items, settingDto, limits);
    }

    /** 그 에이전트의 질문 준비 줄. 에이전트를 만들 때 함께 만들므로 반드시 있다. */
    QuestionGenerationSetting setting(String agentId) {
        QuestionGenerationSetting setting = settingRepository.findById(agentId).orElse(null);
        if (setting == null) {
            throw new IllegalStateException("에이전트 " + agentId + " 의 질문 준비 줄이 없습니다.");
        }
        return setting;
    }

    private List<QuestionType> typesOf(String agentId) {
        return typeRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(agentId);
    }

    /** 같은 구분의 다른 에이전트, 목록 순서대로(유형, 유형 안의 순서). */
    private List<Agent> importSources(Agent agent) {
        List<Agent> list = new ArrayList<Agent>();
        for (Agent other : agents.sorted(agentRepository.findByDeletedFalse())) {
            if (other.getTrack() == agent.getTrack() && !other.getId().equals(agent.getId())) {
                list.add(other);
            }
        }
        return list;
    }

    private QuestionType type(String agentId, String typeId) {
        QuestionType type = typeId == null ? null : typeRepository.findById(typeId).orElse(null);
        if (type == null || type.isDeleted() || !type.getAgentId().equals(agentId)) {
            throw ApiException.notFound("QUESTION_TYPE_NOT_FOUND", "질문 유형을 찾을 수 없습니다.");
        }
        return type;
    }

    /** 필수 칸, 대상 조건, 글 길이, 같은 에이전트 안의 이름 중복을 차례로 검사한다. */
    private static void check(JsonNode body, List<QuestionType> others) {
        String name = txt(body, "name");
        if (name.isEmpty() || txt(body, "description").isEmpty() || txt(body, "criteria").isEmpty()) {
            throw invalid("질문 유형 이름, 설명, 질문 생성 기준을 채워 주세요.");
        }
        boolean all = QuestionType.TARGET_ALL.equals(txt(body, "target"));
        if (!all && txt(body, "rule").isEmpty()) {
            throw invalid("대상 조건을 적어 주세요.");
        }
        maxLen(name, NAME_MAX, "질문 유형 이름은");
        maxLen(txt(body, "description"), DESCRIPTION_MAX, "설명은");
        maxLen(txt(body, "purpose"), PURPOSE_MAX, "확인하려는 것은");
        maxLen(txt(body, "group"), GROUP_MAX, "묶음 이름은");
        maxLen(txt(body, "criteria"), GUIDE_MAX, "질문 생성 기준은");
        if (!all) {
            maxLen(txt(body, "rule"), RULE_MAX, "대상 조건은");
            maxLen(txt(body, "testedRule"), RULE_MAX, "대상 조건은");
        }
        maxLen(txt(body, "examples"), EXAMPLES_MAX, "질문 예시는");
        maxLen(txt(body, "fallback"), FALLBACK_MAX, "대체 질문은");
        maxLen(txt(body, "ban"), BAN_MAX, "금지 질문은");
        for (QuestionType other : others) {
            if (other.getName().equals(name)) {
                throw ApiException.conflict("QUESTION_TYPE_EXISTS", "같은 이름의 질문 유형이 이미 있습니다.");
            }
        }
    }

    private static void apply(QuestionType type, JsonNode body) {
        boolean all = QuestionType.TARGET_ALL.equals(txt(body, "target"));
        type.setName(txt(body, "name"));
        type.setDescription(txt(body, "description"));
        type.setCriteria(txt(body, "criteria"));
        type.setPurpose(emptyToNull(txt(body, "purpose")));
        type.setGroupName(emptyToNull(txt(body, "group")));
        type.setFillOnly(Boolean.valueOf(Boolean.TRUE.equals(Inputs.bool(body, "onlyFill"))));
        type.setTarget(all ? QuestionType.TARGET_ALL : QuestionType.TARGET_RULE);
        type.setRule(all ? null : txt(body, "rule"));
        type.setUnsure(QuestionType.UNSURE_ASK.equals(txt(body, "unsure")) ? QuestionType.UNSURE_ASK : QuestionType.UNSURE_SKIP);
        type.setTestedRule(all ? null : emptyToNull(txt(body, "testedRule")));
        type.setExamples(emptyToNull(txt(body, "examples")));
        type.setFallback(emptyToNull(txt(body, "fallback")));
        type.setBan(emptyToNull(txt(body, "ban")));
        type.setEnabled(Boolean.valueOf(!Boolean.FALSE.equals(Inputs.bool(body, "enabled"))));
    }

    /** 질문 유형을 다른 에이전트로 옮겨 적은 새 줄(ID 는 저장할 때 새로 받는다). 마지막으로 테스트한 글도 옮긴다. */
    private static QuestionType copyOf(QuestionType t, String agentId, int sortOrder, int rank) {
        QuestionType copy = new QuestionType();
        copy.setAgentId(agentId);
        copy.setSortOrder(sortOrder);
        copy.setRank(rank);
        copy.setName(t.getName());
        copy.setDescription(t.getDescription());
        copy.setPurpose(t.getPurpose());
        copy.setFillOnly(Boolean.valueOf(t.isFillOnly()));
        copy.setCriteria(t.getCriteria());
        copy.setTarget(t.getTarget());
        copy.setRule(t.getRule());
        copy.setUnsure(t.getUnsure());
        copy.setTestedRule(t.getTestedRule());
        copy.setExamples(t.getExamples());
        copy.setFallback(t.getFallback());
        copy.setBan(t.getBan());
        copy.setEnabled(Boolean.valueOf(t.isEnabled()));
        return copy;
    }

    private static AgentConfigDtos.QuestionTypeDto typeDto(QuestionType type, Agents.Names names) {
        return new AgentConfigDtos.QuestionTypeDto(type.getId(), type.getName(), nullToEmpty(type.getDescription()),
                nullToEmpty(type.getCriteria()), nullToEmpty(type.getPurpose()), type.getRank(), nullToEmpty(type.getGroupName()),
                type.isFillOnly(), type.getTarget(), nullToEmpty(type.getRule()), type.getUnsure(),
                nullToEmpty(type.getTestedRule()), nullToEmpty(type.getExamples()), nullToEmpty(type.getFallback()),
                nullToEmpty(type.getBan()), type.isEnabled(), Times.toOffset(type.getUpdatedAt()), names.of(type.getUpdatedBy()));
    }
}
