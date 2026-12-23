package com.interview.experienced.generation.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.generation.entity.ExpJobDescription;

public interface ExpJobDescriptionRepository extends JpaRepository<ExpJobDescription, String> {

    /** 코드 넷이 모두 같은 JD(지우지 않은 것). 수정일이 늦은 것부터(같으면 JD ID 가 큰 것부터). */
    List<ExpJobDescription> findByDepartmentCodeAndLargeJobCodeAndMiddleJobCodeAndSmallJobCodeAndDeletedFalseOrderByUpdatedAtDescIdDesc(
            String departmentCode, String largeJobCode, String middleJobCode, String smallJobCode);
}
