package com.interview.user.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.user.entity.HrUser;

/** 사내 USERS 읽기(HrUser). 쓰기는 로컬 견본(HrSampleSeed)만 한다. */
public interface HrUserRepository extends JpaRepository<HrUser, String> {

    /** 녹스아이디로 찾는다(우리 표의 사람 ID. 2026-12-18). 녹스아이디는 기본 키가 아니라 여러 줄일 수 있다. */
    List<HrUser> findByKnoxIdIgnoreCaseAndStatusIn(String knoxId, Collection<String> statuses);

    /** knoxIds 는 Chunks.of 로 나눠 넘긴다(IN 목록 제한). */
    List<HrUser> findByKnoxIdInAndStatusIn(Collection<String> knoxIds, Collection<String> statuses);

    /** 대소문자를 가리지 않고 여럿을 한 번에 찾는다(밖에서 받은 ID 를 USERS 의 값으로 바꿀 때. 2026-12-19). upperIds 는 대문자로 바꾼 값이고 Chunks.of 로 나눠 넘긴다. */
    @Query("select u from HrUser u where upper(u.knoxId) in :upperIds and u.status in :statuses")
    List<HrUser> findByUpperKnoxIdIn(@Param("upperIds") Collection<String> upperIds, @Param("statuses") Collection<String> statuses);

    long countByDepartmentCodeAndStatusIn(String departmentCode, Collection<String> statuses);

    /** 그 부서 사람들의 녹스아이디(빈 것은 뺀다). 부서에 로그인할 수 있는 사람이 있는지 볼 때 쓴다. */
    @Query("select u.knoxId from HrUser u where u.departmentCode = :code and u.status in :statuses and u.knoxId is not null")
    List<String> findKnoxIdsByDepartment(@Param("code") String code, @Param("statuses") Collection<String> statuses);
}
