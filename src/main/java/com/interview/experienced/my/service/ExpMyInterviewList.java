package com.interview.experienced.my.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.experienced.common.service.ExperiencedProperties;
import com.interview.experienced.my.dto.ExpMyInterviewRow;
import com.interview.experienced.my.mapper.ExperiencedMyQueryMapper;
import com.interview.experienced.report.service.ExpReportWork;
import com.interview.experienced.schedule.service.ExpScheduleItems;
import com.interview.experienced.schedule.service.ExperiencedScheduleService;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원의 내 경력 면접 목록을 조회 매퍼로 읽어 만든다(GET /me/experienced/interviews. API 명세 12.2. 2026-12-06).
 * 전에는 일정 · 지원자 · 방 · 질문 묶음을 통째로 읽은 뒤 내 것을 골랐다(ExperiencedMyService 의 옛 구현). 이제 내 면접만 조인으로 읽는다.
 * 응답의 한 줄은 일정 화면과 같은 곳에서 만든다(ExpScheduleItems, ExperiencedScheduleService.reportView): 옛 구현과 같은 응답이 나온다.
 */
@Component
@RequiredArgsConstructor
public class ExpMyInterviewList {

    private final ExperiencedMyQueryMapper queryMapper;
    private final ExpScheduleItems scheduleItems;
    private final ExperiencedProperties props;
    private final ExpReportWork reportWork;

    /** { items[] }: 내가 면접위원인 면접(시각 순). 끝난 면접에는 AI 리포트 작업의 상태가 붙는다. */
    @Transactional(readOnly = true)
    public ObjectNode list(CurrentUser user) {
        // 숨기는 지원자: 마지막 면접일 + hide-days 가 오늘보다 앞 = 마지막 면접 시작이 (오늘 - hide-days) 0시보다 앞
        LocalDateTime hideBefore = Times.today().minusDays(props.getHideDays()).atStartOfDay();
        List<ExpMyInterviewRow> rows = queryMapper.findMyInterviews(user.getEmployeeNo(), hideBefore);

        List<ObjectNode> items = new ArrayList<ObjectNode>();
        for (ExpScheduleItems.Item built : scheduleItems.build(rows)) {
            ExpMyInterviewRow r = (ExpMyInterviewRow) built.row;
            ObjectNode item = built.view;
            if ("DONE".equals(built.status)) {
                item.set("report", ExperiencedScheduleService.reportView(built.agent, r.getReportInterviewId() != null, r.getReportStatus(),
                        r.getReportAttemptCount() == null ? 0 : r.getReportAttemptCount().intValue(), r.getReportGeneratedAt(),
                        r.getReportFailureReason(), r.getReportSkipReason(), r.getReportNextAttemptAt(), reportWork.maxAttempts()));
            } else {
                item.putNull("report");
            }
            items.add(item);
        }
        // 시각 순(같은 시각이면 일정 번호 순: 읽어 온 순서를 지킨다)
        Collections.sort(items, new Comparator<ObjectNode>() {
            @Override
            public int compare(ObjectNode x, ObjectNode y) {
                return x.path("scheduledAt").asText("").compareTo(y.path("scheduledAt").asText(""));
            }
        });
        ObjectNode out = Json.object();
        out.putArray("items").addAll(items);
        return out;
    }
}
