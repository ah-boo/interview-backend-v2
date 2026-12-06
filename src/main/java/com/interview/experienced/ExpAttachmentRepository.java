package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpAttachmentRepository extends JpaRepository<ExpAttachment, String> {

    /** 지우지 않은 첨부파일, 지원자ID · 순번 순. */
    List<ExpAttachment> findByDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc();

    List<ExpAttachment> findByApplicantNumberAndDeletedFalseOrderBySequenceNumberAsc(String applicantNumber);

    /** 그 지원자들의 첨부파일만(지우지 않은 것), 지원자ID · 순번 순. 한 번에 넘기는 수는 Chunks.of 로 나눈다. */
    List<ExpAttachment> findByApplicantNumberInAndDeletedFalseOrderByApplicantNumberAscSequenceNumberAsc(Collection<String> applicantNumbers);

    List<ExpAttachment> findByStatusInAndDeletedFalse(Collection<String> statuses);
}
