package com.interview.newgrad;

import static com.interview.newgrad.NewGradStore.s;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.recruitment.Track;
import com.interview.user.GrantSource;
import com.interview.user.UserAccount;
import com.interview.user.UserService;

import lombok.RequiredArgsConstructor;

/**
 * 신입 면접 일정에서 읽는 권한의 근거: 평가위원조에 든 면접위원(사번)과 그 조의 면접일. 구분은 신입이다.
 * 날짜가 없는 조와, 사용자로 없는 사번은 세지 않는다(일정을 받을 때 사용자로 더해 둔다. NewGradScheduleService).
 * app.new-grad.grant-source=false 면 읽지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.new-grad", name = "grant-source", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NewGradGrantSource implements GrantSource {

    private final NewGradStore store;
    private final UserService userService;

    @Override
    @Transactional(readOnly = true)
    public List<LastInterview> lastInterviews() {
        Map<String, LocalDate> last = new HashMap<String, LocalDate>();
        for (NewGradGroups.Group g : NewGradGroups.of(store.snapshot())) {
            if (g.date == null) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(g.date);
            } catch (RuntimeException e) {
                continue; // 날짜로 읽을 수 없는 값은 세지 않는다
            }
            for (ObjectNode m : g.members) {
                String no = s(m, "employee_no");
                LocalDate before = last.get(no);
                if (before == null || date.isAfter(before)) {
                    last.put(no, date);
                }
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
