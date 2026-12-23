package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.NetWorthSnapshotResponse;
import com.networthtracker.backend.entity.NetWorthSnapshot;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.NetWorthSnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The seam is the snapshot writer: given the portfolio's totals, freeze one row
 * per user per date. The totals themselves are PortfolioService's behaviour and
 * are tested there, so it is mocked here.
 */
@ExtendWith(MockitoExtension.class)
class NetWorthSnapshotServiceTest {

    @Mock private NetWorthSnapshotRepository snapshotRepository;
    @Mock private PortfolioService portfolioService;

    private NetWorthSnapshotService service;
    private User user;

    /**
     * Late on 1 January in UTC, which is already the morning of the 2nd in Sydney
     * — the zone this clock reports. Every expectation below is the 1st, so a
     * writer that dated rows by its clock's own zone fails instead of passing by
     * coincidence.
     */
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2027-01-01T20:00:00Z"), ZoneId.of("Australia/Sydney"));
    private static final LocalDate NEW_YEARS_DAY_UTC = LocalDate.of(2027, 1, 1);

    @BeforeEach
    void setUp() {
        service = new NetWorthSnapshotService(snapshotRepository, portfolioService, CLOCK);
        user = new User();
        user.setPreferredCurrency("AUD");
    }

    @Test
    void writesTheTotalsFrozenInTheUsersPreferredCurrency() {
        totals("AUD", "1200000.00", "300000.00", "900000.00", "800000.00");
        existingRow(Optional.empty());

        NetWorthSnapshotResponse saved = service.snapshotFor(user);

        assertThat(saved.getSnapshotDate()).isEqualTo(NEW_YEARS_DAY_UTC);
        assertThat(saved.getCurrency()).isEqualTo("AUD");
        assertThat(saved.getTotalAssets()).isEqualByComparingTo("1200000.00");
        assertThat(saved.getTotalLiabilities()).isEqualByComparingTo("300000.00");
        assertThat(saved.getNetWorth()).isEqualByComparingTo("900000.00");
        assertThat(saved.getPporValue()).isEqualByComparingTo("800000.00");
        assertThat(written().getUser()).isSameAs(user);
    }

    @Test
    void theDateIsTodayInUtcNotInTheClocksOwnZone() {
        totals("AUD", "1.00", "0.00", "1.00", "0.00");
        existingRow(Optional.empty());

        assertThat(service.snapshotFor(user).getSnapshotDate()).isEqualTo(NEW_YEARS_DAY_UTC);
    }

    @Test
    void aSecondSaveOnTheSameDateRewritesTheRowInsteadOfAddingOne() {
        NetWorthSnapshot existing = new NetWorthSnapshot();
        existing.setId(7);
        existing.setUser(user);
        existing.setSnapshotDate(NEW_YEARS_DAY_UTC);
        existing.setTotalAssets(new BigDecimal("10.00"));
        existing.setTotalLiabilities(new BigDecimal("0.00"));
        existing.setNetWorth(new BigDecimal("10.00"));
        totals("AUD", "1250000.00", "300000.00", "950000.00", "800000.00");
        existingRow(Optional.of(existing));

        NetWorthSnapshotResponse saved = service.snapshotFor(user);

        // the row that was already there, carrying the later figures — the day does
        // not end up with two
        NetWorthSnapshot written = written();
        assertThat(written).isSameAs(existing);
        assertThat(written.getId()).isEqualTo(7);
        assertThat(saved.getTotalAssets()).isEqualByComparingTo("1250000.00");
        assertThat(saved.getNetWorth()).isEqualByComparingTo("950000.00");
        verify(snapshotRepository, times(1)).save(any(NetWorthSnapshot.class));
    }

    private void totals(String currency, String assets, String liabilities, String netWorth, String ppor) {
        when(portfolioService.computeTotals(user)).thenReturn(new PortfolioTotals(
                currency,
                new BigDecimal(assets),
                new BigDecimal(liabilities),
                new BigDecimal(netWorth),
                new BigDecimal(ppor),
                new HashMap<>()));
    }

    private void existingRow(Optional<NetWorthSnapshot> row) {
        when(snapshotRepository.findByUserAndSnapshotDate(user, NEW_YEARS_DAY_UTC)).thenReturn(row);
        when(snapshotRepository.save(any(NetWorthSnapshot.class))).thenAnswer(call -> call.getArgument(0));
    }

    // the entity that actually reached the database
    private NetWorthSnapshot written() {
        ArgumentCaptor<NetWorthSnapshot> captor = ArgumentCaptor.forClass(NetWorthSnapshot.class);
        verify(snapshotRepository).save(captor.capture());
        return captor.getValue();
    }
}
