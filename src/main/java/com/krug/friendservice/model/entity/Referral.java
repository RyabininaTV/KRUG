package com.krug.friendservice.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "Referral")
@Table(schema = "public", name = "referrals")
public class Referral {

    @Id
    @Column(name = "invitee_id", nullable = false)
    private Long inviteeId;

    @Column(name = "inviter_id", nullable = false)
    private Long inviterId;

    protected Referral() {}

    public Referral(long inviteeId, long inviterId) {
        this.inviteeId = inviteeId;
        this.inviterId = inviterId;
    }
}
