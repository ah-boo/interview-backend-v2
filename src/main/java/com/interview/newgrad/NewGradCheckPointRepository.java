package com.interview.newgrad;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradCheckPointRepository extends JpaRepository<NewGradCheckPoint, String> {

    List<NewGradCheckPoint> findByIdInAndDeletedFalse(Collection<String> ids);

    List<NewGradCheckPoint> findByKindReportIdInAndDeletedFalse(Collection<String> kindReportIds);
}
