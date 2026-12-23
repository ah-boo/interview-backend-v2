package com.interview.newgrad;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradJobDescriptionRepository extends JpaRepository<NewGradJobDescription, String> {

    /** 지원부문 · 지원직군이 모두 같은 JD(지우지 않은 것). 수정일이 늦은 것부터(같으면 JD ID 가 큰 것부터). */
    List<NewGradJobDescription> findByApplyDivisionAndJobCategoryAndDeletedFalseOrderByUpdatedAtDescIdDesc(
            String applyDivision, String jobCategory);
}
