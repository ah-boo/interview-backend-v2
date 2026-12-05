package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpPreInterviewReportAttachmentRepository
        extends JpaRepository<ExpPreInterviewReportAttachment, ExpPreInterviewReportAttachmentKey> {

    List<ExpPreInterviewReportAttachment> findByPreInterviewReportIdInAndDeletedFalse(Collection<String> reportIds);
}
