package com.interview.experienced.room.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.room.entity.ExpFollowUpAdoption;
import com.interview.experienced.room.entity.ExpFollowUpAdoptionKey;

public interface ExpFollowUpAdoptionRepository extends JpaRepository<ExpFollowUpAdoption, ExpFollowUpAdoptionKey> {

    List<ExpFollowUpAdoption> findByRecommendationIdIn(Collection<String> recommendationIds);
}
