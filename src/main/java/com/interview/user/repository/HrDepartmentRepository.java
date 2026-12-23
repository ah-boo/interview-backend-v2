package com.interview.user.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.user.entity.HrDepartment;

/** 사내 DEPARTMENT 읽기(HrDepartment). 쓰기는 로컬 견본(HrSampleSeed)만 한다. */
public interface HrDepartmentRepository extends JpaRepository<HrDepartment, String> {

    /** 부서명 · 부서코드에 q 가 든 부서(대소문자 무시). q 는 소문자로 넘긴다. 부서정렬순서 · 부서코드 순. */
    @Query("select d from HrDepartment d where lower(d.departmentName) like concat('%', :q, '%') or lower(d.departmentCode) like concat('%', :q, '%')"
            + " order by d.sortKey, d.departmentCode")
    List<HrDepartment> search(@Param("q") String q, Pageable page);
}
