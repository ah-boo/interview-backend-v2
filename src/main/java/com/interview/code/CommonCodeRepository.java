package com.interview.code;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CommonCodeRepository extends JpaRepository<CommonCode, CommonCodeId> {

    List<CommonCode> findByGroupCodeOrderBySortOrderAscCodeAsc(String groupCode);

    List<CommonCode> findAllByOrderByGroupCodeAscSortOrderAscCodeAsc();
}
