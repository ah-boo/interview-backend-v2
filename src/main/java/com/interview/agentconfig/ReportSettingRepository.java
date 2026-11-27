package com.interview.agentconfig;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportSettingRepository extends JpaRepository<ReportSetting, Long> {

    Optional<ReportSetting> findByInterviewKindId(Long interviewKindId);
}
