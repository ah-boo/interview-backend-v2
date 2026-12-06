package com.interview.code;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CodeGroupRepository extends JpaRepository<CodeGroup, String> {

    List<CodeGroup> findAllByOrderBySortOrderAscGroupCodeAsc();

    /** 지우지 않은 그룹 가운데 그 이름이 있는가(지운 그룹의 이름은 다시 쓸 수 있다). */
    boolean existsByNameAndDeletedFalse(String name);
}
