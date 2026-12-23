package com.interview.newgrad.generation.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.newgrad.generation.entity.NewGradRegenPlan;
import com.interview.newgrad.generation.entity.NewGradRegenPlanKey;

/** 다시 만들기 예약(시즌 × 면접 종류마다 하나). 지우기는 줄을 실제로 지운다(같은 키로 다시 예약한다). */
public interface NewGradRegenPlanRepository extends JpaRepository<NewGradRegenPlan, NewGradRegenPlanKey> {

    List<NewGradRegenPlan> findByDeletedFalse();

    List<NewGradRegenPlan> findByRecruitmentIdAndDeletedFalse(String recruitmentId);
}
