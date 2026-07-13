package com.example.phantom.chat.message;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, Long> {
    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.attachment JOIN FETCH m.user u JOIN FETCH m.chat WHERE m.chat.id = ?1 AND (?2 IS NULL OR m.id < ?2) ORDER BY m.id DESC")
    List<Message> findByChatIdWithAttachmentsAndUsersAndChatsPageable(UUID chatId, Long before, Pageable pageable);

    @Query("""
        SELECT m.attachment.id, COUNT(m)
        FROM Message m
        WHERE m.attachment.id IN :fileIds
        GROUP BY m.attachment.id
    """)
    List<Object[]> countByFileIds(@Param("fileIds") List<UUID> fileIds);

    @Query("SELECT m FROM Message m WHERE m.id in ?1")
    List<Message> findByIds(List<Long> ids);

    @Query("SELECT m FROM Message m WHERE m.chat.id = ?1 AND m.id IN ?2")
    List<Message> findByChatIdAndIds(UUID chatId, List<Long> ids);
}
