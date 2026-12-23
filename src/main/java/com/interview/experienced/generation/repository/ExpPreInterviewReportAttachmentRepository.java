package com.interview.experienced.generation.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.generation.entity.ExpPreInterviewReportAttachment;
import com.interview.experienced.generation.entity.ExpPreInterviewReportAttachmentKey;

public interface ExpPreInterviewReportAttachmentRepository
        extends JpaRepository<ExpPreInterviewReportAttachment, ExpPreInterviewReportAttachmentKey> {

    List<ExpPreInterviewReportAttachment> findByPreInterviewReportIdInAndDeletedFalse(Collection<String> reportIds);
}
