package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.hibernate.SessionFactory;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class DeleteFriendService {

    SessionFactory sessions;
    UserRepository userRepository;
    FriendshipRepository friendshipRepository;

    /**
     * Удаляет общую связь у обоих участников. Повтор и отсутствующая дружба не считаются ошибкой.
     * Заявки и реферальные связи не затрагиваются.
     */
    public void deleteFriend(long userId, long friendId) {
        sessions.inTransaction(session -> {
            if (!userRepository.exists(session, userId)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            friendshipRepository.delete(session, userId, friendId);
        });
    }

}