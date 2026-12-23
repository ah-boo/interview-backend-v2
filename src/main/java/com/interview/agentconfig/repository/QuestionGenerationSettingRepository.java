package com.interview.agentconfig.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.QuestionGenerationSetting;

public interface QuestionGenerationSettingRepository extends JpaRepository<QuestionGenerationSetting, String> {

    List<QuestionGenerationSetting> findByDeletedFalse();
}
