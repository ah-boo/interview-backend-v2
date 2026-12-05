package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpAttachmentRepository extends JpaRepository<ExpAttachment, String> {

    /** 지우지 않은 첨부파일, 지원자ID · 순번 순. */
    List<ExpAttachment> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();

    List<ExpAttachment> findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(String applicantNumber);

    List<ExpAttachment> findByStatusInAndDeletedFalse(Collection<String> statuses);
}
