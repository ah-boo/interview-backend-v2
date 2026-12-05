package com.interview.memo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MyMemoRepository extends JpaRepository<MyMemo, Long> {

    Optional<MyMemo> findByInterviewIdAndUserId(Long interviewId, Long userId);

    java.util.List<MyMemo> findByInterviewId(Long interviewId);
}
