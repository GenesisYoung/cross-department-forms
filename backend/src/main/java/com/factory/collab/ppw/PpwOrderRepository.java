package com.factory.collab.ppw;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PpwOrderRepository extends JpaRepository<PpwOrder, Long> {
    List<PpwOrder> findByActiveTrue();

    List<PpwOrder> findByCycleTimeNotNullOrderByCycleUpdatedAtAsc();
}
