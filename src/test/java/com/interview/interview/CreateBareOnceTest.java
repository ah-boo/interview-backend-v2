package com.interview.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.candidate.ApplicantType;
import com.interview.candidate.Candidate;
import com.interview.recruitment.Track;
import com.interview.support.FixtureTestSupport;

/**
 * 일정 없이 면접을 만드는 createBare: 신입 지원자는 같은 종류의 면접이 이미 있으면 그 면접을 돌려준다(2026-11-29 검토).
 * 부르는 쪽이 "면접이 없다"고 본 뒤에 다른 요청이 먼저 만든 경우, 두 건이 생기던 것을 줄인다.
 * 경력은 가져온 면접 일정마다 면접이 하나라 같은 종류가 여러 건일 수 있어, 전처럼 새로 만든다.
 */
class CreateBareOnceTest extends FixtureTestSupport {

    @Autowired
    private InterviewService interviewService;
    @Autowired
    private InterviewRepository interviewRepository;

    private final List<Long> candidateIds = new ArrayList<Long>();

    @AfterEach
    void cleanUp() {
        for (Long candidateId : candidateIds) {
            for (Interview i : interviewRepository.findByCandidateIdOrderBySeqAsc(candidateId)) {
                interviewRepository.deleteById(i.getId());
            }
            candidateRepository.deleteById(candidateId);
        }
    }

    private Candidate candidate(Track track, String applicantNo, String jobTitle) throws Exception {
        long recruitmentId = newRecruitment(login("E1001"), track, jobTitle);
        Candidate c = newCandidate(recruitmentId, track, applicantNo, jobTitle, ApplicantType.OPEN);
        candidateIds.add(c.getId());
        return c;
    }

    @Test
    void newGradGetsTheInterviewThatAlreadyExists() throws Exception {
        Candidate c = candidate(Track.NEW_GRAD, "ONCE-BARE-1", "면접한번검증직무");

        Interview first = interviewService.createBare(c, InterviewType.JOB);
        Interview again = interviewService.createBare(c, InterviewType.JOB);
        assertThat(again.getId()).isEqualTo(first.getId());

        // 다른 종류는 새로 만들고 차수는 다음 번호다.
        Interview other = interviewService.createBare(c, InterviewType.PERSONALITY);
        assertThat(other.getId()).isNotEqualTo(first.getId());
        assertThat(other.getSeq()).isEqualTo(2);
        assertThat(interviewService.createBare(c, InterviewType.PERSONALITY).getId()).isEqualTo(other.getId());

        assertThat(interviewRepository.findByCandidateIdOrderBySeqAsc(c.getId())).hasSize(2);
    }

    @Test
    void experiencedStillGetsOneInterviewPerCall() throws Exception {
        Candidate c = candidate(Track.EXPERIENCED, "ONCE-BARE-2", "경력면접여러건검증직무");

        Interview first = interviewService.createBare(c, InterviewType.JOB);
        Interview second = interviewService.createBare(c, InterviewType.JOB);
        assertThat(second.getId()).isNotEqualTo(first.getId());
        assertThat(second.getSeq()).isEqualTo(2);
        assertThat(interviewRepository.findByCandidateIdOrderBySeqAsc(c.getId())).hasSize(2);
    }
}
