package com.interview.agentconfig;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportItemRepository extends JpaRepository<ReportItem, Long> {

    List<ReportItem> findByReportSettingIdOrderBySortNoAscIdAsc(Long reportSettingId);
}
