package com.interview.agentconfig;

import static com.interview.agentconfig.Inputs.has;
import static com.interview.agentconfig.Inputs.invalid;
import static com.interview.agentconfig.Inputs.txt;
import static com.interview.agentconfig.Inputs.whole;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.interview.auth.CurrentUser;
import com.interview.common.ApiException;
import com.interview.questionbank.QuestionBankService;
import com.interview.recruitment.Track;

import lombok.RequiredArgsConstructor;

/**
 * 에이전트 관리: 에이전트 = 면접 종류 하나. 유형(구분 · 유형) 하나에 면접 종류 여러 개가 매달린다.
 * 관리자가 면접 종류를 더하고(다른 면접 종류의 설정을 복사할 수 있다. 같은 구분 안에서만), 이름 · 코드 · 스위치를 고치고, 지운다.
 *
 * 규칙:
 * - 같은 유형 안에서 이름과 코드는 겹치지 않는다(AGENT_NAME_DUPLICATE, AGENT_CODE_DUPLICATE).
 * - 경력의 코드는 관리자가 적고(채용 시스템이 면접 일정에 주는 값), 신입의 코드는 시스템이 KIND{id} 로 붙인다.
 * - 새 면접 종류는 사용 여부 N 으로 시작한다. 사용 여부를 켜면 everUsed 가 true 가 된다.
 * - 유형의 마지막 면접 종류(AGENT_LAST)와 쓰인 곳이 있는 면접 종류(AGENT_IN_USE)는 지울 수 없다.
 */
@Service
@RequiredArgsConstructor
public class AgentConfigService {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9_-]{1,30}$");
    private static final String PART_QUESTION = "QUESTION";
    private static final String PART_FOLLOW_UP = "FOLLOW_UP";
    private static final String PART_REPORT = "REPORT";

    private final InterviewKinds kinds;
    private final RecruitTypeRepository recruitTypeRepository;
    private final InterviewKindRepository kindRepository;
    private final QuestionTypeRepository questionTypeRepository;
    private final QuestionSettingRepository questionSettingRepository;
    private final FollowUpSettingRepository followUpSettingRepository;
    private final ReportSettingRepository reportSettingRepository;
    private final ReportItemRepository reportItemRepository;
    private final QuestionPrepService prepService;
    private final FollowUpSettingService followUpService;
    private final ReportSettingService reportService;
    private final AgentConfigProperties props;
    private final QuestionBankService questionBankService;

    /** 모든 에이전트: 구분(신입 → 경력), 유형, 유형 안의 순서대로. */
    @Transactional(readOnly = true)
    public List<AgentConfigDtos.AgentDto> list() {
        final Map<Long, RecruitType> types = new HashMap<Long, RecruitType>();
        for (RecruitType type : recruitTypeRepository.findAll()) {
            types.put(type.getId(), type);
        }
        List<InterviewKind> all = new ArrayList<InterviewKind>(kindRepository.findAll());
        Collections.sort(all, new Comparator<InterviewKind>() {
            @Override
            public int compare(InterviewKind a, InterviewKind b) {
                RecruitType ta = types.get(a.getRecruitTypeId());
                RecruitType tb = types.get(b.getRecruitTypeId());
                int c = ta.getTrack().compareTo(tb.getTrack());
                c = c != 0 ? c : Integer.compare(ta.getSortNo(), tb.getSortNo());
                c = c != 0 ? c : ta.getId().compareTo(tb.getId());
                c = c != 0 ? c : Integer.compare(a.getSortNo(), b.getSortNo());
                return c != 0 ? c : a.getId().compareTo(b.getId());
            }
        });

        // 목록은 표를 통째로 한 번씩 읽어 조립한다(면접 종류마다 따로 묻지 않게).
        Settings settings = new Settings();
        for (QuestionType q : questionTypeRepository.findAllByOrderByPriorityAscIdAsc()) {
            settings.addQuestionType(q);
        }
        for (QuestionSetting s : questionSettingRepository.findAll()) {
            settings.question.put(s.getInterviewKindId(), s);
        }
        for (FollowUpSetting s : followUpSettingRepository.findAll()) {
            settings.followUp.put(s.getInterviewKindId(), s);
        }
        for (ReportSetting s : reportSettingRepository.findAll()) {
            settings.report.put(s.getInterviewKindId(), s);
        }
        for (ReportItem item : reportItemRepository.findAll()) {
            Integer count = settings.reportItemCount.get(item.getReportSettingId());
            settings.reportItemCount.put(item.getReportSettingId(), Integer.valueOf(count == null ? 1 : count.intValue() + 1));
        }
        settings.bankCount.putAll(questionBankService.countsByAgent());
        for (InterviewKind kind : all) {
            Integer count = settings.kindCount.get(kind.getRecruitTypeId());
            settings.kindCount.put(kind.getRecruitTypeId(), Integer.valueOf(count == null ? 1 : count.intValue() + 1));
        }
        List<AgentConfigDtos.AgentDto> items = new ArrayList<AgentConfigDtos.AgentDto>();
        for (InterviewKind kind : all) {
            items.add(dto(kind, types.get(kind.getRecruitTypeId()), settings));
        }
        return items;
    }

    @Transactional(readOnly = true)
    public AgentConfigDtos.AgentDto get(Long id) {
        InterviewKind kind = kinds.get(id);
        return view(kind, kinds.typeOf(kind));
    }

    /** 면접 종류 추가. 처음에는 사용 여부 N 이다. copyFrom 이 있으면 그 면접 종류의 설정을 새 ID 로 복사한다. */
    @Transactional
    public AgentConfigDtos.AgentDto create(JsonNode body, CurrentUser user) {
        Track track = track(txt(body, "track"));
        RecruitType type = track == null ? null
                : recruitTypeRepository.findByTrackAndCode(track, txt(body, "applicantType")).orElse(null);
        if (type == null) {
            throw invalid("구분과 유형을 확인해 주세요.");
        }
        boolean experienced = track == Track.EXPERIENCED;
        if (experienced && txt(body, "code").isEmpty()) {
            throw invalid("면접 종류 코드를 적어 주세요.");
        }
        List<InterviewKind> siblings = kindRepository.findByRecruitTypeIdOrderBySortNoAscIdAsc(type.getId());
        checkName(txt(body, "name"), siblings);
        if (experienced) {
            checkCode(code(body), siblings);
        }
        InterviewKind from = copySource(body);
        if (from != null && kinds.typeOf(from).getTrack() != track) {
            throw ApiException.badRequest("COPY_TRACK_MISMATCH", "신입과 경력은 참고하는 지원자 정보가 달라 서로 복사할 수 없습니다.");
        }

        int sortNo = 0;
        for (InterviewKind sibling : siblings) {
            sortNo = Math.max(sortNo, sibling.getSortNo());
        }
        Boolean liveEnabled = Inputs.bool(body, "liveEnabled");
        InterviewKind kind = new InterviewKind();
        kind.setRecruitTypeId(type.getId());
        kind.setName(txt(body, "name"));
        kind.setSortNo(sortNo + 1);
        kind.setLiveEnabled(liveEnabled != null ? liveEnabled.booleanValue() : from != null && from.isLiveEnabled());
        kind.setEnabled(false);
        kind.setEverUsed(false);
        // 신입은 일정 파일에 면접 종류 칸이 없어 코드를 시스템이 붙인다(번호를 받은 뒤에). 경력은 관리자가 적은 코드를 쓴다.
        kind.setCode(experienced ? code(body) : null);
        kindRepository.save(kind);
        if (!experienced) {
            kind.setCode("KIND" + kind.getId());
        }
        kindRepository.saveAndFlush(kind);

        if (from != null) {
            List<String> parts = copyParts(body);
            if (parts.contains(PART_QUESTION)) {
                prepService.copy(from, kind, user);
            }
            if (parts.contains(PART_FOLLOW_UP)) {
                followUpService.copy(from, track, kind, user);
            }
            if (parts.contains(PART_REPORT)) {
                reportService.copy(from, track, kind, user);
            }
        }
        return view(kind, type);
    }

    /** 보낸 것만 바꾼다: name, code(경력만), liveEnabled, enabled. */
    @Transactional
    public AgentConfigDtos.AgentDto patch(Long id, JsonNode body, CurrentUser user) {
        InterviewKind kind = kinds.get(id);
        RecruitType type = kinds.typeOf(kind);
        boolean hasName = has(body, "name");
        boolean hasCode = has(body, "code");
        if (hasName || hasCode) {
            if (hasCode && type.getTrack() != Track.EXPERIENCED) {
                throw invalid("신입의 면접 종류 코드는 시스템이 정합니다.");
            }
            // 코드는 쓰인 곳이 없을 때만 바꾼다(이미 이어진 면접 일정 · 질문이 끊기지 않게).
            if (hasCode && !code(body).equals(kind.getCode()) && usageOf(kind, type).isAny()) {
                throw ApiException.conflict("AGENT_IN_USE", "이 면접 종류로 만든 질문이나 면접 일정이 있어 코드를 바꿀 수 없습니다.");
            }
            List<InterviewKind> siblings = new ArrayList<InterviewKind>();
            for (InterviewKind sibling : kindRepository.findByRecruitTypeIdOrderBySortNoAscIdAsc(type.getId())) {
                if (!sibling.getId().equals(kind.getId())) {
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
                kind.setName(txt(body, "name"));
            }
            if (hasCode) {
                kind.setCode(code(body));
            }
        }
        Boolean liveEnabled = Inputs.bool(body, "liveEnabled");
        if (liveEnabled != null) {
            kind.setLiveEnabled(liveEnabled.booleanValue());
        }
        Boolean enabled = Inputs.bool(body, "enabled");
        if (enabled != null) {
            kind.setEnabled(enabled.booleanValue());
            if (kind.isEnabled()) {
                kind.setEverUsed(true);
            }
        }
        kindRepository.saveAndFlush(kind);
        return view(kind, type);
    }

    /** 면접 종류와 그 설정(질문 유형, 질문 생성 설정, 꼬리 질문 추천, 리포트 작성)을 지운다. */
    @Transactional
    public void delete(Long id) {
        InterviewKind kind = kinds.get(id);
        RecruitType type = kinds.typeOf(kind);
        if (kindRepository.countByRecruitTypeId(type.getId()) <= 1) {
            throw ApiException.conflict("AGENT_LAST", "유형마다 면접 종류가 하나는 있어야 합니다.");
        }
        AgentConfigDtos.Usage use = usageOf(kind, type);
        if (use.isAny()) {
            throw ApiException.conflict("AGENT_IN_USE", useText(use) + "이 있어 지울 수 없습니다. 대신 사용 여부를 N으로 바꿔 주세요.");
        }
        prepService.deleteAllOf(kind.getId());
        followUpService.deleteAllOf(kind.getId());
        reportService.deleteAllOf(kind.getId());
        kindRepository.delete(kind);
    }

    /**
     * 이 면접 종류가 쓰인 곳: 이 면접 종류로 질문을 만든 지원자 수, 면접 일정 수, 질문 은행의 질문 수.
     * 질문 은행의 질문 수만 센다. 지원자 수와 면접 일정 수는 0 이다: 지원자 · 면접 일정을 면접 종류에 이어 저장하는 것이 아직 없다. 생기면 여기서 센다.
     */
    AgentConfigDtos.Usage usageOf(InterviewKind kind, RecruitType type) {
        return usage(questionBankService.countOfAgent(kind.getId()));
    }

    private static AgentConfigDtos.Usage usage(long bank) {
        return new AgentConfigDtos.Usage(0, 0, bank);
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
        if (use.getBank() > 0) {
            parts.add("질문 은행의 질문(" + use.getBank() + "개)");
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            sb.append(sb.length() > 0 ? " · " : "").append(part);
        }
        return sb.toString();
    }

    /** 면접 종류 하나의 응답. 그 면접 종류의 설정만 읽는다. */
    private AgentConfigDtos.AgentDto view(InterviewKind kind, RecruitType type) {
        Settings settings = new Settings();
        for (QuestionType q : questionTypeRepository.findByInterviewKindIdOrderByPriorityAscIdAsc(kind.getId())) {
            settings.addQuestionType(q);
        }
        QuestionSetting question = questionSettingRepository.findByInterviewKindId(kind.getId()).orElse(null);
        if (question != null) {
            settings.question.put(kind.getId(), question);
        }
        FollowUpSetting followUp = followUpSettingRepository.findByInterviewKindId(kind.getId()).orElse(null);
        if (followUp != null) {
            settings.followUp.put(kind.getId(), followUp);
        }
        ReportSetting report = reportSettingRepository.findByInterviewKindId(kind.getId()).orElse(null);
        if (report != null) {
            settings.report.put(kind.getId(), report);
            settings.reportItemCount.put(report.getId(),
                    Integer.valueOf(reportItemRepository.findByReportSettingIdOrderBySortNoAscIdAsc(report.getId()).size()));
        }
        settings.bankCount.put(kind.getId(), Long.valueOf(questionBankService.countOfAgent(kind.getId())));
        settings.kindCount.put(type.getId(), Integer.valueOf((int) kindRepository.countByRecruitTypeId(type.getId())));
        return dto(kind, type, settings);
    }

    private AgentConfigDtos.AgentDto dto(InterviewKind kind, RecruitType type, Settings settings) {
        List<AgentConfigDtos.QuestionTypeBrief> briefs = new ArrayList<AgentConfigDtos.QuestionTypeBrief>();
        List<QuestionType> questionTypes = settings.questionTypes.get(kind.getId());
        if (questionTypes != null) {
            for (QuestionType q : questionTypes) {
                briefs.add(new AgentConfigDtos.QuestionTypeBrief(q.getId(), q.getName(), q.isEnabled()));
            }
        }
        QuestionSetting question = settings.question.get(kind.getId());
        ReportSetting report = settings.report.get(kind.getId());
        int reportItemCount;
        if (report == null) {
            reportItemCount = reportService.defaultItemCount(kind, type.getTrack());
        } else {
            Integer count = settings.reportItemCount.get(report.getId());
            reportItemCount = count == null ? 0 : count.intValue();
        }
        Integer kindCount = settings.kindCount.get(type.getId());
        Long bankCount = settings.bankCount.get(kind.getId());
        return new AgentConfigDtos.AgentDto(kind.getId(), type.getTrack(), type.getCode(), kind.getCode(), kind.getName(),
                kind.getSortNo(), kind.isLiveEnabled(), kind.isEnabled(), kind.isEverUsed(), briefs,
                prepService.maxQuestions(question), prepService.maxFollowUps(question),
                followUpService.countOf(settings.followUp.get(kind.getId())), reportItemCount,
                usage(bankCount == null ? 0 : bankCount.longValue()),
                kindCount == null || kindCount.intValue() <= 1);
    }

    /** 이름 검사: 빈칸, 글자 수, 같은 유형 안의 중복. */
    private void checkName(String name, List<InterviewKind> siblings) {
        if (name.isEmpty()) {
            throw invalid("면접 종류 이름을 적어 주세요.");
        }
        if (name.length() > props.getNameMaxLength()) {
            throw invalid("면접 종류 이름은 " + props.getNameMaxLength() + "자까지 쓸 수 있습니다.");
        }
        for (InterviewKind sibling : siblings) {
            if (name.equals(sibling.getName())) {
                throw ApiException.conflict("AGENT_NAME_DUPLICATE", "같은 유형에 같은 이름의 면접 종류가 있습니다.");
            }
        }
    }

    /** 코드 검사: 형식, 같은 유형 안의 중복. */
    private static void checkCode(String code, List<InterviewKind> siblings) {
        if (!CODE.matcher(code).matches()) {
            throw invalid("면접 종류 코드는 영문 대문자 · 숫자 · _ · - 로 30자까지 적어 주세요.");
        }
        for (InterviewKind sibling : siblings) {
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

    /** copyFrom.agentId 가 가리키는 면접 종류. 복사하지 않으면 null. */
    private InterviewKind copySource(JsonNode body) {
        JsonNode agentId = Inputs.get(Inputs.get(body, "copyFrom"), "agentId");
        if (agentId == null || agentId.isNull()) {
            return null;
        }
        Long id = whole(agentId);
        if (id == null) {
            throw ApiException.notFound("AGENT_NOT_FOUND", "에이전트를 찾을 수 없습니다.");
        }
        return id.longValue() == 0 ? null : kinds.get(id);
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

    /** 응답을 조립할 때 쓰는, 면접 종류 ID 로 찾는 설정 묶음. */
    private static class Settings {
        final Map<Long, List<QuestionType>> questionTypes = new HashMap<Long, List<QuestionType>>();
        final Map<Long, QuestionSetting> question = new HashMap<Long, QuestionSetting>();
        final Map<Long, FollowUpSetting> followUp = new HashMap<Long, FollowUpSetting>();
        final Map<Long, ReportSetting> report = new HashMap<Long, ReportSetting>();
        /** 리포트 설정 ID → 항목 수. */
        final Map<Long, Integer> reportItemCount = new HashMap<Long, Integer>();
        /** 유형 ID → 면접 종류 수. */
        final Map<Long, Integer> kindCount = new HashMap<Long, Integer>();
        /** 면접 종류 ID → 질문 은행의 질문 수. */
        final Map<Long, Long> bankCount = new HashMap<Long, Long>();

        void addQuestionType(QuestionType q) {
            List<QuestionType> list = questionTypes.get(q.getInterviewKindId());
            if (list == null) {
                list = new ArrayList<QuestionType>();
                questionTypes.put(q.getInterviewKindId(), list);
            }
            list.add(q);
        }
    }

    /** 표가 비어 있으면 유형 일곱 가지와 유형마다 면접 종류 둘(인성 면접, 직무 면접)을 넣는다. 넣었으면 true. */
    @Transactional
    public boolean insertDefaultsIfEmpty() {
        if (recruitTypeRepository.count() > 0) {
            return false;
        }
        for (RecruitType type : AgentConfigDefaults.recruitTypes()) {
            recruitTypeRepository.save(type);
            for (InterviewKind kind : AgentConfigDefaults.interviewKinds(type)) {
                kindRepository.save(kind);
            }
        }
        return true;
    }
}
