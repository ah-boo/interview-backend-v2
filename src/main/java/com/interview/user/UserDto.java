package com.interview.user;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;

@Getter
public class UserDto {

    private final Long id;
    private final String employeeNo;
    private final String name;
    private final String department;
    private final UserRole role;
    private final List<String> jobCodes;

    protected UserDto(UserAccount u) {
        this(u, u.getRole());
    }

    /** role: 실제 역할(개인 + 부서로 받은 관리자 권한을 합친 것. 2026-12-06). */
    protected UserDto(UserAccount u, UserRole role) {
        this.id = u.getId();
        this.employeeNo = u.getEmployeeNo();
        this.name = u.getName();
        this.department = u.getDepartment();
        this.role = role;
        this.jobCodes = new ArrayList<String>(u.getJobCodes());
    }

    public static UserDto from(UserAccount u) {
        return new UserDto(u);
    }
}
