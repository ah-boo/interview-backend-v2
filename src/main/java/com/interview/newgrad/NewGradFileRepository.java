package com.interview.newgrad;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradFileRepository extends JpaRepository<NewGradFile, Long> {

    Optional<NewGradFile> findByKind(String kind);
}
