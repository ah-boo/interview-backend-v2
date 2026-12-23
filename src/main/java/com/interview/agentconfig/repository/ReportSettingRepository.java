package com.interview.agentconfig.repository;

import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.interview.agentconfig.entity.ReportSetting;

/** 리포트 작성 설정. 저장할 때는 그 줄을 잠가(SELECT … FOR UPDATE) 같은 에이전트의 리포트 작성을 두 사람이 동시에 저장하지 않게 한다. */
public interface ReportSettingRepository extends JpaRepository<ReportSetting, String> {

    List<ReportSetting> findByDeletedFalse();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ReportSetting> findWithLockByAgentId(String agentId);
}
