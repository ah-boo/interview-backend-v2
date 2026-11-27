package com.interview.agentconfig;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.recruitment.Track;

public interface RecruitTypeRepository extends JpaRepository<RecruitType, Long> {

    Optional<RecruitType> findByTrackAndCode(Track track, String code);
}
