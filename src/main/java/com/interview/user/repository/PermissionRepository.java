package com.interview.user.repository;

import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.interview.user.entity.Permission;

public interface PermissionRepository extends JpaRepository<Permission, String> {

    /** 권한 줄을 잠근다(SELECT … FOR UPDATE). 관리자 권한을 바꾸는 일을 한 줄로 세울 때 쓴다(PermissionService.lockAdminChanges). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Permission> findWithLockByCode(String code);
}
