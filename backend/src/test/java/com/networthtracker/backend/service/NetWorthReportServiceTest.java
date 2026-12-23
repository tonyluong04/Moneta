package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.NetWorthPoint;
import com.networthtracker.backend.dto.NetWorthReportResponse;
import com.networthtracker.backend.entity.FxRate;
import com.networthtracker.backend.entity.FxRateId;
import com.networthtracker.backend.entity.NetWorthSnapshot;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.FxRateRepository;
import com.networthtracker.backend.repository.NetWorthSnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * The seam is buildReport, with the real CurrencyConverter over a mocked rate
 * store — the only way to prove the behaviour this ticket exists for: a snapshot
 * is converted at the rates of its own day, not at today's.
 */
@ExtendWith(MockitoExtension.class)
class NetWorthReportServiceTest {

    @Mock private NetWorthSnapshotRepository snapshotRepository;
    @Mock private FxRateRepository fxRateRepository;

    private NetWorthReportService service;
    private User user;
    private final List<NetWorthSnapshot> snapshots = new ArrayList<>();

    // the dollar was worth two Australian dollars in June and one and a half in
    // December: far enough apart that converting at the wrong day's rate cannot
    // be mistaken for converting at the right one
    private static final LocalDate JUNE = LocalDate.of(2026, 6, 1);
    private static final LocalDate DECEMBER = LocalDate.of(2026, 12, 1);

    @BeforeEach
    void setUp() {
        service = new NetWorthReportService(snapshotRepository, new CurrencyConverter(fxRateRepository));
        user = new User();
        user.setPreferredCurrency("AUD");

        when(snapshotRepository.findByUserOrderBySnapshotDateAsc(user)).thenReturn(snapshots);
        rate("USD", JUNE, "1");
        rate("AUD", JUNE, "2");
        rate("USD", DECEMBER, "1");
        rate("AUD", DECEMBER, "1.5");
        lenient().when(fxRateRepository.findLatestRateDate()).thenReturn(Optional.of(DECEMBER));
        lenient().when(fxRateRepository.findLatestRateDateOnOrBefore(JUNE)).thenReturn(Optional.of(JUNE));
        lenient().when(fxRateRepository.findLatestRateDateOnOrBefore(DECEMBER)).thenReturn(Optional.of(DECEMBER));
    }

    @Test
    void aSnapshotIsConvertedAtItsOwnDatesRateNotTodays() {
        snapshot(JUNE, "USD", "1000.00", "400.00", "600.00", "500.00");

        NetWorthPoint point = service.buildReport(user).getPoints().get(0);

        // June's rate was 2.00, so US$600 of net worth was A$1,200 then. At
        // December's 1.50 it would read A$900 — the number this test exists to rule out
        assertThat(point.getNetWorth()).isEqualByComparingTo("1200.00");
        assertThat(point.getTotalAssets()).isEqualByComparingTo("2000.00");
        assertThat(point.getTotalLiabilities()).isEqualByComparingTo("800.00");
        assertThat(point.getPporValue()).isEqualByComparingTo("1000.00");
    }

    @Test
    void aSnapshotAlreadyInThePreferredCurrencyPassesThroughUntouched() {
        snapshot(DECEMBER, "AUD", "1200000.00", "300000.00", "900000.00", "800000.00");

        NetWorthReportResponse report = service.buildReport(user);

        assertThat(report.getCurrency()).isEqualTo("AUD");
        assertThat(report.getPoints().get(0).getNetWorth()).isEqualByComparingTo("900000.00");
        assertThat(report.getPoints().get(0).getSnapshotDate()).isEqualTo(DECEMBER);
    }

    @Test
    void eachPointInASeriesUsesItsOwnDateNotOneRateForTheWholeLine() {
        // the same US$600 on both dates reads differently, because the dollar was
        // worth differently on each. One rate for the series would flatten them
        snapshot(JUNE, "USD", "1000.00", "400.00", "600.00", "0.00");
        snapshot(DECEMBER, "USD", "1000.00", "400.00", "600.00", "0.00");

        List<NetWorthPoint> points = service.buildReport(user).getPoints();

        assertThat(points).extracting(NetWorthPoint::getSnapshotDate).containsExactly(JUNE, DECEMBER);
        assertThat(points.get(0).getNetWorth()).isEqualByComparingTo("1200.00");
        assertThat(points.get(1).getNetWorth()).isEqualByComparingTo("900.00");
    }

    @Test
    void aPointThatCannotBeConvertedFailsTheRequestRatherThanVanishingFromTheLine() {
        // a line that quietly misses a point tells the user something false about
        // their past; a failed request at least says so
        snapshot(JUNE, "XYZ", "1000.00", "400.00", "600.00", "0.00");

        assertThatThrownBy(() -> service.buildReport(user))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("XYZ");
    }

    @Test
    void aUserWithNoSnapshotsGetsAnEmptySeriesRatherThanAnError() {
        NetWorthReportResponse report = service.buildReport(user);

        assertThat(report.getPoints()).isEmpty();
        assertThat(report.getCurrency()).isEqualTo("AUD");
    }

    private void rate(String code, LocalDate date, String unitsPerUsd) {
        lenient().when(fxRateRepository.findById(new FxRateId(code, date)))
                .thenReturn(Optional.of(new FxRate(new FxRateId(code, date), new BigDecimal(unitsPerUsd))));
    }

    private void snapshot(LocalDate date, String currency, String assets,
                          String liabilities, String netWorth, String ppor) {
        NetWorthSnapshot snapshot = new NetWorthSnapshot();
        snapshot.setUser(user);
        snapshot.setSnapshotDate(date);
        snapshot.setCurrency(currency);
        snapshot.setTotalAssets(new BigDecimal(assets));
        snapshot.setTotalLiabilities(new BigDecimal(liabilities));
        snapshot.setNetWorth(new BigDecimal(netWorth));
        snapshot.setPporValue(new BigDecimal(ppor));
        snapshots.add(snapshot);
    }
}
