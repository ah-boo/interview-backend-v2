package com.interview.newgrad.generation.service;

import static com.interview.newgrad.common.service.NewGradStore.s;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.service.ApplicantMonths;
import com.interview.agentconfig.service.ApplicantSources;
import com.interview.agentconfig.service.ProfileMask;
import com.interview.common.Times;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradStore;

/**
 * 올린 지원자 정보(8종)의 줄에서 Agent 로 가는 프로필을 만드는 도우미(질문 만들기 {@link NewGradGeneration}).
 * 블라인드 열의 값은 파일을 읽을 때 이미 버려져 여기까지 오지 않는다. 이름 · 접수번호는 넣지 않는다
 * (2026-12-24 새 Agent: 접수번호는 프로필이 아니라 지원자 pk 로만 간다. API 명세 18.1).
 */
public final class NewGradCandidates {

    /** 유형 칸이 비어 있을 때의 유형 코드. */
    public static final String DEFAULT_TYPE = "OPEN";

    private NewGradCandidates() {
    }

    /** 유형 코드(에이전트 관리의 유형 코드와 같은 값). 비어 있으면 공채. */
    public static String typeCode(ObjectNode applicantRow) {
        String t = s(applicantRow, "applicant_type");
        return t.isEmpty() ? DEFAULT_TYPE : t;
    }

    /** 8종의 줄로 만든 프로필(Agent 로 가는 값. 대상 조건과 같은 이름. API 명세 4.1). 이름 · 접수번호 · 학교명 · 병역은 목록에 없어 가지 않고, 글(에세이 등) 속의 이름 · 학교명은 가린다. */
    public static Map<String, Object> profile(NewGradStore.Snapshot data, ObjectNode a) {
        final String no = s(a, "applicant_no");
        ApplicantMonths months = new ApplicantMonths(Times.today());
        for (ObjectNode e : data.of(NewGradKinds.EDUCATION, no)) {
            months.education(s(e, "admission_ym"), s(e, "graduation_ym"), s(e, "graduation_status"));
        }
        for (ObjectNode c : data.of(NewGradKinds.CAREER, no)) {
            months.work(s(c, "join_year_month"), s(c, "leave_year_month"), "Y".equalsIgnoreCase(s(c, "is_employed")));
        }
        // 병역은 공백을 세는 데만 쓴다
        months.military(s(a, "military_status"), s(a, "enlist_date"), s(a, "discharge_date"));
        Map<String, Integer> calc = new HashMap<String, Integer>();
        calc.put(ApplicantSources.CALC_GAP, months.maxGap());
        calc.put(ApplicantSources.CALC_SINCE_GRADUATION, months.sinceGraduation());
        Map<String, Object> profile = ApplicantSources.profile(Track.NEW_GRAD,
                kind -> NewGradKinds.APPLICANT.equals(kind) ? Collections.singletonList(a) : data.of(kind, no), calc);
        return ProfileMask.mask(profile, s(a, "name"),
                Stream.concat(Stream.of(a), Stream.of(NewGradKinds.EDUCATION, NewGradKinds.COURSE).flatMap(kind -> data.of(kind, no).stream()))
                        .map(r -> s(r, "school_name")).collect(Collectors.toSet()));
    }

    public static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(part);
        }
        return sb.toString();
    }
}
