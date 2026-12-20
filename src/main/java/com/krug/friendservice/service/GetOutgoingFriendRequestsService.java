package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetOutgoingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.GetOutgoingFriendRequestsApiResponse.OutgoingFriendRequestApiResponse;
import com.krug.friendservice.model.sql.response.OutgoingFriendRequestSqlResponse;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.hibernate.SessionFactory;

import java.util.List;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class GetOutgoingFriendRequestsService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;

    public GetOutgoingFriendRequestsApiResponse getOutgoing(long userId) {
        List<OutgoingFriendRequestSqlResponse> requests = sessions.fromTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            return friendRequestRepository.getOutgoing(session, userId);
        });

        return new GetOutgoingFriendRequestsApiResponse(requests.stream()
                .map(request -> new OutgoingFriendRequestApiResponse(
                        request.id(), request.recipientId(), request.status()))
                .toList());
    }

}
