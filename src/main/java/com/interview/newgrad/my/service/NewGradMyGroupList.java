package com.interview.newgrad.my.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.auth.dto.CurrentUser;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.common.service.NewGradKinds;
import com.interview.newgrad.common.service.NewGradNames;
import com.interview.newgrad.my.dto.NewGradMyGroupRow;
import com.interview.newgrad.my.mapper.NewGradMyQueryMapper;
import com.interview.newgrad.schedule.service.NewGradGroups;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.service.NewGradSeasons;
import com.interview.user.service.GrantService;
import com.interview.user.service.PersonDirectory;

import lombok.RequiredArgsConstructor;

/**
 * 면접위원 > 내 신입 조 목록을 조회 매퍼로 읽어 만든다(GET /me/new-grad/groups. 2026-12-06).
 * 전에는 진행 중인 시즌마다 일정 표 셋과 지원자 표(기본사항 포함)를 통째로 읽어 내 조를 골랐다.
 * 이제 내 조와 그 조의 지원자 · 면접위원만 읽는다. 한 조의 모양은 전과 같은 곳(NewGradMyService.groupView)에서 만든다: 옛 구현과 같은 응답이 나온다.
 */
@Component
@RequiredArgsConstructor
public class NewGradMyGroupList {

    private final NewGradMyQueryMapper queryMapper;
    private final NewGradSeasons seasons;
    private final PersonDirectory people;
    private final GrantService grants;

    /** 내가 들어가는 조: 마감하지 않은 시즌과, 내 신입 권한이 남아 있으면 마감한 시즌에서도(날짜 → 시즌 → 면접 종류 → 조 코드 순. 날짜 없는 조는 맨 뒤). */
    @Transactional(readOnly = true)
    public ObjectNode groups(CurrentUser user) {
        String me = user.getEmployeeNo();
        // 조를 볼 수 있는 시즌(시즌 ID 순). 조회 매퍼는 마감한 시즌의 조도 읽어 오고 여기서 거른다
        final Map<String, NewGradRecruitment> seasonOf = new LinkedHashMap<String, NewGradRecruitment>();
        final Map<String, Integer> seasonOrder = new HashMap<String, Integer>();
        for (NewGradRecruitment season : seasons.forInterviewer(grants.hasNewGradGrant(me))) {
            seasonOrder.put(season.getId(), Integer.valueOf(seasonOf.size()));
            seasonOf.put(season.getId(), season);
        }
        // 조의 지원자 줄(순번 순) · 면접위원 줄(사번 순). 줄의 키는 스냅숏의 줄과 같다(groupView 가 읽는 것만)
        Map<String, List<ObjectNode>> seats = new HashMap<String, List<ObjectNode>>();
        for (NewGradMyGroupRow s : queryMapper.findSeats(me)) {
            boolean known = s.getFoundApplicantNumber() != null;
            ObjectNode r = Json.object();
            r.put("order_no", s.getInterviewOrder().intValue());
            r.put("applicant_no", s.getApplicantNumber());
            r.put("name", known ? t(s.getApplicantName()) : t(s.getFileApplicantName()));
            r.put("division", t(s.getApplyDivision()));
            r.put("job_category", t(s.getJobCategory()));
            r.put("major_field", t(s.getMajorField()));
            list(seats, key(s)).add(r);
        }
        Map<String, List<ObjectNode>> members = new HashMap<String, List<ObjectNode>>();
        // 사람은 한 명씩 찾지 않고 한 번에 읽는다(저장된 ID 는 USERS 의 값 그대로다. 2026-12-19 코드 검토)
        List<NewGradMyGroupRow> memberRows = queryMapper.findMembers(me);
        Set<String> ids = new HashSet<String>();
        for (NewGradMyGroupRow m : memberRows) {
            ids.add(m.getUserId());
        }
        Map<String, PersonDirectory.Person> persons = people.findAll(ids);
        for (NewGradMyGroupRow m : memberRows) {
            PersonDirectory.Person u = persons.get(m.getUserId());
            ObjectNode r = Json.object();
            r.put("employee_no", m.getUserId());
            r.put("name", u == null || u.getName() == null ? NewGradNames.UNKNOWN : u.getName());
            r.put("department", u == null || u.getDepartmentName() == null ? "" : u.getDepartmentName());
            list(members, key(m)).add(r);
        }
        String today = Times.today().toString();
        List<Object[]> found = new ArrayList<Object[]>();
        for (NewGradMyGroupRow g : queryMapper.findMyGroups(me)) {
            NewGradRecruitment season = seasonOf.get(g.getRecruitmentId());
            if (season == null) {
                continue;
            }
            String date = g.getInterviewAt() == null ? null : g.getInterviewAt().toLocalDate().toString();
            found.add(new Object[] { season, new NewGradGroups.Group(g.getInterviewKindCode(), g.getGroupCode(), null, null, date,
                    date != null && date.compareTo(today) < 0, list(seats, key(g)), list(members, key(g))) });
        }
        Collections.sort(found, new Comparator<Object[]>() {
            @Override
            public int compare(Object[] a, Object[] b) {
                NewGradGroups.Group x = (NewGradGroups.Group) a[1];
                NewGradGroups.Group y = (NewGradGroups.Group) b[1];
                int c = (x.date == null ? "9" : x.date).compareTo(y.date == null ? "9" : y.date);
                if (c == 0) {
                    c = seasonOrder.get(((NewGradRecruitment) a[0]).getId()).compareTo(seasonOrder.get(((NewGradRecruitment) b[0]).getId()));
                }
                if (c == 0) {
                    c = NewGradKinds.kindOrder(x.kind) - NewGradKinds.kindOrder(y.kind);
                }
                return c != 0 ? c : NewGradGroups.natural(x.code, y.code);
            }
        });
        ObjectNode out = Json.object();
        ArrayNode items = out.putArray("items");
        for (Object[] f : found) {
            items.add(NewGradMyService.groupView((NewGradRecruitment) f[0], (NewGradGroups.Group) f[1], false));
        }
        return out;
    }

    private static String key(NewGradMyGroupRow r) {
        return r.getRecruitmentId() + "\n" + r.getInterviewKindCode() + "\n" + r.getGroupCode();
    }

    private static List<ObjectNode> list(Map<String, List<ObjectNode>> map, String key) {
        List<ObjectNode> list = map.get(key);
        if (list == null) {
            list = new ArrayList<ObjectNode>();
            map.put(key, list);
        }
        return list;
    }

    private static String t(String v) {
        return v == null ? "" : v;
    }
}
