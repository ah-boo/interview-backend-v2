package com.interview.newgrad;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradRegenPlanRepository extends JpaRepository<NewGradRegenPlan, Long> {

    /** 예약은 많아야 한 줄이다. 혹시 여러 줄이면 가장 나중 것을 본다. */
    Optional<NewGradRegenPlan> findFirstByOrderByIdDesc();
}
