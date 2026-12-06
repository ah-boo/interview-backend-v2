package com.interview.experienced;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.agentconfig.Track;
import com.interview.user.GrantSource;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

/**
 * 경력 면접 일정에서 읽는 권한의 근거: 면접 일정의 면접위원(사번)과 그 면접의 날짜. 구분은 경력이다(2026-12-06. 옛 면접 배정 표 대신).
 * 지우지 않은 일정만 읽는다. 날짜가 없는 일정과 사용자로 없는 사번은 세지 않는다(불러올 때 사용자로 더해 둔다. ExpImporter).
 * app.experienced.grant-source=false 면 읽지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.experienced", name = "grant-source", havingValue = "true", matchIfMissing = true)
public class ExperiencedGrantSource implements GrantSource {

    private final ExpInterviewScheduleRepository scheduleRepository;
    private final ExpInterviewScheduleInterviewerRepository interviewerRepository;
    private final UserService userService;

    public ExperiencedGrantSource(ExpInterviewScheduleRepository scheduleRepository, ExpInterviewScheduleInterviewerRepository interviewerRepository,
            UserService userService) {
        this.scheduleRepository = scheduleRepository;
        this.interviewerRepository = interviewerRepository;
        this.userService = userService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<LastInterview> lastInterviews() {
        Map<String, LocalDate> dateOf = new HashMap<String, LocalDate>();
        for (ExpInterviewSchedule s : scheduleRepository.findByDeletedFalseOrderByScheduleNumberAsc()) {
            if (s.getStartAt() != null) {
                dateOf.put(s.getInterviewId(), s.getStartAt().toLocalDate());
            }
        }
        Map<String, LocalDate> last = new HashMap<String, LocalDate>();
        for (ExpInterviewScheduleInterviewer m : interviewerRepository.findByDeletedFalseOrderByInterviewIdAscEmployeeNumberAsc()) {
            LocalDate date = dateOf.get(m.getInterviewId());
            if (date == null) {
                continue;
            }
            LocalDate before = last.get(m.getEmployeeNumber());
            if (before == null || date.isAfter(before)) {
                last.put(m.getEmployeeNumber(), date);
            }
        }
        List<LastInterview> result = new ArrayList<LastInterview>();
        for (Map.Entry<String, LocalDate> e : last.entrySet()) {
            UserAccount u = userService.findByEmployeeNo(e.getKey());
            if (u != null) {
                result.add(new LastInterview(u.getId(), Track.EXPERIENCED, e.getValue()));
            }
        }
        return result;
    }
}
