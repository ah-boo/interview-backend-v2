package com.interview.experienced;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpSyncLogRepository extends JpaRepository<ExpSyncLog, Long> {

    Optional<ExpSyncLog> findFirstByOrderByIdDesc();
}
