package com.interview.agentconfig;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FollowUpSettingRepository extends JpaRepository<FollowUpSetting, Long> {

    Optional<FollowUpSetting> findByInterviewKindId(Long interviewKindId);
}
