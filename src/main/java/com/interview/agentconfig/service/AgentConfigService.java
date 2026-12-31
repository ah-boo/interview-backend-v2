package com.interview.agentconfig.service;

import static com.interview.agentconfig.service.Inputs.has;
import static com.interview.agentconfig.service.Inputs.invalid;
import static com.interview.agentconfig.service.Inputs.txt;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.entity.FollowUpSetting;
import com.interview.agentconfig.entity.QuestionGenerationSetting;
import com.interview.agentconfig.entity.QuestionType;
import com.interview.agentconfig.entity.ReportItem;
import com.interview.agentconfig.repository.AgentRepository;
import com.interview.agentconfig.repository.FollowUpSettingRepository;
import com.interview.agentconfig.repository.QuestionGenerationSettingRepository;
import com.interview.agentconfig.repository.QuestionTypeRepository;
import com.interview.agentconfig.repository.ReportItemRepository;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;

import lombok.RequiredArgsConstructor;

/**
 * 에이전트(= 면접 종류) 목록, 추가, 고치기, 지우기.
 * 구분 → 유형 → 면접 종류 여러 개. 유형은 정해진 다섯 가지(신입 셋 · 경력 둘)이고 면접 종류는 관리자가 더하고 지우고 이름을 고친다.
 * 표는 새 DB 구상(`docs/db-v2/20261204/agent-db.md`)을 따른다: 글자 ID, 지우면 지움 표시, 에이전트를 만들 때 설정 세 줄을 함께 만든다.
 */
@Service
@RequiredArgsConstructor
public class AgentConfigService {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9_-]{1,30}$");
    /** 신입은 면접 방이 없어 면접 AI 를 켜지 못한다(2026-12-15). */
    private static final String NEW_GRAD_NO_LIVE = "신입 면접 종류는 면접 AI를 쓰지 않습니다.";
    private static final String PART_QUESTION = "QUESTION";
    private static final String PART_FOLLOW_UP = "FOLLOW_UP";
    private static final String PART_REPORT = "REPORT";
    /** 신입 면접 종류 코드의 머리글자. 뒤에 에이전트 ID 의 날짜 · 번호 16자리가 붙는다(`agent-db.md` 2절 3번. ID 가 겹치지 않으니 코드도 겹치지 않는다). */
    private static final int ID_PREFIX_LENGTH = 3;
    private static final String NEW_GRAD_CODE_PREFIX = "KIND_";

    private final Agents agents;
    private final AgentRepository agentRepository;
    private final QuestionTypeRepository questionTypeRepository;
    private final QuestionGenerationSettingRepository questionSettingRepository;
    private final FollowUpSettingRepository followUpSettingRepository;
    private final ReportItemRepository reportItemRepository;
    private final QuestionPrepService prepService;
    private final FollowUpSettingService followUpService;
    private final ReportSettingService reportService;
    private final AgentConfigProperties props;
    private final List<AgentUsageSource> usageSources;

    /** 모든 에이전트: 구분(신입 → 경력), 유형, 유형 안의 순서대로. */
    @Transactional(readOnly = true)
    public List<AgentConfigDtos.AgentDto> list() {
        List<Agent> all = agents.sorted(agentRepository.findByDeletedFalse());
        // 목록은 표를 통째로 한 번씩 읽어 조립한다(에이전트마다 따로 묻지 않게).
        Settings settings = new Settings();
        for (QuestionType q : questionTypeRepository.findByDeletedFalseOrderBySortOrderAscIdAsc()) {
            settings.addQuestionType(q);
        }
        for (QuestionGenerationSetting s : questionSettingRepository.findByDeletedFalse()) {
            settings.question.put(s.getAgentId(), s);
        }
        for (FollowUpSetting s : followUpSettingRepository.findByDeletedFalse()) {
            settings.followUpCount.put(s.getAgentId(), Integer.valueOf(s.getCount()));
        }
        for (ReportItem item : reportItemRepository.findByDeletedFalse()) {
            increase(settings.reportItemCount, item.getAgentId());
        }
        for (AgentUsageSource source : usageSources) {
            add(settings.applicantCount, source.applicantsByAgent());
            add(settings.interviewCount, source.interviewsByAgent());
        }
        for (Agent agent : all) {
            increase(settings.kindCount, agent.getApplicantType());
            // 유형 안의 순서: 직무 → 인성 → 그 밖은 에이전트 ID 순(= 더한 순서. 2026-12-14 sort_order 칸을 없앴다. 2026-12-18 직무 먼저). all 이 그 순서다
            settings.order.put(agent.getId(), settings.kindCount.get(agent.getApplicantType()));
        }
        List<AgentConfigDtos.AgentDto> items = new ArrayList<AgentConfigDtos.AgentDto>();
        for (Agent agent : all) {
            items.add(dto(agent, settings));
        }
        return items;
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.AgentDto get(String id) {
        return view(agents.get(id));
    }

    /**
     * 면접 종류 추가. 같은 트랜잭션에서 에이전트 한 줄과 설정 세 줄(질문 준비 · 꼬리 질문 추천 · 리포트 작성)을 만든다.
     * 처음에는 사용 여부 N 이다. copyFrom 이 있으면 고른 부분을 그 면접 종류에서 새 ID 로 복사하고, 나머지는 기본값으로 채운다.
     */
    @Transactional
    public AgentConfigDtos.AgentDto create(JsonNode body, CurrentUser user) {
        Track track = track(txt(body, "track"));
        String typeCode = txt(body, "applicantType");
        // 유형은 ApplicantType 이어야 하고 그 구분의 것이어야 한다(표에 CHECK 가 없다).
        if (!agents.types().is(track, typeCode)) {
            throw invalid("구분과 유형을 확인해 주세요.");
        }
        boolean experienced = track == Track.EXPERIENCED;
        if (experienced && txt(body, "code").isEmpty()) {
            throw invalid("면접 종류 코드를 적어 주세요.");
        }
        List<Agent> siblings = agents.siblings(typeCode);
        checkName(txt(body, "name"), siblings);
        if (experienced) {
            checkCode(code(body), siblings);
        }
        Agent from = copySource(body);
        if (from != null && from.getTrack() != track) {
            throw ApiException.badRequest("COPY_TRACK_MISMATCH", "신입과 경력은 참고하는 지원자 정보가 달라 서로 복사할 수 없습니다.");
        }

        Boolean liveEnabled = Inputs.bool(body, "liveEnabled");
        if (!experienced && Boolean.TRUE.equals(liveEnabled)) {
            throw invalid(NEW_GRAD_NO_LIVE);
        }
        Agent agent = new Agent();
        agent.setTrack(track);
        agent.setApplicantType(typeCode);
        agent.setName(txt(body, "name"));
        // 신입은 면접 방이 없어 면접 AI 를 쓰지 않는다(2026-12-15)
        agent.setLiveEnabled(Boolean.valueOf(experienced && (liveEnabled != null ? liveEnabled.booleanValue() : from != null && from.isLiveEnabled())));
        agent.setEnabled(Boolean.FALSE);
        // 신입은 일정 파일에 면접 종류 칸이 없어 코드를 시스템이 붙인다(ID 를 받은 뒤에). 경력은 관리자가 적은 코드를 쓴다.
        agent.setCode(experienced ? code(body) : NEW_GRAD_CODE_PREFIX);
        agent.stamp(Agents.who(user), Times.now());
        agentRepository.save(agent);
        if (!experienced) {
            agent.setCode(NEW_GRAD_CODE_PREFIX + agent.getId().substring(ID_PREFIX_LENGTH));
        }
        agentRepository.flush();

        List<String> parts = from == null ? Collections.<String>emptyList() : copyParts(body);
        prepService.createFor(agent, parts.contains(PART_QUESTION) ? from : null, user);
        followUpService.createFor(agent, parts.contains(PART_FOLLOW_UP) ? from : null, user);
        reportService.createFor(agent, parts.contains(PART_REPORT) ? from : null, user);
        agentRepository.flush();
        return view(agent);
    }

    /** 보낸 것만 바꾼다: name, code(경력만), liveEnabled, enabled. */
    @Transactional
    public AgentConfigDtos.AgentDto patch(String id, JsonNode body, CurrentUser user) {
        Agent agent = agents.get(id);
        boolean hasName = has(body, "name");
        boolean hasCode = has(body, "code");
        if (hasName || hasCode) {
            if (hasCode && agent.getTrack() != Track.EXPERIENCED) {
                throw invalid("신입의 면접 종류 코드는 시스템이 정합니다.");
            }
            // 코드는 쓰인 곳이 없을 때만 바꾼다(이미 이어진 면접 일정 · 질문이 끊기지 않게).
            if (hasCode && !code(body).equals(agent.getCode()) && usageOf(agent).isAny()) {
                throw ApiException.conflict("AGENT_IN_USE", "이 면접 종류로 만든 질문이나 면접 일정이 있어 코드를 바꿀 수 없습니다.");
            }
            List<Agent> siblings = new ArrayList<Agent>();
            for (Agent sibling : agents.siblings(agent.getApplicantType())) {
                if (!sibling.getId().equals(agent.getId())) {
                    siblings.add(sibling);
                }
            }
            if (hasName) {
                checkName(txt(body, "name"), siblings);
            }
            if (hasCode) {
                checkCode(code(body), siblings);
            }
            if (hasName) {
                agent.setName(txt(body, "name"));
            }
            if (hasCode) {
                agent.setCode(code(body));
            }
        }
        Boolean liveEnabled = Inputs.bool(body, "liveEnabled");
        if (liveEnabled != null) {
            if (liveEnabled && agent.getTrack() != Track.EXPERIENCED) {
                throw invalid(NEW_GRAD_NO_LIVE);
            }
            agent.setLiveEnabled(liveEnabled);
        }
        Boolean enabled = Inputs.bool(body, "enabled");
        if (enabled != null) {
            agent.setEnabled(enabled);
        }
        agent.touch(Agents.who(user), Times.now());
        agentRepository.flush();
        return view(agent);
    }

    /** 에이전트와 그 설정(질문 준비 · 질문 유형 · 꼬리 질문 추천 · 리포트 작성 · 리포트 항목)을 한 트랜잭션에서 지움 표시한다. */
    @Transactional
    public void delete(String id, CurrentUser user) {
        Agent agent = agents.get(id);
        if (agentRepository.countByApplicantTypeAndDeletedFalse(agent.getApplicantType()) <= 1) {
            throw ApiException.conflict("AGENT_LAST", "유형마다 면접 종류가 하나는 있어야 합니다.");
        }
        AgentConfigDtos.Usage use = usageOf(agent);
        if (use.isAny()) {
            throw ApiException.conflict("AGENT_IN_USE", useText(use) + "이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요.");
        }
        String who = Agents.who(user);
        LocalDateTime now = Times.now();
        prepService.removeAllOf(agent.getId(), who, now);
        followUpService.removeOf(agent.getId(), who, now);
        reportService.removeAllOf(agent.getId(), who, now);
        agent.remove(who, now);
    }

    /**
     * 이 면접 종류가 쓰인 곳: 이 면접 종류로 질문을 만든 지원자 수, 면접 일정 수.
     * 저장하지 않고 읽을 때 센다(지운 것은 세지 않는다). 질문 묶음과 면접 일정은 그 주인 기능(경력 · 신입)이 세어 준다({@link AgentUsageSource}).
     */
    AgentConfigDtos.Usage usageOf(Agent agent) {
        long applicants = 0;
        long interviews = 0;
        for (AgentUsageSource source : usageSources) {
            applicants += source.applicantsOf(agent.getId());
            interviews += source.interviewsOf(agent.getId());
        }
        return new AgentConfigDtos.Usage(applicants, interviews);
    }

    private static void add(Map<String, Long> sum, Map<String, Long> counts) {
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            Long before = sum.get(e.getKey());
            sum.put(e.getKey(), Long.valueOf((before == null ? 0 : before.longValue()) + e.getValue().longValue()));
        }
    }

    private static long count(Map<String, Long> counts, String agentId) {
        Long count = counts.get(agentId);
        return count == null ? 0 : count.longValue();
    }

    /** 쓰인 곳을 한 줄로(0 인 것은 뺀다). */
    private static String useText(AgentConfigDtos.Usage use) {
        List<String> parts = new ArrayList<String>();
        if (use.getApplicants() > 0) {
            parts.add("이 면접 종류로 만든 질문(" + use.getApplicants() + "명)");
        }
        if (use.getInterviews() > 0) {
            parts.add("면접 일정(" + use.getInterviews() + "건)");
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            sb.append(sb.length() > 0 ? " · " : "").append(part);
        }
        return sb.toString();
    }

    /** 에이전트 하나의 응답. 그 에이전트의 설정만 읽는다. */
    private AgentConfigDtos.AgentDto view(Agent agent) {
        Settings settings = new Settings();
        for (QuestionType q : questionTypeRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(agent.getId())) {
            settings.addQuestionType(q);
        }
        settings.question.put(agent.getId(), prepService.setting(agent.getId()));
        settings.followUpCount.put(agent.getId(), Integer.valueOf(followUpService.get(agent.getId()).getCount()));
        settings.reportItemCount.put(agent.getId(),
                Integer.valueOf(reportItemRepository.findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(agent.getId()).size()));
        AgentConfigDtos.Usage use = usageOf(agent);
        settings.applicantCount.put(agent.getId(), Long.valueOf(use.getApplicants()));
        settings.interviewCount.put(agent.getId(), Long.valueOf(use.getInterviews()));
        settings.kindCount.put(agent.getApplicantType(),
                Integer.valueOf((int) agentRepository.countByApplicantTypeAndDeletedFalse(agent.getApplicantType())));
        settings.order.put(agent.getId(), Integer.valueOf(agents.siblings(agent.getApplicantType()).indexOf(agent) + 1));
        return dto(agent, settings);
    }

    private AgentConfigDtos.AgentDto dto(Agent agent, Settings settings) {
        List<AgentConfigDtos.QuestionTypeBrief> briefs = new ArrayList<AgentConfigDtos.QuestionTypeBrief>();
        List<QuestionType> questionTypes = settings.questionTypes.get(agent.getId());
        if (questionTypes != null) {
            for (QuestionType q : questionTypes) {
                briefs.add(new AgentConfigDtos.QuestionTypeBrief(q.getId(), q.getName(), q.isEnabled(), q.getRank()));
            }
        }
        QuestionGenerationSetting question = settings.question.get(agent.getId());
        Integer followUpCount = settings.followUpCount.get(agent.getId());
        Integer reportItemCount = settings.reportItemCount.get(agent.getId());
        Integer kindCount = settings.kindCount.get(agent.getApplicantType());
        return new AgentConfigDtos.AgentDto(agent.getId(), agent.getTrack(), agent.getApplicantType(), agent.getCode(), agent.getName(),
                orderOf(settings, agent), agent.isLiveEnabled(), agent.isEnabled(), briefs,
                question == null ? props.maxQuestions(agent.getTrack()).getDefaultValue() : question.getMaxQuestions(),
                question == null ? props.getMaxFollowUps().getDefaultValue() : question.getMaxFollowUps(),
                followUpCount == null ? props.getFollowUpCount().getDefaultValue() : followUpCount.intValue(),
                reportItemCount == null ? 0 : reportItemCount.intValue(),
                new AgentConfigDtos.Usage(count(settings.applicantCount, agent.getId()), count(settings.interviewCount, agent.getId())),
                kindCount == null || kindCount.intValue() <= 1);
    }

    /** 이름 검사: 빈칸, 글자 수, 같은 유형 안의 중복. */
    private void checkName(String name, List<Agent> siblings) {
        if (name.isEmpty()) {
            throw invalid("면접 종류 이름을 적어 주세요.");
        }
        if (name.length() > props.getNameMaxLength()) {
            throw invalid("면접 종류 이름은 " + props.getNameMaxLength() + "자까지 쓸 수 있습니다.");
        }
        for (Agent sibling : siblings) {
            if (name.equals(sibling.getName())) {
                throw ApiException.conflict("AGENT_NAME_DUPLICATE", "같은 유형에 같은 이름의 면접 종류가 있습니다.");
            }
        }
    }

    /** 코드 검사: 형식, 같은 유형 안의 중복. */
    private static void checkCode(String code, List<Agent> siblings) {
        if (!CODE.matcher(code).matches()) {
            throw invalid("면접 종류 코드는 영문 대문자 · 숫자 · _ · - 로 30자까지 적어 주세요.");
        }
        for (Agent sibling : siblings) {
            if (code.equals(sibling.getCode())) {
                throw ApiException.conflict("AGENT_CODE_DUPLICATE", "같은 유형에 같은 코드의 면접 종류가 있습니다.");
            }
        }
    }

    /** 적은 코드는 대문자로 바꿔 쓴다. */
    private static String code(JsonNode body) {
        return txt(body, "code").toUpperCase(Locale.ROOT);
    }

    private static Track track(String value) {
        for (Track track : Track.values()) {
            if (track.name().equals(value)) {
                return track;
            }
        }
        return null;
    }

    /** copyFrom.agentId 가 가리키는 에이전트. 복사하지 않으면 null. */
    private Agent copySource(JsonNode body) {
        String agentId = txt(Inputs.get(Inputs.get(body, "copyFrom"), "agentId"));
        return agentId.isEmpty() ? null : agents.get(agentId);
    }

    /** 복사할 것. parts 를 보내지 않으면 셋 다. */
    private static List<String> copyParts(JsonNode body) {
        JsonNode parts = Inputs.get(Inputs.get(body, "copyFrom"), "parts");
        if (parts == null || !parts.isArray()) {
            return Arrays.asList(PART_QUESTION, PART_FOLLOW_UP, PART_REPORT);
        }
        List<String> list = new ArrayList<String>();
        for (JsonNode part : parts) {
            list.add(txt(part));
        }
        return list;
    }

    private static <K> void increase(Map<K, Integer> counts, K key) {
        Integer count = counts.get(key);
        counts.put(key, Integer.valueOf(count == null ? 1 : count.intValue() + 1));
    }

    private static int orderOf(Settings settings, Agent agent) {
        Integer order = settings.order.get(agent.getId());
        return order == null || order.intValue() < 1 ? 1 : order.intValue();
    }

    /** 응답을 조립할 때 쓰는, 에이전트 ID 로 찾는 설정 묶음. */
    private static class Settings {
        final Map<String, List<QuestionType>> questionTypes = new HashMap<String, List<QuestionType>>();
        final Map<String, QuestionGenerationSetting> question = new HashMap<String, QuestionGenerationSetting>();
        final Map<String, Integer> followUpCount = new HashMap<String, Integer>();
        final Map<String, Integer> reportItemCount = new HashMap<String, Integer>();
        /** 유형 코드 → 면접 종류 수. */
        final Map<String, Integer> kindCount = new HashMap<String, Integer>();
        /** 에이전트 ID → 유형 안의 순서(1부터, 에이전트 ID 순). */
        final Map<String, Integer> order = new HashMap<String, Integer>();
        /** 에이전트 ID → 질문 묶음을 만든 지원자 수. */
        final Map<String, Long> applicantCount = new HashMap<String, Long>();
        /** 에이전트 ID → 맞춰진 면접 일정 수. */
        final Map<String, Long> interviewCount = new HashMap<String, Long>();

        void addQuestionType(QuestionType q) {
            List<QuestionType> list = questionTypes.get(q.getAgentId());
            if (list == null) {
                list = new ArrayList<QuestionType>();
                questionTypes.put(q.getAgentId(), list);
            }
            list.add(q);
        }
    }

    /**
     * 표가 비어 있으면(지움 표시한 줄도 없으면) ApplicantType 가운데 에이전트를 두는 유형마다 면접 종류 둘(처음 값이면 열. 이름은 InterviewType.firstName)과 그 설정을 넣는다. 넣었으면 true.
     * 서버가 넣은 줄의 등록아이디는 SYSTEM 이다. 질문 유형은 넣지 않는다(빈 채로 시작한다).
     */
    @Transactional
    public boolean insertDefaultsIfEmpty() {
        if (agentRepository.count() > 0) {
            return false;
        }
        LocalDateTime now = Times.now();
        for (Agent agent : AgentConfigDefaults.agents(agents.types())) {
            agent.stamp(AuditedRow.SYSTEM, now);
            agentRepository.save(agent);
            prepService.createFor(agent, null, null);
            followUpService.createFor(agent, null, null);
            reportService.createFor(agent, null, null);
        }
        return true;
    }
    /** 에이전트 유형 코드의 이름(ApplicantType 의 에이전트 이름). 모르는 코드면 코드 그대로, 비어 있으면 null. Agent 요청의 applicantTypeName 에 쓴다. */
    @Transactional(readOnly = true)
    public String applicantTypeName(String typeCode) {
        if (typeCode == null || typeCode.trim().isEmpty()) {
            return null;
        }
        return agents.types().name(typeCode.trim());
    }
}
