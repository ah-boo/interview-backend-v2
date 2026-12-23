package com.interview.newgrad.season.repository;

import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.newgrad.season.entity.NewGradRecruitment;

public interface NewGradRecruitmentRepository extends JpaRepository<NewGradRecruitment, String> {

    Optional<NewGradRecruitment> findByIdAndDeletedFalse(String id);

    List<NewGradRecruitment> findByDeletedFalse();

    List<NewGradRecruitment> findByNameAndDeletedFalse(String name);

    /** 시즌 줄을 잠그고 읽는다(트랜잭션이 끝날 때까지 같은 시즌의 일정을 고치는 다른 요청은 기다린다). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from NewGradRecruitment r where r.id = :id")
    Optional<NewGradRecruitment> lockById(@Param("id") String id);
}
