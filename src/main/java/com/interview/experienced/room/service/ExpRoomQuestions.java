package com.interview.experienced.room.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.common.json.Json;
import com.interview.experienced.generation.entity.ExpQuestion;
import com.interview.experienced.generation.entity.ExpQuestionSet;
import com.interview.experienced.generation.repository.ExpQuestionRepository;
import com.interview.experienced.generation.repository.ExpQuestionSetRepository;
import com.interview.experienced.room.entity.ExpFollowUpAdoption;
import com.interview.experienced.room.entity.ExpFollowUpRecommendation;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpQuestionAskedMark;
import com.interview.experienced.room.repository.ExpFollowUpAdoptionRepository;
import com.interview.experienced.room.repository.ExpFollowUpRecommendationRepository;
import com.interview.experienced.room.repository.ExpQuestionAskedMarkRepository;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;

/**
 * 면접 방의 질문 목록(2026-12-06). 물었음 · 채택한 꼬리 질문은 **면접위원마다 따로다**(2026-11-27 사용자 결정).
 * <ul>
 * <li>준비된 질문: 그 면접(지원자 × 에이전트)의 지금 쓰는 기본 질문 묶음(2026-12-15 부터 모든 면접위원이 같다). id 는 질문 ID(`EQI…`).
 * 페르소나를 고르면 글만 그 페르소나의 것으로 바꾼다(id 는 그대로).</li>
 * <li>예상 꼬리 질문: 그 질문을 부모로 둔다. 실시간 기능을 쓰는 면접에서는 추천되어 내가 채택하기 전까지 숨긴다(hidden).</li>
 * <li>채택한 꼬리 질문(답변에서 만든 추천): id 는 추천 ID(`EFR…`), 부모 없음.</li>
 * </ul>
 * 물었음은 표 `ITV_EXP_QST_ASK` 의 내 줄이다.
 */
@Component
public class ExpRoomQuestions {

    static final String SOURCE_PREPARED = "QUESTION_TYPE";
    static final String SOURCE_FOLLOW_UP = "FOLLOW_UP";

    private final ExpQuestionSetRepository setRepository;
    private final ExpQuestionRepository questionRepository;
    private final ExpFollowUpRecommendationRepository recommendationRepository;
    private final ExpFollowUpAdoptionRepository adoptionRepository;
    private final ExpQuestionAskedMarkRepository markRepository;

    public ExpRoomQuestions(ExpQuestionSetRepository setRepository, ExpQuestionRepository questionRepository,
            ExpFollowUpRecommendationRepository recommendationRepository, ExpFollowUpAdoptionRepository adoptionRepository,
            ExpQuestionAskedMarkRepository markRepository) {
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.recommendationRepository = recommendationRepository;
        this.adoptionRepository = adoptionRepository;
        this.markRepository = markRepository;
    }

    /**
     * 그 면접위원이 쓰는 질문 묶음: 지금 쓰는 기본 묶음. 없으면 null.
     * 2026-12-15 부터 면접위원마다 다르지 않다(면접위원의 다시 만들기를 없앴다. 앞에 만든 면접위원 묶음은 쓰지 않는다). employeeNo 는 보지 않는다.
     */
    public ExpQuestionSet setOf(ExpRoomAccess.Interview iv, String employeeNo) {
        String agentId = iv.schedule.getAgentId();
        if (agentId == null) {
            return null;
        }
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(iv.schedule.getApplicantNumber()))) {
            if (agentId.equals(s.getAgentId()) && s.isCurrent() && s.isDefaultSet()) {
                return s;
            }
        }
        return null;
    }

    /**
     * 페르소나 칩(2026-12-15. API 명세 17.1): 기본 묶음의 질문 ID → 그 페르소나의 말투로 바꾼 글. 그 기본 묶음으로 만든 지금 쓰는 페르소나 묶음이 없으면 빈 맵
     * (그러면 기본 질문의 글 그대로다). 면접 방은 질문 ID 를 바꾸지 않고 글만 바꾼다: 물었음 · 채택 · Agent 의 질문 맞추기가 기본 질문 ID 로 그대로 돈다.
     */
    Map<String, String> personaTexts(ExpQuestionSet base, String personaId) {
        Map<String, String> out = new HashMap<String, String>();
        if (base == null || personaId == null) {
            return out;
        }
        for (ExpQuestionSet s : setRepository.findByApplicantNumberInAndDeletedFalse(Collections.singletonList(base.getApplicantNumber()))) {
            if (s.isPersonaSet() && s.isCurrent() && personaId.equals(s.getPersonaId()) && base.getId().equals(s.getDefaultQuestionSetId())) {
                for (ExpQuestion q : questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(s.getId()))) {
                    if (q.getDefaultQuestionId() != null) {
                        out.put(q.getDefaultQuestionId(), q.getQuestionText());
                    }
                }
            }
        }
        return out;
    }

    /** 묶음의 질문(순번 순). */
    public List<ExpQuestion> questionsOf(ExpQuestionSet set) {
        if (set == null) {
            return new ArrayList<ExpQuestion>();
        }
        List<ExpQuestion> all = new ArrayList<ExpQuestion>(questionRepository.findByQuestionSetIdInAndDeletedFalse(Collections.singletonList(set.getId())));
        Collections.sort(all, new Comparator<ExpQuestion>() {
            @Override
            public int compare(ExpQuestion x, ExpQuestion y) {
                return Integer.compare(x.getSequenceNumber().intValue(), y.getSequenceNumber().intValue());
            }
        });
        return all;
    }

    /** 그 방의 추천(넣은 순서). 방이 없으면 빈 목록. */
    public List<ExpFollowUpRecommendation> recommendations(ExpInterviewSession room) {
        return room == null ? new ArrayList<ExpFollowUpRecommendation>() : recommendationRepository.findByInterviewSessionIdOrderByIdAsc(room.getId());
    }

    /** 준비된 질문(EQI)인가. 받아 적은 말의 question_id 칸은 이 표를 가리킨다(설계의 참조). */
    public boolean isQuestion(String questionId) {
        return questionId != null && questionRepository.existsById(questionId);
    }

    /** 그 면접위원이 채택한 추천 ID. */
    public Set<String> adoptedBy(List<ExpFollowUpRecommendation> recs, String employeeNo) {
        return adoptionMethods(recs, employeeNo).keySet();
    }

    /** 그 면접위원이 채택한 추천 ID → 채택 방법(CLICK · SPOKEN). 방에 다시 들어온 화면이 "말로 물어 채택됨"을 다시 보여 준다. */
    public Map<String, String> adoptionMethods(List<ExpFollowUpRecommendation> recs, String employeeNo) {
        Map<String, String> out = new HashMap<String, String>();
        if (recs.isEmpty() || employeeNo == null) {
            return out;
        }
        List<String> ids = new ArrayList<String>();
        for (ExpFollowUpRecommendation r : recs) {
            ids.add(r.getId());
        }
        for (List<String> chunk : com.interview.common.Chunks.of(ids)) {
            for (ExpFollowUpAdoption a : adoptionRepository.findByRecommendationIdIn(chunk)) {
                if (!a.isDeleted() && employeeNo.equals(a.getUserId())) {
                    out.put(a.getRecommendationId(), a.getAdoptionMethod());
                }
            }
        }
        return out;
    }

    /** 준비된 질문을 추천한 것(PREPARED)이 가리키는 내 목록의 예상 꼬리 질문: 같은 질문 ID, 아니면 같은 글. 없으면 null. */
    static ExpQuestion expectedFor(ExpFollowUpRecommendation r, List<ExpQuestion> mine) {
        if (!ExpFollowUpRecommendation.PREPARED.equals(r.getOriginKind())) {
            return null;
        }
        for (ExpQuestion q : mine) {
            if (q.getParentQuestionId() != null && q.getId().equals(r.getPreparedQuestionId())) {
                return q;
            }
        }
        for (ExpQuestion q : mine) {
            if (q.getParentQuestionId() != null && q.getQuestionText().equals(r.getRecommendationText())) {
                return q;
            }
        }
        return null;
    }

    /** 내 목록에서 그 추천을 채택해 생긴(보이게 된) 질문의 id: 예상 꼬리 질문이면 그 질문 ID, 아니면 추천 ID. */
    static String questionIdOf(ExpFollowUpRecommendation r, List<ExpQuestion> mine) {
        ExpQuestion q = expectedFor(r, mine);
        return q == null ? r.getId() : q.getId();
    }

    /** 그 면접위원의 질문 목록(API 명세의 Question 모양). room 이 없으면 채택 · 물었음 없이. */
    public List<ObjectNode> list(ExpRoomAccess.Interview iv, ExpInterviewSession room, String employeeNo) {
        return list(iv, room, employeeNo, null);
    }

    /** personaId(2026-12-15): 주면 준비된 질문 · 예상 꼬리 질문의 글을 그 페르소나의 것으로(id 는 그대로. {@link #personaTexts}). */
    public List<ObjectNode> list(ExpRoomAccess.Interview iv, ExpInterviewSession room, String employeeNo, String personaId) {
        ExpQuestionSet set = setOf(iv, employeeNo);
        List<ExpQuestion> qs = questionsOf(set);
        Map<String, String> styled = personaTexts(set, personaId);
        List<ExpFollowUpRecommendation> recs = recommendations(room);
        Set<String> adopted = adoptedBy(recs, employeeNo);
        Set<String> revealed = new HashSet<String>();
        List<ExpFollowUpRecommendation> extra = new ArrayList<ExpFollowUpRecommendation>();
        for (ExpFollowUpRecommendation r : recs) {
            if (!adopted.contains(r.getId())) {
                continue;
            }
            ExpQuestion q = expectedFor(r, qs);
            if (q != null) {
                revealed.add(q.getId());
            } else {
                extra.add(r);
            }
        }
        Map<String, ExpQuestionAskedMark> marks = marks(employeeNo, qs, extra);
        boolean live = iv.live();
        List<ObjectNode> out = new ArrayList<ObjectNode>();
        Map<String, Integer> childOrder = new HashMap<String, Integer>();
        int order = 0;
        for (ExpQuestion q : qs) {
            ObjectNode o = Json.object();
            o.put("id", q.getId());
            o.put("interviewId", iv.key());
            if (q.getParentQuestionId() == null) {
                order++;
                o.put("source", SOURCE_PREPARED);
                o.put("category", q.getQuestionTypeName() == null ? "" : q.getQuestionTypeName());
                // 참고한 지원자 정보는 AI 가 주지 않는다(2026-12-15 칸을 지웠다)
                o.put("intent", "");
                o.put("text", styled.containsKey(q.getId()) ? styled.get(q.getId()) : q.getQuestionText());
                o.put("orderNo", order);
                o.put("fallback", q.isFallback());
                o.put("expected", false);
                o.put("hidden", false);
                o.putNull("parentQuestionId");
            } else {
                Integer n = childOrder.get(q.getParentQuestionId());
                n = n == null ? 1 : n + 1;
                childOrder.put(q.getParentQuestionId(), n);
                o.put("source", SOURCE_FOLLOW_UP);
                o.put("category", "예상 꼬리 질문");
                o.put("intent", "");
                o.put("text", styled.containsKey(q.getId()) ? styled.get(q.getId()) : q.getQuestionText());
                o.put("orderNo", n.intValue());
                o.put("fallback", false);
                o.put("expected", true);
                o.put("hidden", live && !revealed.contains(q.getId()));
                o.put("parentQuestionId", q.getParentQuestionId());
            }
            asked(o, marks.get(q.getId()));
            out.add(o);
        }
        int n = 0;
        for (ExpFollowUpRecommendation r : extra) {
            n++;
            out.add(adoptedView(iv, r, n, marks.get(r.getId())));
        }
        return out;
    }

    private static ObjectNode adoptedView(ExpRoomAccess.Interview iv, ExpFollowUpRecommendation r, int order, ExpQuestionAskedMark mark) {
        ObjectNode o = Json.object();
        o.put("id", r.getId());
        o.put("interviewId", iv.key());
        o.put("source", SOURCE_FOLLOW_UP);
        o.put("category", "꼬리 질문");
        o.put("intent", r.getRationale() == null ? "" : r.getRationale());
        o.put("text", r.getRecommendationText());
        o.put("orderNo", order);
        o.put("fallback", false);
        o.put("expected", false);
        o.put("hidden", false);
        o.putNull("parentQuestionId");
        asked(o, mark);
        return o;
    }

    private static void asked(ObjectNode o, ExpQuestionAskedMark mark) {
        o.put("asked", mark != null);
        if (mark == null || mark.getAskedAtSequenceNumber() == null) {
            o.putNull("askedAtSeq");
        } else {
            o.put("askedAtSeq", mark.getAskedAtSequenceNumber().intValue());
        }
    }

    /**
     * 리포트 근거(API 명세 12장 report.content.basis 의 questions · asked): 그 면접의 면접위원마다 그 사람의 질문 목록(준비된 질문 +
     * 채택한 꼬리 질문)과 그 사람의 물었음 표시를 모아 센다(2026-11-27 사용자 결정: 리포트는 모든 면접위원의 질문을 참고한다).
     * 같은 질문은 한 번만 센다: 준비된 질문은 옮겨 적은 원래 질문 ID(고른 질문만 다시 만든 묶음의 그대로 둔 질문), 채택한 추천은 추천 ID 로 가린다.
     * 물었음은 그 면접위원이 자기 목록의 질문에 한 표시만 보므로, 같은 질문이 나오는 다른 면접의 표시는 섞이지 않는다(그 면접위원이 두 면접에 다 있으면 빼고).
     * 돌려주는 값은 { 질문 수, 물은 질문 수 }.
     */
    public int[] basis(ExpRoomAccess.Interview iv, ExpInterviewSession room) {
        Set<String> all = new HashSet<String>();
        Map<String, AgentLookupDtos.AskedQuestion> asked = new LinkedHashMap<String, AgentLookupDtos.AskedQuestion>();
        collect(iv, room, all, asked, new java.util.IdentityHashMap<AgentLookupDtos.AskedQuestion, Integer>());
        return new int[] { all.size(), asked.size() };
    }

    /**
     * 그 면접의 면접위원들이 물었음으로 표시한 질문(API 명세 18.6 의 asked_questions. 2026-12-25): {@link #basis} 가 세는 "물은 질문"과 같은 것이고
     * 같은 질문은 한 번만 싣는다. 준비된 질문은 PREPARED, 예상 꼬리 질문과 채택한 추천은 FOLLOW_UP 이다. 글은 페르소나로 바꾸기 전의 것이다.
     * 물은 차례대로 싣는다(물었음으로 표시한 때의 발화 번호. 번호가 없는 것은 뒤에).
     */
    public List<AgentLookupDtos.AskedQuestion> asked(ExpRoomAccess.Interview iv, ExpInterviewSession room) {
        Map<String, AgentLookupDtos.AskedQuestion> asked = new LinkedHashMap<String, AgentLookupDtos.AskedQuestion>();
        final Map<AgentLookupDtos.AskedQuestion, Integer> when = new java.util.IdentityHashMap<AgentLookupDtos.AskedQuestion, Integer>();
        collect(iv, room, new HashSet<String>(), asked, when);
        List<AgentLookupDtos.AskedQuestion> out = new ArrayList<AgentLookupDtos.AskedQuestion>();
        Set<String> texts = new HashSet<String>();
        for (AgentLookupDtos.AskedQuestion part : asked.values()) {
            if (part.getText() != null && texts.add(part.getText().trim())) { // 글이 같은 것(같은 추천을 두 면접위원이 채택한 때 등)은 한 번만
                out.add(part);
            }
        }
        java.util.Collections.sort(out, new java.util.Comparator<AgentLookupDtos.AskedQuestion>() { // 차례가 같으면 모은 차례 그대로(안정 정렬)
            @Override
            public int compare(AgentLookupDtos.AskedQuestion a, AgentLookupDtos.AskedQuestion b) {
                return when.get(a).compareTo(when.get(b));
            }
        });
        return out;
    }

    /** 면접위원마다의 질문 목록과 물었음 표시를 모은다: all 은 서로 다른 질문, asked 는 그 가운데 물은 질문(처음 나온 차례대로), when 은 물은 때. */
    private void collect(ExpRoomAccess.Interview iv, ExpInterviewSession room, Set<String> all, Map<String, AgentLookupDtos.AskedQuestion> asked,
            Map<AgentLookupDtos.AskedQuestion, Integer> when) {
        List<ExpFollowUpRecommendation> recs = recommendations(room);
        Set<String> seen = new HashSet<String>();
        for (ExpInterviewScheduleInterviewer m : iv.interviewers) {
            String emp = m.getUserId();
            if (emp == null || !seen.add(emp)) {
                continue;
            }
            List<ExpQuestion> qs = questionsOf(setOf(iv, emp));
            Set<String> adopted = adoptedBy(recs, emp);
            List<ExpQuestion> counted = new ArrayList<ExpQuestion>();
            for (ExpQuestion q : qs) {
                if (q.getParentQuestionId() == null) {
                    counted.add(q);
                }
            }
            List<ExpFollowUpRecommendation> extra = new ArrayList<ExpFollowUpRecommendation>();
            for (ExpFollowUpRecommendation r : recs) {
                if (!adopted.contains(r.getId())) {
                    continue;
                }
                ExpQuestion q = expectedFor(r, qs);
                if (q != null) {
                    counted.add(q); // 채택해 보이게 된 예상 꼬리 질문
                } else {
                    extra.add(r);
                }
            }
            Map<String, ExpQuestionAskedMark> mine = marks(emp, counted, extra);
            for (ExpQuestion q : counted) {
                String k = "Q:" + (q.getCopiedFromQuestionId() == null ? q.getId() : q.getCopiedFromQuestionId());
                all.add(k);
                if (mine.containsKey(q.getId())) {
                    if (!asked.containsKey(k)) {
                        asked.put(k, new AgentLookupDtos.AskedQuestion(q.getParentQuestionId() == null ? "PREPARED" : "FOLLOW_UP", q.getId(), q.getQuestionText()));
                    }
                    when.merge(asked.get(k), askedAt(mine.get(q.getId())), Math::min); // 두 사람이 표시했으면 먼저 표시한 때
                }
            }
            for (ExpFollowUpRecommendation r : extra) {
                String k = "R:" + r.getId();
                all.add(k);
                if (mine.containsKey(r.getId())) {
                    if (!asked.containsKey(k)) {
                        asked.put(k, new AgentLookupDtos.AskedQuestion("FOLLOW_UP", r.getId(), r.getRecommendationText()));
                    }
                    when.merge(asked.get(k), askedAt(mine.get(r.getId())), Math::min);
                }
            }
        }
    }

    /** 그 면접의 물었음 표시에 적은 말의 순번을 by 만큼 앞으로 민다(받아 적은 말의 순번과 함께. {@link ExpRoomLookup#liveContext}). */
    void shiftMarks(ExpRoomAccess.Interview iv, ExpInterviewSession room, int by) {
        List<ExpQuestion> qs = questionsOf(setOf(iv, null));
        List<ExpFollowUpRecommendation> recs = recommendations(room);
        for (ExpInterviewScheduleInterviewer m : iv.interviewers) {
            for (ExpQuestionAskedMark mark : marks(m.getUserId(), qs, recs).values()) {
                if (mark.getAskedAtSequenceNumber() != null) {
                    mark.setAskedAtSequenceNumber(Integer.valueOf(mark.getAskedAtSequenceNumber().intValue() - by));
                    markRepository.save(mark);
                }
            }
        }
    }

    private static Integer askedAt(ExpQuestionAskedMark mark) {
        return mark.getAskedAtSequenceNumber() == null ? Integer.valueOf(Integer.MAX_VALUE) : mark.getAskedAtSequenceNumber();
    }

    /** 내 물었음 표시: 질문 ID 또는 추천 ID → 줄. */
    private Map<String, ExpQuestionAskedMark> marks(String employeeNo, List<ExpQuestion> qs, List<ExpFollowUpRecommendation> recs) {
        Map<String, ExpQuestionAskedMark> out = new HashMap<String, ExpQuestionAskedMark>();
        if (employeeNo == null) {
            return out;
        }
        List<String> qids = new ArrayList<String>();
        for (ExpQuestion q : qs) {
            qids.add(q.getId());
        }
        for (List<String> chunk : com.interview.common.Chunks.of(qids)) {
            for (ExpQuestionAskedMark m : markRepository.findByUserIdAndQuestionIdIn(employeeNo, chunk)) {
                out.put(m.getQuestionId(), m);
            }
        }
        List<String> rids = new ArrayList<String>();
        for (ExpFollowUpRecommendation r : recs) {
            rids.add(r.getId());
        }
        for (List<String> chunk : com.interview.common.Chunks.of(rids)) {
            for (ExpQuestionAskedMark m : markRepository.findByUserIdAndRecommendationIdIn(employeeNo, chunk)) {
                out.put(m.getRecommendationId(), m);
            }
        }
        return out;
    }
}
