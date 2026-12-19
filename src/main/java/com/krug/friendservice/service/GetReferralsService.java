package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetReferralsApiResponse;
import com.krug.friendservice.model.api.response.GetReferralsApiResponse.ReferralItemApiResponse;
import com.krug.friendservice.model.sql.response.ReferralSqlResponse;
import com.krug.friendservice.repository.ReferralRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.SessionFactory;

import java.util.List;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;

@RequiredArgsConstructor
public class GetReferralsService {

    private final SessionFactory sessions;
    private final UserRepository users;
    private final ReferralRepository referrals;

    public GetReferralsApiResponse getReferrals(long userId) {
        List<ReferralSqlResponse> items = sessions.fromTransaction(session -> {
            if (!users.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            return referrals.getReferrals(session, userId);
        });
        return new GetReferralsApiResponse(items.stream()
                .map(item -> new ReferralItemApiResponse(item.id(), item.username()))
                .toList(), items.size());
    }
}
