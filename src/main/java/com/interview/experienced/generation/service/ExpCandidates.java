package com.interview.experienced.generation.service;

import static com.interview.experienced.common.service.ExpStore.s;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.ApplicantMonths;
import com.interview.agentconfig.service.ApplicantSources;
import com.interview.agentconfig.service.ProfileMask;
import com.interview.common.Times;
import com.interview.experienced.common.service.ExpKinds;
import com.interview.experienced.common.service.ExpStore;

/** 가져온 경력 지원자 정보의 줄에서 Agent 로 가는 프로필을 만드는 도우미(질문 만들기 {@link ExpGeneration}, 사전 리포트 {@link ExpBrief}). */
public final class ExpCandidates {

    private ExpCandidates() {
    }

    /** 받았지만 저장하지 않은 블라인드 항목의 이름(겹치지 않게). */
    public static List<String> blinded(ExpStore.Snapshot data) {
        return new ArrayList<String>(data.blinded());
    }

    /** 가져온 줄로 만든 프로필(Agent 로 가는 값. 대상 조건과 같은 이름. API 명세 4.1). 이름 · 지원자 ID · 학교명 · 병역은 목록에 없어 가지 않고, 글(첨부파일 등) 속의 이름 · 학교명은 가린다. */
    public static Map<String, Object> profile(ExpStore.Snapshot data, ObjectNode a) {
        return profile(data, a, Collections.<String, Object>emptyMap());
    }

    /** extra: 프로필에 더 싣는 항목(이름 → 값. 예: 앞선 기술면접 결과). 다른 글과 함께 이름 · 학교명 · 연락처를 가린다. */
    static Map<String, Object> profile(ExpStore.Snapshot data, ObjectNode a, Map<String, Object> extra) {
        final String id = s(a, "applicant_id");
        List<ObjectNode> works = data.of(ExpKinds.WORK, id);
        ApplicantMonths months = new ApplicantMonths(Times.today());
        for (ObjectNode e : data.of(ExpKinds.EDUCATION, id)) {
            months.education(s(e, "admission_date"), s(e, "graduation_date"), s(e, "graduation_status"));
        }
        for (ObjectNode w : works) {
            months.work(s(w, "join_date"), s(w, "leave_date"), "Y".equalsIgnoreCase(s(w, "is_employed")));
        }
        for (ObjectNode r : data.of(ExpKinds.RESEARCH, id)) {
            months.research(s(r, "start_date"), s(r, "end_date"));
        }
        // 병역은 줄에 없다(화면 · AI 로 가지 않게). 공백을 세는 데만 따로 읽는다
        data.countMilitary(id, months);
        Map<String, Integer> calc = new HashMap<String, Integer>();
        calc.put(ApplicantSources.CALC_CAREER, ExpBrief.careerMonths(works, Times.today()));
        calc.put(ApplicantSources.CALC_GAP, months.maxGap());
        calc.put(ApplicantSources.CALC_SINCE_GRADUATION, months.sinceGraduation());
        Map<String, Object> profile = ApplicantSources.profile(Track.EXPERIENCED,
                kind -> ExpKinds.APPLICANT.equals(kind) ? Collections.singletonList(a) : data.of(kind, id), calc);
        profile.putAll(extra);
        return ProfileMask.mask(profile, s(a, "name"),
                data.of(ExpKinds.EDUCATION, id).stream().map(e -> s(e, "school_name")).collect(Collectors.toSet()));
    }
}
