package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.util.Collections;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.common.ApiException;
import com.interview.experienced.applicant.repository.ExpApplicantRepository;
import com.interview.experienced.common.service.ExpStore;
import com.interview.experienced.generation.entity.ExpJobDescription;

import lombok.RequiredArgsConstructor;

/**
 * Agent 가 경력 사전 리포트 · 질문을 만드는 동안 읽어 가는 지원자 자료와 JD(API 명세 18.5 의 조회).
 * 지원자 pk 는 지원자 번호 그대로다. 지원자 자료는 지금까지 Agent 에 보내던 프로필과 같은 것이다
 * (이름 · 지원자 번호 · 학교명 · 병역은 없고, 첨부파일에서 뽑은 글은 「첨부파일」에 가린 채 들어 있다).
 */
@Service
@RequiredArgsConstructor
public class ExpAgentLookup {

    private final ExpStore store;
    private final ExpApplicantRepository applicants;
    private final ExpJobDescriptions jobDescriptions;

    /** 그 값이 경력 지원자 번호인가. JD 조회의 주소에는 신입 · 경력 구분이 없어 이것으로 가린다. */
    public boolean has(String applicantId) {
        return applicantId != null && applicants.existsById(applicantId);
    }

    @Transactional(readOnly = true)
    public AgentLookupDtos.Applicant applicant(String applicantId) {
        ExpStore.Snapshot data = store.one(applicantId);
        // 경력의 job_id 도 지원자 pk 와 같다: JD 를 지원자의 코드 넷으로 찾기 때문이다
        return new AgentLookupDtos.Applicant(applicantId, applicantId, ExpCandidates.profile(data, row(data, applicantId)),
                Collections.emptyList());
    }

    /** 지원자의 코드 넷이 모두 같은 JD(가장 늦게 고친 것). 없으면 지원부서 이름만 준다: JD 가 없어도 기술면접 질문을 만들 수 있어야 한다. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.JobDescription jobDescription(String jobId) {
        ObjectNode row = row(store.one(jobId), jobId);
        ExpJobDescription jd = jobDescriptions.find(jobId);
        if (jd == null) {
            return new AgentLookupDtos.JobDescription(jobId, s(row, "apply_dept_name"), "", "", "", "", "");
        }
        return new AgentLookupDtos.JobDescription(jobId, ExpJobDescriptions.title(jd), text(jd.getResponsibilities()),
                text(jd.getNeededCompetency()), text(jd.getPreferredCompetency()), "", "");
    }

    private static ObjectNode row(ExpStore.Snapshot data, String applicantId) {
        ObjectNode row = data.applicant(applicantId);
        if (row == null) {
            throw ApiException.notFound("APPLICANT_NOT_FOUND", "지원자를 찾을 수 없습니다.");
        }
        return row;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
