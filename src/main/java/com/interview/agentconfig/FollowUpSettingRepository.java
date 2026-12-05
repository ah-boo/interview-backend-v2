package com.interview.agentconfig;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FollowUpSettingRepository extends JpaRepository<FollowUpSetting, String> {

    List<FollowUpSetting> findByDeletedFalse();
}
