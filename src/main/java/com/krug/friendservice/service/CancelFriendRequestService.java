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

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_CANCEL_ACCESS_DENIED;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_NOT_PENDING;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class CancelFriendRequestService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;

    /**
     * Только отправитель отменяет свою pending-заявку. Заявка остаётся в истории
     * со статусом cancelled и заполненным decided_at. Повторная отмена возвращает 200 без изменений.
     */
    public FriendRequestDecisionApiResponse cancel(long userId, long requestId) {
        return sessions.fromTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            FriendRequest request = friendRequestRepository.findForUpdate(session, requestId)
                    .orElseThrow(() -> BusinessLogicException.of(FRIEND_REQUEST_NOT_FOUND));
            if (request.getSenderId() != userId) {
                throw BusinessLogicException.of(FRIEND_REQUEST_CANCEL_ACCESS_DENIED);
            }
            if (FriendRequest.PENDING.equals(request.getStatus())) {
                request.decide(FriendRequest.CANCELLED, OffsetDateTime.now());
            } else if (!FriendRequest.CANCELLED.equals(request.getStatus())) {
                throw BusinessLogicException.of(FRIEND_REQUEST_NOT_PENDING);
            }
            return new FriendRequestDecisionApiResponse(request.getId(), request.getStatus());
        });
    }

}
