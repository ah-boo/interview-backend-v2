package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpMailDeliveryRepository extends JpaRepository<ExpMailDelivery, ExpMailDeliveryKey> {

    List<ExpMailDelivery> findByScheduleNumberIn(Collection<String> scheduleNumbers);

    List<ExpMailDelivery> findByDeliveryStatusInAndDeletedFalse(Collection<String> statuses);
}
