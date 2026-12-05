package com.interview.user;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionAssignmentRepository extends JpaRepository<PermissionAssignment, String> {

    java.util.List<PermissionAssignment> findByPermissionCodeAndDepartmentCodeIsNotNull(String permissionCode);
}
