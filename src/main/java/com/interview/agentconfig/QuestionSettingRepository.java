package com.interview.agentconfig;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionSettingRepository extends JpaRepository<QuestionSetting, Long> {

    Optional<QuestionSetting> findByInterviewKindId(Long interviewKindId);
}
