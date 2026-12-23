package com.interview.agentconfig.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.ReportItem;

public interface ReportItemRepository extends JpaRepository<ReportItem, String> {

    /** 한 에이전트의 리포트 항목, 순서대로. */
    List<ReportItem> findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(String agentId);

    List<ReportItem> findByDeletedFalse();
}
