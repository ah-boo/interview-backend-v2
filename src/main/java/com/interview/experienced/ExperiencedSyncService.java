package com.interview.experienced;

import static com.interview.experienced.ExpStore.n;
import static com.interview.experienced.ExpStore.s;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.candidate.Candidate;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.interview.Interview;
import com.interview.interview.InterviewService;
import com.interview.interview.InterviewStatus;
import com.interview.interview.InterviewType;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 > 경력: 지원자 정보 가져오기. 가져오는 곳({@link ExperiencedSource})에서 지원자 정보와 면접 일정을 받아 저장한다.
 * - 종류마다 줄 전체를 새로 받은 것으로 바꾼다. 다만 면접일이 지난 지원자의 줄은 앞의 것을 그대로 둔다(kept).
 * - 블라인드 칸(app.experienced.blind-columns)은 저장하기 전에 버린다.
 * - 지원자는 기존 면접자(IV_CANDIDATE)로, 면접 일정은 기존 면접(IV_INTERVIEW)과 면접위원 배정으로 맞춘다. 시작했거나 끝난 면접은 건드리지 않는다.
 * - 첨부파일은 글자 추출을 접수한다(요청 스레드 밖에서 돈다).
 * - 설정이 켜져 있으면(generate-on-sync) 아직 만든 적이 없는 질문과 사전 리포트 만들기를 접수한다.
 */
@Service
@RequiredArgsConstructor
public class ExperiencedSyncService {

    /** 면접위원 계정을 일정으로 만들 때 "누가 역할을 줬는가"에 남기는 값. */
    static final String ROLE_BY = "면접 일정";

    private final ExpStore store;
    private final ExperiencedSource source;
    private final ExpCandidates candidates;
    private final ExpQuestions questions;
    private final ExpAttachments attachments;
    private final ExpInterviewLinkRepository linkRepository;
    private final InterviewService interviewService;
    private final UserService userService;
    private final ExperiencedProperties props;

    /** 가져온 지원자 정보의 상태: 정보마다 건수, 마지막으로 가져온 기록, 지원자 수. */
    @Transactional(readOnly = true)
    public ObjectNode view() {
        return view(store.snapshot());
    }

    private ObjectNode view(ExpStore.Snapshot data) {
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (String[] t : ExpKinds.TABLES) {
            ObjectNode item = items.addObject();
            item.put("table", t[0]);
            item.put("name", t[1]);
            item.put("rows", data.rows(t[0]).size());
        }
        out.set("lastSync", ExpViews.sync(store.lastSync()));
        out.put("applicantCount", data.rows(ExpKinds.APPLICANT).size());
        return out;
    }

    public boolean everSynced() {
        return store.anySync();
    }

    @Transactional
    public ObjectNode sync(String by) {
        return sync(by, false);
    }

    /**
     * includeLocked: 면접일이 오늘이거나 지나 잠긴 것도, 아직 만든 적이 없으면 질문 만들기를 접수한다.
     * 화면의 가져오기는 false 다. local 견본(ExperiencedSeed)만 true 로 불러, 오늘 · 지난 면접에도 볼 질문이 있게 한다.
     */
    @Transactional
    public ObjectNode sync(String by, boolean includeLocked) {
        Map<String, List<ObjectNode>> fetched;
        try {
            fetched = source.fetch();
        } catch (RuntimeException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "EXP_SOURCE_FAILED", "채용 시스템에서 지원자 정보를 가져오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.");
        }
        ExpStore.Snapshot before = store.snapshot();
        Set<String> beforeIds = new HashSet<String>();
        // 면접일이 지난 지원자의 정보는 바꾸지 않는다: 줄 · 면접 · 첨부파일 추출 결과를 그대로 둔다
        Set<String> closed = new LinkedHashSet<String>();
        for (ObjectNode r : before.rows(ExpKinds.APPLICANT)) {
            String id = s(r, "applicant_id");
            beforeIds.add(id);
            if (before.closed(id)) {
                closed.add(id);
            }
        }
        for (String[] t : ExpKinds.TABLES) {
            List<String> blinded = new ArrayList<String>();
            List<ObjectNode> fresh = clean(fetched.get(t[0]), blinded);
            store.save(t[0], keepClosed(fresh, before.rows(t[0]), closed), merge(before.table(t[0]), blinded));
        }

        ExpStore.Snapshot after = store.snapshot();
        Map<String, Candidate> people = candidates.sync(after, closed);
        ExpQuestions.Ctx ctx = questions.context(after);
        syncInterviews(after, ctx, people, closed);
        syncAttachments(after, closed, by);

        ExpSyncLog log = new ExpSyncLog();
        log.setSyncedAt(Times.now());
        log.setSyncedBy(by);
        int added = 0;
        for (ObjectNode r : after.rows(ExpKinds.APPLICANT)) {
            if (!beforeIds.contains(s(r, "applicant_id"))) {
                added++;
            }
        }
        log.setApplicants(after.rows(ExpKinds.APPLICANT).size());
        log.setAdded(added);
        log.setInterviews(after.rows(ExpKinds.INTERVIEW).size());
        log.setKept(closed.size());
        store.saveSync(log);

        if (props.isGenerateOnSync()) {
            for (ObjectNode row : after.rows(ExpKinds.APPLICANT)) {
                String id = s(row, "applicant_id");
                Candidate c = people.get(id);
                if (c == null || closed.contains(id)) {
                    continue;
                }
                for (ExpQuestions.QSet set : ctx.setsOf(row)) {
                    if ("NONE".equals(set.status) && set.generatable() && (includeLocked || !set.locked)) {
                        questions.submit(ctx, set, c, by, false);
                    }
                }
            }
        }
        return view(after);
    }

    /** 받은 줄에서 블라인드 칸과 첨부파일의 원문 칸(content)을 뺀다. blinded 에 뺀 항목의 이름을 모은다. */
    private List<ObjectNode> clean(List<ObjectNode> rows, List<String> blinded) {
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        if (rows == null) {
            return out;
        }
        for (ObjectNode r : rows) {
            ObjectNode copy = r.deepCopy();
            for (String column : props.getBlindColumns()) {
                if (copy.has(column)) {
                    copy.remove(column);
                    String name = ExpBrief.blindName(column);
                    if (!blinded.contains(name)) {
                        blinded.add(name);
                    }
                }
            }
            copy.remove("content");
            out.add(copy);
        }
        return out;
    }

    private static List<String> merge(ExpTable old, List<String> blinded) {
        List<String> all = new ArrayList<String>(blinded);
        if (old != null && old.getBlindedFields() != null) {
            for (String b : old.getBlindedFields()) {
                if (!all.contains(b)) {
                    all.add(b);
                }
            }
        }
        return all;
    }

    /** 새로 받은 줄로 바꾸되, 면접일이 지난 지원자의 줄은 앞의 것을 그대로 둔다. 줄의 순서는 새로 받은 순서를 따른다. */
    static List<ObjectNode> keepClosed(List<ObjectNode> fresh, List<ObjectNode> old, Set<String> closed) {
        if (closed.isEmpty() || old.isEmpty()) {
            return fresh;
        }
        Map<String, List<ObjectNode>> oldBy = new LinkedHashMap<String, List<ObjectNode>>();
        for (ObjectNode r : old) {
            String id = s(r, "applicant_id");
            if (!closed.contains(id)) {
                continue;
            }
            List<ObjectNode> list = oldBy.get(id);
            if (list == null) {
                list = new ArrayList<ObjectNode>();
                oldBy.put(id, list);
            }
            list.add(r.deepCopy());
        }
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        Set<String> done = new HashSet<String>();
        for (ObjectNode r : fresh) {
            String id = s(r, "applicant_id");
            if (!oldBy.containsKey(id)) {
                out.add(r);
            } else if (done.add(id)) {
                // 지난 지원자: 새 줄 대신 앞의 줄을 넣는다(한 번만)
                out.addAll(oldBy.get(id));
            }
        }
        // 새로 받은 것에는 없는 지난 지원자도 지우지 않는다
        for (Map.Entry<String, List<ObjectNode>> e : oldBy.entrySet()) {
            if (!done.contains(e.getKey())) {
                out.addAll(e.getValue());
            }
        }
        return out;
    }

    static boolean started(Interview i) {
        return i.getStatus() == InterviewStatus.IN_PROGRESS || i.getStatus() == InterviewStatus.EVALUATING
                || i.getStatus() == InterviewStatus.DONE;
    }

    /** 면접 일정 줄마다 면접과 면접위원 배정을 맞춘다. 가져온 것에 없어진 일정의 면접은(시작 전이면) 취소로 둔다. */
    private void syncInterviews(ExpStore.Snapshot data, ExpQuestions.Ctx ctx, Map<String, Candidate> people, Set<String> closed) {
        Map<String, ExpInterviewLink> links = new HashMap<String, ExpInterviewLink>();
        Set<Long> linked = new HashSet<Long>();
        for (ExpInterviewLink l : linkRepository.findAll()) {
            links.put(l.getSourceInterviewId(), l);
            linked.add(l.getInterviewId());
        }
        Set<String> seen = new HashSet<String>();
        for (ObjectNode row : data.rows(ExpKinds.INTERVIEW)) {
            String sourceId = s(row, "interview_id");
            String applicantId = s(row, "applicant_id");
            seen.add(sourceId);
            InterviewType type = ExpQuestions.interviewType(s(row, "interview_type"));
            Candidate candidate = people.get(applicantId);
            if (sourceId.isEmpty() || closed.contains(applicantId) || type == null || candidate == null) {
                continue; // 기존 면접 유형에 없는 면접 종류 코드의 일정은 줄만 남고 면접은 만들지 않는다(화면에는 "맞는 면접 종류 없음")
            }
            ExpInterviewLink link = links.get(sourceId);
            Interview interview = link == null ? null : ctx.interviewById.get(link.getInterviewId());
            if (interview == null) {
                // 일정이 없을 때 질문을 만들면서 생긴 면접이 있으면 그것을 쓴다
                Interview bare = ctx.interview(candidate, type);
                interview = bare != null && !linked.contains(bare.getId()) ? bare : null;
                if (interview == null) {
                    interview = interviewService.createBare(candidate, type);
                    ctx.addInterview(interview);
                }
                if (link == null) {
                    link = new ExpInterviewLink();
                    link.setSourceInterviewId(sourceId);
                }
                link.setInterviewId(interview.getId());
                linked.add(interview.getId());
            }
            link.setApplicantId(applicantId);
            link.setRoomName(s(row, "room_name").isEmpty() ? null : s(row, "room_name"));
            links.put(sourceId, linkRepository.save(link));
            if (started(interview)) {
                continue;
            }
            LocalDateTime start = ExpViews.at(s(row, "interview_date"), s(row, "start_time"));
            LocalDateTime end = ExpViews.at(s(row, "interview_date"), s(row, "end_time"));
            Integer minutes = start != null && end != null && end.isAfter(start) ? Integer.valueOf((int) ChronoUnit.MINUTES.between(start, end)) : null;
            interviewService.schedule(interview.getId(), start, minutes);
            List<Long> userIds = new ArrayList<Long>();
            for (JsonNode v : row.path("interviewers")) {
                String no = s(v, "employee_no");
                if (no.isEmpty()) {
                    continue;
                }
                UserAccount u = userService.ensureInterviewer(no, s(v, "name"), s(v, "dept_name"), ROLE_BY);
                if (u.isActive()) {
                    userIds.add(u.getId());
                }
            }
            interviewService.setInterviewers(interview.getId(), userIds);
        }
        for (Iterator<ExpInterviewLink> it = links.values().iterator(); it.hasNext();) {
            ExpInterviewLink l = it.next();
            if (seen.contains(l.getSourceInterviewId()) || closed.contains(l.getApplicantId())) {
                continue;
            }
            Interview interview = ctx.interviewById.get(l.getInterviewId());
            if (interview != null && !started(interview) && interview.getStatus() != InterviewStatus.CANCELED) {
                interviewService.changeStatus(interview.getId(), InterviewStatus.CANCELED);
            }
        }
    }

    /** 첨부파일마다 글자 추출을 접수한다(새 원본이 들어왔으므로 다시 추출한 기록은 비운다). 없어진 파일의 결과는 지운다. */
    private void syncAttachments(ExpStore.Snapshot data, Set<String> closed, String by) {
        Map<String, ExpAttachment> records = attachments.all();
        Set<String> keep = new HashSet<String>();
        for (ObjectNode row : data.rows(ExpKinds.ATTACHMENT)) {
            String id = s(row, "applicant_id");
            int seq = n(row, "seq");
            keep.add(ExpAttachments.key(id, seq));
            if (!closed.contains(id)) {
                attachments.start(records, id, seq, s(row, "file_name"), by, false);
            }
        }
        for (ExpAttachment a : new ArrayList<ExpAttachment>(records.values())) {
            if (!keep.contains(ExpAttachments.key(a.getApplicantId(), a.getSeq())) && !closed.contains(a.getApplicantId())) {
                attachments.delete(a);
            }
        }
    }
}
