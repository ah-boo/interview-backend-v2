package com.interview.agentconfig;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionGenerationSettingRepository extends JpaRepository<QuestionGenerationSetting, String> {

    List<QuestionGenerationSetting> findByDeletedFalse();
}
