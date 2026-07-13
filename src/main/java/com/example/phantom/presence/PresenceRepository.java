package com.example.phantom.presence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PresenceRepository extends JpaRepository<Presence, Long> {
    @Modifying
    @Query(value = "INSERT INTO presences (user_id, last_seen) VALUES (?1, ?2) ON CONFLICT (user_id) DO UPDATE SET last_seen = ?2", nativeQuery = true)
    void updateLastSeen(Long userId, Long lastSeen);

    @Query("SELECT p FROM Presence p WHERE p.id IN ?1")
    List<Presence> findByIds(List<Long> userIds);
}
