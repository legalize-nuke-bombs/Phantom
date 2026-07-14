package com.example.phantom.chat.viewing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ViewingRepository extends JpaRepository<Viewing, Long> {
    Optional<Viewing> findByMessageIdAndUserId(Long messageId, Long userId);

    List<Viewing> findByUserIdAndMessageIdIn(Long userId, List<Long> messageIds);

    @Query("SELECT v.message.id, COUNT(v) FROM Viewing v WHERE v.message.id IN ?1 GROUP BY v.message.id")
    List<Object[]> countViewsByMessageIds(List<Long> messageIds);

    @Query("SELECT v.message.id, v.reaction, COUNT(v) FROM Viewing v WHERE v.message.id IN ?1 AND v.reaction IS NOT NULL GROUP BY v.message.id, v.reaction")
    List<Object[]> countReactionsByMessageIds(List<Long> messageIds);

    @Query("SELECT v.message.id, v.reaction FROM Viewing v WHERE v.message.id IN ?1 AND v.user.id = ?2 AND v.reaction IS NOT NULL")
    List<Object[]> findReactionsOfUser(List<Long> messageIds, Long userId);

    @Query(value = "INSERT INTO viewings (message_id, user_id, timestamp) " +
            "SELECT m.id, :userId, :timestamp FROM messages m " +
            "WHERE m.id IN (:messageIds) AND NOT EXISTS (SELECT 1 FROM viewings v WHERE v.message_id = m.id AND v.user_id = :userId) " +
            "ON CONFLICT (message_id, user_id) DO NOTHING RETURNING message_id", nativeQuery = true)
    List<Long> insertMissingViewings(@Param("messageIds") List<Long> messageIds, @Param("userId") Long userId, @Param("timestamp") Long timestamp);
}
