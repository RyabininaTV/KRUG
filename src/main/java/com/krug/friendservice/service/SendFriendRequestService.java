package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.request.SendFriendRequestRequest;
import com.krug.friendservice.model.api.response.FriendRequestSentApiResponse;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.exception.ConstraintViolationException;

import java.sql.SQLException;
import java.util.Optional;

import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_COUNTER_EXISTS;
import static com.krug.friendservice.exception.BusinessErrorType.FRIEND_REQUEST_SELF;
import static com.krug.friendservice.exception.BusinessErrorType.FRIENDSHIP_ALREADY_EXISTS;
import static com.krug.friendservice.exception.BusinessErrorType.RECIPIENT_NOT_FOUND;
import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static lombok.AccessLevel.PRIVATE;

@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class SendFriendRequestService {

    private static final String PENDING_PAIR_UNIQUE_INDEX = "uq_fr_one_pending_per_pair";
    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    SessionFactory sessions;
    UserRepository userRepository;
    FriendRequestRepository friendRequestRepository;
    FriendshipRepository friendshipRepository;

    /**
     * Проверка прав и пары, повтор своей открытой заявки и вставка выполняются в одной транзакции.
     * Гонка двух одновременных свежих вставок опознаётся строго по конфликту частичного
     * уникального индекса (имя ограничения или SQLState 23505): неуспешная транзакция
     * откатывается и исход пары читается повторно в новой транзакции.
     */
    public FriendRequestSentApiResponse send(long userId, SendFriendRequestRequest request) {
        long recipientId = request.recipientId();
        try {
            return sessions.fromTransaction(session -> sendWithinTransaction(session, userId, recipientId));
        } catch (PersistenceException exception) {
            if (!isPendingPairUniqueViolation(exception)) {
                throw exception;
            }
            return resolveRaceOutcome(userId, recipientId);
        }
    }

    private FriendRequestSentApiResponse sendWithinTransaction(Session session, long userId, long recipientId) {
        if (!userRepository.exists(session, userId)) {
            throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
        }
        if (recipientId == userId) {
            throw BusinessLogicException.of(FRIEND_REQUEST_SELF);
        }
        if (!userRepository.exists(session, recipientId)) {
            throw BusinessLogicException.of(RECIPIENT_NOT_FOUND);
        }
        if (friendshipRepository.exists(session, userId, recipientId)) {
            throw BusinessLogicException.of(FRIENDSHIP_ALREADY_EXISTS);
        }
        Optional<FriendRequest> pending = friendRequestRepository.findPendingBetween(session, userId, recipientId);
        if (pending.isPresent()) {
            return existingPendingResponse(pending.get(), userId);
        }
        FriendRequest created = new FriendRequest(null, userId, recipientId, FriendRequest.PENDING);
        session.persist(created);
        session.flush();
        return new FriendRequestSentApiResponse(created.getId(), userId, recipientId, FriendRequest.PENDING);
    }

    /**
     * Повторное чтение открытой заявки пары после отката неуспешной вставки.
     * Своя заявка даёт тот же ответ 200, встречная — конфликт 409.
     */
    private FriendRequestSentApiResponse resolveRaceOutcome(long userId, long recipientId) {
        return sessions.fromTransaction(session ->
                friendRequestRepository.findPendingBetween(session, userId, recipientId)
                        .map(pending -> existingPendingResponse(pending, userId))
                        .orElseThrow(() -> new IllegalStateException(
                                "Открытая заявка пары не найдена после конфликта уникального индекса")));
    }

    /**
     * Своя открытая заявка — допустимый повтор с той же записью, встречная — конфликт.
     */
    private FriendRequestSentApiResponse existingPendingResponse(FriendRequest pending, long userId) {
        if (pending.getSenderId() != userId) {
            throw BusinessLogicException.of(FRIEND_REQUEST_COUNTER_EXISTS);
        }
        return new FriendRequestSentApiResponse(pending.getId(), pending.getSenderId(),
                pending.getReceiverId(), pending.getStatus());
    }

    /**
     * Опознаёт только конфликт частичного уникального индекса открытой заявки пары.
     * Остальные нарушения целостности и ошибки SQL в 409 не превращаются.
     */
    private static boolean isPendingPairUniqueViolation(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint
                    && constraint.getConstraintName() != null
                    && PENDING_PAIR_UNIQUE_INDEX.equalsIgnoreCase(
                    constraint.getConstraintName().replace("\"", "").strip())) {
                return true;
            }
            if (cause instanceof SQLException sql && UNIQUE_VIOLATION_SQL_STATE.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

}
