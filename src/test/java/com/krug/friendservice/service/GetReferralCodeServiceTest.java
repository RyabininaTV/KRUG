package com.krug.friendservice.service;

import com.krug.friendservice.exception.BusinessLogicException;
import com.krug.friendservice.model.api.response.GetReferralCodeApiResponse;
import com.krug.friendservice.model.sql.response.GetReferralCodeSqlResponse;
import com.krug.friendservice.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GetReferralCodeServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final GetReferralCodeService service = new GetReferralCodeService(userRepository);

    @Test
    void returnsStoredCodeForEachOwner() {
        when(userRepository.getReferralCode(1L)).thenReturn(Optional.of(new GetReferralCodeSqlResponse("DEMO0001")));
        when(userRepository.getReferralCode(6L)).thenReturn(Optional.of(new GetReferralCodeSqlResponse("K7M2Q9AZ")));

        GetReferralCodeApiResponse first = service.getReferralCode(1L);
        GetReferralCodeApiResponse second = service.getReferralCode(6L);

        assertEquals(new GetReferralCodeApiResponse("DEMO0001"), first);
        assertEquals(new GetReferralCodeApiResponse("K7M2Q9AZ"), second);
        verify(userRepository).getReferralCode(1L);
        verify(userRepository).getReferralCode(6L);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void returnsSameCodeWhenUserRequestsItTwice() {
        when(userRepository.getReferralCode(6L)).thenReturn(Optional.of(new GetReferralCodeSqlResponse("K7M2Q9AZ")));

        GetReferralCodeApiResponse first = service.getReferralCode(6L);
        GetReferralCodeApiResponse second = service.getReferralCode(6L);

        assertEquals(new GetReferralCodeApiResponse("K7M2Q9AZ"), first);
        assertEquals(first, second);
        verify(userRepository, times(2)).getReferralCode(6L);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void throwsUserNotIdentifiedWhenUserDoesNotExist() {
        when(userRepository.getReferralCode(42L)).thenReturn(Optional.empty());

        BusinessLogicException exception = assertThrows(BusinessLogicException.class,
                () -> service.getReferralCode(42L));

        assertSame(USER_NOT_IDENTIFIED, exception.getErrorType());
        verify(userRepository, only()).getReferralCode(42L);
    }

    @Test
    void propagatesRepositoryExceptionWhenLookupFails() {
        IllegalStateException failure = new IllegalStateException("Repository unavailable");
        when(userRepository.getReferralCode(6L)).thenThrow(failure);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.getReferralCode(6L));

        assertSame(failure, exception);
        verify(userRepository, only()).getReferralCode(6L);
    }
}
