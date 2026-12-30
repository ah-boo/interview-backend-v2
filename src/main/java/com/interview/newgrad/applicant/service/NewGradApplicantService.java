package com.interview.newgrad.applicant.service;

import static com.interview.newgrad.common.service.NewGradStore.n;
import static com.interview.newgrad.common.service.NewGradStore.s;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.dto.ApplicantType;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.common.service.NewGradProperties;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.common.service.NewGradViews;
import com.interview.newgrad.generation.entity.NewGradKindReport;
import com.interview.newgrad.generation.entity.NewGradPreInterviewReport;
import com.interview.newgrad.generation.entity.NewGradQuestionSet;
import com.interview.newgrad.generation.entity.NewGradRegenPlan;
import com.interview.newgrad.generation.entity.NewGradRegenPlanKey;
import com.interview.newgrad.generation.repository.NewGradRegenPlanRepository;
import com.interview.newgrad.generation.service.NewGradBrief;
import com.interview.newgrad.generation.service.NewGradCandidates;
import com.interview.newgrad.generation.service.NewGradGeneration;
import com.interview.newgrad.generation.service.NewGradQuestions;
import com.interview.newgrad.generation.service.NewGradRegenPlanRunner;
import com.interview.newgrad.schedule.service.NewGradGroups;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.service.NewGradSeasons;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 지원자 · 질문: 지원자 정보 파일 8종을 올리고, 지원자마다 만들어진 질문과 사전 리포트를 보고, 필요한 지원자만 다시 만든다.
 * - 지원자 정보는 채용 시즌마다 새 DB 구상의 표 9개에 줄 단위로 둔다(2026-12-05. {@link NewGradStore}).
 * - 같은 정보를 다시 올리면 그 정보의 줄을 모두 지우고 새로 넣는다(2026-12-14). 다만 면접일이 지난 지원자의 줄은 앞의 것을 그대로 둔다(kept).
 * - 지원자의 유형은 기본사항의 채용차수로 지원자마다 정한다(2026-12-21. 짝은 newgrad-columns.yml 의 round-types, 짝이 없거나 비면 공채.
 *   파일의 "유형" 열은 읽지 않는다. 2026-12-14 ~ 12-20 에는 채용 시즌의 유형이었다).
 * - 지원자 목록은 기본사항의 줄이다.
 * - 질문 만들기 · 예약 · 질문 엑셀도 채용 시즌마다 따로다. 질문 생성 결과는 {@link NewGradQuestions} 가 새 표(사전 리포트 · 질문 묶음 · 질문)에서 읽고,
 *   만들기는 {@link NewGradGeneration} 이 한다.
 * - 지원자 정보를 다시 올려 내용이 바뀐 지원자의 사전 리포트 · 질문은 "다시 만들 것"으로 표시한다(저녁 자동 생성이 다시 만든다).
 *   기본사항에서 빠진 지원자의 사전 리포트 · 질문은 지움으로 표시한다.
 */
@Service
@RequiredArgsConstructor
public class NewGradApplicantService {

    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final NewGradNames names;
    private final NewGradFileReader reader;
    private final NewGradQuestions questions;
    private final NewGradProperties props;
    private final NewGradGeneration generation;
    private final NewGradRegenPlanRepository planRepository;
    private final NewGradApplicantList applicantList;
    private final NewGradRowMapper rowMapper;
    private final com.interview.persona.service.PersonaService personaService;

    // ---- 파일 ----

    @Transactional(readOnly = true)
    public ObjectNode files(String seasonId) {
        String recruitmentId = seasons.resolve(seasonId).getId();
        NewGradNames.Lookup who = names.lookup();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            ObjectNode item = items.addObject();
            item.put("table", t[0]);
            item.put("name", t[1]);
            item.set("upload", NewGradViews.uploadOrNull(store.uploadOf(recruitmentId, t[0]), who));
        }
        out.put("applicantCount", store.applicantCount(recruitmentId));
        // 기본사항에 없는 접수번호의 줄 수(다른 일곱 정보를 합쳐서)
        out.put("orphanRows", store.orphanRows(recruitmentId));
        return out;
    }

    /**
     * 지원자 정보 파일 하나를 그 채용 시즌에 올린다(마감한 시즌이면 409 SEASON_CLOSED).
     * 그 정보의 표 전체를 파일의 줄로 바꾼다({@link #replace}). 어느 파일이든 먼저 올릴 수 있다(2026-12-14).
     * 지원자의 유형은 채용차수로 정한다(2026-12-21. {@link NewGradRowMapper#typeOf}). 기본사항이면 응답의 unmatchedRounds 에
     * 짝이 없는(또는 빈) 채용차수라 공채로 본 줄 수를 알린다. 파일의 "유형" 열은 읽지 않는다.
     */
    @Transactional
    public ObjectNode upload(String seasonId, String table, MultipartFile file, CurrentUser user) {
        NewGradRecruitment season = seasons.writable(seasonId);
        String recruitmentId = season.getId();
        String fileName = NewGradViews.excelName(file);
        String key = table == null ? "" : table.trim();
        String name = NewGradKinds.tableName(key);
        if (name == null) {
            throw NewGradViews.invalid("어느 정보의 파일인지 골라 주세요.");
        }
        NewGradFileReader.Result read;
        try {
            read = reader.read(key, file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("FILE_UNREADABLE", "파일을 읽을 수 없습니다.");
        }
        boolean basic = NewGradKinds.APPLICANT.equals(key);
        NewGradStore.Snapshot before = store.snapshot(season);
        LocalDateTime now = Times.now();
        String who = NewGradNames.who(user);
        int kept = replace(before, key, read.getRows(), read.getLines(), who, now);
        // 줄을 지우면서 영속성 컨텍스트가 비워졌다: 시즌을 다시 읽어 수정 칸을 고친다(상태는 면접 날짜로만 바뀐다. 2026-12-15)
        seasons.uploaded(recruitmentId, basic, who, now);

        // 내용이 바뀐 지원자의 사전 리포트 · 질문은 "다시 만들 것"으로, 기본사항에서 빠진 지원자의 것은 지움으로 표시한다.
        // 설정이 켜져 있으면 아직 만든 적이 없는 질문 만들기를 접수한다
        NewGradStore.Snapshot after = store.snapshot(seasons.require(recruitmentId));
        markChanges(before, after, key, basic, who, now);
        if (props.isGenerateOnUpload()) {
            generateMissing(after, false);
        }
        ObjectNode out = Json.object();
        out.put("table", key);
        out.put("name", name);
        out.put("fileName", fileName);
        out.put("rows", after.rows(key).size());
        out.put("uploadedAt", NewGradViews.iso(now));
        out.put("uploadedBy", user.getName() == null || user.getName().isEmpty() ? NewGradNames.UNKNOWN : user.getName()); // 이름이 없으면 목록(GET)과 같이 "-"
        out.put("kept", kept);
        // 채용차수로 유형을 찾지 못해 공채로 본 줄 수(기본사항만. 2026-12-21). 면접일이 지나 그대로 둔 지원자의 줄도 센다(파일의 줄을 센다)
        int unmatched = 0;
        if (basic) {
            for (ObjectNode r : read.getRows()) {
                if (rowMapper.roundUnmatched(r)) {
                    unmatched++;
                }
            }
        }
        out.put("unmatchedRounds", unmatched);
        return out;
    }

    /**
     * 그 시즌 · 그 종류의 줄을 새 파일의 줄로 통째로 바꾼다(2026-12-14. 그전에는 파일에 든 유형의 지원자 줄만 바꿨다).
     * 기본사항에 없는 접수번호의 앞 줄도 지운다. 면접일이 지난 지원자는 앞의 줄을 그대로 두고 새 파일의 그 지원자 줄은 넣지 않는다.
     * 돌려주는 값은 그렇게 그대로 둔 지원자 수(응답의 kept).
     */
    int replace(NewGradStore.Snapshot data, String kind, List<ObjectNode> fresh, List<Integer> lines, String who, LocalDateTime now) {
        if (NewGradKinds.APPLICANT.equals(kind)) {
            // 표의 이름 칸은 비울 수 없다: 빈 이름은 접수번호
            for (ObjectNode r : fresh) {
                if (s(r, "name").isEmpty()) {
                    r.put("name", s(r, "applicant_no"));
                }
            }
        }
        Set<String> closed = new HashSet<String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            String no = s(r, "applicant_no");
            if (data.closed(no)) {
                closed.add(no);
            }
        }
        Set<String> remove = new HashSet<String>();
        Set<String> keep = new HashSet<String>();
        for (ObjectNode r : data.rows(kind)) {
            String no = s(r, "applicant_no");
            (closed.contains(no) ? keep : remove).add(no);
        }
        List<ObjectNode> rows = fresh;
        List<Integer> rowLines = lines;
        if (!keep.isEmpty()) {
            rows = new ArrayList<ObjectNode>();
            rowLines = new ArrayList<Integer>();
            for (int i = 0; i < fresh.size(); i++) {
                if (!keep.contains(s(fresh.get(i), "applicant_no"))) {
                    rows.add(fresh.get(i));
                    rowLines.add(Integer.valueOf(lines != null && i < lines.size() ? lines.get(i).intValue() : 0));
                }
            }
        }
        store.replaceRows(data.recruitmentId(), kind, keep.isEmpty() ? null : remove, rows, rowLines, who, now);
        return keep.size();
    }

    /**
     * 다시 올리기 앞뒤를 견준다(그 정보의 줄만): 줄이 달라진 지원자의 지금 쓰는 사전 리포트 · 질문 묶음에 "다시 만들 것"을 켜고,
     * 기본사항에서 빠진 지원자의 사전 리포트 · 질문에는 지움 표시를 한다. 처음 올린 지원자는 표시할 것이 없다.
     * 채용차수가 바뀌어 유형이 바뀐 지원자(기본사항)도 사전 리포트 · 질문에 지움 표시를 한다(2026-12-21 사용자 결정: 유형이 바뀌면 새로 만든다).
     * 앞 유형의 에이전트로 만든 질문 · 면접 종류별 리포트는 새 유형에서 쓰지 않기 때문이다. 그 지원자는 처음 올린 지원자처럼 "미생성"이 되어
     * 저녁 자동 생성 · "사전 리포트가 없는 지원자 모두 만들기" · 지원자의 다시 만들기가 새 유형으로 만든다. 면접일이 지나 줄을 그대로 둔 지원자는 줄이 같아 해당하지 않는다.
     */
    private void markChanges(NewGradStore.Snapshot before, NewGradStore.Snapshot after, String kind, boolean basic, String who,
            LocalDateTime now) {
        Map<String, List<ObjectNode>> was = before.byApplicant(kind);
        Map<String, List<ObjectNode>> is = after.byApplicant(kind);
        Set<String> nos = new HashSet<String>(was.keySet());
        nos.addAll(is.keySet());
        Set<String> changed = new HashSet<String>();
        Set<String> removed = new HashSet<String>();
        for (String no : nos) {
            List<ObjectNode> a = was.get(no);
            List<ObjectNode> b = is.get(no);
            if (basic && b == null) {
                removed.add(no);
            } else if (basic && a != null && !a.isEmpty() && !b.isEmpty()
                    && !NewGradCandidates.typeCode(a.get(0)).equals(NewGradCandidates.typeCode(b.get(0)))) {
                // 유형이 바뀌었다: 앞 유형으로 만든 것을 지우고 새로 만든다
                removed.add(no);
            } else if (!String.valueOf(a).equals(String.valueOf(b))) {
                changed.add(no);
            }
        }
        if (!removed.isEmpty()) {
            generation.removeApplicants(after.recruitmentId(), removed, who, now);
        }
        if (!changed.isEmpty()) {
            generation.markChanged(after.recruitmentId(), changed, who, now);
        }
    }

    /**
     * 아직 질문을 만든 적이 없는 지원자 × 면접 종류의 만들기를 접수한다. 돌려주는 값은 접수한 건수.
     * includeLocked: 면접일이 오늘이거나 지난 지원자도 만든다(견본을 넣을 때만 쓴다).
     */
    public int generateMissing(NewGradStore.Snapshot data, boolean includeLocked) {
        NewGradQuestions.Ctx ctx = questions.context(data);
        int submitted = 0;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if ("NONE".equals(set.status) && set.generatable() && (includeLocked || !set.locked)) {
                    questions.submit(ctx, set, AuditedRow.SYSTEM, NewGradQuestionSet.CAUSE_FIRST);
                    submitted++;
                }
            }
        }
        return submitted;
    }

    /**
     * 저녁 자동 생성: 마감하지 않은 모든 시즌에서, 아직 만들지 않았거나 지원자 정보가 바뀌어 다시 만들 지원자 × 면접 종류 가운데 면접일이 가장 가까운 하나.
     * submit 이 true 면 그 하나의 만들기를 접수한다. 돌려주는 값은 그 면접일(면접일이 없으면 빈 글자), 만들 것이 없으면 null.
     * 면접일이 지난 것, 만들었다가 실패한 것, 만드는 중인 것은 고르지 않는다. 면접일이 오늘이고 질문이 없는 것은 고른다(자정이 지난 밤).
     */
    @Transactional
    public String nearestPending(boolean submit) {
        // 고르기는 좁은 칸 · 질문 묶음만으로 한다(2026-12-07. 저녁 자동 생성이 하나 접수할 때마다 부르므로 시즌 전체의 지원자 정보 · 사전 리포트를 읽지 않는다)
        NewGradQuestions.QSet best = null;
        NewGradRecruitment bestSeason = null;
        for (NewGradRecruitment season : seasons.open()) {
            NewGradStore.Snapshot data = store.scheduleSnapshot(season);
            NewGradQuestions.Ctx ctx = questions.stateContext(data);
            for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
                for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                    if (!set.pendingForNight()) {
                        continue;
                    }
                    if (best == null || (set.interviewDate != null && (best.interviewDate == null || set.interviewDate.compareTo(best.interviewDate) < 0))) {
                        best = set;
                        bestSeason = season;
                    }
                }
            }
        }
        if (best == null) {
            return nearestMissingPersonas(submit);
        }
        if (submit) {
            submitOne(bestSeason, best, AuditedRow.SYSTEM, best.nightCause());
        }
        return best.interviewDate == null ? "" : best.interviewDate;
    }

    /**
     * 저녁 자동 생성의 "페르소나 묶음만"(2026-12-15. API 명세 10.3): 만들 기본 질문이 없을 때, 잠기지 않은 면접의 지금 쓰는 기본 묶음에
     * 사용 중인 페르소나의 묶음이 없는 것 가운데 면접일이 가장 가까운 하나. submit 이면 빠진 페르소나 묶음을 모두 시작한다.
     */
    private String nearestMissingPersonas(boolean submit) {
        List<String> enabled = generation.enabledPersonaIds();
        if (enabled.isEmpty()) {
            return null;
        }
        NewGradQuestions.QSet best = null;
        List<String> bestMissing = null;
        for (NewGradRecruitment season : seasons.open()) {
            NewGradStore.Snapshot data = store.scheduleSnapshot(season);
            NewGradQuestions.Ctx ctx = questions.stateContext(data);
            Map<String, Set<String>> made = generation.personaSetsByBase(season.getId());
            for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
                for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                    List<String> missing = missingPersonas(set, made, enabled);
                    if (missing.isEmpty()) {
                        continue;
                    }
                    if (best == null || (set.interviewDate != null && (best.interviewDate == null || set.interviewDate.compareTo(best.interviewDate) < 0))) {
                        best = set;
                        bestMissing = missing;
                    }
                }
            }
        }
        if (best == null) {
            return null;
        }
        if (submit) {
            generation.startPersonaSets(best.current, bestMissing, Times.now());
        }
        return best.interviewDate == null ? "" : best.interviewDate;
    }

    /** 그 면접의 지금 쓰는 기본 묶음에 아직 없는 사용 중인 페르소나. 잠겼거나 · 만드는 중이거나 · 기본 묶음이 없으면 빈 목록. */
    private static List<String> missingPersonas(NewGradQuestions.QSet set, Map<String, Set<String>> made, List<String> enabled) {
        List<String> out = new ArrayList<String>();
        if (set.locked || !set.generatable() || set.inFlight() || set.pendingForNight() || set.current == null || !set.current.isDone()) {
            return out;
        }
        Set<String> have = made.get(set.current.getId());
        for (String id : enabled) {
            if (have == null || !have.contains(id)) {
                out.add(id);
            }
        }
        return out;
    }

    /** 좁게 읽어 고른 묶음을 그 지원자만 온전히 읽어 다시 찾아 접수한다(2026-12-07). 그 사이에 없어졌으면 접수하지 않는다. */
    private void submitOne(NewGradRecruitment season, NewGradQuestions.QSet picked, String who, String cause) {
        submitOne(season, picked, who, cause, false);
    }

    /** renewKind: 그 면접 종류의 리포트부터 새로 만든다(2026-12-18). */
    private void submitOne(NewGradRecruitment season, NewGradQuestions.QSet picked, String who, String cause, boolean renewKind) {
        String no = picked.applicantNo;
        NewGradStore.Snapshot one = store.snapshot(season, Collections.singletonList(no));
        List<ObjectNode> rows = one.of(NewGradKinds.APPLICANT, no);
        if (rows.isEmpty()) {
            return;
        }
        NewGradQuestions.Ctx ctx = questions.context(one, Collections.singletonList(no));
        for (NewGradQuestions.QSet set : ctx.setsOf(rows.get(0))) {
            if (set.agent.getId().equals(picked.agent.getId())) {
                questions.submit(ctx, set, who, cause, renewKind);
                return;
            }
        }
    }

    /** 저녁 자동 생성이 만들 것의 수(nearestPending 과 같은 기준). */
    @Transactional(readOnly = true)
    public int pendingCount() {
        int count = 0;
        List<String> enabled = generation.enabledPersonaIds();
        for (NewGradRecruitment season : seasons.open()) {
            // 좁은 칸 · 질문 묶음만 읽는다(2026-12-07)
            NewGradStore.Snapshot data = store.scheduleSnapshot(season);
            NewGradQuestions.Ctx ctx = questions.stateContext(data);
            Map<String, Set<String>> made = generation.personaSetsByBase(season.getId());
            for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
                for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                    if (set.pendingForNight()) {
                        count++;
                    } else if (!enabled.isEmpty() && !missingPersonas(set, made, enabled).isEmpty()) {
                        // 페르소나 묶음만 만들 것(2026-12-15)
                        count++;
                    }
                }
            }
        }
        return count;
    }

    // ---- 지원자 목록 · 팝업 ----

    /** 지원자 한 줄(질문 요약은 뺀 부분). */
    static ObjectNode applicantRow(NewGradStore.Snapshot data, ObjectNode r) {
        String no = s(r, "applicant_no");
        ObjectNode o = Json.object();
        o.put("closed", data.closed(no));
        o.put("lastInterviewDate", data.interviewDate(no));
        o.put("applicantNo", no);
        o.put("name", s(r, "name"));
        o.put("applicantType", s(r, "applicant_type"));
        o.put("applyDivision", s(r, "apply_division"));
        o.put("jobGroup", s(r, "job_group"));
        o.put("jobCategory", s(r, "job_category"));
        o.put("majorField", s(r, "major_field"));
        o.put("finalEducation", s(r, "final_education"));
        ObjectNode counts = o.putObject("counts");
        counts.put("education", data.of(NewGradKinds.EDUCATION, no).size());
        counts.put("course", data.of(NewGradKinds.COURSE, no).size());
        counts.put("certificate", data.of(NewGradKinds.CERTIFICATE, no).size());
        counts.put("award", data.of(NewGradKinds.AWARD, no).size());
        counts.put("activity", data.of(NewGradKinds.ACTIVITY, no).size());
        counts.put("career", data.of(NewGradKinds.CAREER, no).size());
        counts.put("essay", data.of(NewGradKinds.ESSAY, no).size());
        return o;
    }

    /**
     * 지원자 목록. q(이름 · 접수번호), applicantType(유형 코드), applyDivision(지원부문. 같은 값만), questionState=CHECK(확인이 필요한 지원자만)로 거른다.
     * 응답: { items[지원자 한 줄 + questions[] + questionState], page, size, total, questionSummary(거르기 전 전체의 요약),
     * applyDivisions[그 시즌 지원자 전체의 지원부문. 가나다순] }
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String seasonId, String q, String applicantType, String applyDivision, String questionState, Integer page,
            Integer size) {
        return list(seasonId, q, applicantType, applyDivision, questionState, null, page, size);
    }

    /** interviewType(2026-12-14): 질문 탭의 면접 종류. 주면 CHECK 거르기가 그 면접 종류의 것이다. 응답에 interviewKinds(면접 종류마다의 요약). */
    @Transactional(readOnly = true)
    public ObjectNode list(String seasonId, String q, String applicantType, String applyDivision, String questionState, String interviewType,
            Integer page, Integer size) {
        return applicantList.list(seasons.resolve(seasonId), q, applicantType, applyDivision, questionState, interviewType, page, size);
    }

    /** 지원자 탭의 고르기(2026-12-16): jobCategory(지원 직군) · majorField(전공계열) · briefState(사전 리포트 생성 상태)를 더한 목록. */
    @Transactional(readOnly = true)
    public ObjectNode list(String seasonId, String q, String applicantType, String applyDivision, String jobCategory, String majorField, String briefState,
            String questionState, String interviewType, Integer page, Integer size) {
        return applicantList.list(seasons.resolve(seasonId), q, applicantType, applyDivision, jobCategory, majorField, briefState, questionState,
                interviewType, page, size);
    }

    private static ObjectNode requireApplicant(NewGradStore.Snapshot data, String applicantNo) {
        List<ObjectNode> rows = data.of(NewGradKinds.APPLICANT, applicantNo);
        if (rows.isEmpty()) {
            throw ApiException.notFound("APPLICANT_NOT_FOUND", "지원자를 찾을 수 없습니다.");
        }
        return rows.get(0);
    }

    /** 지원자 팝업: 지원자 한 줄 + 사전 리포트 + 면접 종류마다 질문. */
    @Transactional(readOnly = true)
    public ObjectNode detail(String seasonId, String applicantNo) {
        return detail(seasonId, applicantNo, null);
    }

    /** personaId(2026-12-15): 주면 면접 종류마다 그 페르소나의 질문(API 명세 10.2 "페르소나 질문"). 없으면 404, 쓰지 않으면 400 PERSONA_NOT_AVAILABLE. */
    @Transactional(readOnly = true)
    public ObjectNode detail(String seasonId, String applicantNo, String personaId) {
        String pid = personaId == null || personaId.trim().isEmpty() ? null : personaId.trim();
        if (pid != null) {
            personaService.requireAvailable(pid);
        }
        // 그 지원자의 줄만 읽는다(2026-12-07. 시즌 전체의 지원자 정보 8종을 읽지 않는다)
        NewGradStore.Snapshot data = store.snapshot(seasons.resolve(seasonId), Collections.singletonList(applicantNo));
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        ObjectNode row = requireApplicant(data, applicantNo);
        ObjectNode out = detail(data, ctx, row);
        List<com.interview.persona.entity.Persona> enabled = new ArrayList<com.interview.persona.entity.Persona>();
        for (com.interview.persona.entity.Persona p : personaService.list()) {
            if (p.isEnabled()) {
                enabled.add(p);
            }
        }
        questions.putPersonas(out, data.recruitmentId(), applicantNo, ctx.setsOf(row), enabled, pid);
        return out;
    }

    private ObjectNode detail(NewGradStore.Snapshot data, NewGradQuestions.Ctx ctx, ObjectNode row) {
        String no = s(row, "applicant_no");
        List<NewGradQuestions.QSet> sets = ctx.setsOf(row);
        // 사전 리포트: 지원자마다 하나(지금 쓰는 줄). 다시 만든 기록은 사람이 다시 만든 질문 묶음 가운데 가장 늦게 만든 것
        String regeneratedAt = null;
        String regeneratedBy = "";
        for (NewGradQuestions.QSet set : sets) {
            if (set.round > 0 && set.generatedAt != null && (regeneratedAt == null || set.generatedAt.compareTo(regeneratedAt) > 0)) {
                regeneratedAt = set.generatedAt;
                regeneratedBy = set.regeneratedBy;
            }
        }
        NewGradQuestions.Reports reports = ctx.reportsOf(no);
        NewGradPreInterviewReport latest = reports.latest;
        NewGradPreInterviewReport current = reports.current;
        // 사전 리포트만 다시 만든 것(2026-12-09)도 다시 만든 기록이다. 질문을 다시 만든 것과 견줘 늦은 쪽(면접 종류별 리포트도. 2026-12-14)
        List<com.interview.agentconfig.entity.AuditedRow> manuals = new ArrayList<com.interview.agentconfig.entity.AuditedRow>();
        List<java.time.LocalDateTime> manualTimes = new ArrayList<java.time.LocalDateTime>();
        if (reports.lastManual != null) {
            manuals.add(reports.lastManual);
            manualTimes.add(reports.lastManual.getGeneratedAt());
        }
        for (NewGradQuestions.QSet set : sets) {
            if (set.kindLastManual != null) {
                manuals.add(set.kindLastManual);
                manualTimes.add(set.kindLastManual.getGeneratedAt());
            }
        }
        for (int i = 0; i < manuals.size(); i++) {
            if (manualTimes.get(i) == null) {
                continue;
            }
            String madeAt = NewGradViews.iso(manualTimes.get(i));
            if (regeneratedAt == null || madeAt.compareTo(regeneratedAt) > 0) {
                regeneratedAt = madeAt;
                regeneratedBy = ctx.nameOf(manuals.get(i).getCreatedBy());
            }
        }
        ObjectNode out = Json.object();
        out.set("applicant", applicantRow(data, row));
        out.set("brief", NewGradBrief.of(data, no, ctx.reportContent(no), ctx.blindedOf(no)));
        ObjectNode info = out.putObject("briefInfo");
        info.put("regeneratedAt", regeneratedAt);
        info.put("regeneratedBy", regeneratedBy);
        info.putArray("changedAttachments");
        info.put("stale", false);
        // 사전 리포트를 만드는 상태: NONE(만들기 전) · RUNNING · RETRY · SUCCEEDED · FAILED(지금 쓰는 줄이 있으면 지난 결과를 보여 준다)
        // 공통 부분과 면접 종류별 리포트를 묶는다(2026-12-14): 하나라도 만드는 중 · 다시 시도 기다림이면 그 값
        String status = latest == null ? "NONE" : latest.getGenerationStatus();
        for (NewGradQuestions.QSet set : sets) {
            if (!(latest != null && latest.isInFlight()) && set.kindLatest != null && set.kindLatest.isInFlight()) {
                status = set.kindLatest.getGenerationStatus();
            }
        }
        info.put("status", status);
        info.put("generatedAt", current == null ? null : NewGradViews.iso(current.getGeneratedAt()));
        info.put("attempts", latest == null ? 0 : latest.getAttemptCount().intValue());
        info.put("maxAttempts", props.getGeneration().getMaxAttempts());
        info.put("nextRetryAt", latest == null ? null : NewGradViews.iso(latest.getNextAttemptAt()));
        info.put("showingPrevious", NewGradPreInterviewReport.FAILED.equals(status) && current != null);
        info.put("needsRegeneration", current != null && current.isNeedsRegeneration());
        info.put("regenerationCause", current != null && current.isNeedsRegeneration() ? NewGradQuestionSet.CAUSE_INFO_CHANGED : null);
        info.put("reason", latest == null || latest.getFailureReason() == null || NewGradPreInterviewReport.SUCCEEDED.equals(status) ? ""
                : latest.getFailureReason());
        // 사전 리포트만 다시 만들기의 잠금(2026-12-09): 공통 줄은 면접일이 된(질문이 잠긴) 면접 종류가 하나라도 있으면,
        // 면접 종류 줄은 그 면접 종류가 잠기면(2026-12-14). 모든 줄이 잠겼을 때 잠김이다. 마감한 시즌도 잠긴다
        String lockedDate = briefLockedDate(sets);
        info.put("locked", ctx.seasonClosed || (anyLocked(sets) && openKinds(sets).isEmpty()));
        info.put("lockedDate", lockedDate);
        ArrayNode interviews = out.putArray("interviews");
        for (NewGradQuestions.QSet set : sets) {
            ObjectNode o = questions.detail(set);
            // 사전 리포트를 따로 다시 만들기 전에 만든 질문인가: 지금 질문이 쓴 리포트가 지금 쓰는 리포트가 아니고, 지금 리포트는 화면에서 다시 만든 것.
            // 고른 질문만 다시 만든 묶음은 바탕 묶음의 리포트를 따른다(2026-12-10. 고르지 않은 질문은 앞의 리포트로 만든 것이다)
            boolean commonChanged = current != null && NewGradQuestionSet.CAUSE_MANUAL.equals(current.getCreationCause()) && set.current != null
                    && questions.questionsReportId(set.current) != null && !current.getId().equals(questions.questionsReportId(set.current));
            // 면접 종류별 리포트도 같다(2026-12-14)
            NewGradKindReport kind = set.kindCurrent;
            boolean kindChanged = kind != null && NewGradQuestionSet.CAUSE_MANUAL.equals(kind.getCreationCause()) && set.current != null
                    && questions.questionsKindReportId(set.current) != null && !kind.getId().equals(questions.questionsKindReportId(set.current));
            o.put("briefChanged", commonChanged || kindChanged);
            interviews.add(o);
        }
        out.put("questionState", NewGradQuestions.stateOf(sets));
        return out;
    }

    private static boolean anyLocked(List<NewGradQuestions.QSet> sets) {
        for (NewGradQuestions.QSet set : sets) {
            if (set.locked) {
                return true;
            }
        }
        return false;
    }

    /** 사전 리포트의 면접 종류 줄을 다시 만들 수 있는 면접 종류(잠기지 않았고 쓰는 것)의 에이전트 ID(2026-12-14). */
    private static List<String> openKinds(List<NewGradQuestions.QSet> sets) {
        List<String> ids = new ArrayList<String>();
        for (NewGradQuestions.QSet set : sets) {
            if (!set.locked && !set.kindOff && set.type != null && set.agent.isEnabled()) {
                ids.add(set.agent.getId());
            }
        }
        return ids;
    }

    /** 잠긴 면접 종류 가운데 가장 이른 면접일(없으면 null). */
    private static String briefLockedDate(List<NewGradQuestions.QSet> sets) {
        String first = null;
        for (NewGradQuestions.QSet set : sets) {
            if (set.locked && set.interviewDate != null && (first == null || set.interviewDate.compareTo(first) < 0)) {
                first = set.interviewDate;
            }
        }
        return first;
    }

    // ---- 사전 리포트만 다시 만들기 ----

    /**
     * 그 지원자의 사전 리포트만 다시 만든다(2026-12-09. API 명세 10.3). 질문은 그대로 둔다. 응답은 접수한 뒤의 지원자 팝업(briefInfo.status 가 RUNNING).
     * 잠기지 않은 줄만 만든다(2026-12-14): 공통 줄은 면접일이 된 면접 종류가 하나도 없을 때, 면접 종류 줄은 그 면접 종류가 잠기지 않았을 때.
     * 마감한 시즌이면 409 SEASON_CLOSED, 모든 줄이 잠겼으면 409 BRIEF_LOCKED, 이미 만드는 중 · 다시 시도를 기다리는 중인 줄이 있으면 409 BRIEF_RUNNING.
     */
    @Transactional
    public ObjectNode regenerateBrief(String seasonId, String applicantNo, CurrentUser user) {
        NewGradRecruitment season = seasons.writable(seasonId);
        NewGradStore.Snapshot data = store.snapshot(season, Collections.singletonList(applicantNo));
        ObjectNode row = requireApplicant(data, applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        List<NewGradQuestions.QSet> sets = ctx.setsOf(row);
        boolean commonLocked = anyLocked(sets);
        List<String> kinds = openKinds(sets);
        if (commonLocked && kinds.isEmpty()) {
            throw ApiException.conflict("BRIEF_LOCKED", "면접일이 지나 사전 리포트를 다시 만들 수 없습니다.");
        }
        NewGradPreInterviewReport latest = ctx.reportsOf(applicantNo).latest;
        boolean running = latest != null && latest.isInFlight();
        for (NewGradQuestions.QSet set : sets) {
            running = running || (set.kindLatest != null && set.kindLatest.isInFlight());
        }
        if (running) {
            throw ApiException.conflict("BRIEF_RUNNING", "이미 사전 리포트를 만드는 중입니다.");
        }
        generation.startReport(data.recruitmentId(), applicantNo, NewGradNames.who(user), !commonLocked, kinds);
        NewGradStore.Snapshot after = store.snapshot(season, Collections.singletonList(applicantNo));
        return detail(after, questions.context(after, Collections.singletonList(applicantNo)), requireApplicant(after, applicantNo));
    }

    // ---- 다시 만들기 ----

    /**
     * 그 지원자의 질문을 다시 만든다(사전 리포트가 없거나 "다시 만들 것"이면 사전 리포트도). interviewType 을 주면 그 면접 종류(정상이어도), 안 주면 확인이 필요한 면접 종류 모두.
     * 마감한 시즌이거나(409 SEASON_CLOSED), 잠겼거나(409 QUESTION_LOCKED), 만들 수 없는 면접 종류거나(409 QUESTION_NO_AGENT),
     * 이미 만드는 중 · 다시 시도를 기다리는 중이면(409 QUESTION_RUNNING) 받지 않는다.
     */
    @Transactional
    public ObjectNode regenerate(String seasonId, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradRecruitment season = seasons.writable(seasonId);
        // 이 지원자의 것만 읽는다(채용 전체를 읽지 않는다)
        NewGradStore.Snapshot data = store.snapshot(season, Collections.singletonList(applicantNo));
        ObjectNode row = requireApplicant(data, applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        String who = NewGradNames.who(user);
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        List<NewGradQuestions.QSet> sets = ctx.setsOf(row);
        if (!interviewType.isEmpty()) {
            NewGradQuestions.QSet target = regenTarget(sets, interviewType);
            questions.submit(ctx, target, who, NewGradQuestionSet.CAUSE_MANUAL);
        } else {
            int submitted = 0;
            for (NewGradQuestions.QSet set : sets) {
                // 고른 질문만 다시 만드는 중(partialRunning)인 것은 빼다: 상태가 지금 쓰는 묶음의 것이라 확인 필요로 보인다(2026-12-10. 경력과 같게)
                if (set.needsCheck() && set.generatable() && !set.inFlight()) {
                    questions.submit(ctx, set, who, NewGradQuestionSet.CAUSE_MANUAL);
                    submitted++;
                }
            }
            if (submitted == 0) {
                throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
            }
        }
        // 접수한 뒤의 모습(만드는 중)을 돌려준다
        NewGradStore.Snapshot after = store.snapshot(season, Collections.singletonList(applicantNo));
        return detail(after, questions.context(after, Collections.singletonList(applicantNo)), requireApplicant(after, applicantNo));
    }

    /** 다시 만들 면접 종류. 없거나(400 VALIDATION) 잠겼거나 · 만들 수 없거나 · 만드는 중이면 409. */
    private static NewGradQuestions.QSet regenTarget(List<NewGradQuestions.QSet> sets, String interviewType) {
        NewGradQuestions.QSet target = null;
        for (NewGradQuestions.QSet set : sets) {
            if (set.agent.getInterviewType().equals(interviewType)) {
                target = set;
            }
        }
        if (target == null) {
            throw NewGradViews.invalid("면접 종류를 확인해 주세요.");
        }
        if (target.locked) {
            throw ApiException.conflict("QUESTION_LOCKED", "면접일이 지나 질문을 다시 만들 수 없습니다.");
        }
        if (!target.generatable()) {
            throw ApiException.conflict("QUESTION_NO_AGENT", "이 면접 종류는 없거나 사용하지 않아 질문을 다시 만들 수 없습니다.");
        }
        if (target.inFlight()) {
            throw ApiException.conflict("QUESTION_RUNNING", "이미 질문을 만드는 중입니다.");
        }
        return target;
    }

    /** body 의 questionIds(비어 있으면 빈 집합). */
    public static Set<String> questionIds(JsonNode body) {
        Set<String> ids = new LinkedHashSet<String>();
        JsonNode list = body == null ? null : body.get("questionIds");
        if (list != null && list.isArray()) {
            for (JsonNode v : list) {
                ids.add(v.asText(""));
            }
        }
        return ids;
    }

    /**
     * 고른 질문만 다시 만든다(API 명세 10.3. 2026-12-06): body { interviewType, questionIds[] }. 사전 리포트는 그대로다.
     * 트랜잭션을 걸지 않는다(묶음을 저장한 뒤 다른 스레드에 맡긴다. 2026-12-09 전에는 요청 안에서 만들고 실패하면 502 REGEN_FAILED 였다). 지금 질문이 아닌 id 가 있으면 409 QUESTION_CHANGED.
     */
    public ObjectNode regeneratePicked(String seasonId, String applicantNo, JsonNode body, CurrentUser user) {
        NewGradRecruitment season = seasons.writable(seasonId);
        NewGradStore.Snapshot data = store.snapshot(season, Collections.singletonList(applicantNo));
        ObjectNode row = requireApplicant(data, applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data, Collections.singletonList(applicantNo));
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        if (interviewType.isEmpty()) {
            throw NewGradViews.invalid("면접 종류를 골라 주세요.");
        }
        NewGradQuestions.QSet target = regenTarget(ctx.setsOf(row), interviewType);
        Set<String> picked = questionIds(body);
        if (target.current == null || !target.current.isDone() || !questions.validPicks(target.current.getId(), picked)) {
            throw ApiException.conflict("QUESTION_CHANGED", "질문이 바뀌었습니다. 화면을 새로 읽어 주세요.");
        }
        // 2026-12-09: 기다리지 않는다. 응답은 접수한 뒤의 지원자 팝업(그 면접 종류의 partialRunning 이 true). 만들지 못하면 그 면접 종류가 FAILED(앞의 질문을 보여 줌)
        generation.regenerateSelectedDefault(data.recruitmentId(), applicantNo, target.agent, NewGradNames.who(user), target.current.getId(), picked);
        NewGradStore.Snapshot after = store.snapshot(season, Collections.singletonList(applicantNo));
        return detail(after, questions.context(after, Collections.singletonList(applicantNo)), requireApplicant(after, applicantNo));
    }

    /**
     * 그 시즌의 확인이 필요한 지원자 모두의 질문을 다시 만든다. 응답 { applicants, sets, startAt, interviewType }
     * 한꺼번에 접수하지 않는다: 접수할 것을 "예약"으로 적어 두고 {@link NewGradRegenPlanRunner} 가 면접일이 가까운 것부터 차례로 접수한다
     * (사내 LLM 은 키마다 호출 제한이 있어, 여러 명을 한꺼번에 접수하면 줄을 서다가 제한 시간을 넘겨 실패한다).
     * - body 의 startAt("HH:mm")이 없으면 지금부터 차례로 만든다(응답의 startAt 은 null). 첫 하나는 이 요청에서 바로 접수한다.
     * - startAt 이 있으면 그 시각부터 만든다(오늘 그 시각이 지났으면 내일).
     * 예약은 시즌 × 면접 종류마다 하나다(표 `ITV_NEW_REGEN_SCHD`. 2026-12-18 사용자 결정 "직무 · 인성별로"): 같은 면접 종류로 다시 누르면 그 종류의 것만 바뀐다.
     * - body 의 interviewType: 주면 그 면접 종류의 것만 세고 그 종류의 예약만 만든다 · 바꾼다(다른 종류의 예약은 그대로다). 그 시즌에 없는 면접 종류면 400 VALIDATION.
     *   안 주면 다시 만들 것이 있는 면접 종류마다 예약을 하나씩 만든다 · 바꾼다(다시 만들 것이 없는 종류의 예약은 그대로다).
     * - 어느 쪽이든 예약은 그 면접 종류의 리포트를 먼저 다시 만들고 그것으로 질문을 만든다(공통 부분은 없거나 다시 만들 것일 때만 만든다).
     * applicants · sets 는 누른 때에 확인이 필요한 수다.
     */
    @Transactional
    public ObjectNode regenerateCheck(String seasonId, JsonNode body, CurrentUser user) {
        NewGradRecruitment season = seasons.writable(seasonId);
        String at = body == null || body.path("startAt").isNull() ? "" : body.path("startAt").asText("").trim();
        LocalTime time = null;
        if (!at.isEmpty()) {
            try {
                time = LocalTime.parse(at.length() == 4 ? "0" + at : at);
            } catch (RuntimeException e) {
                throw NewGradViews.invalid("시작 시각은 21:00 처럼 시:분으로 적어 주세요.");
            }
        }
        // 다시 만들 것이 하나도 없으면 적어 두지 않는다
        NewGradStore.Snapshot data = store.snapshot(season);
        NewGradQuestions.Ctx ctx = questions.context(data);
        String kind = kindOf(body, ctx.allKinds());
        int applicants = 0;
        int count = 0;
        // 다시 만들 것이 있는 면접 종류(예약을 만들 종류)
        Set<String> kinds = new LinkedHashSet<String>();
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            int n = 0;
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                // 고른 질문만 다시 만드는 중(partialRunning)인 것은 빼다: 상태가 지금 쓰는 묶음의 것이라 확인 필요로 보인다(2026-12-10. 경력과 같게)
                if (regenTarget(set, kind)) {
                    n++;
                    kinds.add(set.agent.getInterviewType());
                }
            }
            if (n > 0) {
                applicants++;
                count += n;
            }
        }
        if (applicants == 0) {
            throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
        }
        LocalDateTime now = Times.now();
        LocalDateTime startAt = now;
        if (time != null) {
            startAt = LocalDateTime.of(now.toLocalDate(), time.withSecond(0).withNano(0));
            if (!startAt.isAfter(now)) {
                startAt = startAt.plusDays(1);
            }
        }
        String who = NewGradNames.who(user);
        List<String> ordered = orderedKinds(kinds);
        for (String k : ordered) {
            NewGradRegenPlan plan = planRepository.findById(new NewGradRegenPlanKey(season.getId(), k)).orElse(null);
            if (plan == null) {
                plan = new NewGradRegenPlan();
                plan.setRecruitmentId(season.getId());
                plan.setInterviewKindCode(k);
                plan.setFresh(true);
                plan.stamp(who, now);
            } else {
                plan.setDeleted(Boolean.FALSE);
                plan.touch(who, now);
            }
            plan.setScheduledAt(startAt);
            plan.setRequestedAt(now);
            plan.setRequestedBy(who);
            planRepository.saveAndFlush(plan);
        }
        if (time == null) {
            // 지금 바로: 첫 하나는 기다리지 않고 접수한다. 나머지는 차례로 접수된다
            for (String k : ordered) {
                if (submitNextOfPlan(season.getId(), k)) {
                    break;
                }
            }
        }
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("sets", count);
        out.put("startAt", time == null ? null : NewGradViews.iso(startAt));
        out.put("interviewType", kind);
        return out;
    }

    /** 면접 종류 코드를 직무 → 인성 → 그 밖(코드 순)으로 세운다. */
    static List<String> orderedKinds(java.util.Collection<String> kinds) {
        List<String> out = new ArrayList<String>(kinds);
        Collections.sort(out, new Comparator<String>() {
            @Override
            public int compare(String x, String y) {
                int c = Integer.compare(com.interview.agentconfig.dto.InterviewType.rank(x), com.interview.agentconfig.dto.InterviewType.rank(y));
                return c != 0 ? c : x.compareTo(y);
            }
        });
        return out;
    }

    /**
     * body 의 interviewType: 없으면 null(모든 면접 종류). 그 시즌의 면접 종류 코드가 아니면 400 VALIDATION.
     * "모두 다시 만들기"와 "사전 리포트가 없는 지원자 모두 만들기"가 함께 쓴다(2026-12-18).
     */
    public static String kindOf(JsonNode body, java.util.Collection<AgentConfigDtos.AgentDto> kinds) {
        String kind = body == null || body.path("interviewType").isNull() ? "" : body.path("interviewType").asText("").trim();
        if (kind.isEmpty()) {
            return null;
        }
        for (AgentConfigDtos.AgentDto a : kinds) {
            if (kind.equals(a.getInterviewType())) {
                return kind;
            }
        }
        throw NewGradViews.invalid("면접 종류를 확인해 주세요.");
    }

    /** "모두 다시 만들기"가 접수할 묶음인가: 확인이 필요하고 만들 수 있고 만드는 중이 아니다. kind 를 주면 그 면접 종류의 것만. */
    static boolean regenTarget(NewGradQuestions.QSet set, String kind) {
        return (kind == null || kind.equals(set.agent.getInterviewType())) && set.needsCheck() && set.generatable() && !set.inFlight();
    }

    /** "모두 다시 만들기" 예약 모두(마감 · 삭제하지 않은 시즌의 것). 시작 시각이 이른 것부터, 같으면 직무 → 인성 → 그 밖. */
    @Transactional(readOnly = true)
    public List<NewGradRegenPlan> regenPlans() {
        List<NewGradRegenPlan> planned = new ArrayList<NewGradRegenPlan>();
        Map<String, Boolean> open = new HashMap<String, Boolean>();
        for (NewGradRegenPlan plan : planRepository.findByDeletedFalse()) {
            Boolean ok = open.get(plan.getRecruitmentId());
            if (ok == null) {
                NewGradRecruitment season = seasons.find(plan.getRecruitmentId());
                ok = season != null && !season.isClosed();
                open.put(plan.getRecruitmentId(), ok);
            }
            if (ok) {
                planned.add(plan);
            }
        }
        sortPlans(planned, true);
        return planned;
    }

    /** 그 시즌의 예약들: 직무 → 인성 → 그 밖. */
    @Transactional(readOnly = true)
    public List<NewGradRegenPlan> regenPlansOf(String recruitmentId) {
        List<NewGradRegenPlan> plans = new ArrayList<NewGradRegenPlan>(planRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId));
        sortPlans(plans, false);
        return plans;
    }

    private static void sortPlans(List<NewGradRegenPlan> plans, final boolean byStart) {
        Collections.sort(plans, new Comparator<NewGradRegenPlan>() {
            @Override
            public int compare(NewGradRegenPlan x, NewGradRegenPlan y) {
                int c = byStart ? x.getScheduledAt().compareTo(y.getScheduledAt()) : 0;
                c = c != 0 ? c : Integer.compare(com.interview.agentconfig.dto.InterviewType.rank(x.getInterviewKindCode()),
                        com.interview.agentconfig.dto.InterviewType.rank(y.getInterviewKindCode()));
                c = c != 0 ? c : x.getInterviewKindCode().compareTo(y.getInterviewKindCode());
                return c != 0 ? c : x.getRecruitmentId().compareTo(y.getRecruitmentId());
            }
        });
    }

    /**
     * 예약의 모습(2026-12-18 면접 종류마다 하나): { plans: [{ interviewType, startAt, requestedAt, requestedBy, started }], startAt, requestedAt, requestedBy, started, interviewType }.
     * plans 는 직무 → 인성 → 그 밖, 예약이 없으면 빈 배열. started 는 시작 시각이 지나 지금 차례로 만들고 있는가.
     * 맨 위의 다섯 칸은 앞의 모양을 읽는 화면을 위한 것이다: 가장 먼저 시작하는 예약의 값(같으면 직무가 먼저). 예약이 없으면 모두 null.
     */
    @Transactional(readOnly = true)
    public ObjectNode regenPlanView(String seasonId) {
        NewGradRecruitment season = seasons.resolve(seasonId);
        List<NewGradRegenPlan> plans = season.isClosed() ? new ArrayList<NewGradRegenPlan>() : regenPlansOf(season.getId());
        NewGradNames.Lookup who = names.lookup();
        LocalDateTime now = Times.now();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("plans");
        NewGradRegenPlan first = null;
        for (NewGradRegenPlan plan : plans) {
            planFields(items.addObject(), plan, who, now);
            if (first == null || plan.getScheduledAt().isBefore(first.getScheduledAt())) {
                first = plan;
            }
        }
        if (first == null) {
            out.putNull("startAt");
            out.putNull("requestedAt");
            out.putNull("requestedBy");
            out.putNull("started");
            out.putNull("interviewType");
        } else {
            planFields(out, first, who, now);
        }
        return out;
    }

    private static void planFields(ObjectNode out, NewGradRegenPlan plan, NewGradNames.Lookup who, LocalDateTime now) {
        String name = who.of(plan.getRequestedBy());
        out.put("interviewType", plan.getInterviewKindCode());
        out.put("startAt", NewGradViews.iso(plan.getScheduledAt()));
        out.put("requestedAt", NewGradViews.iso(plan.getRequestedAt()));
        out.put("requestedBy", name == null ? "" : name);
        out.put("started", !plan.getScheduledAt().isAfter(now));
    }

    /**
     * 예약을 취소한다(마감한 시즌이면 409 SEASON_CLOSED). 이미 접수한 것은 그대로 돈다.
     * interviewType: 주면 그 면접 종류의 예약만 취소한다(다른 면접 종류의 예약은 그대로 둔다). 안 주면 그 시즌의 예약을 모두 취소한다.
     */
    @Transactional
    public void cancelRegenPlan(String seasonId, String interviewType) {
        NewGradRecruitment season = seasons.writable(seasonId);
        String kind = interviewType == null ? "" : interviewType.trim();
        if (kind.isEmpty()) {
            clearRegenPlan(season.getId());
        } else {
            clearRegenPlan(season.getId(), kind);
        }
    }

    /** 그 시즌의 예약을 모두 지운다(취소 · 마감 · 시즌 지우기). */
    @Transactional
    public void clearRegenPlan(String recruitmentId) {
        List<NewGradRegenPlan> plans = planRepository.findByRecruitmentIdAndDeletedFalse(recruitmentId);
        if (!plans.isEmpty()) {
            planRepository.deleteAll(plans);
            planRepository.flush();
        }
    }

    /** 그 면접 종류의 예약 하나를 지운다(취소했거나, 다 접수했다). */
    @Transactional
    public void clearRegenPlan(String recruitmentId, String kind) {
        NewGradRegenPlan plan = planRepository.findById(new NewGradRegenPlanKey(recruitmentId, kind)).orElse(null);
        if (plan != null) {
            planRepository.delete(plan);
            planRepository.flush();
        }
    }

    /**
     * 그 시즌 · 그 면접 종류의 예약에서 다음 하나를 접수한다: 그 종류의 확인이 필요한 것 가운데 면접일이 가장 가까운 것. 접수했으면 true, 더 없으면 false.
     * 이 예약을 한 뒤에 한 번이라도 접수한 것(이 예약이 접수했거나, 그 사이에 화면에서 누른 것)은 다시 접수하지 않는다(예약마다 자기 요청 시각으로 본다).
     * 그 면접 종류의 리포트부터 다시 만든다(2026-12-18).
     */
    @Transactional
    public boolean submitNextOfPlan(String recruitmentId, String kind) {
        NewGradRecruitment season = seasons.find(recruitmentId);
        NewGradRegenPlan plan = planRepository.findById(new NewGradRegenPlanKey(recruitmentId, kind)).orElse(null);
        if (season == null || season.isClosed() || plan == null || plan.isDeleted()) {
            return false;
        }
        LocalDateTime requestedAt = plan.getRequestedAt();
        // 고르기는 좁은 칸 · 질문 묶음만으로 한다(2026-12-07. 예약이 하나 접수할 때마다 부른다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(season);
        NewGradQuestions.Ctx ctx = questions.stateContext(data);
        NewGradQuestions.QSet best = null;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (!regenTarget(set, kind)) {
                    continue;
                }
                if (set.latest != null && !set.latest.getCreatedAt().isBefore(requestedAt)) {
                    continue;
                }
                if (best == null || (set.interviewDate != null && (best.interviewDate == null || set.interviewDate.compareTo(best.interviewDate) < 0))) {
                    best = set;
                }
            }
        }
        if (best == null) {
            return false;
        }
        String who = plan.getRequestedBy();
        submitOne(season, best, who == null ? AuditedRow.SYSTEM : who, NewGradQuestionSet.CAUSE_MANUAL, true);
        return true;
    }

    // ---- 면접 질문 엑셀 내려받기 ----

    /** 질문 엑셀에 내려주는 질문 상태와 "질문 상태" 열에 적는 말(화면의 배지와 같은 말). */
    private static final Map<String, String> EXPORT_STATUS = new HashMap<String, String>();
    static {
        EXPORT_STATUS.put("OK", "정상");
        EXPORT_STATUS.put("SHORT", "개수 부족");
        EXPORT_STATUS.put("FALLBACK", "대체 질문");
    }

    /**
     * 질문 상태가 정상 · 개수 부족 · 대체 질문인 지원자 × 면접 종류의 만들어진 질문을, 한 줄에 질문 하나(2026-12-29 고객 요청. 앞에는 정상만).
     * 실패 · 만들기 전 · 만드는 중은 뺀다. 범위: 전체 또는 면접일 하루(date).
     * interviewTypes: 쉼표로 이은 면접 종류 코드(없으면 모두). followUps=N 이면 예상 꼬리 질문 열을 뺀다.
     * countOnly=Y 면 줄 없이 수만 준다(창을 열 때). 화면이 이 줄로 엑셀 파일을 만든다.
     */
    @Transactional(readOnly = true)
    public ObjectNode questionExport(String seasonId, String interviewTypes, String followUps, String dateParam, String countOnly) {
        // 지원자는 좁은 칸만, 질문은 묶음만 읽는다(2026-12-07. 내려받는 칸은 접수번호 · 이름 · 유형 · 직군뿐이고 사전 리포트는 쓰지 않는다)
        NewGradStore.Snapshot data = store.scheduleSnapshot(seasons.resolve(seasonId));
        NewGradQuestions.Ctx ctx = questions.stateContext(data);
        // 고를 수 있는 면접 종류: 코드마다 하나. 유형마다 이름이 다르면 " / "로 잇는다
        Map<String, List<String>> kindNames = new LinkedHashMap<String, List<String>>();
        List<AgentConfigDtos.AgentDto> allKinds = new ArrayList<AgentConfigDtos.AgentDto>(ctx.allKinds());
        Collections.sort(allKinds, new Comparator<AgentConfigDtos.AgentDto>() {
            @Override
            public int compare(AgentConfigDtos.AgentDto x, AgentConfigDtos.AgentDto y) {
                return Integer.compare(x.getOrder(), y.getOrder());
            }
        });
        for (AgentConfigDtos.AgentDto a : allKinds) {
            List<String> names = kindNames.get(a.getInterviewType());
            if (names == null) {
                names = new ArrayList<String>();
                kindNames.put(a.getInterviewType(), names);
            }
            if (!names.contains(a.getName())) {
                names.add(a.getName());
            }
        }
        List<String> types = new ArrayList<String>();
        if (interviewTypes == null) {
            types.addAll(kindNames.keySet());
        } else {
            for (String t : interviewTypes.split(",")) {
                if (kindNames.containsKey(t.trim()) && !types.contains(t.trim())) {
                    types.add(t.trim());
                }
            }
        }
        if (types.isEmpty()) {
            throw NewGradViews.invalid("면접 종류를 하나 이상 골라 주세요.");
        }
        boolean withFollowUps = !"N".equals(followUps);
        String date = dateParam == null ? "" : dateParam.trim();

        // 면접 일정: 접수번호 → [면접일, 조, 순번]
        Map<String, Object[]> where = new HashMap<String, Object[]>();
        for (NewGradGroups.Group g : NewGradGroups.of(data)) {
            for (ObjectNode r : g.applicants) {
                where.put(s(r, "applicant_no"), new Object[] { g.date, g.code, Integer.valueOf(n(r, "order_no")) });
            }
        }
        List<ObjectNode> known = data.rows(NewGradKinds.APPLICANT);
        Map<String, Integer> perDay = new java.util.TreeMap<String, Integer>();
        List<ObjectNode> people = new ArrayList<ObjectNode>();
        for (ObjectNode r : known) {
            Object[] w = where.get(s(r, "applicant_no"));
            String d = w == null ? null : (String) w[0];
            if (d != null) {
                Integer before = perDay.get(d);
                perDay.put(d, Integer.valueOf(before == null ? 1 : before.intValue() + 1));
            }
            if (date.isEmpty() || date.equals(d)) {
                people.add(r);
            }
        }
        if (!date.isEmpty() && people.isEmpty()) {
            throw ApiException.notFound("SCHEDULE_DAY_NOT_FOUND", "그 날 면접을 보는 지원자가 없습니다.");
        }
        int exCheck = 0;
        int exRunning = 0;
        int exOther = 0;
        final Map<ObjectNode, Object[]> whereOf = new java.util.IdentityHashMap<ObjectNode, Object[]>();
        Map<ObjectNode, List<NewGradQuestions.QSet>> okSets = new LinkedHashMap<ObjectNode, List<NewGradQuestions.QSet>>();
        Map<String, ArrayNode> questionCache = new HashMap<String, ArrayNode>();
        int questionCount = 0;
        for (ObjectNode r : people) {
            List<NewGradQuestions.QSet> ok = new ArrayList<NewGradQuestions.QSet>();
            boolean badCheck = false;
            boolean badRunning = false;
            boolean bad = false;
            for (NewGradQuestions.QSet set : ctx.setsOf(r)) {
                if (!types.contains(set.agent.getInterviewType())) {
                    continue;
                }
                // 2026-12-29(고객 요청 · 사용자 결정): 정상뿐 아니라 개수 부족 · 대체 질문도 만들어진 질문을 내려준다(상태는 "질문 상태" 열에)
                // 고른 질문만 다시 만드는 중이면 상태는 앞의 것(정상 등)이지만 내려주지 않고 만드는 중으로 센다(2026-12-29 PR 검토)
                if (EXPORT_STATUS.containsKey(set.status) && set.count > 0 && set.current != null && !set.inFlight()) {
                    ok.add(set);
                } else {
                    bad = true;
                    badCheck = badCheck || (!set.inFlight() && set.needsCheck());
                    badRunning = badRunning || set.inFlight();
                }
            }
            if (badCheck) {
                exCheck++;
            } else if (badRunning) {
                exRunning++;
            } else if (bad) {
                exOther++;
            }
            if (!ok.isEmpty()) {
                okSets.put(r, ok);
                whereOf.put(r, where.get(s(r, "applicant_no")));
                for (NewGradQuestions.QSet set : ok) {
                    questionCount += set.count;
                }
            }
        }
        String tag = date.isEmpty() ? "전체" : date.substring(Math.min(5, date.length())).replace("-", "");
        String today = Times.today().toString().replace("-", "");
        ObjectNode out = Json.object();
        if (date.isEmpty()) {
            out.putNull("date");
        } else {
            out.put("date", date);
        }
        ArrayNode days = out.putArray("days");
        for (Map.Entry<String, Integer> e : perDay.entrySet()) {
            ObjectNode d = days.addObject();
            d.put("date", e.getKey());
            d.put("applicants", e.getValue().intValue());
        }
        ArrayNode kinds = out.putArray("kinds");
        for (Map.Entry<String, List<String>> e : kindNames.entrySet()) {
            ObjectNode kd = kinds.addObject();
            kd.put("code", e.getKey());
            kd.put("name", NewGradCandidates.join(" / ", e.getValue().toArray(new String[0])));
        }
        ArrayNode typesNode = out.putArray("types");
        for (String t : types) {
            typesNode.add(t);
        }
        out.put("applicants", okSets.size());
        out.put("questions", questionCount);
        ObjectNode excluded = out.putObject("excluded");
        excluded.put("check", exCheck);
        excluded.put("running", exRunning);
        excluded.put("other", exOther);
        out.put("fileName", "면접질문_신입_" + tag + "_" + today + ".xlsx");
        if ("Y".equals(countOnly)) {
            return out;
        }
        if (questionCount == 0) {
            throw ApiException.conflict("QUESTION_EXPORT_EMPTY", "받을 수 있는 질문이 없습니다. 질문 상태가 정상 · 개수 부족 · 대체 질문인 것만 받을 수 있습니다.");
        }
        // 줄 순서: 면접일 → 조 → 순번. 일정이 없는 지원자는 맨 뒤에 접수번호 순
        List<ObjectNode> ordered = new ArrayList<ObjectNode>(okSets.keySet());
        Collections.sort(ordered, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                Object[] wx = whereOf.get(x);
                Object[] wy = whereOf.get(y);
                int c = 0;
                if (wx != null && wy != null) {
                    c = (wx[0] == null ? "9" : (String) wx[0]).compareTo(wy[0] == null ? "9" : (String) wy[0]);
                    if (c == 0) {
                        c = NewGradGroups.natural((String) wx[1], (String) wy[1]);
                    }
                    if (c == 0) {
                        c = ((Integer) wx[2]).compareTo((Integer) wy[2]);
                    }
                } else if (wx != null) {
                    c = -1;
                } else if (wy != null) {
                    c = 1;
                }
                return c != 0 ? c : s(x, "applicant_no").compareTo(s(y, "applicant_no"));
            }
        });
        int follow = 0;
        for (List<NewGradQuestions.QSet> sets : okSets.values()) {
            for (NewGradQuestions.QSet set : sets) {
                ArrayNode qs = questions.questions(set.current.getId());
                questionCache.put(set.current.getId(), qs);
                if (withFollowUps) {
                    for (JsonNode q : qs) {
                        follow = Math.max(follow, q.path("followUps").size());
                    }
                }
            }
        }
        out.put("sheetName", "면접 질문");
        ArrayNode columns = out.putArray("columns");
        for (String c : new String[] { "번호", "면접일", "조", "순번", "접수번호", "지원자", "유형", "지원 직군", "면접 종류", "질문 상태", "질문 순서", "질문 유형", "질문" }) {
            columns.add(c);
        }
        for (int i = 1; i <= follow; i++) {
            columns.add("예상 꼬리 질문 " + i);
        }
        columns.add("참고한 지원자 정보");
        columns.add("만든 때");
        ArrayNode rows = out.putArray("rows");
        DateTimeFormatter stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        for (ObjectNode r : ordered) {
            Object[] w = whereOf.get(r);
            ApplicantType type = ApplicantType.parse(NewGradCandidates.typeCode(r));
            for (NewGradQuestions.QSet set : okSets.get(r)) {
                String madeAt = set.current.getGeneratedAt() == null ? "" : set.current.getGeneratedAt().format(stamp);
                for (JsonNode q : questionCache.get(set.current.getId())) {
                    ArrayNode line = rows.addArray();
                    line.add(rows.size());
                    line.add(w == null || w[0] == null ? "" : (String) w[0]);
                    line.add(w == null ? "" : (String) w[1]);
                    if (w == null) {
                        line.add("");
                    } else {
                        line.add(((Integer) w[2]).intValue());
                    }
                    line.add(s(r, "applicant_no"));
                    line.add(s(r, "name"));
                    line.add(type == null ? NewGradCandidates.typeCode(r) : type.getLabel());
                    line.add(s(r, "job_category"));
                    line.add(set.agent.getName());
                    line.add(EXPORT_STATUS.get(set.status));
                    line.add(q.path("order").asInt());
                    line.add(q.path("typeName").asText(""));
                    line.add(q.path("text").asText(""));
                    for (int i = 0; i < follow; i++) {
                        JsonNode f = q.path("followUps").get(i);
                        line.add(f == null ? "" : f.asText(""));
                    }
                    StringBuilder basis = new StringBuilder();
                    for (JsonNode b : q.path("basis")) {
                        basis.append(basis.length() == 0 ? "" : ", ").append(b.asText(""));
                    }
                    line.add(basis.toString());
                    line.add(madeAt);
                }
            }
        }
        // 열 너비(글자 수). 질문 · 꼬리 질문 열은 넓게
        ArrayNode widths = out.putArray("widths");
        for (int wdt : new int[] { 6, 11, 7, 6, 12, 9, 7, 16, 10, 10, 8, 18, 60 }) {
            widths.add(wdt);
        }
        for (int i = 0; i < follow; i++) {
            widths.add(40);
        }
        widths.add(22);
        widths.add(16);
        return out;
    }
}
