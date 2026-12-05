package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpFollowUpAdoptionRepository extends JpaRepository<ExpFollowUpAdoption, ExpFollowUpAdoptionKey> {

    List<ExpFollowUpAdoption> findByRecommendationIdIn(Collection<String> recommendationIds);
}
