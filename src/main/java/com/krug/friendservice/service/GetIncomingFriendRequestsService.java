package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetIncomingFriendRequestsApiResponse;
import com.krug.friendservice.model.api.response.GetIncomingFriendRequestsApiResponse.IncomingFriendRequestApiResponse;
import com.krug.friendservice.model.sql.response.IncomingFriendRequestSqlResponse;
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
public class GetIncomingFriendRequestsService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;

    /**
     * Только pending-заявки, адресованные текущему пользователю; фильтр и сортировка выполняются в запросе.
     */
    public GetIncomingFriendRequestsApiResponse getIncoming(long userId) {
        List<IncomingFriendRequestSqlResponse> requests = sessions.fromTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            return friendRequestRepository.getIncoming(session, userId);
        });

        return new GetIncomingFriendRequestsApiResponse(requests.stream()
                .map(request -> new IncomingFriendRequestApiResponse(
                        request.id(), request.requesterId(), request.status()))
                .toList());
    }

}
