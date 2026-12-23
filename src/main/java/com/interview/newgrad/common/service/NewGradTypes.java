package com.interview.newgrad.common.service;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.dto.ApplicantType;
import com.interview.agentconfig.dto.Track;
import com.interview.newgrad.applicant.service.NewGradRowMapper;
import com.interview.newgrad.generation.service.NewGradCandidates;

/**
 * 신입 지원자의 유형. {@link ApplicantType} 가운데 구분이 신입인 것이다(2026-12-15. 표의 CHECK 는 두지 않는다).
 * 공채(OPEN) · 인턴(INTERN) · 장학생(SCHOLARSHIP). 지원자의 유형은 기본사항의 채용차수로 지원자마다 정한다(2026-12-21. {@link NewGradRowMapper#typeOf}.
 * 파일의 "유형" 칸은 읽지 않는다. 2026-12-14 ~ 12-20 에는 채용 시즌의 유형이었다).
 */
public final class NewGradTypes {

    /** 신입 유형: [코드, 화면 이름], 목록의 순서대로. */
    private static List<String[]> types() {
        List<String[]> list = new ArrayList<String[]>();
        for (ApplicantType t : ApplicantType.values()) {
            if (t.getTrack() == Track.NEW_GRAD) {
                list.add(new String[] { t.getCode(), t.getLabel() });
            }
        }
        return list;
    }

    /** 오류 글에 늘어놓는 건수. 넘는 것은 "외 N건"으로 줄인다(ExcelNewGradFileReader 와 같다). */
    private static final int MESSAGE_ITEMS = 5;

    private NewGradTypes() {
    }

    /** 신입의 유형 코드(목록의 순서대로). */
    public static List<String> codes() {
        List<String> codes = new ArrayList<String>();
        for (String[] t : types()) {
            codes.add(t[0]);
        }
        return codes;
    }

    /** 지원자 줄의 유형 코드: 지원자 표의 유형 칸(채용차수로 정한 값. 2026-12-21). 비어 있으면 공채(NewGradCandidates.typeCode 와 같다). */
    public static String of(ObjectNode applicantRow) {
        return NewGradCandidates.typeCode(applicantRow);
    }

    /** 오류 글에 늘어놓을 것을 쉼표로 잇는다(넘는 것은 "외 N건"). */
    public static String listed(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size() && i < MESSAGE_ITEMS; i++) {
            sb.append(i > 0 ? ", " : "").append(items.get(i));
        }
        if (items.size() > MESSAGE_ITEMS) {
            sb.append(" 외 ").append(items.size() - MESSAGE_ITEMS).append("건");
        }
        return sb.toString();
    }
}
