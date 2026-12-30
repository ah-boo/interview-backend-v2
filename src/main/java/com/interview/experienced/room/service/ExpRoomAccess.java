package com.interview.experienced.room.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.interview.agentconfig.dto.AgentConfigDtos;
import com.interview.agentconfig.service.AgentConfigService;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.ApiException;
import com.interview.common.Times;
import com.interview.experienced.room.entity.ExpInterviewSession;
import com.interview.experienced.room.repository.ExpInterviewSessionRepository;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;

/**
 * 경력 면접 방의 면접과 권한(2026-12-06. 새 DB 구상 `experienced-db.md` 2절 10번).
 * 면접 한 건 = 면접 일정 한 줄이고 우리가 만든 면접 키(`EIV…`)로 가리킨다. 방은 `ERM…` 이다.
 * 방 · 질문 · 받아 적은 말 · 메모는 그 면접의 면접위원(일정의 면접위원 사번)만 읽고 쓴다(관리자도 면접위원이 아니면 안 된다).
 */
@Component
public class ExpRoomAccess {

    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewScheduleInterviewerRepository interviewerRepository;
    private final ExpInterviewSessionRepository sessionRepository;
    private final AgentConfigService agentConfigService;

    public ExpRoomAccess(ExpInterviewScheduleRepository scheduleRepository, ExpInterviewScheduleInterviewerRepository interviewerRepository,
            ExpInterviewSessionRepository sessionRepository, AgentConfigService agentConfigService) {
        this.scheduleRepository = scheduleRepository;
        this.interviewerRepository = interviewerRepository;
        this.sessionRepository = sessionRepository;
        this.agentConfigService = agentConfigService;
    }

    /** 면접 한 건: 일정 줄, 면접위원(사번 순), 맞춘 에이전트(없으면 null). */
    public static final class Interview {
        public ExpInterviewSchedule schedule;
        public List<ExpInterviewScheduleInterviewer> interviewers = new ArrayList<ExpInterviewScheduleInterviewer>();
        public AgentConfigDtos.AgentDto agent;

        public String key() {
            return schedule.getInterviewId();
        }

        public boolean has(String employeeNo) {
            if (employeeNo == null) {
                return false;
            }
            for (ExpInterviewScheduleInterviewer m : interviewers) {
                if (employeeNo.equals(m.getUserId())) {
                    return true;
                }
            }
            return false;
        }

        /** 실시간 기능(녹음 · 받아 적기 · 꼬리 질문 추천 · 면접 뒤 리포트)을 쓰는 면접인가: 켜져 있는 에이전트가 실시간 기능을 쓴다. */
        public boolean live() {
            return agent != null && agent.isEnabled() && agent.isLiveEnabled();
        }
    }

    /** 면접 키로 읽는다. 없으면 null. */
    public Interview find(String interviewKey) {
        if (interviewKey == null || interviewKey.isEmpty()) {
            return null;
        }
        ExpInterviewSchedule s = scheduleRepository.findById(interviewKey).orElse(null);
        if (s == null || s.isDeleted()) {
            return null;
        }
        Interview out = new Interview();
        out.schedule = s;
        out.interviewers = interviewerRepository.findByInterviewIdAndDeletedFalseOrderByUserIdAsc(s.getInterviewId());
        if (s.getAgentId() != null) {
            try {
                out.agent = agentConfigService.get(s.getAgentId());
            } catch (ApiException e) {
                out.agent = null;
            }
        }
        return out;
    }

    /** 면접(권한은 보지 않는다. Agent 가 부르는 것). 없으면 404 INTERVIEW_NOT_FOUND. */
    Interview requireInterview(String interviewKey) {
        Interview iv = find(interviewKey);
        if (iv == null) {
            throw ApiException.notFound("INTERVIEW_NOT_FOUND", "면접을 찾을 수 없습니다.");
        }
        return iv;
    }

    /** 그 면접의 방. 없으면 404 ROOM_NOT_FOUND. */
    ExpInterviewSession roomOf(Interview iv) {
        return sessionRepository.findFirstByInterviewIdAndDeletedFalse(iv.key())
                .orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "방을 찾을 수 없습니다."));
    }

    /** 내가 면접위원인 면접. 없는 면접은 404 INTERVIEW_NOT_FOUND, 면접위원이 아니면 403. */
    public Interview require(String interviewKey, CurrentUser user) {
        Interview iv = requireInterview(interviewKey);
        if (!iv.has(user.getEmployeeNo())) {
            throw ApiException.forbidden("이 면접의 면접위원이 아닙니다.");
        }
        return iv;
    }

    /** 내가 면접위원인 면접. 아니면(없는 면접 포함) 404 MY_INTERVIEW_NOT_FOUND(면접위원 화면 · 내 메모와 같다). */
    public Interview requireMine(String interviewKey, CurrentUser user) {
        Interview iv = find(interviewKey);
        if (iv == null || !iv.has(user.getEmployeeNo())) {
            throw ApiException.notFound("MY_INTERVIEW_NOT_FOUND", "내가 면접위원인 면접이 아닙니다.");
        }
        return iv;
    }

    /**
     * 오늘이 면접일이면 그 면접의 그 면접위원을 참석으로 남긴다(이미 참석이면 그대로). 일정 줄을 잠근 뒤(lock) 같은 트랜잭션에서 부른다:
     * 기다리는 사이에 불러오기가 면접 날짜를 바꿨을 수 있어 날짜를 DB 에서 다시 읽는다.
     */
    void attendToday(String interviewKey, String employeeNo) {
        LocalDateTime startAt = scheduleRepository.startAtOf(interviewKey).orElse(null);
        if (startAt != null && startAt.toLocalDate().equals(Times.today())) {
            interviewerRepository.attend(interviewKey, employeeNo, Boolean.TRUE, Times.now());
        }
    }

    public ExpInterviewSession requireRoom(String roomId) {
        ExpInterviewSession s = roomId == null ? null : sessionRepository.findById(roomId).orElse(null);
        if (s == null || s.isDeleted()) {
            throw ApiException.notFound("ROOM_NOT_FOUND", "방을 찾을 수 없습니다.");
        }
        return s;
    }

    /**
     * 같은 면접의 면접 중 쓰기(방 열기 · 물었음 · 꼬리 질문 채택 · 추천 저장 · 받아 적은 말 저장)를 한 줄로 세운다: 그 면접 일정 줄을 잠근다(트랜잭션이 끝나면 풀린다).
     * DB 에 유니크가 없다(2026-12-17 결정). 방 하나 · 면접위원마다 한 질문에 물었음 하나 · 방 안의 Agent 추천 키 하나 · 받아 적은 말의 순번 하나는
     * "읽고 없으면 넣는다"가 겹쳐 두 줄이 되지 않게 서버가 이 잠금으로 막는다(DB 의 줄 잠금이라 서버가 여러 대여도 통한다).
     */
    public void lock(String interviewKey) {
        if (interviewKey != null) {
            scheduleRepository.lockById(interviewKey);
        }
    }

    /** 방과 그 면접(권한을 본다). */
    public Interview interviewOfRoom(ExpInterviewSession room, CurrentUser user) {
        return require(room.getInterviewId(), user);
    }
}
