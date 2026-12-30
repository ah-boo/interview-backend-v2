package com.interview.agentconfig.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.Prompt;

/** 프롬프트. 한 작업의 지우지 않은 줄을 새로 넣은 것부터 읽는다(ID 가 PMT + 날짜 + 순번이라 ID 의 역순이 넣은 순서의 역순이다). */
public interface PromptRepository extends JpaRepository<Prompt, String> {

    List<Prompt> findByTaskIdAndDeletedFalseOrderByIdDesc(String taskId);
}
