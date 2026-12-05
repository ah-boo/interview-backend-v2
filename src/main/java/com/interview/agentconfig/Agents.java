package com.interview.agentconfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.interview.auth.CurrentUser;
import com.interview.code.CodeService;
import com.interview.code.CommonCode;
import com.interview.common.ApiException;
import com.interview.recruitment.Track;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/** 에이전트를 찾고, 유형(코드 그룹 APPLICANT_TYPE)을 읽고, 등록 · 수정 칸에 적을 사번과 화면에 보일 이름을 정한다. 이 패키지의 서비스들이 함께 쓴다. */
@Component
@RequiredArgsConstructor
class Agents {

    private final AgentRepository agentRepository;
    private final UserService userService;
    private final CodeService codeService;

    /** 지우지 않은 에이전트. 없거나 지웠으면 404. */
    Agent get(String id) {
        Agent agent = id == null ? null : agentRepository.findByIdAndDeletedFalse(id).orElse(null);
        if (agent == null) {
            throw ApiException.notFound("AGENT_NOT_FOUND", "에이전트를 찾을 수 없습니다.");
        }
        return agent;
    }

    /** 구분 · 유형 코드 · 면접 종류 코드로 에이전트를 찾는다. 하나라도 없거나 맞는 것이 없으면 null. */
    Agent find(Track track, String typeCode, String kindCode) {
        if (track == null || typeCode == null || kindCode == null) {
            return null;
        }
        for (Agent agent : siblings(typeCode)) {
            if (agent.getTrack() == track && kindCode.equals(agent.getCode())) {
                return agent;
            }
        }
        return null;
    }

    /** 한 유형의 면접 종류, 순서대로. */
    List<Agent> siblings(String typeCode) {
        return agentRepository.findByApplicantTypeAndDeletedFalseOrderBySortOrderAscIdAsc(typeCode);
    }

    /** 유형. 표의 CHECK 대신 코드 그룹 APPLICANT_TYPE 으로만 관리한다(`agent-db.md` 3.1). 쓰지 않는 코드도 읽는다(이미 있는 에이전트를 보여야 한다). */
    Types types() {
        return new Types(codeService.codesOrEmpty(CodeService.APPLICANT_TYPE));
    }

    /** 구분(신입 → 경력), 유형(코드 그룹의 순서), 유형 안의 순서대로. */
    List<Agent> sorted(List<Agent> list) {
        final Types types = types();
        List<Agent> all = new ArrayList<Agent>(list);
        Collections.sort(all, new Comparator<Agent>() {
            @Override
            public int compare(Agent a, Agent b) {
                int c = a.getTrack().compareTo(b.getTrack());
                c = c != 0 ? c : Integer.compare(types.order(a.getApplicantType()), types.order(b.getApplicantType()));
                c = c != 0 ? c : a.getApplicantType().compareTo(b.getApplicantType());
                c = c != 0 ? c : Integer.compare(a.getSortOrder(), b.getSortOrder());
                return c != 0 ? c : a.getId().compareTo(b.getId());
            }
        });
        return all;
    }

    /** 등록아이디 · 수정아이디에 적을 사번. 사람이 아니면 SYSTEM. */
    static String who(CurrentUser user) {
        return user == null || user.getEmployeeNo() == null ? AuditedRow.SYSTEM : user.getEmployeeNo();
    }

    /** 사번 → 화면에 보일 이름. 요청 하나 안에서 같은 사번을 여러 번 찾지 않게 기억해 둔다. */
    Names names() {
        return new Names(userService);
    }

    /** 코드 그룹 APPLICANT_TYPE 을 한 번 읽은 것. 추가 내용 1 이 구분이다. */
    static final class Types {
        private final List<CommonCode> codes;

        private Types(List<CommonCode> codes) {
            this.codes = codes;
        }

        /** 유형 코드, 코드 그룹의 순서대로. */
        List<String> codes() {
            List<String> list = new ArrayList<String>();
            for (CommonCode c : codes) {
                list.add(c.getCode());
            }
            return list;
        }

        /** 그 유형의 구분. 코드 그룹에 없거나 추가 내용 1 이 구분이 아니면 null. */
        Track trackOf(String typeCode) {
            for (CommonCode c : codes) {
                if (c.getCode().equals(typeCode)) {
                    for (Track track : Track.values()) {
                        if (track.name().equals(c.getExtra1())) {
                            return track;
                        }
                    }
                }
            }
            return null;
        }

        /** 코드 그룹에 있는 유형이고 그 구분의 것인가. */
        boolean is(Track track, String typeCode) {
            return track != null && track == trackOf(typeCode);
        }

        /** 유형의 순서(0부터). 모르는 유형은 맨 뒤. */
        int order(String typeCode) {
            for (int i = 0; i < codes.size(); i++) {
                if (codes.get(i).getCode().equals(typeCode)) {
                    return i;
                }
            }
            return codes.size();
        }

        /** 유형의 화면 이름. 모르는 유형은 코드 그대로. */
        String name(String typeCode) {
            for (CommonCode c : codes) {
                if (c.getCode().equals(typeCode)) {
                    return c.getName();
                }
            }
            return typeCode;
        }
    }

    static final class Names {
        /** 사용자 표에 없는 사번(퇴사 등)의 이름 자리에 보이는 글(`agent-db.md` 2절 15번). */
        static final String UNKNOWN = "-";

        private final UserService userService;
        private final Map<String, String> found = new HashMap<String, String>();

        private Names(UserService userService) {
            this.userService = userService;
        }

        /** 저장한 사람의 이름. 사번이 없거나 SYSTEM 이면 null(저장한 적 없음), 사용자 표에 없는 사번이면 "-". */
        String of(String employeeNo) {
            if (employeeNo == null || AuditedRow.SYSTEM.equals(employeeNo)) {
                return null;
            }
            String name = found.get(employeeNo);
            if (name == null) {
                UserAccount user = userService.findByEmployeeNo(employeeNo);
                name = user == null || user.getName() == null ? UNKNOWN : user.getName();
                found.put(employeeNo, name);
            }
            return name;
        }
    }
}
