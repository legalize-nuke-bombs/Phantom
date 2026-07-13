package com.example.phantom.chat.viewing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ViewingRepository extends JpaRepository<Viewing, Long> {
    Optional<Viewing> findByMessageIdAndUserId(Long messageId, Long userId);

    @Query("SELECT v.message.id, COUNT(v) FROM Viewing v WHERE v.message.id IN ?1 GROUP BY v.message.id")
    List<Object[]> countViewsByMessageIds(List<Long> messageIds);

    @Query("SELECT v.message.id, v.reaction, COUNT(v) FROM Viewing v WHERE v.message.id IN ?1 AND v.reaction IS NOT NULL GROUP BY v.message.id, v.reaction")
    List<Object[]> countReactionsByMessageIds(List<Long> messageIds);

    @Query("SELECT v.message.id, v.reaction FROM Viewing v WHERE v.message.id IN ?1 AND v.user.id = ?2 AND v.reaction IS NOT NULL")
    List<Object[]> findReactionsOfUser(List<Long> messageIds, Long userId);

    // Bulk-mark every message in a chat as viewed by this user: one INSERT of the missing
    // (message, user) rows. ON CONFLICT DO NOTHING keeps it idempotent under a concurrent
    // reader. Native — Postgres upsert has no JPQL form.
    @Modifying
    @Query(value = """
            INSERT INTO viewings (message_id, user_id, timestamp)
            SELECT m.id, :userId, :timestamp FROM messages m
            WHERE m.chat_id = :chatId
              AND NOT EXISTS (SELECT 1 FROM viewings v WHERE v.message_id = m.id AND v.user_id = :userId)
            ON CONFLICT (message_id, user_id) DO NOTHING
            """, nativeQuery = true)
    int insertMissingViewings(@Param("chatId") UUID chatId, @Param("userId") Long userId, @Param("timestamp") Long timestamp);
}
