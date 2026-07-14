package com.example.phantom.chat.viewing;

import org.springframework.data.jpa.repository.JpaRepository;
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

    @Query("SELECT m.id FROM Message m WHERE m.chat.id = :chatId AND NOT EXISTS " +
            "(SELECT 1 FROM Viewing v WHERE v.message = m AND v.user.id = :userId) ORDER BY m.id")
    List<Long> findUnviewedMessageIds(@Param("chatId") UUID chatId, @Param("userId") Long userId);
}
