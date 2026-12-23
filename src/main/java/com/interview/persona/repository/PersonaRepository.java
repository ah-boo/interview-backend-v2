package com.interview.persona.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.persona.entity.Persona;

public interface PersonaRepository extends JpaRepository<Persona, String> {

    /** 지우지 않은 것 전체, 만든 순서(등록일, 같으면 ID). */
    List<Persona> findByDeletedFalseOrderByCreatedAtAscIdAsc();

    /** 지우지 않은 것 가운데 이 이름인 것. */
    List<Persona> findByNameAndDeletedFalse(String name);

    /** 지우지 않은 것의 수. */
    long countByDeletedFalse();

    /** 사용 중인(지우지 않고 켠) 페르소나 수. 다섯까지다(API 명세 2.12). */
    long countByDeletedFalseAndEnabledTrue();
}
