package com.krug.friendservice.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.OffsetDateTime;

@Getter
@Entity(name = "FriendRequest")
@Table(schema = "public", name = "friend_requests")
public class FriendRequest {

    public static final String PENDING = "pending";
    public static final String ACCEPTED = "accepted";
    public static final String REJECTED = "rejected";
    public static final String CANCELLED = "cancelled";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    @Column(name = "receiver_id", nullable = false)
    private Long receiverId;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    protected FriendRequest() {}

    public FriendRequest(Long id, Long senderId, Long receiverId, String status) {
        this.id = id;
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.status = status;
    }

    public void decide(String newStatus, OffsetDateTime decidedAt) {
        this.status = newStatus;
        this.decidedAt = decidedAt;
    }
}