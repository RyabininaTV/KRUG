package com.krug.friendservice.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@Entity(name = "FriendUser")
@Table(schema = "public", name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "login", nullable = false)
    private String username;

    @Column(name = "referral_code", nullable = false)
    private String referralCode;

    protected User() {}

    public User(String username, String referralCode) {
        this.username = username;
        this.referralCode = referralCode;
    }
}
