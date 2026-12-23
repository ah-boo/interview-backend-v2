package com.interview.user.service;

import java.util.ArrayList;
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
import org.springframework.transaction.annotation.Transactional;

import com.interview.user.entity.HrDepartment;
import com.interview.user.entity.HrUser;
import com.interview.user.repository.HrDepartmentRepository;
import com.interview.user.repository.HrUserRepository;

import lombok.RequiredArgsConstructor;

/**
 * local(테스트 포함) + app.hr.mode=db: H2 의 사내 흉내 표 USERS · DEPARTMENT(로컬은 DEV_ 접두사)에 지어낸 견본을 넣는다(2026-12-18).
 * 표가 비었을 때만 넣는다(파일 DB 를 다시 띄워도 겹치지 않는다. 견본 파일을 고쳤으면 로컬 DB 의 두 표를 비우고 다시 띄운다).
 * 견본은 resources/people/sample-departments.tsv · sample-people.tsv(첫 줄이 사내 칸 이름). 사람 정보가 필요한 다른 초기화보다 먼저 돈다.
 * 사내(dev · prod)에서는 돌지 않는다: 사내 표에는 우리가 쓰지 않는다.
 */
@Component
@Profile("local")
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "db")
@Order(1)
@RequiredArgsConstructor
public class HrSampleSeed implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HrSampleSeed.class);

    public static final String DEPARTMENTS = "people/sample-departments.tsv";
    public static final String PEOPLE = "people/sample-people.tsv";

    private final HrDepartmentRepository departments;
    private final HrUserRepository users;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (departments.count() == 0) {
            List<HrDepartment> rows = new ArrayList<HrDepartment>();
            for (Map<String, String> r : FakePersonDirectory.read(DEPARTMENTS)) {
                rows.add(department(r));
            }
            departments.saveAll(rows);
            log.info("견본 부서 {}곳을 넣었습니다({}).", rows.size(), DEPARTMENTS);
        }
        if (users.count() == 0) {
            List<HrUser> rows = new ArrayList<HrUser>();
            for (Map<String, String> r : FakePersonDirectory.read(PEOPLE)) {
                rows.add(user(r));
            }
            users.saveAll(rows);
            log.info("견본 사람 {}명을 넣었습니다({}).", rows.size(), PEOPLE);
        }
    }

    static HrDepartment department(Map<String, String> r) {
        HrDepartment d = new HrDepartment();
        d.setDepartmentCode(value(r, "DEPT_CODE"));
        d.setCompanyCode(value(r, "COMPANY_CODE"));
        d.setCompanyName(value(r, "COMPANY_NAME"));
        d.setSortKey(value(r, "DEPT_BLD_NO"));
        d.setFullPath(value(r, "DEPT_FULL_PATH"));
        d.setDepartmentName(value(r, "DEPT_NAME"));
        d.setDivisionCode(value(r, "DIV_CD"));
        d.setKnoxDepartmentCode(value(r, "KNOX_DEPT_CODE"));
        d.setHasLowerDepartments(value(r, "LR_DEPT_EXST_YN"));
        d.setManagerEmployeeNo(value(r, "MANAGER_EMP_NO"));
        d.setManagerKnoxId(value(r, "MANAGER_KNOX_ID"));
        d.setManagerName(value(r, "MANAGER_NAME"));
        d.setUpperDepartmentId(value(r, "UPPER_DEPT_ID"));
        d.setUpperDepartmentName(value(r, "UPPER_DEPT_NAME"));
        return d;
    }

    static HrUser user(Map<String, String> r) {
        HrUser u = new HrUser();
        u.setEmployeeNo(value(r, "EMP_NO"));
        u.setUserId(value(r, "USER_ID"));
        u.setCareerLevel(value(r, "CAREER_LEVEL"));
        u.setCareerLevelName(value(r, "CAREER_LEVEL_NAME"));
        u.setDepartmentCode(value(r, "DEPT_CODE"));
        u.setDepartmentName(value(r, "DEPT_NAME"));
        u.setEmail(value(r, "EMAIL"));
        u.setJobCode(value(r, "JOB_CODE"));
        u.setJobName(value(r, "JOB_NAME"));
        u.setKnoxId(value(r, "KNOX_ID"));
        u.setName(value(r, "NAME"));
        u.setResponsibility(value(r, "RESPONSIBILITY"));
        u.setStatus(value(r, "STATUS"));
        u.setSubDepartmentCode(value(r, "SUB_DEPT_CODE"));
        u.setSubDepartmentName(value(r, "SUB_DEPT_NAME"));
        return u;
    }

    /** 칸 이름이 견본 파일에 없으면 멈춘다(칸 이름이 바뀌었는데 파일을 고치지 않은 것). 빈 칸은 NULL. */
    private static String value(Map<String, String> r, String column) {
        if (!r.containsKey(column)) {
            throw new IllegalStateException("견본 파일에 칸이 없습니다: " + column);
        }
        String v = r.get(column);
        return v.isEmpty() ? null : v;
    }
}
