package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.FriendRequestDecisionApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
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
public class AcceptFriendRequestService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;
    FriendshipRepository friendshipRepository;

    /**
     * Смена статуса и создание дружбы выполняются в одной транзакции.
     * Повторное принятие возвращает accepted без новых записей и не восстанавливает удалённую дружбу.
     */
    public FriendRequestDecisionApiResponse accept(long userId, long requestId) {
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
                request.decide(FriendRequest.ACCEPTED, OffsetDateTime.now());
                if (!friendshipRepository.exists(session, request.getSenderId(), request.getReceiverId())) {
                    friendshipRepository.create(session, request.getSenderId(), request.getReceiverId());
                }
            } else if (!FriendRequest.ACCEPTED.equals(request.getStatus())) {
                throw BusinessLogicException.of(FRIEND_REQUEST_ALREADY_DECIDED);
            }
            return new FriendRequestDecisionApiResponse(request.getId(), request.getStatus());
        });
    }

}