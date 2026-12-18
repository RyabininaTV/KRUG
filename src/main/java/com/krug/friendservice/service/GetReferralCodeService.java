package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetReferralCodeApiResponse;
import com.krug.friendservice.model.sql.response.GetReferralCodeSqlResponse;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class GetReferralCodeService {

    UserRepository userRepository;

    public GetReferralCodeApiResponse getReferralCode(long userId) {
        GetReferralCodeSqlResponse response = userRepository.getReferralCode(userId)
                .orElseThrow(() -> BusinessLogicException.of(USER_NOT_IDENTIFIED));

        return new GetReferralCodeApiResponse(response.referralCode());
    }

}
