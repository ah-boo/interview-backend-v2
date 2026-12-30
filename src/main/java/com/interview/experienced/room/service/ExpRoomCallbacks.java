package com.interview.experienced.room.service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.room.dto.ExpRoomDtos.FollowUpInput;
import com.interview.experienced.room.dto.ExpRoomDtos.UtteranceInput;
import com.interview.experienced.room.entity.ExpFollowUpRecommendation;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.entity.ExpInterviewUtterance;
import com.interview.experienced.room.repository.ExpFollowUpRecommendationRepository;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.room.repository.ExpInterviewUtteranceRepository;

import lombok.RequiredArgsConstructor;

/**
 * 면접 중에 Agent 가 저장하는 것(API 명세 18.6): 확정된 말 한 줄과 답변에서 만든 꼬리 질문 추천.
 * 받아 적은 말로 저절로 붙는 물었음은 방의 메인 면접위원(마이크 입장권을 받은 사람)의 목록에만 붙는다.
 */
@Service
@RequiredArgsConstructor
public class ExpRoomCallbacks {

    private static final Logger log = LoggerFactory.getLogger(ExpRoomCallbacks.class);
    /** 실시간 꼬리 질문 추천의 지시문 판. Agent 의 꼬리 질문 지시문을 바꾸면 올린다(2026-12-15) */
    public static final String PROMPT_FOLLOW_UP = "follow-up-v1";
    private static final String SYSTEM = AuditedRow.SYSTEM;

    private final ExpRoomAccess access;
    private final ExpRoomQuestions roomQuestions;
    private final ExpRoomService roomService;
    private final ExpInterviewSessionRepository sessionRepository;
    private final ExpInterviewUtteranceRepository utteranceRepository;
    private final ExpFollowUpRecommendationRepository recommendationRepository;

    /**
     * 확정된 말 한 줄 저장. (방, 순번)이 같으면 덮어쓴다. 이미 다시 받아 적은 방이면 늦게 온 실시간 전사는 버린다.
     * 말이 빈 줄은 저장하지 않는다(설계의 `raw_text` 는 비지 않는다). 돌려주는 값: 저장했는가.
     */
    @Transactional
    public boolean saveLive(String interviewId, UtteranceInput in) {
        ExpInterviewSession room = access.roomOf(access.requireInterview(interviewId));
        // 같은 말이 겹쳐 들어와도(Agent 가 시간 초과 뒤 다시 보낼 때) 같은 순번이 두 줄이 되지 않게 한 줄로 세운다(2026-12-17. 유니크가 없다)
        access.lock(interviewId);
        // 다시 받아 적은 방인가는 잠금 뒤에 DB 에서 바로 읽는다(앞에 읽은 값은 잠금 전의 것이다)
        if (sessionRepository.countRefined(room.getId()) > 0) {
            return false;
        }
        if (textOf(in) == null) {
            log.warn("말이 빈 전사 줄은 저장하지 않습니다 interviewId={} seq={}", interviewId, in.getSeq());
            return false;
        }
        LocalDateTime now = Times.now();
        List<ExpInterviewUtterance> existing = utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndSequenceNumberIn(room.getId(),
                ExpInterviewUtterance.LIVE, Collections.singletonList(in.getSeq()));
        ExpInterviewUtterance u = existing.isEmpty() ? new ExpInterviewUtterance() : existing.get(0);
        String before = u.getQuestionId();
        if (existing.isEmpty()) {
            u.setInterviewSessionId(room.getId());
            u.setTranscriptSource(ExpInterviewUtterance.LIVE);
            u.setSequenceNumber(in.getSeq());
            u.stamp(SYSTEM, now);
        } else {
            u.touch(SYSTEM, now);
            u.setDeleted(Boolean.FALSE);
        }
        apply(u, in);
        if (u.getQuestionId() != null && !roomQuestions.isQuestion(u.getQuestionId())) {
            log.info("모르는 질문 ID 라 물었음으로 표시하지 않습니다 interviewId={} questionId={}", interviewId, u.getQuestionId());
            u.setQuestionId(null); // 준비된 질문(EQI)만 가리킨다(설계의 참조)
        }
        utteranceRepository.save(u);
        // 받아 적은 말이 질문과 맞으면 메인 면접위원의 물었음으로 표시한다. 화자만 고쳐 다시 온 것이면 사람이 지운 표시를 되살리지 않는다
        String main = room.getMainInterviewerId();
        if (u.getQuestionId() != null && !u.getQuestionId().equals(before) && main != null) {
            roomService.mark(u.getQuestionId(), null, main, true, in.getSeq(), room);
        }
        return true;
    }

    /** 답변에서 만든 꼬리 질문 추천 저장(ANSWER). 미리 만든 예상 꼬리 질문의 추천은 물었음을 표시할 때 서버가 넣는다({@link ExpRoomService#mark}). */
    @Transactional
    public int saveFollowUps(String interviewId, Integer basedOnSeq, List<FollowUpInput> items) {
        ExpInterviewSession room = access.roomOf(access.requireInterview(interviewId));
        access.lock(interviewId); // 같은 추천을 겹쳐 받아도 한 줄
        String utteranceId = null;
        if (basedOnSeq != null) {
            for (ExpInterviewUtterance u : utteranceRepository.findByInterviewSessionIdAndTranscriptSourceAndSequenceNumberIn(room.getId(),
                    ExpInterviewUtterance.LIVE, Collections.singletonList(basedOnSeq))) {
                utteranceId = u.getId();
            }
        }
        LocalDateTime now = Times.now();
        int saved = 0;
        for (FollowUpInput in : items) {
            String key = cut(in.getId(), 50);
            if (key != null && recommendationRepository.existsByInterviewSessionIdAndAgentRecommendationKey(room.getId(), key)) {
                continue; // Agent 가 같은 추천을 다시 보냈다(이미 저장했다)
            }
            if (longer(in.getText(), 1000) || longer(in.getRationale(), 500)) {
                // 넘으면 뒤가 사라지므로 알 수 있게 남긴다(내용은 적지 않는다)
                log.warn("꼬리 질문 추천이 길어 뒤를 잘랐습니다(추천 1,000자 · 근거 500자까지) interviewId={} 추천={}자 근거={}자", interviewId,
                        in.getText() == null ? 0 : in.getText().length(), in.getRationale() == null ? 0 : in.getRationale().length());
            }
            ExpFollowUpRecommendation r = new ExpFollowUpRecommendation();
            r.setInterviewSessionId(room.getId());
            r.setUtteranceId(utteranceId);
            r.setQuestionId(roomQuestions.isQuestion(in.getQuestionId()) ? in.getQuestionId() : null);
            r.setOriginKind(ExpFollowUpRecommendation.ANSWER);
            r.setRecommendationText(cut(in.getText(), 1000));
            r.setRationale(cut(in.getRationale(), 500));
            r.setAgentRecommendationKey(key);
            r.setPromptVersion(PROMPT_FOLLOW_UP);
            r.stamp(SYSTEM, now);
            recommendationRepository.saveAndFlush(r); // 같은 묶음 안의 같은 키도 위의 확인에 걸리게
            saved++;
        }
        return saved;
    }

    /** 설계의 CHECK 가 받는 화자 값(SPEAKER 값). */
    private static final Set<String> SPEAKERS = new HashSet<String>(java.util.Arrays.asList("INTERVIEWER", "CANDIDATE", "UNKNOWN"));
    /** 설계의 CHECK 가 받는 화자 판정 방법(SPEAKER_METHOD 값). 판정하지 못함(NONE)은 비운다. */
    private static final Set<String> SPEAKER_METHODS = new HashSet<String>(
            java.util.Arrays.asList("MANUAL", "QUESTION_MATCH", "RULE", "LLM", "CHANNEL"));

    /**
     * 저장할 원문: rawText, 비어 있으면 refinedText(원문 칸은 비지 않는다). 둘 다 비어 있으면(빈칸뿐이어도) null 이고 그 줄은 저장하지 않는다.
     * 엔티티에 nullable = false 를 걸지 않고 여기서 거른다: Oracle 은 빈 글을 NULL 로 본다(AGENTS.md 2장).
     */
    static String textOf(UtteranceInput in) {
        String raw = in.getRawText() == null || in.getRawText().trim().isEmpty() ? in.getRefinedText() : in.getRawText();
        return raw == null || raw.trim().isEmpty() ? null : cut(raw, 1000);
    }

    /** 표가 받는 화자 값으로 맞춘다: 모르는 값은 UNKNOWN(판정하지 못함)으로 두고 로그를 남긴다. 묶음 전체를 거절하면 다른 말까지 잃는다. */
    static String speakerOf(String speaker) {
        if (speaker == null || speaker.isEmpty()) {
            return "UNKNOWN";
        }
        if (!SPEAKERS.contains(speaker)) {
            log.warn("모르는 화자 값이라 UNKNOWN 으로 저장합니다: {}", cut(speaker, 30));
            return "UNKNOWN";
        }
        return speaker;
    }

    /** 표가 받는 판정 방법으로 맞춘다: NONE · 모르는 값은 비운다(모르는 값은 로그를 남긴다). */
    static String speakerMethodOf(String method) {
        if (method == null || method.isEmpty() || "NONE".equals(method)) {
            return null;
        }
        if ("FIXED_ROLE".equals(method)) {
            return "CHANNEL"; // 마이크의 역할을 고정해 둔 것. 사람이 한 줄씩 고친 MANUAL 과 가른다(리포트가 MANUAL 만 고친 말로 싣는다)
        }
        if (!SPEAKER_METHODS.contains(method)) {
            log.warn("모르는 화자 판정 방법이라 비워서 저장합니다: {}", cut(method, 30));
            return null;
        }
        return method;
    }

    private static void apply(ExpInterviewUtterance u, UtteranceInput in) {
        if (longer(in.getRawText(), 1000) || longer(in.getRefinedText(), 1000)) {
            // Agent 는 긴 말을 글자 수로 나누지 않는다(2026-12-30). 넘으면 뒤가 사라지므로 알 수 있게 남긴다(내용은 적지 않는다)
            log.warn("받아 적은 말이 1,000자를 넘어 뒤를 잘랐습니다 seq={} 원문={}자 다듬은 글={}자", in.getSeq(),
                    in.getRawText() == null ? 0 : in.getRawText().length(), in.getRefinedText() == null ? 0 : in.getRefinedText().length());
        }
        u.setSpeaker(speakerOf(in.getSpeaker()));
        u.setSpeakerMethod(speakerMethodOf(in.getSpeakerMethod()));
        u.setRawText(textOf(in));
        u.setRefinedText(cut(in.getRefinedText(), 1000));
        u.setStartOffsetMilliseconds(in.getStartMs());
        u.setEndOffsetMilliseconds(in.getEndMs());
        u.setQuestionId(in.getMatchedQuestionId() == null || in.getMatchedQuestionId().isEmpty() ? null : cut(in.getMatchedQuestionId(), 20));
    }

    private static boolean longer(String s, int max) {
        return s != null && s.length() > max;
    }

    private static String cut(String s, int max) {
        return s == null || s.isEmpty() ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
