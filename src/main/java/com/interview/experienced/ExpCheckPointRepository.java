package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpCheckPointRepository extends JpaRepository<ExpCheckPoint, String> {

    List<ExpCheckPoint> findByIdInAndDeletedFalse(Collection<String> ids);

    List<ExpCheckPoint> findByKindReportIdInAndDeletedFalse(Collection<String> kindReportIds);
}
