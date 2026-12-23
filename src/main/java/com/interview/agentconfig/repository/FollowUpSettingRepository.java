package com.interview.agentconfig.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.FollowUpSetting;

public interface FollowUpSettingRepository extends JpaRepository<FollowUpSetting, String> {

    List<FollowUpSetting> findByDeletedFalse();
}
