package com.factory.collab.ppw;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PpwSyncStateRepository extends JpaRepository<PpwSyncState, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PpwSyncState s where s.id = 1")
    PpwSyncState lock();
}
