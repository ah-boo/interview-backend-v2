package com.interview.newgrad.generation.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agent.dto.AgentLookupDtos;
import com.interview.agentconfig.service.BlindFilter;
import com.interview.common.ApiException;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;
import com.interview.newgrad.generation.entity.NewGradJobDescription;
import com.interview.newgrad.generation.repository.NewGradJobDescriptionRepository;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;

import lombok.RequiredArgsConstructor;

/**
 * Agent 가 신입 사전 리포트 · 질문을 만드는 동안 읽어 가는 지원자 자료와 JD(API 명세 18.3).
 * 지원자 pk 는 `채용 시즌 ID:접수번호` 다(18.1). 지원자 자료는 지금까지 Agent 에 보내던 것과 같은 것이다(이름 · 학교명 · 연락처를 가린 값).
 */
@Service
@RequiredArgsConstructor
public class NewGradAgentLookup {

    private final NewGradRecruitmentRepository seasonRepository;
    private final NewGradStore store;
    private final NewGradJobDescriptionRepository jdRepository;
    private final BlindFilter blindFilter;

    @Transactional(readOnly = true)
    public AgentLookupDtos.Applicant applicant(String applicantId) {
        NewGradStore.Snapshot data = snapshot(applicantId);
        // 신입의 job_id 는 지원자 pk 와 같다: JD 를 지원자의 지원부문 · 지원직군으로 찾기 때문이다
        return new AgentLookupDtos.Applicant(applicantId, applicantId, blindFilter.filter(NewGradCandidates.profile(data, row(data, applicantId))),
                Collections.emptyList());
    }

    /** 지원자의 지원부문 · 지원직군이 같은 JD(가장 늦게 고친 것). 없으면 직무 이름만 준다: JD 가 없어도 기술면접 질문을 만들 수 있어야 한다. */
    @Transactional(readOnly = true)
    public AgentLookupDtos.JobDescription jobDescription(String jobId) {
        ObjectNode row = row(snapshot(jobId), jobId);
        String job = s(row, "job_category");
        List<NewGradJobDescription> found = jdRepository
                .findByApplyDivisionAndJobCategoryAndDeletedFalseOrderByUpdatedAtDescIdDesc(s(row, "apply_division"), job);
        if (found.isEmpty()) {
            return new AgentLookupDtos.JobDescription(jobId, job, "", "", "", "", "");
        }
        NewGradJobDescription jd = found.get(0);
        return new AgentLookupDtos.JobDescription(jobId, job, text(jd.getResponsibilities()), text(jd.getNeededCompetency()),
                text(jd.getPreferredCompetency()), text(jd.getJobDescription()), text(jd.getRecommendedCourses()));
    }

    private NewGradStore.Snapshot snapshot(String applicantId) {
        int cut = applicantId == null ? -1 : applicantId.indexOf(':');
        NewGradRecruitment season = cut <= 0 ? null : seasonRepository.findByIdAndDeletedFalse(applicantId.substring(0, cut)).orElse(null);  // 지운 시즌은 없는 것이다
        if (season == null) {
            throw notFound();
        }
        return store.snapshot(season, Collections.singletonList(applicantId.substring(cut + 1)));
    }

    private static ObjectNode row(NewGradStore.Snapshot data, String applicantId) {
        List<ObjectNode> rows = data.of(NewGradKinds.APPLICANT, applicantId.substring(applicantId.indexOf(':') + 1));
        if (rows.isEmpty()) {
            throw notFound();
        }
        return rows.get(0);
    }

    private static ApiException notFound() {
        return ApiException.notFound("APPLICANT_NOT_FOUND", "지원자를 찾을 수 없습니다.");
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
