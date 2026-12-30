package com.interview.experienced.room.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.common.ApiException;
import com.interview.experienced.common.service.ExpTypes;
import com.interview.experienced.generation.entity.ExpQuestion;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;

import lombok.RequiredArgsConstructor;

/** Agent 가 면접 방을 열 때와 면접 뒤 리포트를 만들 때 읽어 가는 면접 정보(API 명세 18.6). 지원자의 이름은 넣지 않는다. */
@Service
@RequiredArgsConstructor
public class ExpRoomLookup {

    private final ExpRoomAccess access;
    private final ExpRoomQuestions roomQuestions;
    private final ExpInterviewUtteranceRepository utteranceRepository;

    /**
     * 방을 열 때 한 번 읽는 정보: 준비된 질문과 그 예상 꼬리 질문.
     * Agent 는 방을 열 때마다 말의 순번을 1부터 새로 센다(모두 나갔다 다시 들어와도 새 방이다). 앞에 받아 적은 말을 덮지 않게, 여기서 저장된 순번을 0 이하로 민다.
     */
    @Transactional
    public AgentLookupDtos.LiveContext liveContext(String interviewId) {
        ExpRoomAccess.Interview iv = access.requireInterview(interviewId);
        ExpInterviewSession room = access.roomOf(iv);
        String interviewType = interviewType(iv);
        makeWay(iv, room);
        Map<String, List<AgentLookupDtos.StoredFollowUp>> followUps = new LinkedHashMap<String, List<AgentLookupDtos.StoredFollowUp>>();
        List<ExpQuestion> all = roomQuestions.questionsOf(roomQuestions.setOf(iv, null));
        for (ExpQuestion q : all) {
            if (q.getParentQuestionId() == null) {
                followUps.put(q.getId(), new ArrayList<AgentLookupDtos.StoredFollowUp>());
            }
        }
        List<AgentLookupDtos.StoredQuestion> questions = new ArrayList<AgentLookupDtos.StoredQuestion>();
        for (ExpQuestion q : all) {
            if (q.getParentQuestionId() == null) {
                questions.add(new AgentLookupDtos.StoredQuestion(q.getId(), iv.schedule.getApplicantNumber(), interviewType, questions.size() + 1,
                        q.getQuestionTypeId(), q.getQuestionText(), text(q.getRationale()),
                        q.getQuestionTypePriority() == null ? 0 : q.getQuestionTypePriority().intValue(), followUps.get(q.getId()),
                        text(q.getEvaluationGuide())));
            } else if (followUps.containsKey(q.getParentQuestionId())) {
                followUps.get(q.getParentQuestionId()).add(new AgentLookupDtos.StoredFollowUp(q.getId(), q.getQuestionText()));
            }
        }
        // 방의 질문은 기본 질문 묶음이라 페르소나가 없다(화면의 페르소나 칩은 보는 사람마다 글만 바꾼다)
        return new AgentLookupDtos.LiveContext(iv.key(), iv.schedule.getApplicantNumber(), ExpTypes.toAgent(iv.agent.getApplicantType()),
                interviewType, null, questions);
    }

    /** 면접 뒤 리포트에 쓰는 기록: 면접위원들이 물었음으로 표시한 질문과, 화자를 손으로 고친 말. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.ReportContext reportContext(String interviewId) {
        ExpRoomAccess.Interview iv = access.requireInterview(interviewId);
        ExpInterviewSession room = access.roomOf(iv);
        List<AgentLookupDtos.SpeakerFix> fixes = new ArrayList<AgentLookupDtos.SpeakerFix>();
        for (ExpInterviewUtterance u : live(room)) {
            if ("MANUAL".equals(u.getSpeakerMethod()) && !"UNKNOWN".equals(u.getSpeaker())) {
                fixes.add(new AgentLookupDtos.SpeakerFix(u.getSequenceNumber().intValue(), u.getSpeaker(),
                        u.getRefinedText() == null ? u.getRawText() : u.getRefinedText()));
            }
        }
        return new AgentLookupDtos.ReportContext(iv.key(), iv.schedule.getApplicantNumber(), ExpTypes.toAgent(iv.agent.getApplicantType()),
                interviewType(iv), roomQuestions.asked(iv, room), fixes);
    }

    private void makeWay(ExpRoomAccess.Interview iv, ExpInterviewSession room) {
        access.lock(iv.key());
        List<ExpInterviewUtterance> before = live(room);
        int last = before.isEmpty() ? 0 : before.get(before.size() - 1).getSequenceNumber().intValue();
        if (last <= 0) {
            return;
        }
        for (ExpInterviewUtterance u : before) {
            u.setSequenceNumber(Integer.valueOf(u.getSequenceNumber().intValue() - last));
        }
        utteranceRepository.saveAll(before);
        roomQuestions.shiftMarks(iv, room, last);
    }

    private List<ExpInterviewUtterance> live(ExpInterviewSession room) {
        return utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(room.getId(),
                ExpInterviewUtterance.LIVE);
    }

    /** Agent 쪽 면접 유형 JOB · PERSONALITY. 에이전트가 없거나 Agent 가 모르는 면접 종류(관리자가 더한 것)면 409. */
    private static String interviewType(ExpRoomAccess.Interview iv) {
        InterviewType type = iv.agent == null ? null : InterviewType.of(iv.agent.getInterviewType());
        if (type == null) {
            throw ApiException.conflict("LIVE_DISABLED", "실시간 기능을 쓸 수 없는 면접 종류입니다.");
        }
        return type.name();
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
