package com.interview.user;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 사내 USERS 읽기(HrUser). 쓰기는 로컬 견본(HrSampleSeed)만 한다. */
public interface HrUserRepository extends JpaRepository<HrUser, String> {

    /** 녹스아이디로 찾는다(우리 표의 사람 ID. 2026-12-18). 녹스아이디는 기본 키가 아니라 여러 줄일 수 있다. */
    List<HrUser> findByKnoxIdIgnoreCaseAndStatus(String knoxId, String status);

    /** knoxIds 는 Chunks.of 로 나눠 넘긴다(IN 목록 제한). */
    List<HrUser> findByKnoxIdInAndStatus(Collection<String> knoxIds, String status);

    long countByDepartmentCodeAndStatus(String departmentCode, String status);
}
