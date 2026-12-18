package com.krug.friendservice.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Активная дружба. Пара хранится одной строкой: user_low_id &lt; user_high_id.
 */
@Getter
@Entity(name = "Friendship")
@Table(schema = "public", name = "friendships")
@IdClass(Friendship.Key.class)
public class Friendship {

    @Id
    @Column(name = "user_low_id", nullable = false)
    private Long userLowId;

    @Id
    @Column(name = "user_high_id", nullable = false)
    private Long userHighId;

    protected Friendship() {}

    public Friendship(long firstUserId, long secondUserId) {
        this.userLowId = Math.min(firstUserId, secondUserId);
        this.userHighId = Math.max(firstUserId, secondUserId);
    }

    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private Long userLowId;
        private Long userHighId;
    }
}