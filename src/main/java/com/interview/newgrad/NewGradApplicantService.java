package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.n;
import static com.interview.newgrad.NewGradStore.s;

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
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.AgentConfigDtos;
import com.interview.auth.CurrentUser;
import com.interview.briefing.Briefing;
import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.common.web.PageResponse;
import com.interview.interview.Interview;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 신입 > 지원자 · 질문: 지원자 정보 파일 8종을 올리고, 지원자마다 만들어진 질문과 사전 리포트를 보고, 필요한 지원자만 다시 만든다.
 * - 같은 정보를 다시 올리면 그 정보 전체가 새 파일의 내용으로 바뀐다. 다만 면접일이 지난 지원자의 줄은 앞의 것을 그대로 둔다(kept).
 * - 유형(공채 · 인턴 · 장학생)을 골라 올리면 그 유형인 지원자의 줄만 바뀌고 다른 유형의 줄은 그대로 남는다(keptOtherRows).
 * - 지원자 목록은 기본사항 파일의 줄이다. 질문 생성 결과는 {@link NewGradQuestions} 가 기존 면접 · 브리핑 · 질문에서 계산한다.
 */
@Service
@RequiredArgsConstructor
public class NewGradApplicantService {

    private final NewGradStore store;
    private final NewGradFileReader reader;
    private final NewGradCandidates candidates;
    private final NewGradQuestions questions;
    private final NewGradProperties props;
    private final NewGradRegenPlanRepository planRepository;

    // ---- 파일 ----

    @Transactional(readOnly = true)
    public ObjectNode files() {
        NewGradStore.Snapshot data = store.snapshot();
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            ObjectNode item = items.addObject();
            item.put("table", t[0]);
            item.put("name", t[1]);
            item.set("upload", NewGradViews.uploadOrNull(data.file(t[0])));
        }
        out.put("applicantCount", data.rows(NewGradKinds.APPLICANT).size());
        // 기본사항에 없는 접수번호의 줄 수(다른 일곱 정보를 합쳐서)
        Set<String> known = NewGradGroups.knownApplicants(data);
        int orphans = 0;
        for (String[] t : NewGradKinds.APPLICANT_TABLES) {
            if (NewGradKinds.APPLICANT.equals(t[0])) {
                continue;
            }
            for (ObjectNode r : data.rows(t[0])) {
                if (!known.contains(s(r, "applicant_no"))) {
                    orphans++;
                }
            }
        }
        out.put("orphanRows", orphans);
        return out;
    }

    /**
     * 지원자 정보 파일 하나를 올린다.
     * applicantType(유형 코드)이 없으면 그 정보 전체를 바꾸고, 있으면 그 유형인 지원자의 줄만 바꾼다(다른 유형의 줄은 그대로).
     * 기본사항의 "유형" 칸은 코드로 맞춰 저장한다(알 수 없는 값이면 파일을 받지 않는다).
     */
    @Transactional
    public ObjectNode upload(String table, String applicantType, MultipartFile file, CurrentUser user) {
        String fileName = NewGradViews.excelName(file);
        String key = table == null ? "" : table.trim();
        String name = NewGradKinds.tableName(key);
        if (name == null) {
            throw NewGradViews.invalid("어느 정보의 파일인지 골라 주세요.");
        }
        String chosen = NewGradTypes.chosen(applicantType);
        NewGradFileReader.Result read;
        try {
            read = reader.read(key, file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("FILE_UNREADABLE", "파일을 읽을 수 없습니다.");
        }
        if (NewGradKinds.APPLICANT.equals(key)) {
            NewGradTypes.normalize(read.getRows(), read.getLines(), chosen);
        }
        int[] keptOther = new int[1];
        NewGradFile saved = replace(key, fileName, read.getRows(), read.getBlinded(), user.getName(), chosen, keptOther);

        // 올린 내용으로 면접자(프로필)를 맞춘다. 설정이 켜져 있으면 아직 만든 적이 없는 질문 만들기를 접수한다
        NewGradStore.Snapshot after = store.snapshot();
        Map<String, Candidate> synced = candidates.sync(after);
        if (props.isGenerateOnUpload()) {
            generateMissing(after, synced, false);
        }
        ObjectNode out = Json.object();
        out.put("table", key);
        out.put("name", name);
        out.setAll(NewGradViews.upload(saved));
        out.put("applicantType", chosen);
        out.put("keptOtherRows", keptOther[0]);
        return out;
    }

    /**
     * 그 종류의 줄을 새 줄로 바꾼다. 면접일이 지난 지원자의 줄은 앞의 것을 그대로 둔다.
     * chosen(고른 유형 코드)이 있으면 앞 줄 가운데 다음은 건드리지 않고 그대로 둔다(그 줄 수를 keptOther[0] 에 적는다):
     * 지금 저장된 기본사항에서 고른 유형이 아닌 지원자의 줄, 그리고 기본사항에 없는 접수번호의 줄.
     * 다만 새 파일에 든 접수번호의 앞 줄은 유형과 상관없이 새 줄로 바뀐다(같은 지원자의 줄이 두 벌이 되지 않게).
     */
    NewGradFile replace(String kind, String fileName, List<ObjectNode> fresh, List<String> blinded, String by, String chosen,
            int[] keptOther) {
        NewGradStore.Snapshot data = store.snapshot();
        Set<String> closed = new HashSet<String>();
        for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
            if (data.closed(s(r, "applicant_no"))) {
                closed.add(s(r, "applicant_no"));
            }
        }
        List<ObjectNode> old = data.rows(kind);
        List<ObjectNode> others = new ArrayList<ObjectNode>();
        if (chosen != null && !old.isEmpty()) {
            Map<String, String> typeOf = new HashMap<String, String>();
            for (ObjectNode r : data.rows(NewGradKinds.APPLICANT)) {
                typeOf.put(s(r, "applicant_no"), NewGradTypes.of(r));
            }
            Set<String> freshNos = new HashSet<String>();
            for (ObjectNode r : fresh) {
                freshNos.add(s(r, "applicant_no"));
            }
            List<ObjectNode> target = new ArrayList<ObjectNode>();
            for (ObjectNode r : old) {
                String no = s(r, "applicant_no");
                if (!freshNos.contains(no) && !chosen.equals(typeOf.get(no))) {
                    others.add(r.deepCopy());
                } else {
                    target.add(r);
                }
            }
            old = target;
        }
        keptOther[0] = others.size();
        List<ObjectNode> rows = fresh;
        int kept = 0;
        if (!closed.isEmpty() && !old.isEmpty()) {
            Map<String, List<ObjectNode>> oldBy = new LinkedHashMap<String, List<ObjectNode>>();
            for (ObjectNode r : old) {
                String no = s(r, "applicant_no");
                if (!closed.contains(no)) {
                    continue;
                }
                List<ObjectNode> list = oldBy.get(no);
                if (list == null) {
                    list = new ArrayList<ObjectNode>();
                    oldBy.put(no, list);
                }
                list.add(r.deepCopy());
            }
            rows = new ArrayList<ObjectNode>();
            Set<String> done = new HashSet<String>();
            for (ObjectNode r : fresh) {
                String no = s(r, "applicant_no");
                if (!oldBy.containsKey(no)) {
                    rows.add(r);
                } else if (done.add(no)) {
                    rows.addAll(oldBy.get(no));
                }
            }
            // 새 파일에는 없는 지난 지원자도 지우지 않는다
            for (Map.Entry<String, List<ObjectNode>> e : oldBy.entrySet()) {
                if (!done.contains(e.getKey())) {
                    rows.addAll(e.getValue());
                }
            }
            kept = oldBy.size();
        }
        if (!others.isEmpty()) {
            // 다른 유형의 앞 줄을 앞에 두고, 고른 유형의 새 줄을 뒤에 둔다
            others.addAll(rows);
            rows = others;
        }
        return store.saveUploaded(kind, fileName, rows, by, kept, blinded);
    }

    /**
     * 아직 질문을 만든 적이 없는(브리핑이 없는) 지원자 × 면접 종류의 만들기를 접수한다. 돌려주는 값은 접수한 건수.
     * includeLocked: 면접일이 오늘이거나 지난 지원자도 만든다(견본을 넣을 때만 쓴다).
     */
    int generateMissing(NewGradStore.Snapshot data, Map<String, Candidate> synced, boolean includeLocked) {
        NewGradQuestions.Ctx ctx = questions.context(data);
        int submitted = 0;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            Candidate c = synced.get(s(row, "applicant_no"));
            if (c == null) {
                continue;
            }
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if ("NONE".equals(set.status) && set.generatable() && (includeLocked || !set.locked)) {
                    questions.submit(ctx, set, c, "", false);
                    submitted++;
                }
            }
        }
        return submitted;
    }

    /**
     * 저녁 자동 생성: 아직 질문을 만든 적이 없는 지원자 × 면접 종류 가운데 면접일이 가장 가까운 하나.
     * submit 이 true 면 그 하나의 만들기를 접수한다. 돌려주는 값은 그 면접일(면접일이 없으면 빈 글자), 만들 것이 없으면 null.
     * 면접일이 오늘이거나 지난 것, 만들었다가 실패한 것은 고르지 않는다(generateMissing 과 같은 기준).
     */
    @Transactional
    public String nearestMissing(boolean submit) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        NewGradQuestions.QSet best = null;
        Candidate bestCandidate = null;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            Candidate c = ctx.candidateByNo.get(s(row, "applicant_no"));
            if (c == null) {
                continue;
            }
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (!"NONE".equals(set.status) || !set.generatable() || set.locked) {
                    continue;
                }
                if (best == null || (set.interviewDate != null && (best.interviewDate == null || set.interviewDate.compareTo(best.interviewDate) < 0))) {
                    best = set;
                    bestCandidate = c;
                }
            }
        }
        if (best == null) {
            return null;
        }
        if (submit) {
            questions.submit(ctx, best, bestCandidate, "", false);
        }
        return best.interviewDate == null ? "" : best.interviewDate;
    }

    /** 저녁 자동 생성이 만들 것의 수: 아직 질문을 만든 적이 없는 지원자 × 면접 종류(nearestMissing 과 같은 기준). */
    @Transactional(readOnly = true)
    public int missingCount() {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        int count = 0;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            if (ctx.candidateByNo.get(s(row, "applicant_no")) == null) {
                continue;
            }
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if ("NONE".equals(set.status) && set.generatable() && !set.locked) {
                    count++;
                }
            }
        }
        return count;
    }

    // ---- 지원자 목록 · 팝업 ----

    /** 지원자 한 줄(질문 요약은 뺀 부분). */
    private static ObjectNode applicantRow(NewGradStore.Snapshot data, ObjectNode r) {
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
     * 지원자 목록. q(이름 · 접수번호), applicantType(유형 코드), questionState=CHECK(확인이 필요한 지원자만)로 거른다.
     * 응답: { items[지원자 한 줄 + questions[] + questionState], page, size, total, questionSummary(거르기 전 전체의 요약) }
     */
    @Transactional(readOnly = true)
    public ObjectNode list(String q, String applicantType, String questionState, Integer page, Integer size) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        String k = q == null ? "" : q.trim().toLowerCase();
        String type = applicantType == null ? "" : applicantType.trim();

        ObjectNode summary = Json.object();
        int ok = 0;
        int check = 0;
        int running = 0;
        int locked = 0;
        Map<String, Integer> byStatus = new LinkedHashMap<String, Integer>();
        for (String st : new String[] { "OK", "SHORT", "FALLBACK", "FAILED", "NONE", "RUNNING", "SKIPPED" }) {
            byStatus.put(st, Integer.valueOf(0));
        }
        List<ObjectNode> picked = new ArrayList<ObjectNode>();
        Map<ObjectNode, List<NewGradQuestions.QSet>> setsOf = new java.util.IdentityHashMap<ObjectNode, List<NewGradQuestions.QSet>>();
        List<ObjectNode> all = data.rows(NewGradKinds.APPLICANT);
        for (ObjectNode r : all) {
            List<NewGradQuestions.QSet> sets = ctx.setsOf(r);
            boolean anyLocked = false;
            for (NewGradQuestions.QSet set : sets) {
                byStatus.put(set.status, Integer.valueOf(byStatus.get(set.status).intValue() + 1));
                anyLocked = anyLocked || set.locked;
            }
            if (anyLocked) {
                locked++;
            }
            String state = NewGradQuestions.stateOf(sets);
            if ("OK".equals(state)) {
                ok++;
            } else if ("CHECK".equals(state)) {
                check++;
            } else {
                running++;
            }
            if (!type.isEmpty() && !type.equals(s(r, "applicant_type"))) {
                continue;
            }
            if (!k.isEmpty() && !s(r, "name").toLowerCase().contains(k) && !s(r, "applicant_no").toLowerCase().contains(k)) {
                continue;
            }
            if ("CHECK".equals(questionState) && !"CHECK".equals(state)) {
                continue;
            }
            picked.add(r);
            setsOf.put(r, sets);
        }
        PageResponse<ObjectNode> sliced = PageResponse.slice(picked, page, size);
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (ObjectNode r : sliced.getItems()) {
            ObjectNode item = applicantRow(data, r);
            ArrayNode qs = item.putArray("questions");
            List<NewGradQuestions.QSet> sets = setsOf.get(r);
            for (NewGradQuestions.QSet set : sets) {
                qs.add(set.brief());
            }
            item.put("questionState", NewGradQuestions.stateOf(sets));
            items.add(item);
        }
        out.put("page", sliced.getPage());
        out.put("size", sliced.getSize());
        out.put("total", sliced.getTotal());
        summary.put("total", all.size());
        summary.put("ok", ok);
        summary.put("check", check);
        summary.put("running", running);
        ObjectNode by = summary.putObject("byStatus");
        for (Map.Entry<String, Integer> e : byStatus.entrySet()) {
            by.put(e.getKey(), e.getValue().intValue());
        }
        summary.put("locked", locked);
        // 정해진 때에 한꺼번에 만드는 자동 생성은 아직 없다. 그때가 정해지면 채운다
        summary.putNull("lastBatchAt");
        summary.putNull("nextBatchAt");
        out.set("questionSummary", summary);
        return out;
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
    public ObjectNode detail(String applicantNo) {
        NewGradStore.Snapshot data = store.snapshot();
        return detail(data, questions.context(data), requireApplicant(data, applicantNo));
    }

    private ObjectNode detail(NewGradStore.Snapshot data, NewGradQuestions.Ctx ctx, ObjectNode row) {
        String no = s(row, "applicant_no");
        List<NewGradQuestions.QSet> sets = ctx.setsOf(row);
        // 사전 리포트: 그 지원자의 면접들 가운데 요약이 있는 첫 브리핑. 다시 만든 기록은 가장 늦게 만든 것
        Briefing briefing = null;
        String regeneratedAt = null;
        String regeneratedBy = "";
        for (NewGradQuestions.QSet set : sets) {
            Interview i = set.interview;
            Briefing b = i == null ? null : ctx.briefings.get(i.getId());
            if (b == null || b.getSummary() == null || b.getGeneratedAt() == null) {
                continue;
            }
            if (briefing == null) {
                briefing = b;
            }
            String madeAt = NewGradViews.iso(b.getGeneratedAt());
            if (set.round > 0 && (regeneratedAt == null || madeAt.compareTo(regeneratedAt) > 0)) {
                regeneratedAt = madeAt;
                regeneratedBy = set.regeneratedBy;
            }
        }
        ObjectNode out = Json.object();
        out.set("applicant", applicantRow(data, row));
        out.set("brief", NewGradBrief.of(data, no, briefing));
        ObjectNode info = out.putObject("briefInfo");
        info.put("regeneratedAt", regeneratedAt);
        info.put("regeneratedBy", regeneratedBy);
        info.putArray("changedAttachments");
        info.put("stale", false);
        ArrayNode interviews = out.putArray("interviews");
        for (NewGradQuestions.QSet set : sets) {
            interviews.add(questions.detail(set));
        }
        out.put("questionState", NewGradQuestions.stateOf(sets));
        return out;
    }

    // ---- 다시 만들기 ----

    /**
     * 그 지원자의 질문과 사전 리포트를 다시 만든다. interviewType 을 주면 그 면접 종류(정상이어도), 안 주면 확인이 필요한 면접 종류 모두.
     * 잠겼거나(409 QUESTION_LOCKED), 만들 수 없는 면접 종류거나(409 QUESTION_NO_AGENT), 이미 만드는 중이면(409 QUESTION_RUNNING) 받지 않는다.
     */
    @Transactional
    public ObjectNode regenerate(String applicantNo, JsonNode body, CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        ObjectNode row = requireApplicant(data, applicantNo);
        NewGradQuestions.Ctx ctx = questions.context(data);
        Candidate candidate = candidateOf(ctx, data, applicantNo);
        String interviewType = body == null ? "" : body.path("interviewType").asText("").trim();
        List<NewGradQuestions.QSet> sets = ctx.setsOf(row);
        if (!interviewType.isEmpty()) {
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
                throw ApiException.conflict("QUESTION_LOCKED", "면접일부터는 질문을 다시 만들 수 없습니다.");
            }
            if (!target.generatable()) {
                throw ApiException.conflict("QUESTION_NO_AGENT", "이 면접 종류는 없거나 사용하지 않아 질문을 다시 만들 수 없습니다.");
            }
            if ("RUNNING".equals(target.status)) {
                throw ApiException.conflict("QUESTION_RUNNING", "이미 질문을 만드는 중입니다.");
            }
            questions.submit(ctx, target, candidate, user.getName(), true);
        } else {
            int submitted = 0;
            for (NewGradQuestions.QSet set : sets) {
                if (set.needsCheck() && set.generatable()) {
                    questions.submit(ctx, set, candidate, user.getName(), true);
                    submitted++;
                }
            }
            if (submitted == 0) {
                throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
            }
        }
        // 접수한 뒤의 모습(만드는 중)을 돌려준다
        NewGradStore.Snapshot after = store.snapshot();
        return detail(after, questions.context(after), requireApplicant(after, applicantNo));
    }

    /**
     * 확인이 필요한 지원자 모두의 질문을 다시 만든다. 응답 { applicants, sets, startAt }
     * body 의 startAt("HH:mm". 선택)이 있으면 지금 접수하지 않고 그 시각으로 예약한다(오늘 그 시각이 지났으면 내일).
     * 예약은 하나만 둔다: 다시 예약하면 앞의 것이 바뀌고, 지금 바로 만들면 예약은 지워진다.
     */
    @Transactional
    public ObjectNode regenerateCheck(JsonNode body, CurrentUser user) {
        String at = body == null || body.path("startAt").isNull() ? "" : body.path("startAt").asText("").trim();
        if (at.isEmpty()) {
            ObjectNode out = regenerateCheck(user);
            planRepository.deleteAllInBatch();
            out.putNull("startAt");
            return out;
        }
        LocalTime time;
        try {
            time = LocalTime.parse(at.length() == 4 ? "0" + at : at);
        } catch (RuntimeException e) {
            throw NewGradViews.invalid("시작 시각은 21:00 처럼 시:분으로 적어 주세요.");
        }
        // 예약할 때 다시 만들 것이 하나도 없으면 예약하지 않는다
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        int applicants = 0;
        int count = 0;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            int n = 0;
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (set.needsCheck() && set.generatable()) {
                    n++;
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
        LocalDateTime startAt = LocalDateTime.of(now.toLocalDate(), time.withSecond(0).withNano(0));
        if (!startAt.isAfter(now)) {
            startAt = startAt.plusDays(1);
        }
        planRepository.deleteAllInBatch();
        NewGradRegenPlan plan = new NewGradRegenPlan();
        plan.setStartAt(startAt);
        plan.setRequestedAt(now);
        plan.setRequestedBy(user.getName());
        planRepository.save(plan);
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("sets", count);
        out.put("startAt", NewGradViews.iso(startAt));
        return out;
    }

    /** 예약한 "모두 다시 만들기". 없으면 null. */
    @Transactional(readOnly = true)
    public NewGradRegenPlan regenPlan() {
        return planRepository.findFirstByOrderByIdDesc().orElse(null);
    }

    /** 예약의 모습: { startAt, requestedAt, requestedBy }. 예약이 없으면 모두 null. */
    @Transactional(readOnly = true)
    public ObjectNode regenPlanView() {
        NewGradRegenPlan plan = regenPlan();
        ObjectNode out = Json.object();
        if (plan == null) {
            out.putNull("startAt");
            out.putNull("requestedAt");
            out.putNull("requestedBy");
        } else {
            out.put("startAt", NewGradViews.iso(plan.getStartAt()));
            out.put("requestedAt", NewGradViews.iso(plan.getRequestedAt()));
            out.put("requestedBy", plan.getRequestedBy());
        }
        return out;
    }

    /** 예약을 지운다(취소했거나, 다 접수했다). 이미 접수한 작업은 그대로 돈다. */
    @Transactional
    public void cancelRegenPlan() {
        planRepository.deleteAllInBatch();
    }

    /**
     * 예약에서 다음 하나를 접수한다: 확인이 필요한 것 가운데 면접일이 가장 가까운 것. 접수했으면 true, 더 없으면 false.
     * 이 예약을 한 뒤에 한 번이라도 접수한 것(이 예약이 접수했거나, 그 사이에 화면에서 누른 것)은 다시 접수하지 않는다.
     */
    @Transactional
    public boolean submitNextOfPlan(Long planId) {
        NewGradRegenPlan plan = planRepository.findById(planId).orElse(null);
        if (plan == null) {
            return false;
        }
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        NewGradQuestions.QSet best = null;
        String bestNo = null;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (!set.needsCheck() || !set.generatable()) {
                    continue;
                }
                NewGradQuestionSet record = set.interview == null ? null : ctx.records.get(set.interview.getId());
                if (record != null && record.getRequestedAt() != null && !record.getRequestedAt().isBefore(plan.getRequestedAt())) {
                    continue;
                }
                if (best == null || (set.interviewDate != null && (best.interviewDate == null || set.interviewDate.compareTo(best.interviewDate) < 0))) {
                    best = set;
                    bestNo = s(row, "applicant_no");
                }
            }
        }
        if (best == null) {
            return false;
        }
        Candidate c = ctx.candidateByNo.get(bestNo);
        if (c == null) {
            c = candidates.sync(data).get(bestNo);
        }
        if (c == null) {
            return false;
        }
        questions.submit(ctx, best, c, plan.getRequestedBy(), true);
        return true;
    }

    /** 확인이 필요한 지원자 모두의 질문을 지금 접수한다. 응답 { applicants, sets } */
    @Transactional
    public ObjectNode regenerateCheck(CurrentUser user) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
        Map<String, Candidate> synced = null;
        int applicants = 0;
        int count = 0;
        for (ObjectNode row : data.rows(NewGradKinds.APPLICANT)) {
            List<NewGradQuestions.QSet> targets = new ArrayList<NewGradQuestions.QSet>();
            for (NewGradQuestions.QSet set : ctx.setsOf(row)) {
                if (set.needsCheck() && set.generatable()) {
                    targets.add(set);
                }
            }
            if (targets.isEmpty()) {
                continue;
            }
            String no = s(row, "applicant_no");
            Candidate c = ctx.candidateByNo.get(no);
            if (c == null) {
                if (synced == null) {
                    synced = candidates.sync(data);
                }
                c = synced.get(no);
            }
            for (NewGradQuestions.QSet set : targets) {
                questions.submit(ctx, set, c, user.getName(), true);
            }
            applicants++;
            count += targets.size();
        }
        if (applicants == 0) {
            throw ApiException.conflict("QUESTION_NOTHING", "다시 만들 질문이 없습니다.");
        }
        ObjectNode out = Json.object();
        out.put("applicants", applicants);
        out.put("sets", count);
        return out;
    }

    /** 그 지원자의 면접자. 파일을 올릴 때 이미 맞춰 두지만, 없으면 지금 맞춘다. */
    private Candidate candidateOf(NewGradQuestions.Ctx ctx, NewGradStore.Snapshot data, String applicantNo) {
        Candidate c = ctx.candidateByNo.get(applicantNo);
        if (c == null) {
            c = candidates.sync(data).get(applicantNo);
            ctx.candidateByNo.put(applicantNo, c);
        }
        return c;
    }

    // ---- 면접 질문 엑셀 내려받기 ----

    /**
     * 정상(OK)으로 만들어진 지원자 × 면접 종류의 질문만, 한 줄에 질문 하나. 범위: 전체 또는 면접일 하루(date).
     * interviewTypes: 쉼표로 이은 면접 종류 코드(없으면 모두). followUps=N 이면 예상 꼬리 질문 열을 뺀다.
     * countOnly=Y 면 줄 없이 수만 준다(창을 열 때). 화면이 이 줄로 엑셀 파일을 만든다.
     */
    @Transactional(readOnly = true)
    public ObjectNode questionExport(String interviewTypes, String followUps, String dateParam, String countOnly) {
        NewGradStore.Snapshot data = store.snapshot();
        NewGradQuestions.Ctx ctx = questions.context(data);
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
        Map<Long, ArrayNode> questionCache = new HashMap<Long, ArrayNode>();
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
                if ("OK".equals(set.status) && set.count > 0) {
                    ok.add(set);
                } else {
                    bad = true;
                    badCheck = badCheck || set.needsCheck();
                    badRunning = badRunning || "RUNNING".equals(set.status);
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
            throw ApiException.conflict("QUESTION_EXPORT_EMPTY", "받을 수 있는 질문이 없습니다. 정상적으로 만들어진 질문만 받을 수 있습니다.");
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
                ArrayNode qs = questions.questions(set.interview.getId());
                questionCache.put(set.interview.getId(), qs);
                if (withFollowUps) {
                    for (JsonNode q : qs) {
                        follow = Math.max(follow, q.path("followUps").size());
                    }
                }
            }
        }
        out.put("sheetName", "면접 질문");
        ArrayNode columns = out.putArray("columns");
        for (String c : new String[] { "번호", "면접일", "조", "순번", "접수번호", "지원자", "유형", "지원 직군", "면접 종류", "질문 순서", "질문 유형", "질문" }) {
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
                Briefing b = ctx.briefings.get(set.interview.getId());
                String madeAt = b == null || b.getGeneratedAt() == null ? "" : b.getGeneratedAt().format(stamp);
                for (JsonNode q : questionCache.get(set.interview.getId())) {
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
                    line.add(q.path("order").asInt());
                    line.add(q.path("typeName").asText(""));
                    line.add(q.path("text").asText(""));
                    for (int i = 0; i < follow; i++) {
                        JsonNode f = q.path("followUps").get(i);
                        line.add(f == null ? "" : f.asText(""));
                    }
                    line.add("");
                    line.add(madeAt);
                }
            }
        }
        // 열 너비(글자 수). 질문 · 꼬리 질문 열은 넓게
        ArrayNode widths = out.putArray("widths");
        for (int wdt : new int[] { 6, 11, 7, 6, 12, 9, 7, 16, 10, 8, 18, 60 }) {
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
