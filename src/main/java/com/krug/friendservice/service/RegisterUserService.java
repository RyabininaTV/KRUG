package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.request.RegisterUserApiRequest;
import com.krug.friendservice.model.api.response.RegisterUserApiResponse;
import com.krug.friendservice.repository.ReferralRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.SessionFactory;
import org.hibernate.exception.ConstraintViolationException;

import static com.krug.friendservice.exception.BusinessErrorType.REFERRAL_CODE_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USERNAME_ALREADY_EXISTS;

@RequiredArgsConstructor
public class RegisterUserService {

    private final SessionFactory sessions;
    private final UserRepository users;
    private final ReferralRepository referrals;
    private final ReferralCodeGenerator codes;

    public RegisterUserApiResponse register(RegisterUserApiRequest request) {
        while (true) {
            String code = codes.nextCode();
            try {
                return sessions.fromTransaction(session -> {
                    Long inviterId = request.referralCode() == null ? null
                            : users.findIdByReferralCode(session, request.referralCode())
                                    .orElseThrow(() -> BusinessLogicException.of(REFERRAL_CODE_NOT_FOUND));
                    long userId = users.create(session, request.username(), code);
                    if (inviterId != null) {
                        referrals.create(session, userId, inviterId);
                    }
                    return new RegisterUserApiResponse(userId, request.username(), code, inviterId);
                });
            } catch (RuntimeException exception) {
                String constraint = constraintName(exception);
                if ("uq_users_login".equals(constraint)) {
                    throw BusinessLogicException.of(USERNAME_ALREADY_EXISTS);
                }
                if (!"uq_users_referral_code".equals(constraint)) {
                    throw exception;
                }
                // The failed transaction has rolled back. Retry with a fresh code and transaction.
            }
        }
    }

    private String constraintName(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                return violation.getConstraintName();
            }
            current = current.getCause();
        }
        return null;
    }
}
