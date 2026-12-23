package com.interview.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.interview.agentconfig.dto.Track;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.experienced.schedule.entity.ExpInterviewSchedule;
import com.interview.experienced.schedule.entity.ExpInterviewScheduleInterviewer;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleInterviewerRepository;
import com.interview.experienced.schedule.repository.ExpInterviewScheduleRepository;
import com.interview.newgrad.schedule.entity.NewGradInterviewerGroup;
import com.interview.newgrad.schedule.entity.NewGradInterviewerSchedule;
import com.interview.newgrad.schedule.repository.NewGradInterviewerGroupRepository;
import com.interview.newgrad.schedule.repository.NewGradInterviewerScheduleRepository;
import com.interview.newgrad.season.entity.NewGradRecruitment;
import com.interview.newgrad.season.repository.NewGradRecruitmentRepository;
import com.interview.support.ApiTestSupport;
import com.interview.user.service.GrantSource;

/**
 * 면접위원 권한의 근거(사번마다 마지막 면접일)를 읽는 조회 매퍼(2026-12-06. MyBatis 의 첫 매퍼).
 * experienced.common.mapper.ExperiencedGrantQueryMapper · newgrad.common.mapper.NewGradGrantQueryMapper 가 DB 에서 한 번에 묶어 읽는다.
 * 전에는 일정 표를 통째로 읽어 서버에서 묶었다: 그 계산을 여기서 다시 해 결과가 같은지 견준다.
 */
class GrantSourceQueryTest extends ApiTestSupport {

    private static final String WHO = "T9102";
    private static final String OTHER = "T9101";

    @Autowired
    private List<GrantSource> sources;
    @Autowired
    private ExpInterviewScheduleRepository expScheduleRepository;
    @Autowired
    private ExpInterviewScheduleInterviewerRepository expMemberRepository;
    @Autowired
    private NewGradRecruitmentRepository seasonRepository;
    @Autowired
    private NewGradInterviewerGroupRepository groupRepository;
    @Autowired
    private NewGradInterviewerScheduleRepository memberRepository;

    private final List<String> expSchedules = new ArrayList<String>();
    private final List<NewGradRecruitment> seasons = new ArrayList<NewGradRecruitment>();

    @AfterEach
    void cleanUp() {
        for (ExpInterviewScheduleInterviewer m : expMemberRepository.findAll()) {
            if (expSchedules.contains(m.getInterviewId())) {
                expMemberRepository.delete(m);
            }
        }
        expScheduleRepository.deleteAllById(expSchedules);
        // 다시 읽어 지운다(넣을 때의 객체는 새 줄 표시가 남아 있어 그대로는 지워지지 않는다). 외래 키 때문에 면접위원 → 조 → 시즌 순서다
        List<String> seasonIds = new ArrayList<String>();
        for (NewGradRecruitment season : seasons) {
            seasonIds.add(season.getId());
        }
        for (NewGradInterviewerSchedule m : memberRepository.findAll()) {
            if (seasonIds.contains(m.getRecruitmentId())) {
                memberRepository.delete(m);
            }
        }
        for (NewGradInterviewerGroup g : groupRepository.findAll()) {
            if (seasonIds.contains(g.getRecruitmentId())) {
                groupRepository.delete(g);
            }
        }
        seasonRepository.deleteAllById(seasonIds);
    }

    @Test
    void experiencedTakesLatestStartOfLiveSchedulesPerInterviewer() {
        LocalDate today = Times.today();
        expMember(expSchedule(today.plusDays(2), false), WHO, false);
        expMember(expSchedule(today.plusDays(9), false), WHO, false); // 가장 늦은 날
        expMember(expSchedule(today.plusDays(30), true), WHO, false); // 지운 일정은 세지 않는다
        expMember(expSchedule(today.plusDays(40), false), WHO, true); // 지운 면접위원 줄은 세지 않는다
        expMember(expSchedule(today.plusDays(1), false), OTHER, false);

        Map<String, LocalDate> read = read(Track.EXPERIENCED);
        assertThat(read.get(WHO)).isEqualTo(today.plusDays(9));
        assertThat(read.get(OTHER)).isEqualTo(today.plusDays(1));
        assertThat(read).isEqualTo(experiencedByOldWay());
    }

    @Test
    void newGradTakesLatestDatedGroupOfOpenSeasonsPerInterviewer() {
        LocalDate today = Times.today();
        String open = season("권한근거 진행", NewGradRecruitment.OPEN, false);
        String closed = season("권한근거 마감", NewGradRecruitment.CLOSED, false);
        String deleted = season("권한근거 지움", NewGradRecruitment.OPEN, true);
        member(group(open, "JOB", "Q1", today.plusDays(3), false), WHO, false);
        member(group(open, "PERSONALITY", "Q2", today.plusDays(6), false), WHO, false); // 가장 늦은 날(다른 면접 종류)
        member(group(open, "JOB", "Q3", null, false), WHO, false); // 날짜가 없는 조는 세지 않는다
        member(group(open, "JOB", "Q4", today.plusDays(20), true), WHO, false); // 지운 조
        member(group(open, "JOB", "Q5", today.plusDays(25), false), WHO, true); // 지운 면접위원 줄
        member(group(closed, "JOB", "Q6", today.plusDays(50), false), WHO, false); // 마감한 시즌
        member(group(deleted, "JOB", "Q7", today.plusDays(60), false), WHO, false); // 지운 시즌
        member(group(closed, "JOB", "Q8", today.plusDays(4), false), OTHER, false); // 마감한 시즌에만 있는 사람은 나오지 않는다

        Map<String, LocalDate> read = read(Track.NEW_GRAD);
        assertThat(read.get(WHO)).isEqualTo(today.plusDays(6));
        assertThat(read).doesNotContainKey(OTHER);
        assertThat(read).isEqualTo(newGradByOldWay());
    }

    // ---- 매퍼로 읽은 것 ----

    private Map<String, LocalDate> read(Track track) {
        Map<String, LocalDate> out = new HashMap<String, LocalDate>();
        for (GrantSource source : sources) {
            for (GrantSource.LastInterview row : source.lastInterviews()) {
                if (row.getTrack() == track) {
                    assertThat(out).as("사번마다 한 줄").doesNotContainKey(row.getEmployeeNo());
                    out.put(row.getEmployeeNo(), row.getLastDate());
                }
            }
        }
        return out;
    }

    // ---- 전의 방식: 표를 통째로 읽어 묶는다 ----

    private Map<String, LocalDate> experiencedByOldWay() {
        Map<String, LocalDate> dateOf = new HashMap<String, LocalDate>();
        for (ExpInterviewSchedule s : expScheduleRepository.findByDeletedFalseOrderByScheduleNumberAsc()) {
            if (s.getStartAt() != null) {
                dateOf.put(s.getInterviewId(), s.getStartAt().toLocalDate());
            }
        }
        Map<String, LocalDate> last = new HashMap<String, LocalDate>();
        for (ExpInterviewScheduleInterviewer m : expMemberRepository.findByDeletedFalseOrderByInterviewIdAscUserIdAsc()) {
            keepLater(last, m.getUserId(), dateOf.get(m.getInterviewId()));
        }
        return last;
    }

    private Map<String, LocalDate> newGradByOldWay() {
        List<String> open = new ArrayList<String>();
        for (NewGradRecruitment season : seasonRepository.findByDeletedFalse()) {
            if (!season.isClosed()) {
                open.add(season.getId());
            }
        }
        Map<String, LocalDate> dateOf = new HashMap<String, LocalDate>();
        for (NewGradInterviewerGroup g : groupRepository.findByRecruitmentIdInAndDeletedFalse(open)) {
            if (g.getInterviewAt() != null) {
                dateOf.put(g.getRecruitmentId() + ":" + g.getInterviewKindCode() + ":" + g.getGroupCode(), g.getInterviewAt().toLocalDate());
            }
        }
        Map<String, LocalDate> last = new HashMap<String, LocalDate>();
        for (NewGradInterviewerSchedule m : memberRepository.findByRecruitmentIdInAndDeletedFalse(open)) {
            keepLater(last, m.getUserId(), dateOf.get(m.getRecruitmentId() + ":" + m.getInterviewKindCode() + ":" + m.getGroupCode()));
        }
        return last;
    }

    private static void keepLater(Map<String, LocalDate> last, String employeeNo, LocalDate date) {
        if (date != null && (last.get(employeeNo) == null || date.isAfter(last.get(employeeNo)))) {
            last.put(employeeNo, date);
        }
    }

    // ---- 견본 줄 ----

    private String expSchedule(LocalDate date, boolean deleted) {
        ExpInterviewSchedule s = new ExpInterviewSchedule();
        s.setScheduleNumber("GQ-" + System.nanoTime());
        s.setApplicantNumber("GQ-NONE");
        s.setInterviewKindCode("JOB");
        s.setStartAt(date.atTime(10, 0));
        s.setMatchStatus(ExpInterviewSchedule.NO_APPLICANT);
        s.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            s.remove(AuditedRow.SYSTEM, Times.now());
        }
        String id = expScheduleRepository.save(s).getInterviewId();
        expSchedules.add(id);
        return id;
    }

    private void expMember(String interviewId, String employeeNo, boolean deleted) {
        ExpInterviewScheduleInterviewer m = new ExpInterviewScheduleInterviewer();
        m.setInterviewId(interviewId);
        m.setUserId(employeeNo);
        m.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            m.remove(AuditedRow.SYSTEM, Times.now());
        }
        m.setFresh(true);
        expMemberRepository.save(m);
    }

    private String season(String name, String status, boolean deleted) {
        NewGradRecruitment r = new NewGradRecruitment();
        r.setName(name + (System.nanoTime() % 100000L));
        r.setStatus(status);
        if (NewGradRecruitment.CLOSED.equals(status)) {
            r.setInterviewEndDate(Times.today());
        }
        r.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            r.remove(AuditedRow.SYSTEM, Times.now());
        }
        r = seasonRepository.save(r);
        seasons.add(r);
        return r.getId();
    }

    private NewGradInterviewerGroup group(String seasonId, String kind, String code, LocalDate date, boolean deleted) {
        NewGradInterviewerGroup g = new NewGradInterviewerGroup();
        g.setRecruitmentId(seasonId);
        g.setInterviewKindCode(kind);
        g.setGroupCode(code);
        g.setInterviewAt(date == null ? null : date.atStartOfDay());
        g.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            g.remove(AuditedRow.SYSTEM, Times.now());
        }
        g.setFresh(true);
        return groupRepository.save(g);
    }

    private void member(NewGradInterviewerGroup group, String employeeNo, boolean deleted) {
        NewGradInterviewerSchedule m = new NewGradInterviewerSchedule();
        m.setRecruitmentId(group.getRecruitmentId());
        m.setInterviewKindCode(group.getInterviewKindCode());
        m.setGroupCode(group.getGroupCode());
        m.setUserId(employeeNo);
        m.stamp(AuditedRow.SYSTEM, Times.now());
        if (deleted) {
            m.remove(AuditedRow.SYSTEM, Times.now());
        }
        m.setFresh(true);
        memberRepository.save(m);
    }
}
