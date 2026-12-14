package com.interview.persona;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonaRepository extends JpaRepository<Persona, String> {

    /** 지우지 않은 것 전체, 만든 순서(등록일, 같으면 ID). */
    List<Persona> findByDeletedFalseOrderByCreatedAtAscIdAsc();

    /** 지우지 않은 것 가운데 이 이름인 것. */
    List<Persona> findByNameAndDeletedFalse(String name);

    /** 지우지 않은 것의 수. */
    long countByDeletedFalse();
}
