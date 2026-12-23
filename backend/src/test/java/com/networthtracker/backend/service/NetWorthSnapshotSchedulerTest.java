package com.networthtracker.backend.service;

import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The seam is the monthly run: which users it visits, and that one bad account
 * cannot take the rest of them down with it. What a single snapshot contains is
 * NetWorthSnapshotServiceTest's.
 */
@ExtendWith(MockitoExtension.class)
class NetWorthSnapshotSchedulerTest {

    @Mock private UserRepository userRepository;
    @Mock private NetWorthSnapshotService snapshotService;

    private NetWorthSnapshotScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new NetWorthSnapshotScheduler(userRepository, snapshotService);
    }

    @Test
    void snapshotsEveryUserTheQueryReturns() {
        User first = user(1);
        User second = user(2);
        when(userRepository.findAllWithHoldings()).thenReturn(List.of(first, second));

        scheduler.snapshotEveryUser();

        verify(snapshotService).snapshotFor(first);
        verify(snapshotService).snapshotFor(second);
    }

    @Test
    void oneUsersFailureDoesNotStopTheRun() {
        // the real case: a holding in a currency the FX feed does not cover makes
        // the converter throw. The other accounts still get their month recorded
        User broken = user(1);
        User fine = user(2);
        when(userRepository.findAllWithHoldings()).thenReturn(List.of(broken, fine));
        when(snapshotService.snapshotFor(broken)).thenThrow(new IllegalStateException("no rate for XYZ"));

        scheduler.snapshotEveryUser();

        verify(snapshotService).snapshotFor(fine);
    }

    private static User user(int id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setPreferredCurrency("AUD");
        return user;
    }
}
