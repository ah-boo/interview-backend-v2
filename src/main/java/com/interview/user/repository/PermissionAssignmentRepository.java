package com.interview.user.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.user.entity.PermissionAssignment;

public interface PermissionAssignmentRepository extends JpaRepository<PermissionAssignment, String> {

    List<PermissionAssignment> findByPermissionCodeAndDepartmentCodeIsNotNull(String permissionCode);

    List<PermissionAssignment> findByPermissionCodeAndUserIdIsNotNull(String permissionCode);

    /** 그 사람에게 준 줄(부서 줄은 빼고). */
    List<PermissionAssignment> findByUserId(String userId);

    /** 끝난 줄(끝이 비지 않았고 끝 ≤ at). */
    List<PermissionAssignment> findByEndAtLessThanEqual(LocalDateTime at);
}
