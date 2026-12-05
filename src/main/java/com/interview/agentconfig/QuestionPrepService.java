package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.emptyToNull;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.limit;
import static com.interview.agentconfig.Inputs.nullToEmpty;
import static com.interview.agentconfig.Inputs.txt;
import static com.interview.agentconfig.Inputs.whole;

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
import com.interview.agent.dto.AgentDtos;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Chunks;
import com.interview.common.Times;
import com.interview.persona.Persona;
import com.interview.persona.PersonaService;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 질문 준비: 공통 금지 질문, 질문 유형(우선순위 순)과 대상 조건, 질문 생성 설정(최대 질문 수 · 예상 꼬리 질문 수 · 기본 페르소나).
 * 설정은 저장한 뒤에 만드는 질문부터 쓰인다. 이미 만든 질문은 바뀌지 않는다.
 */
@Service
@RequiredArgsConstructor
public class QuestionPrepService {

    private static final int NAME_MAX = 100;
    private static final int TEXT_MAX = 1000;
    private static final int SOURCE_MAX = 100;
    /** CLOB 이라 DB 가 막지 않는 글(생성 기준 · 예시 · 금지 질문)과 대체 질문의 글자 수 상한, 질문 유형 하나의 대상 조건 수 상한(2026-11-29 검토). */
    private static final int GUIDE_MAX = 4000;
    private static final int FALLBACK_MAX = 1000;
    private static final int CONDITIONS_MAX = 20;

    private final InterviewKinds kinds;
    private final QuestionSettingRepository settingRepository;
    private final QuestionTypeRepository typeRepository;
    private final QuestionTypeConditionRepository conditionRepository;
    private final PersonaService personaService;
    private final AgentConfigProperties props;

    @Transactional(readOnly = true)
    public AgentConfigDtos.PrepDto get(Long kindId) {
        return view(kinds.get(kindId));
    }

    /**
     * 면접 한 건에 맞는 면접 종류의 질문 유형(사용 중인 것만, 우선순위 순)과 공통 금지 질문. 사전 리포트 요청(4.1)을 만들 때 부른다.
     * 구분 · 유형 코드 · 면접 종류 코드로 면접 종류를 찾는다(꼬리 질문 설정을 찾는 것과 같다).
     * 맞는 면접 종류가 없거나, 사용 중인 질문 유형도 공통 금지 질문도 없으면 null(요청에 싣지 않는다).
     */
    @Transactional(readOnly = true)
    public AgentDtos.QuestionSettingPart findFor(Track track, String typeCode, String kindCode) {
        InterviewKind kind = kinds.find(track, typeCode, kindCode);
        if (kind == null) {
            return null;
        }
        List<QuestionType> enabled = new ArrayList<QuestionType>();
        for (QuestionType type : typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId())) {
            if (type.isEnabled()) {
                enabled.add(type);
            }
        }
        QuestionSetting setting = settingRepository.findByInterviewKindId(kind.getId()).orElse(null);
        String ban = setting == null ? "" : nullToEmpty(setting.getBan());
        if (enabled.isEmpty() && ban.isEmpty()) {
            return null;
        }
        Map<Long, List<QuestionTypeCondition>> conditions = conditionsOf(enabled);
        List<AgentDtos.QuestionTypePart> types = new ArrayList<AgentDtos.QuestionTypePart>();
        for (QuestionType type : enabled) {
            List<AgentDtos.QuestionConditionPart> list = new ArrayList<AgentDtos.QuestionConditionPart>();
            for (QuestionTypeCondition c : conditions.get(type.getId())) {
                list.add(new AgentDtos.QuestionConditionPart(c.getSource(), new ArrayList<String>(c.getFields()),
                        nullToEmpty(c.getCondition())));
            }
            types.add(new AgentDtos.QuestionTypePart(type.getName(), nullToEmpty(type.getDescription()),
                    nullToEmpty(type.getCriteria()), type.getConditionMode(), list, nullToEmpty(type.getExamples()),
                    nullToEmpty(type.getFallback()), nullToEmpty(type.getBan())));
        }
        return new AgentDtos.QuestionSettingPart(ban, types);
    }

    @Transactional
    public AgentConfigDtos.PrepDto saveBan(Long kindId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        // 2026-11-29 검토: 공통 금지 질문에 글자 수 상한을 둔다.
        limit(txt(body, "ban"), GUIDE_MAX, "공통 금지 질문");
        QuestionSetting setting = settingOrNew(kind.getId());
        setting.setBan(emptyToNull(txt(body, "ban")));
        setting.setBanAt(Times.now());
        setting.setBanBy(user.getName());
        settingRepository.save(setting);
        return view(kind);
    }

    @Transactional
    public AgentConfigDtos.PrepDto saveSetting(Long kindId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        AgentConfigProperties.Range questions = props.getMaxQuestions();
        AgentConfigProperties.Range followUps = props.getMaxFollowUps();
        Long maxQuestions = whole(Inputs.get(body, "maxQuestions"));
        Long maxFollowUps = whole(Inputs.get(body, "maxFollowUps"));
        if (maxQuestions == null || maxFollowUps == null || !questions.contains(maxQuestions.longValue())
                || !followUps.contains(maxFollowUps.longValue())) {
            throw invalid("질문은 " + questions.getMin() + "~" + questions.getMax() + "개, 예상 꼬리 질문은 " + followUps.getMin() + "~"
                    + followUps.getMax() + "개 사이에서 정해 주세요.");
        }
        String personaId = null;
        JsonNode personaNode = Inputs.get(body, "personaId");
        if (personaNode != null && !personaNode.isNull()) {
            personaId = personaNode.isTextual() ? personaNode.asText().trim() : null;
            if (personaId == null || availablePersona(personaId) == null) {
                throw ApiException.badRequest("PERSONA_NOT_AVAILABLE", "쓸 수 없는 페르소나입니다.");
            }
        }
        QuestionSetting setting = settingOrNew(kind.getId());
        setting.setMaxQuestions(Integer.valueOf(maxQuestions.intValue()));
        setting.setMaxFollowUps(Integer.valueOf(maxFollowUps.intValue()));
        setting.setPersonaId(personaId);
        setting.setSavedAt(Times.now());
        setting.setSavedBy(user.getName());
        settingRepository.save(setting);
        return view(kind);
    }

    /** 질문 유형을 우선순위 맨 아래에 더한다. */
    @Transactional
    public AgentConfigDtos.QuestionTypeDto addType(Long kindId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        List<QuestionType> others = typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId());
        check(body, others);
        QuestionType type = new QuestionType();
        type.setInterviewKindId(kind.getId());
        type.setPriority(others.isEmpty() ? 1 : others.get(others.size() - 1).getPriority() + 1);
        apply(type, body, user);
        typeRepository.save(type);
        return typeDto(type, saveConditions(type.getId(), body));
    }

    @Transactional
    public AgentConfigDtos.QuestionTypeDto updateType(Long kindId, Long typeId, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(kindId);
        QuestionType type = type(kind.getId(), typeId);
        List<QuestionType> others = new ArrayList<QuestionType>();
        for (QuestionType other : typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId())) {
            if (!other.getId().equals(type.getId())) {
                others.add(other);
            }
        }
        check(body, others);
        apply(type, body, user);
        typeRepository.save(type);
        conditionRepository.deleteAll(conditionRepository.findByQuestionTypeIdOrderByIdAsc(type.getId()));
        return typeDto(type, saveConditions(type.getId(), body));
    }

    @Transactional
    public void deleteType(Long kindId, Long typeId) {
        InterviewKind kind = kinds.get(kindId);
        QuestionType type = type(kind.getId(), typeId);
        conditionRepository.deleteAll(conditionRepository.findByQuestionTypeIdOrderByIdAsc(type.getId()));
        typeRepository.delete(type);
    }

    /** 우선순위 저장. ids 는 그 면접 종류의 질문 유형 전체를 새 순서로 적은 것이어야 한다. */
    @Transactional
    public AgentConfigDtos.PrepDto order(Long kindId, JsonNode body) {
        InterviewKind kind = kinds.get(kindId);
        List<QuestionType> types = typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId());
        List<Long> ids = new ArrayList<Long>();
        JsonNode idsNode = Inputs.get(body, "ids");
        if (idsNode != null && idsNode.isArray()) {
            for (JsonNode node : idsNode) {
                ids.add(whole(node));
            }
        }
        boolean same = ids.size() == types.size();
        for (QuestionType type : types) {
            same = same && ids.contains(type.getId());
        }
        if (!same) {
            throw invalid("질문 유형 순서를 다시 확인해 주세요.");
        }
        for (QuestionType type : types) {
            type.setPriority(ids.indexOf(type.getId()) + 1);
        }
        typeRepository.saveAll(types);
        return view(kind);
    }

    /** 다른 면접 종류의 질문 유형(조건 포함) · 질문 생성 설정 · 공통 금지 질문을 새 ID 로 복사한다. */
    @Transactional
    public void copy(InterviewKind from, InterviewKind to, CurrentUser user) {
        LocalDateTime now = Times.now();
        QuestionSetting source = settingRepository.findByInterviewKindId(from.getId()).orElse(null);
        QuestionSetting target = settingOrNew(to.getId());
        if (source != null) {
            target.setMaxQuestions(source.getMaxQuestions());
            target.setMaxFollowUps(source.getMaxFollowUps());
            target.setPersonaId(source.getPersonaId());
            target.setBan(source.getBan());
        }
        target.setSavedAt(now);
        target.setSavedBy(user.getName());
        target.setBanAt(target.getBan() == null ? null : now);
        target.setBanBy(target.getBan() == null ? null : user.getName());
        settingRepository.save(target);

        List<QuestionType> types = typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(from.getId());
        Map<Long, List<QuestionTypeCondition>> conditions = conditionsOf(types);
        for (QuestionType t : types) {
            QuestionType copy = new QuestionType();
            copy.setInterviewKindId(to.getId());
            copy.setName(t.getName());
            copy.setDescription(t.getDescription());
            copy.setCriteria(t.getCriteria());
            copy.setConditionMode(t.getConditionMode());
            copy.setExamples(t.getExamples());
            copy.setFallback(t.getFallback());
            copy.setBan(t.getBan());
            copy.setPriority(t.getPriority());
            copy.setEnabled(t.isEnabled());
            copy.setUpdatedAt(now);
            copy.setUpdatedBy(user.getName());
            typeRepository.save(copy);
            for (QuestionTypeCondition c : conditions.get(t.getId())) {
                QuestionTypeCondition cc = new QuestionTypeCondition();
                cc.setQuestionTypeId(copy.getId());
                cc.setSource(c.getSource());
                cc.setFields(new ArrayList<String>(c.getFields()));
                cc.setCondition(c.getCondition());
                conditionRepository.save(cc);
            }
        }
    }

    /** 면접 종류를 지울 때 그 질문 준비 설정을 모두 지운다. */
    @Transactional
    public void deleteAllOf(Long kindId) {
        List<QuestionType> types = typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kindId);
        for (List<QuestionTypeCondition> list : conditionsOf(types).values()) {
            conditionRepository.deleteAll(list);
        }
        typeRepository.deleteAll(types);
        QuestionSetting setting = settingRepository.findByInterviewKindId(kindId).orElse(null);
        if (setting != null) {
            settingRepository.delete(setting);
        }
    }

    private AgentConfigDtos.PrepDto view(InterviewKind kind) {
        QuestionSetting setting = settingRepository.findByInterviewKindId(kind.getId()).orElse(null);
        List<QuestionType> types = typeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId());
        Map<Long, List<QuestionTypeCondition>> conditions = conditionsOf(types);
        List<AgentConfigDtos.QuestionTypeDto> items = new ArrayList<AgentConfigDtos.QuestionTypeDto>();
        for (QuestionType type : types) {
            items.add(typeDto(type, conditions.get(type.getId())));
        }
        // 정해 둔 페르소나가 지워졌거나 꺼져 있으면 쓰이지 않는다: personaId 는 null, personaOff 는 true.
        String chosen = setting == null ? null : setting.getPersonaId();
        Persona persona = chosen == null ? null : availablePersona(chosen);
        AgentConfigDtos.PrepSetting settingDto = new AgentConfigDtos.PrepSetting(maxQuestions(setting), maxFollowUps(setting),
                persona == null ? null : persona.getId(), chosen != null && persona == null,
                setting == null ? null : Times.toOffset(setting.getSavedAt()), setting == null ? null : setting.getSavedBy());
        AgentConfigDtos.Limits limits = new AgentConfigDtos.Limits(
                new AgentConfigDtos.Limit(props.getMaxQuestions().getMin(), props.getMaxQuestions().getMax()),
                new AgentConfigDtos.Limit(props.getMaxFollowUps().getMin(), props.getMaxFollowUps().getMax()));
        return new AgentConfigDtos.PrepDto(setting == null ? "" : nullToEmpty(setting.getBan()),
                setting == null ? null : Times.toOffset(setting.getBanAt()), setting == null ? null : setting.getBanBy(), items,
                settingDto, limits);
    }

    /** 저장한 값이 없으면 처음 값(app.agent-config.max-questions.default-value). */
    int maxQuestions(QuestionSetting setting) {
        return setting == null || setting.getMaxQuestions() == null ? props.getMaxQuestions().getDefaultValue()
                : setting.getMaxQuestions().intValue();
    }

    int maxFollowUps(QuestionSetting setting) {
        return setting == null || setting.getMaxFollowUps() == null ? props.getMaxFollowUps().getDefaultValue()
                : setting.getMaxFollowUps().intValue();
    }

    private QuestionSetting settingOrNew(Long kindId) {
        QuestionSetting setting = settingRepository.findByInterviewKindId(kindId).orElse(null);
        if (setting == null) {
            setting = new QuestionSetting();
            setting.setInterviewKindId(kindId);
        }
        return setting;
    }

    /** 쓰는 중인 페르소나만 돌려준다. 없거나 꺼져 있으면 null. */
    private Persona availablePersona(String personaId) {
        for (Persona p : personaService.list()) {
            if (p.getId().equals(personaId)) {
                return p.isEnabled() ? p : null;
            }
        }
        return null;
    }

    private QuestionType type(Long kindId, Long typeId) {
        QuestionType type = typeRepository.findById(typeId).orElse(null);
        if (type == null || !type.getInterviewKindId().equals(kindId)) {
            throw ApiException.notFound("QUESTION_TYPE_NOT_FOUND", "질문 유형을 찾을 수 없습니다.");
        }
        return type;
    }

    /** 필수 칸, 대상 조건, 같은 면접 종류 안의 이름 중복을 차례로 검사한다. */
    private void check(JsonNode body, List<QuestionType> others) {
        String name = txt(body, "name");
        if (name.isEmpty() || txt(body, "description").isEmpty() || txt(body, "criteria").isEmpty()) {
            throw invalid("질문 유형 이름, 설명, 질문 생성 기준을 채워 주세요.");
        }
        JsonNode conditions = Inputs.get(body, "conditions");
        boolean complete = conditions != null && conditions.isArray() && conditions.size() > 0;
        if (complete) {
            for (JsonNode c : conditions) {
                complete = complete && completeCondition(c);
            }
        }
        if (!complete) {
            throw invalid("대상 조건마다 지원자 정보, 항목, 조건을 채워 주세요.");
        }
        for (QuestionType other : others) {
            if (other.getName().equals(name)) {
                throw ApiException.conflict("QUESTION_TYPE_EXISTS", "같은 이름의 질문 유형이 이미 있습니다.");
            }
        }
        // DB 컬럼 길이
        limit(name, NAME_MAX, "질문 유형 이름");
        limit(txt(body, "description"), TEXT_MAX, "설명");
        // 2026-11-29 검토: CLOB 에 들어가는 글과 대상 조건 수에도 상한을 둔다.
        limit(txt(body, "criteria"), GUIDE_MAX, "질문 생성 기준");
        limit(txt(body, "examples"), GUIDE_MAX, "질문 예시");
        limit(txt(body, "fallback"), FALLBACK_MAX, "대체 질문");
        limit(txt(body, "ban"), GUIDE_MAX, "금지 질문");
        if (conditions.size() > CONDITIONS_MAX) {
            throw invalid("대상 조건은 질문 유형 하나에 " + CONDITIONS_MAX + "개까지 둘 수 있습니다.");
        }
        for (JsonNode c : conditions) {
            limit(txt(c, "source"), SOURCE_MAX, "지원자 정보");
            limit(txt(c, "condition"), TEXT_MAX, "조건");
            int length = 0;
            for (JsonNode f : c.get("fields")) {
                length += txt(f).length() + 1;
            }
            if (length - 1 > TEXT_MAX) {
                throw invalid("대상 조건 하나의 항목이 너무 많습니다.");
            }
        }
    }

    /** 대상 조건 하나: 지원자 정보, 항목 하나 이상, 조건이 모두 있어야 한다. 항목은 쉼표로 이어 저장하므로 쉼표가 든 키는 받지 않는다. */
    private static boolean completeCondition(JsonNode c) {
        if (c == null || !c.isObject() || txt(c, "source").isEmpty() || txt(c, "condition").isEmpty()) {
            return false;
        }
        JsonNode fields = c.get("fields");
        if (fields == null || !fields.isArray() || fields.size() == 0) {
            return false;
        }
        for (JsonNode f : fields) {
            String key = txt(f);
            if (key.isEmpty() || key.indexOf(',') >= 0) {
                return false;
            }
        }
        return true;
    }

    private void apply(QuestionType type, JsonNode body, CurrentUser user) {
        type.setName(txt(body, "name"));
        type.setDescription(txt(body, "description"));
        type.setCriteria(txt(body, "criteria"));
        type.setConditionMode("OR".equals(txt(body, "conditionMode")) ? "OR" : "AND");
        type.setExamples(emptyToNull(txt(body, "examples")));
        type.setFallback(emptyToNull(txt(body, "fallback")));
        type.setBan(emptyToNull(txt(body, "ban")));
        type.setEnabled(!Boolean.FALSE.equals(Inputs.bool(body, "enabled")));
        type.setUpdatedAt(Times.now());
        type.setUpdatedBy(user.getName());
    }

    private List<QuestionTypeCondition> saveConditions(Long typeId, JsonNode body) {
        List<QuestionTypeCondition> saved = new ArrayList<QuestionTypeCondition>();
        for (JsonNode c : body.get("conditions")) {
            QuestionTypeCondition condition = new QuestionTypeCondition();
            condition.setQuestionTypeId(typeId);
            condition.setSource(txt(c, "source"));
            List<String> fields = new ArrayList<String>();
            for (JsonNode f : c.get("fields")) {
                fields.add(txt(f));
            }
            condition.setFields(fields);
            condition.setCondition(txt(c, "condition"));
            saved.add(conditionRepository.save(condition));
        }
        return saved;
    }

    /** 질문 유형 ID → 그 대상 조건(넣은 순서). 조건이 없는 질문 유형도 빈 목록으로 들어 있다. */
    private Map<Long, List<QuestionTypeCondition>> conditionsOf(List<QuestionType> types) {
        Map<Long, List<QuestionTypeCondition>> byType = new HashMap<Long, List<QuestionTypeCondition>>();
        Set<Long> ids = new HashSet<Long>();
        for (QuestionType type : types) {
            ids.add(type.getId());
            byType.put(type.getId(), new ArrayList<QuestionTypeCondition>());
        }
        for (List<Long> chunk : Chunks.of(ids)) {
            for (QuestionTypeCondition c : conditionRepository.findByQuestionTypeIdInOrderByIdAsc(chunk)) {
                byType.get(c.getQuestionTypeId()).add(c);
            }
        }
        return byType;
    }

    private static AgentConfigDtos.QuestionTypeDto typeDto(QuestionType type, List<QuestionTypeCondition> conditions) {
        List<AgentConfigDtos.ConditionDto> list = new ArrayList<AgentConfigDtos.ConditionDto>();
        for (QuestionTypeCondition c : conditions) {
            list.add(new AgentConfigDtos.ConditionDto(c.getSource(), new ArrayList<String>(c.getFields()),
                    nullToEmpty(c.getCondition())));
        }
        return new AgentConfigDtos.QuestionTypeDto(type.getId(), type.getName(), nullToEmpty(type.getDescription()),
                nullToEmpty(type.getCriteria()), type.getConditionMode(), list, nullToEmpty(type.getExamples()),
                nullToEmpty(type.getFallback()), nullToEmpty(type.getBan()), type.isEnabled(), Times.toOffset(type.getUpdatedAt()),
                type.getUpdatedBy());
    }
}
