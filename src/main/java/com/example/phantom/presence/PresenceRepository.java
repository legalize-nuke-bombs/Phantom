package com.example.phantom.presence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PresenceRepository extends JpaRepository<Presence, Long> {
    @Modifying
    @Query("UPDATE Presence p SET p.lastSeen = ?2 WHERE p.id = ?1")
    void updateLastSeen(Long userId, Long lastSeen);

    @Query("SELECT p FROM Presence p WHERE p.id IN ?1")
    List<Presence> findByIds(List<Long> userIds);
}
