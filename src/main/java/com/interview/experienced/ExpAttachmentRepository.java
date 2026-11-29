package com.interview.experienced;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpAttachmentRepository extends JpaRepository<ExpAttachment, Long> {

    Optional<ExpAttachment> findByApplicantIdAndSeq(String applicantId, int seq);

    List<ExpAttachment> findByStatus(String status);

    List<ExpAttachment> findByApplicantId(String applicantId);
}
