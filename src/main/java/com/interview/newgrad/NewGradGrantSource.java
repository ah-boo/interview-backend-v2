package com.interview.newgrad;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.interview.recruitment.Track;
import com.interview.user.GrantSource;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 신입 면접 일정에서 읽는 권한의 근거: 평가위원조에 든 면접위원(사번)과 그 조의 면접일. 구분은 신입이다.
 * 마감하지 않고 지우지 않은 채용 시즌의 조만 읽는다(두 면접 종류 모두).
 * 날짜가 없는 조와, 사용자로 없는 사번은 세지 않는다(일정을 받을 때 사용자로 더해 둔다. NewGradScheduleService).
 * app.new-grad.grant-source=false 면 읽지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.new-grad", name = "grant-source", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NewGradGrantSource implements GrantSource {

    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final UserService userService;

    @Override
    @Transactional(readOnly = true)
    public List<LastInterview> lastInterviews() {
        Map<String, LocalDate> last = new HashMap<String, LocalDate>();
        List<String> seasonIds = new ArrayList<String>();
        for (NewGradRecruitment season : seasons.open()) {
            seasonIds.add(season.getId());
        }
        NewGradScheduleStore.Data data = store.schedule().read(seasonIds);
        // 시즌 · 면접 종류 · 조 코드 → 면접일
        Map<String, LocalDate> dateOf = new HashMap<String, LocalDate>();
        for (NewGradInterviewerGroup g : data.groups) {
            if (g.getInterviewAt() != null) {
                dateOf.put(g.getRecruitmentId() + ":" + g.getInterviewKindCode() + ":" + g.getGroupCode(), g.getInterviewAt().toLocalDate());
            }
        }
        for (NewGradInterviewerSchedule m : data.members) {
            LocalDate date = dateOf.get(m.getRecruitmentId() + ":" + m.getInterviewKindCode() + ":" + m.getGroupCode());
            if (date == null) {
                continue; // 날짜가 없는 조는 세지 않는다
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
                result.add(new LastInterview(u.getId(), Track.NEW_GRAD, e.getValue()));
            }
        }
        return result;
    }
}
