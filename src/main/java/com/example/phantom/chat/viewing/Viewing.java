package com.example.phantom.chat.viewing;

import com.example.phantom.chat.message.Message;
import com.example.phantom.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/*
Simple viewings should not be allowed in chats with allowAuthorized flags, only reactions
 */
@Entity
@Table(name = "viewings", indexes = {
        @Index(name = "idx_viewings_message_id", columnList = "message_id"),
        @Index(name = "idx_viewings_user_id", columnList = "user_id")
}, uniqueConstraints = {
        @UniqueConstraint(columnNames = {"message_id", "user_id"})
})
@Getter
@Setter
public class Viewing {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "message_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Message message;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false)
    private Long timestamp;

    @Column(length = 2)
    private String reaction;
}
