package com.interview.newgrad.common.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.interview.agentconfig.entity.AuditedRow;
import com.interview.common.Times;
import com.interview.common.json.Json;
import com.interview.newgrad.applicant.service.NewGradApplicantService;
import com.interview.newgrad.schedule.service.NewGradScheduleService;
import com.interview.newgrad.season.service.NewGradSeasons;

import lombok.RequiredArgsConstructor;

/**
 * local 에서 관리자 > 신입 화면이 바로 보이도록 지어낸 견본을 넣는다(app.new-grad.seed.enabled=true 일 때, 올린 파일이 하나도 없을 때만).
 * 지원자 정보 8종과 면접 일정 2종을 파일을 올린 것과 같은 모양으로 넣는다. 이름 · 학교 · 회사는 모두 지어낸 것이다.
 * 면접일은 지난 평일 · 오늘 · 다음 평일들이라, 지난 조(고칠 수 없음)와 오늘의 조(질문 잠김)를 함께 볼 수 있다.
 * 사용자 시드(seed.LocalSeedRunner, 순서 10)와 멈춘 추출 정리(experienced.attachment.service.ExpExtractRecovery, 순서 105) 뒤에 돈다.
 * 정리보다 먼저 돌면 방금 접수한 질문 만들기가 "서버가 다시 시작되어 중단된 작업"으로 실패 처리된다.
 */
@Component
@Profile("local")
@ConditionalOnProperty(prefix = "app.new-grad.seed", name = "enabled", havingValue = "true")
@Order(110)
@RequiredArgsConstructor
public class NewGradSeed implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(NewGradSeed.class);
    private static final String BY = "견본";
    private static final int PER_GROUP = 5;
    private static final int GROUPS_PER_DAY = 2;
    private static final int MEMBERS_PER_GROUP = 3;

    private static final String[] SURNAMES = { "김", "이", "박", "최", "정", "강", "조", "윤", "장", "임" };
    private static final String[] GIVEN = { "민준", "서연", "도현", "지우", "하은", "시우", "수아", "예준", "지호", "채원", "주원", "다은" };
    /** [그룹직군, 지원직군, 전공계열, 전공명] */
    private static final String[][] JOBS = { { "연구개발직", "회로설계", "전기전자", "전자공학" }, { "연구개발직", "소프트웨어개발", "전산/컴퓨터", "컴퓨터공학" },
            { "연구개발직", "반도체공정설계", "재료/금속", "신소재공학" }, { "설비/제조직", "설비기술", "기계", "기계공학" },
            { "설비/제조직", "품질·신뢰성", "산업공학", "산업공학" } };
    private static final String[] DIVISIONS = { "가상사업부", "견본사업부", "예시연구소" };
    private static final String[] SCHOOLS = { "한빛대학교", "새솔대학교", "가람대학교", "누리대학교" };
    /**
     * 견본 지원자의 채용차수(2026-12-21: 유형은 지원자마다 채용차수로 정한다. 짝은 newgrad-columns.yml 의 round-types 예시 값).
     * 열 명 가운데 여섯은 공채(1 ~ 3), 하나씩 인턴(5) · 장학생(8), 짝이 없는 차수(12) 하나와 빈 칸 하나(둘 다 공채로 본다).
     */
    private static final String[] ROUNDS = { "1", "1", "2", "1", "3", "12", "2", "5", "8", "" };
    /** 견본 면접위원: [사람 ID, 이름, 부서, 녹스아이디]. 사람 ID 가 녹스아이디라 둘이 같다(2026-12-18). 사람 정보 견본(people/sample-people.tsv)의 KNOX_ID 와 같은 값이다. 앞의 다섯은 사용자 시드의 면접위원과 같은 사번이다. */
    private static final String[][] MEMBERS = { { "E1002", "박준호", "SW개발1팀", "E1002" }, { "E1003", "이하린", "HW설계팀", "E1003" },
            { "E1004", "최민재", "AI연구소", "E1004" }, { "E1005", "정유진", "경영지원팀", "E1005" }, { "E1006", "한지후", "플랫폼개발팀", "E1006" },
            { "E2001", "오태윤", "공정개발팀", "E2001" }, { "E2002", "문서하", "회로설계팀", "E2002" }, { "E2003", "배도윤", "품질보증팀", "E2003" },
            { "E2004", "신하람", "설비기술팀", "E2004" } };

    private final NewGradStore store;
    private final NewGradSeasons seasons;
    private final NewGradScheduleService scheduleService;
    private final NewGradApplicantService applicantService;
    private final NewGradProperties props;
    private final PlatformTransactionManager transactionManager;

    @Override
    public void run(ApplicationArguments args) {
        new TransactionTemplate(transactionManager).execute(status -> {
            if (store.anyFile()) {
                return null;
            }
            int submitted = seed();
            log.info("신입 견본(지원자 {}명, 면접 일정)을 넣었습니다. 질문 만들기 {}건을 접수했습니다.", props.getSeed().getApplicants(), submitted);
            return null;
        });
    }

    private int seed() {
        int count = Math.max(PER_GROUP, props.getSeed().getApplicants());
        List<ObjectNode> applicant = new ArrayList<ObjectNode>();
        List<ObjectNode> education = new ArrayList<ObjectNode>();
        List<ObjectNode> course = new ArrayList<ObjectNode>();
        List<ObjectNode> certificate = new ArrayList<ObjectNode>();
        List<ObjectNode> award = new ArrayList<ObjectNode>();
        List<ObjectNode> activity = new ArrayList<ObjectNode>();
        List<ObjectNode> career = new ArrayList<ObjectNode>();
        List<ObjectNode> essay = new ArrayList<ObjectNode>();
        List<ObjectNode> scheduleApplicant = new ArrayList<ObjectNode>();
        List<ObjectNode> scheduleMember = new ArrayList<ObjectNode>();
        int perDay = PER_GROUP * GROUPS_PER_DAY;
        int days = (count + perDay - 1) / perDay;
        for (int i = 0; i < count; i++) {
            String no = String.format("NG-2026-%04d", i + 1);
            String[] job = JOBS[(i * 3) % JOBS.length];
            boolean master = i % 5 == 3;
            String name = SURNAMES[i % SURNAMES.length] + GIVEN[(i * 5 + i / SURNAMES.length) % GIVEN.length];
            String school = SCHOOLS[(i * 3) % SCHOOLS.length];
            double gpa = 3.2 + ((i * 37) % 120) / 100.0;

            ObjectNode a = Json.object();
            a.put("applicant_no", no);
            a.put("name", name);
            a.put("apply_division", DIVISIONS[i % DIVISIONS.length]);
            a.put("job_group", job[0]);
            a.put("job_category", job[1]);
            a.put("major_field", job[2]);
            a.put("hobby_skill", new String[] { "등산, 사진", "러닝, 독서", "기타 연주" }[i % 3]);
            a.put("respected_person", new String[] { "지도교수", "동아리 선배" }[i % 2]);
            a.put("respected_reason", "끝까지 원인을 찾는 태도를 배웠습니다.");
            a.put("test_type", "직무적성검사");
            a.put("final_education", master ? "석사" : "학사");
            a.put("apply_education", master ? "석사" : "학사");
            a.put("graduation_status", "졸업예정");
            a.put("main_activities", new String[] { "캡스톤 디자인 팀장", "학부 연구생", "교내 프로그래밍 동아리 운영" }[i % 3]);
            a.put("recruitment_round", ROUNDS[i % ROUNDS.length]);
            // 병역(2026-12-15 부터 저장한다. 화면 · AI 로 가는 줄에는 없다)
            a.put("military_status", i % 2 == 0 ? "군필" : "비대상");
            if (i % 2 == 0) {
                a.put("military_branch", "육군");
                a.put("discharge_type", "만기전역");
                a.put("enlist_date", "2019-03-04");
                a.put("discharge_date", "2020-09-03");
            }
            applicant.add(a);

            ObjectNode e = Json.object();
            e.put("applicant_no", no);
            e.put("seq", 1);
            e.put("edu_level", "학사");
            e.put("admission_ym", (2019 + i % 3) + "-03");
            e.put("graduation_ym", master ? (2023 + i % 3) + "-02" : "2027-02");
            e.put("graduation_status", master ? "졸업" : "졸업예정");
            e.put("school_name", school);
            e.put("is_apply_education", master ? "N" : "Y");
            e.put("major_field", job[2]);
            e.put("major_name", job[3]);
            e.put("college_name", "공과대학");
            e.put("gpa_max", 4.5);
            e.put("gpa_earned", Math.round(gpa * 100) / 100.0);
            e.put("gpa_converted", Math.round(gpa * 100) / 100.0);
            e.put("academic_note", i % 11 == 6 ? "2학년 2학기 휴학 뒤 복학" : "");
            education.add(e);
            if (master) {
                ObjectNode m = Json.object();
                m.put("applicant_no", no);
                m.put("seq", 2);
                m.put("edu_level", "석사");
                m.put("admission_ym", (2023 + i % 3) + "-03");
                m.put("graduation_ym", "2027-02");
                m.put("graduation_status", "졸업예정");
                m.put("school_name", school);
                m.put("is_apply_education", "Y");
                m.put("major_field", job[2]);
                m.put("major_name", job[3]);
                m.put("college_name", "공과대학");
                m.put("gpa_max", 4.5);
                m.put("gpa_earned", 4.3);
                m.put("gpa_converted", 4.3);
                m.put("grad_detail_major", new String[] { "아날로그 회로 설계", "박막 증착 공정", "분산 시스템" }[i % 3]);
                m.put("grad_thesis_title", new String[] { "저전력 변환기의 오프셋 보정 기법", "증착 공정의 균일도 개선 연구", "스트림 집계 구조" }[i % 3]);
                education.add(m);
            }
            String[] courses = { "전공기초", "전공심화", "설계실습" };
            for (int n = 0; n < courses.length; n++) {
                ObjectNode c = Json.object();
                c.put("applicant_no", no);
                c.put("grade_year", 2 + n);
                c.put("course_year", 2021 + n);
                c.put("semester", n % 2 == 0 ? "1학기" : "2학기");
                c.put("course_type", n == 2 ? "전공선택" : "전공필수");
                c.put("course_name", job[3] + " " + courses[n]);
                c.put("credit", 3);
                c.put("grade", new String[] { "A+", "A0", "B+" }[(i + n) % 3]);
                c.put("school_name", school);
                c.put("major_field", job[2]);
                c.put("major_name", job[3]);
                course.add(c);
            }
            ObjectNode cert = Json.object();
            cert.put("applicant_no", no);
            cert.put("category", "어학");
            cert.put("cert_name", "영어 말하기 시험");
            cert.put("cert_grade", new String[] { "IH", "AL", "IM" }[i % 3]);
            cert.put("acquired_date", "2026-05-10");
            certificate.add(cert);
            if (i % 3 != 2) {
                ObjectNode w = Json.object();
                w.put("applicant_no", no);
                w.put("seq", 1);
                w.put("award_type", "교내");
                w.put("award_ym", "2025-12");
                w.put("award_name", new String[] { "캡스톤디자인 경진대회 우수상", "학부 연구 발표회 장려상" }[i % 2]);
                w.put("award_org", school);
                w.put("award_detail", "팀 프로젝트 결과물로 수상했습니다.");
                award.add(w);
            }
            ObjectNode act = Json.object();
            act.put("applicant_no", no);
            act.put("seq", 1);
            act.put("category", "교내");
            act.put("activity_type", new String[] { "동아리", "프로젝트", "연구" }[i % 3]);
            act.put("start_ym", "2024-03");
            act.put("end_ym", "2025-12");
            act.put("activity_name", new String[] { "프로그래밍 동아리", "캡스톤 디자인 프로젝트", "학부 연구생" }[i % 3]);
            act.put("activity_detail", new String[] { "동아리 회장을 맡아 주간 스터디를 운영했습니다.", "4인 팀의 팀장으로 설계와 일정 관리를 맡았습니다.",
                    "연구실 과제에서 측정 자동화 스크립트를 만들었습니다." }[i % 3]);
            activity.add(act);
            if (i % 3 == 0) {
                ObjectNode c = Json.object();
                c.put("applicant_no", no);
                c.put("seq", 1);
                c.put("company_name", new String[] { "가상테크", "샘플소프트", "예시전자" }[i % 3]);
                c.put("department", new String[] { "공정개발팀", "회로설계팀", "플랫폼개발팀" }[i % 3]);
                c.put("position", "인턴");
                c.put("job_duty", job[1]);
                c.put("is_intern", "Y");
                c.put("career_detail", "8주 동안 측정 데이터 정리와 자동화 도구 개선을 맡았습니다.");
                career.add(c);
            }
            ObjectNode es = Json.object();
            es.put("applicant_no", no);
            es.put("essay_topic1", "지원 동기와 입사 후 포부");
            es.put("essay1", job[1] + " 직무에서 전공에서 배운 것을 실제 제품에 적용해 보고 싶어 지원했습니다.");
            es.put("essay_topic2", "성장 과정에서 가장 큰 영향을 준 경험");
            es.put("essay2", "팀 프로젝트에서 일정이 크게 밀렸을 때 범위를 줄이고 역할을 다시 나눠 마무리한 경험이 있습니다.");
            essay.add(es);

            // 일정: 하루에 조 둘, 조마다 다섯 명. 첫날은 지난 평일, 둘째 날은 오늘, 그 뒤는 다음 평일들
            int day = i / perDay;
            int r = i % perDay;
            String group = (char) ('A' + day) + String.valueOf(r / PER_GROUP + 1);
            ObjectNode sa = Json.object();
            sa.put("no", i + 1);
            sa.put("name", name);
            sa.put("applicant_no", no);
            sa.put("division", DIVISIONS[i % DIVISIONS.length]);
            sa.put("job_category", job[1]);
            sa.put("major_field", job[2]);
            sa.put("group_code", group);
            sa.put("order_no", r % PER_GROUP + 1);
            sa.put("interview_date", dayOf(day).toString());
            sa.put("half", r % PER_GROUP < 3 ? "오전" : "오후");
            scheduleApplicant.add(sa);
        }
        for (int day = 0; day < days; day++) {
            for (int g = 0; g < GROUPS_PER_DAY; g++) {
                String group = (char) ('A' + day) + String.valueOf(g + 1);
                for (int k = 0; k < MEMBERS_PER_GROUP; k++) {
                    // 하루에 한 사람은 한 조에만 든다
                    String[] m = MEMBERS[(g * MEMBERS_PER_GROUP + k + day * 2) % MEMBERS.length];
                    ObjectNode row = Json.object();
                    row.put("no", scheduleMember.size() + 1);
                    row.put("group_code", group);
                    row.put("member_no", k + 1);
                    row.put("member_id", group + "-" + (k + 1));
                    row.put("category", "");
                    row.put("employee_no", m[0]);
                    row.put("name", m[1]);
                    row.put("company", props.getDefaultCompany());
                    row.put("department", m[2]);
                    row.put("last_logout", "");
                    row.put("closed", "N");
                    row.put("knox_id", m[3]);
                    scheduleMember.add(row);
                }
            }
        }
        // 지원자 정보와 일정은 기본 채용 시즌의 새 표에 넣는다(등록아이디 SYSTEM)
        String recruitmentId = seasons.ensureDefault().getId();
        LocalDateTime now = Times.now();
        store.replaceRows(recruitmentId, NewGradKinds.APPLICANT, null, applicant, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.EDUCATION, null, education, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.COURSE, null, course, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.CERTIFICATE, null, certificate, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.AWARD, null, award, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.ACTIVITY, null, activity, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.CAREER, null, career, null, AuditedRow.SYSTEM, now);
        store.replaceRows(recruitmentId, NewGradKinds.ESSAY, null, essay, null, AuditedRow.SYSTEM, now);
        seasons.uploaded(recruitmentId, true, AuditedRow.SYSTEM, now);
        // 일정은 임원면접의 것으로 넣는다(기술면접의 일정은 비워 둔다: 면접위원 화면 · 질문 만들기는 아직 면접 종류를 가리지 않는다)
        scheduleService.replaceKind(recruitmentId, NewGradKinds.DEFAULT_INTERVIEW_KIND, scheduleApplicant, scheduleMember, null, AuditedRow.SYSTEM, now);

        NewGradStore.Snapshot data = store.snapshot();
        return props.getSeed().isGenerate() ? applicantService.generateMissing(data, true) : 0;
    }

    /** n 번째 면접일: 0 = 지난 평일, 1 = 오늘, 2 이상 = 그 뒤의 평일들. */
    private static LocalDate dayOf(int n) {
        LocalDate today = Times.today();
        if (n == 1) {
            return today;
        }
        LocalDate d = today;
        int left = n == 0 ? 1 : n - 1;
        int step = n == 0 ? -1 : 1;
        while (left > 0) {
            d = d.plusDays(step);
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                left--;
            }
        }
        return d;
    }
}
