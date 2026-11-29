package com.interview.briefing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.agent.AgentException;
import com.interview.agent.dto.AgentDtos;
import com.interview.question.Question;
import com.interview.question.QuestionRepository;
import com.interview.support.ApiTestSupport;

/**
 * Agent 가 "성공"으로 답했지만 내용이 빈 응답: 저장하지 않고 실패로 끝내 앞의 요약과 질문을 남긴다(2026-11-29 검토).
 * 전에는 그대로 저장해 요약이 빈 값으로 덮이고, 아직 묻지 않은 질문이 지워진 채 성공이 됐다.
 */
class BriefingEmptyResponseTest extends ApiTestSupport {

    @Autowired
    private BriefingService briefingService;
    @Autowired
    private BriefingRepository briefingRepository;
    @Autowired
    private QuestionRepository questionRepository;

    /** 요약과 질문이 이미 있는 면접 하나 */
    private Briefing existing() {
        for (Briefing b : briefingRepository.findAll()) {
            if (b.getSummary() != null && !questions(b.getInterviewId()).isEmpty()) {
                return b;
            }
        }
        return null;
    }

    private List<Question> questions(Long interviewId) {
        return questionRepository.findByInterviewIdOrderByOrderNoAscIdAsc(interviewId);
    }

    private AgentDtos.BriefingResponse response(boolean withSummary, String... texts) {
        AgentDtos.BriefingResponse r = new AgentDtos.BriefingResponse();
        if (withSummary) {
            r.setSummary(objectMapper.createObjectNode().put("headline", "테스트 요약"));
        }
        List<AgentDtos.GeneratedQuestion> list = new ArrayList<AgentDtos.GeneratedQuestion>();
        for (String text : texts) {
            list.add(new AgentDtos.GeneratedQuestion("JD", "테스트", text, "테스트"));
        }
        r.setQuestions(list);
        return r;
    }

    @Test
    void emptyResponseKeepsTheSummaryAndQuestionsWeHad() {
        Briefing before = existing();
        Assumptions.assumeTrue(before != null, "요약과 질문이 있는 면접이 있을 때만 본다");
        final Long interviewId = before.getInterviewId();
        String summary = before.getSummary().toString();
        int count = questions(interviewId).size();

        // 질문이 하나도 없는 응답
        assertThatThrownBy(() -> briefingService.saveResult(interviewId, response(true), null, BriefingTarget.ALL))
                .isInstanceOf(AgentException.class).hasMessageContaining("질문 없이");
        // 글이 빈 질문만 있는 응답
        assertThatThrownBy(() -> briefingService.saveResult(interviewId, response(true, "", "   "), null, BriefingTarget.QUESTIONS))
                .isInstanceOf(AgentException.class).hasMessageContaining("질문 없이");
        // 요약이 없는 응답
        assertThatThrownBy(() -> briefingService.saveResult(interviewId, response(false, "질문 하나"), null, BriefingTarget.ALL))
                .isInstanceOf(AgentException.class).hasMessageContaining("요약 없이");
        assertThatThrownBy(() -> briefingService.saveResult(interviewId, response(false), null, BriefingTarget.SUMMARY))
                .isInstanceOf(AgentException.class).hasMessageContaining("요약 없이");

        assertThat(briefingRepository.findByInterviewId(interviewId).get().getSummary().toString()).isEqualTo(summary);
        assertThat(questions(interviewId)).hasSize(count);
    }
}
