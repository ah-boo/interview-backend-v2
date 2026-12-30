package com.interview.agentconfig.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.dto.ApplicantType;
import com.interview.agentconfig.dto.InterviewType;
import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.Agent;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.agentconfig.repository.AgentRepository;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/** 에이전트를 찾고, 유형({@link ApplicantType})을 읽고, 등록 · 수정 칸에 적을 사번과 화면에 보일 이름을 정한다. 이 패키지의 서비스들이 함께 쓴다. */
@Component
@RequiredArgsConstructor
public class Agents {

    private final AgentRepository agentRepository;
    private final PersonDirectory people;

    /** 지우지 않은 에이전트. 없거나 지웠으면 404. */
    public Agent get(String id) {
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

    /**
     * 한 유형의 면접 종류, 순서대로: 직무(신입 JOB · 경력 TECH) → 인성(신입 PERSONALITY · 경력 HR) → 그 밖은 에이전트 ID 순(= 더한 순서. 2026-12-14).
     * 2026-12-18: 직무를 인성보다 앞에 둔다({@link InterviewType#rank}).
     */
    List<Agent> siblings(String typeCode) {
        List<Agent> list = new ArrayList<Agent>(agentRepository.findByApplicantTypeAndDeletedFalseOrderByIdAsc(typeCode));
        Collections.sort(list, new Comparator<Agent>() {
            @Override
            public int compare(Agent a, Agent b) {
                // 안정 정렬이라 차례가 같은 것끼리는 ID 순이 그대로 남는다
                return Integer.compare(InterviewType.rank(a.getCode()), InterviewType.rank(b.getCode()));
            }
        });
        return list;
    }

    /** 유형. 표의 CHECK 대신 enum {@link ApplicantType} 으로 관리한다(2026-12-15). */
    Types types() {
        return new Types();
    }

    /** 구분(신입 → 경력), 유형(enum 의 순서), 유형 안의 순서(직무 → 인성 → 그 밖은 ID 순)대로. */
    List<Agent> sorted(List<Agent> list) {
        final Types types = types();
        List<Agent> all = new ArrayList<Agent>(list);
        Collections.sort(all, new Comparator<Agent>() {
            @Override
            public int compare(Agent a, Agent b) {
                int c = a.getTrack().compareTo(b.getTrack());
                c = c != 0 ? c : Integer.compare(types.order(a.getApplicantType()), types.order(b.getApplicantType()));
                c = c != 0 ? c : a.getApplicantType().compareTo(b.getApplicantType());
                c = c != 0 ? c : Integer.compare(InterviewType.rank(a.getCode()), InterviewType.rank(b.getCode()));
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
        return new Names(people);
    }

    /** 유형 목록({@link ApplicantType}). 저장된 값은 글자라 모르는 값이 올 수 있어 글자로 묻는다. */
    static final class Types {

        /** 에이전트를 두는 유형의 코드, enum 의 순서대로(경력은 PHD · CAREER 둘. 2026-12-29). */
        List<String> codes() {
            List<String> list = new ArrayList<String>();
            for (ApplicantType t : ApplicantType.values()) {
                if (t.isAgentType()) {
                    list.add(t.getCode());
                }
            }
            return list;
        }

        /** 그 유형의 구분. 모르는 유형이면 null. */
        Track trackOf(String typeCode) {
            ApplicantType t = ApplicantType.of(typeCode);
            return t == null ? null : t.getTrack();
        }

        /** 에이전트를 두는 유형이고 그 구분의 것인가. */
        boolean is(Track track, String typeCode) {
            ApplicantType t = ApplicantType.of(typeCode);
            return track != null && t != null && t.isAgentType() && track == t.getTrack();
        }

        /** 유형의 순서(0부터). 모르는 유형은 맨 뒤. */
        int order(String typeCode) {
            ApplicantType t = ApplicantType.of(typeCode);
            return t == null ? ApplicantType.values().length : t.ordinal();
        }

        /** 에이전트 유형의 화면 이름(경력은 신입박사(석사) · 기업체). 모르는 유형은 코드 그대로. */
        String name(String typeCode) {
            ApplicantType t = ApplicantType.of(typeCode);
            return t == null ? typeCode : t.getAgentLabel();
        }
    }

    static final class Names {
        /** 사내 사람 정보에 없는 사번(퇴사 등)의 이름 자리에 보이는 글(`agent-db.md` 2절 15번). */
        static final String UNKNOWN = "-";

        private final PersonDirectory people;
        private final Map<String, String> found = new HashMap<String, String>();

        private Names(PersonDirectory people) {
            this.people = people;
        }

        /** 저장한 사람의 이름. 사번이 없거나 SYSTEM 이면 null(저장한 적 없음), 사내 사람 정보에 없는 사번이면 "-". */
        String of(String employeeNo) {
            if (employeeNo == null || AuditedRow.SYSTEM.equals(employeeNo)) {
                return null;
            }
            String name = found.get(employeeNo);
            if (name == null) {
                String known = people.nameOf(employeeNo);
                name = known == null ? UNKNOWN : known;
                found.put(employeeNo, name);
            }
            return name;
        }
    }
}
