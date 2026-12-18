package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.hibernate.SessionFactory;

import java.time.OffsetDateTime;

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_ACCESS_DENIED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_ALREADY_DECIDED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class RejectFriendRequestService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;

    /**
     * Дружба не создаётся, заявка остаётся в истории. Повторное отклонение возвращает rejected.
     */
    public FriendRequestDecisionApiResponse reject(long userId, long requestId) {
        return sessions.fromTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            FriendRequest request = friendRequestRepository.findForUpdate(session, requestId)
                    .orElseThrow(() -> BusinessLogicException.of(FRIEND_REQUEST_NOT_FOUND));
            if (request.getReceiverId() != userId) {
                throw BusinessLogicException.of(FRIEND_REQUEST_ACCESS_DENIED);
            }
            if (FriendRequest.PENDING.equals(request.getStatus())) {
                request.decide(FriendRequest.REJECTED, OffsetDateTime.now());
            } else if (!FriendRequest.REJECTED.equals(request.getStatus())) {
                throw BusinessLogicException.of(FRIEND_REQUEST_ALREADY_DECIDED);
            }
            return new FriendRequestDecisionApiResponse(request.getId(), request.getStatus());
        });
    }

}