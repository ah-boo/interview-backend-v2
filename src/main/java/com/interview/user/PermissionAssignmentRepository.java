package com.interview.user;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionAssignmentRepository extends JpaRepository<PermissionAssignment, String> {

    List<PermissionAssignment> findByPermissionCodeAndDepartmentCodeIsNotNull(String permissionCode);

    List<PermissionAssignment> findByPermissionCodeAndEmployeeNumberIsNotNull(String permissionCode);

    /** 그 사람에게 준 줄(부서 줄은 빼고). */
    List<PermissionAssignment> findByEmployeeNumber(String employeeNumber);

    /** 끝난 줄(끝이 비지 않았고 끝 ≤ at). */
    List<PermissionAssignment> findByEndAtLessThanEqual(LocalDateTime at);
}
