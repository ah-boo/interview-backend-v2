package com.interview.newgrad;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradGroupMetaRepository extends JpaRepository<NewGradGroupMeta, Long> {

    Optional<NewGradGroupMeta> findByGroupCode(String groupCode);
}
