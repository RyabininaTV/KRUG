package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetFriendsApiResponse;
import com.krug.friendservice.model.api.response.GetFriendsApiResponse.FriendItemApiResponse;
import com.krug.friendservice.model.sql.response.FriendSqlResponse;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.hibernate.SessionFactory;

import java.util.List;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class GetFriendsService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendshipRepository friendshipRepository;

    public GetFriendsApiResponse getFriends(long userId) {
        List<FriendSqlResponse> friends = sessions.fromTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            return friendshipRepository.getFriends(session, userId);
        });

        return new GetFriendsApiResponse(friends.stream()
                .map(friend -> new FriendItemApiResponse(friend.id(), friend.username()))
                .toList());
    }

}