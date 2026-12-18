package com.krug.friendservice.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "FriendUser")
@Table(schema = "public", name = "users")
public class User {

    @Id
    private Long id;

    @Column(name = "login", nullable = false)
    private String username;

    @Column(name = "referral_code", nullable = false)
    private String referralCode;

    protected User() {}
}