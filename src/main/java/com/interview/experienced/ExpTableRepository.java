package com.interview.experienced;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpTableRepository extends JpaRepository<ExpTable, Long> {

    Optional<ExpTable> findByKind(String kind);
}
