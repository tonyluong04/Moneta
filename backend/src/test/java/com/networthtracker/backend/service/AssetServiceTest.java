package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.AssetResponse;
import com.networthtracker.backend.dto.CreateAssetRequest;
import com.networthtracker.backend.dto.PriceFailure;
import com.networthtracker.backend.dto.PriceFailureReason;
import com.networthtracker.backend.dto.RefreshPricesResponse;
import com.networthtracker.backend.dto.UpdateAssetRequest;
import com.networthtracker.backend.entity.Asset;
import com.networthtracker.backend.entity.AssetCategory;
import com.networthtracker.backend.entity.FxRate;
import com.networthtracker.backend.entity.FxRateId;
import com.networthtracker.backend.entity.PriceSource;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.AssetCategoryRepository;
import com.networthtracker.backend.repository.AssetRepository;
import com.networthtracker.backend.repository.FxRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The seam is create / update / findAll, with the repositories mocked and the real
 * CurrencyConverter over a mocked rate store. The category's price_source decides
 * how a row is valued: a manual value, or ticker + quantity × last live price.
 */
@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    @Mock private AssetRepository assetRepository;
    @Mock private AssetCategoryRepository assetCategoryRepository;
    @Mock private FxRateRepository fxRateRepository;
    @Mock private PriceService priceService;

    private AssetService service;
    private User user;
    private AssetCategory cash;
    private AssetCategory shares;
    private AssetCategory crypto;

    private static final LocalDate RATE_DAY = LocalDate.of(2026, 11, 20);
    private static final Instant AS_OF = Instant.parse("2026-11-24T21:00:00Z");

    private final Map<String, PriceResult> quotes = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        service = new AssetService(assetRepository, assetCategoryRepository,
                new CurrencyConverter(fxRateRepository), priceService,
                new CurrencyService(List.of("AUD", "USD"), fxRateRepository));
        user = new User();
        user.setPreferredCurrency("AUD");
        cash = category(1, "Cash", null);
        shares = category(4, "Shares", PriceSource.STOCK);
        crypto = category(5, "Crypto", PriceSource.CRYPTO);

        // save hands back what it was given, as JPA does for a new row
        lenient().when(assetRepository.save(any(Asset.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(fxRateRepository.findLatestRateDate()).thenReturn(Optional.of(RATE_DAY));
        rate("USD", "1");
        rate("AUD", "1.5");
    }

    @Test
    void aNewShareHoldingIsTickerAndQuantityInThePreferredCurrencyUntilPriced() {
        CreateAssetRequest request = createRequest("Apple", shares);
        request.setTickerSymbol(" aapl ");
        request.setQuantity(new BigDecimal("10"));
        request.setCurrency("USD"); // ignored: the quote decides (PRD §4.3.3)

        AssetResponse response = service.create(user, request);

        assertThat(response.getTickerSymbol()).isEqualTo("AAPL");
        assertThat(response.getQuantity()).isEqualByComparingTo("10");
        assertThat(response.getManualValue()).isNull();
        assertThat(response.getCurrency()).isEqualTo("AUD");
        assertThat(response.getLastLivePrice()).isNull();
        assertThat(response.getValue()).isEqualByComparingTo("0");
        assertThat(response.getDisplayValue()).isEqualByComparingTo("0");
        assertThat(response.getCategory().getPriceSource()).isEqualTo(PriceSource.STOCK);
    }

    @Test
    void aHoldingNeedsBothATickerAndAQuantity() {
        CreateAssetRequest noQuantity = createRequest("Bitcoin", crypto);
        noQuantity.setTickerSymbol("BTC-USD");
        CreateAssetRequest blankTicker = createRequest("Bitcoin", crypto);
        blankTicker.setTickerSymbol("  ");
        blankTicker.setQuantity(new BigDecimal("0.5"));

        assertThatThrownBy(() -> service.create(user, noQuantity))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Crypto needs a ticker and a quantity");
        assertThatThrownBy(() -> service.create(user, blankTicker))
                .hasMessage("Crypto needs a ticker and a quantity");
        verify(assetRepository, never()).save(any());
    }

    @Test
    void aHoldingRefusesATypedValue() {
        CreateAssetRequest request = createRequest("Apple", shares);
        request.setTickerSymbol("AAPL");
        request.setQuantity(new BigDecimal("10"));
        request.setManualValue(new BigDecimal("5000.00"));

        assertThatThrownBy(() -> service.create(user, request))
                .hasMessage("Shares is valued from its ticker and quantity, not a typed value");
    }

    @Test
    void aManualCategoryNeedsAValueAndRefusesATicker() {
        CreateAssetRequest noValue = createRequest("Savings", cash);
        CreateAssetRequest withTicker = createRequest("Savings", cash);
        withTicker.setManualValue(new BigDecimal("100.00"));
        withTicker.setTickerSymbol("AAPL");

        assertThatThrownBy(() -> service.create(user, noValue)).hasMessage("Value is required");
        assertThatThrownBy(() -> service.create(user, withTicker))
                .hasMessage("Cash is valued by hand, so it takes a value, not a ticker or quantity");
    }

    @Test
    void aManualAssetKeepsItsValueAndChosenCurrency() {
        CreateAssetRequest request = createRequest("US savings", cash);
        request.setManualValue(new BigDecimal("100.00"));
        request.setCurrency("USD");

        AssetResponse response = service.create(user, request);

        assertThat(response.getCurrency()).isEqualTo("USD");
        assertThat(response.getValue()).isEqualByComparingTo("100.00");
        assertThat(response.getDisplayValue()).isEqualByComparingTo("150.00");
        assertThat(response.getTickerSymbol()).isNull();
        assertThat(response.getCategory().getPriceSource()).isNull();
    }

    @Test
    void aPricedHoldingIsWorthQuantityTimesPriceRoundedToTheMinorUnit() {
        // 0.123456789 BTC at US$60,371.8912345678 = US$7,453.3197…
        Asset bitcoin = holding(crypto, "BTC-USD", "0.123456789", "60371.8912345678", "USD");
        when(assetRepository.findByUserOrdered(user)).thenReturn(List.of(bitcoin));

        AssetResponse response = service.findAll(user, null).get(0);

        assertThat(response.getValue()).isEqualTo(new BigDecimal("7453.32"));
        assertThat(response.getDisplayValue()).isEqualTo(new BigDecimal("11179.98")); // × 1.5, rounded once
        assertThat(response.getLastLivePrice()).isEqualByComparingTo("60371.8912345678");
    }

    @Test
    void changingTheQuantityKeepsTheLastPrice() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setQuantity(new BigDecimal("20"));
        request.setCurrency("JPY"); // ignored on a holding

        AssetResponse response = service.update(user, 7, own(apple, request));

        assertThat(response.getValue()).isEqualByComparingTo("6981.60");
        assertThat(response.getCurrency()).isEqualTo("USD");
    }

    @Test
    void anotherTickerDropsTheOldSymbolsPrice() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setTickerSymbol("msft");

        AssetResponse response = service.update(user, 7, own(apple, request));

        assertThat(response.getTickerSymbol()).isEqualTo("MSFT");
        assertThat(response.getQuantity()).isEqualByComparingTo("10");
        assertThat(response.getLastLivePrice()).isNull();
        assertThat(response.getLastPriceUpdatedAt()).isNull();
        assertThat(response.getValue()).isEqualByComparingTo("0");
    }

    @Test
    void aHoldingRefusesATypedValueOnUpdate() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setManualValue(new BigDecimal("1.00"));

        assertThatThrownBy(() -> service.update(user, 7, own(apple, request)))
                .hasMessage("Shares is valued from its ticker and quantity, not a typed value");
    }

    @Test
    void movingAManualAssetToSharesSwapsTheValueForAHolding() {
        Asset savings = manual(cash, "100.00", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setCategoryId(shares.getId());
        request.setTickerSymbol("CBA.AX");
        request.setQuantity(new BigDecimal("5"));

        AssetResponse response = service.update(user, 7, own(savings, request));

        assertThat(response.getManualValue()).isNull();
        assertThat(response.getTickerSymbol()).isEqualTo("CBA.AX");
        assertThat(response.getCurrency()).isEqualTo("AUD"); // the placeholder, until refreshed
        assertThat(response.getValue()).isEqualByComparingTo("0");
    }

    @Test
    void movingToSharesWithoutAHoldingIsRefused() {
        Asset savings = manual(cash, "100.00", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setCategoryId(shares.getId());

        assertThatThrownBy(() -> service.update(user, 7, own(savings, request)))
                .hasMessage("Shares needs a ticker and a quantity");
    }

    @Test
    void movingAHoldingToAManualCategorySwapsTheHoldingForAValue() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        apple.setLastPriceUpdatedAt(LocalDateTime.of(2026, 11, 24, 9, 0));
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setCategoryId(cash.getId());
        request.setManualValue(new BigDecimal("3000.00"));

        AssetResponse response = service.update(user, 7, own(apple, request));

        assertThat(response.getValue()).isEqualByComparingTo("3000.00");
        assertThat(response.getCurrency()).isEqualTo("AUD"); // the quote's USD was never the user's choice
        assertThat(response.getTickerSymbol()).isNull();
        assertThat(response.getQuantity()).isNull();
        assertThat(response.getLastLivePrice()).isNull();
        assertThat(response.getLastPriceUpdatedAt()).isNull();
    }

    @Test
    void movingAHoldingToAManualCategoryWithoutAValueIsRefused() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setCategoryId(cash.getId());

        assertThatThrownBy(() -> service.update(user, 7, own(apple, request)))
                .hasMessage("Value is required");
    }

    @Test
    void aManualAssetRefusesATickerOnUpdate() {
        Asset savings = manual(cash, "100.00", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setQuantity(new BigDecimal("3"));

        assertThatThrownBy(() -> service.update(user, 7, own(savings, request)))
                .hasMessage("Cash is valued by hand, so it takes a value, not a ticker or quantity");
    }

    @Test
    void aHoldingWithNoPriceYetIsWorthNothing() {
        Asset apple = holding(shares, "AAPL", "10", "1", "AUD");
        apple.setLastLivePrice(null);
        when(assetRepository.findByUserOrdered(user)).thenReturn(List.of(apple));

        AssetResponse response = service.findAll(user, null).get(0);

        assertThat(response.getValue()).isEqualByComparingTo("0");
        assertThat(response.getDisplayValue()).isEqualByComparingTo("0");
    }

    @Test
    void movingAHoldingBetweenSharesAndCryptoKeepsItsTickerAndPrice() {
        Asset grayscale = holding(shares, "GBTC", "4", "50.00", "USD");
        UpdateAssetRequest request = new UpdateAssetRequest();
        request.setCategoryId(crypto.getId());

        AssetResponse response = service.update(user, 7, own(grayscale, request));

        assertThat(response.getCategory().getPriceSource()).isEqualTo(PriceSource.CRYPTO);
        assertThat(response.getTickerSymbol()).isEqualTo("GBTC");
        assertThat(response.getCurrency()).isEqualTo("USD");
        assertThat(response.getValue()).isEqualByComparingTo("200.00");
    }

    @Test
    void aBlankTickerOnAManualAssetCountsAsNotSent() {
        CreateAssetRequest request = createRequest("Savings", cash);
        request.setManualValue(new BigDecimal("100.00"));
        request.setTickerSymbol(""); // a form may send its hidden field empty

        assertThat(service.create(user, request).getValue()).isEqualByComparingTo("100.00");
    }

    @Test
    void aManualAssetRefusesAQuantityOnCreateAndATickerOnUpdate() {
        CreateAssetRequest withQuantity = createRequest("Savings", cash);
        withQuantity.setManualValue(new BigDecimal("100.00"));
        withQuantity.setQuantity(BigDecimal.ONE);
        UpdateAssetRequest withTicker = new UpdateAssetRequest();
        withTicker.setTickerSymbol("AAPL");

        assertThatThrownBy(() -> service.create(user, withQuantity))
                .hasMessage("Cash is valued by hand, so it takes a value, not a ticker or quantity");
        assertThatThrownBy(() -> service.update(user, 7, own(manual(cash, "100.00", "AUD"), withTicker)))
                .hasMessage("Cash is valued by hand, so it takes a value, not a ticker or quantity");
    }

    @Test
    void aRefreshWritesThePriceTheQuotesCurrencyAndItsAsOfTime() {
        Asset apple = unpriced(shares, "AAPL", "10");
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(apple));
        quoted("AAPL", "349.08", "USD", AS_OF);

        RefreshPricesResponse response = service.refreshPrices(user, null);

        AssetResponse refreshed = response.getAssets().get(0);
        assertThat(refreshed.getLastLivePrice()).isEqualByComparingTo("349.08");
        assertThat(refreshed.getCurrency()).isEqualTo("USD");
        assertThat(refreshed.getValue()).isEqualByComparingTo("3490.80");
        assertThat(refreshed.getDisplayValue()).isEqualByComparingTo("5236.20"); // x 1.5
        assertThat(response.getFailures()).isEmpty();

        // the quote's own time, not the moment we wrote it: a close from weeks ago
        // still reads as weeks ago (PRD 4.3.4)
        assertThat(response.getRefreshedAt()).isAfter(LocalDateTime.now().minusMinutes(1));
        assertThat(refreshed.getLastPriceUpdatedAt())
                .isEqualTo(LocalDateTime.ofInstant(AS_OF, ZoneId.systemDefault()))
                .isBefore(response.getRefreshedAt().minusDays(7));
    }

    @Test
    void aTickerYahooDoesNotKnowKeepsItsLastPriceAndIsReportedAsNotFound() {
        Asset typo = holding(shares, "APPL", "10", "349.08", "USD");
        typo.setId(7);
        typo.setLastPriceUpdatedAt(LocalDateTime.ofInstant(AS_OF, ZoneId.systemDefault()));
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(typo));
        feedAnswers("APPL", new PriceResult.NotFound("APPL"));

        RefreshPricesResponse response = service.refreshPrices(user, null);

        PriceFailure failure = response.getFailures().get(0);
        assertThat(failure.getReason()).isEqualTo(PriceFailureReason.NOT_FOUND);
        assertThat(failure.getAssetId()).isEqualTo(7);
        assertThat(failure.getTickerSymbol()).isEqualTo("APPL");

        // the row is still in the list, still worth what it was
        AssetResponse unchanged = response.getAssets().get(0);
        assertThat(unchanged.getLastLivePrice()).isEqualByComparingTo("349.08");
        assertThat(unchanged.getLastPriceUpdatedAt())
                .isEqualTo(LocalDateTime.ofInstant(AS_OF, ZoneId.systemDefault()));
        verify(assetRepository, never()).save(any());
    }

    @Test
    void aQuoteInACurrencyTheFxFeedDoesNotCoverIsRefused() {
        // HKD is neither a display currency nor in the latest rate set, so converting
        // it would throw on every later read of this row and of the whole portfolio
        when(fxRateRepository.findCurrencyCodesOn(RATE_DAY)).thenReturn(List.of("USD", "AUD", "JPY"));
        Asset tencent = unpriced(shares, "0700.HK", "100");
        tencent.setId(7);
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(tencent));
        quoted("0700.HK", "612.50", "HKD", AS_OF);

        RefreshPricesResponse response = service.refreshPrices(user, null);

        assertThat(response.getFailures().get(0).getReason())
                .isEqualTo(PriceFailureReason.CURRENCY_UNSUPPORTED);
        AssetResponse unchanged = response.getAssets().get(0);
        assertThat(unchanged.getCurrency()).isEqualTo("AUD"); // still the placeholder
        assertThat(unchanged.getLastLivePrice()).isNull();
        assertThat(unchanged.getValue()).isEqualByComparingTo("0");
        verify(assetRepository, never()).save(any());
    }

    @Test
    void aQuoteInAnyCurrencyTheFxFeedCoversIsStored() {
        when(fxRateRepository.findCurrencyCodesOn(RATE_DAY)).thenReturn(List.of("USD", "AUD", "JPY"));
        rate("JPY", "150");
        Asset toyota = unpriced(shares, "7203.T", "100");
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(toyota));
        quoted("7203.T", "3000", "JPY", AS_OF);

        AssetResponse response = service.refreshPrices(user, null).getAssets().get(0);

        assertThat(response.getCurrency()).isEqualTo("JPY");
        assertThat(response.getValue()).isEqualByComparingTo("300000"); // JPY has no minor unit
        assertThat(response.getDisplayValue()).isEqualByComparingTo("3000.00"); // x 1.5 / 150
    }

    @Test
    void aSourceNarrowsTheRefreshToThatPagesHoldings() {
        Asset bitcoin = unpriced(crypto, "BTC-USD", "0.5");
        when(assetRepository.findByUserAndPriceSourceOrdered(user, PriceSource.CRYPTO))
                .thenReturn(List.of(bitcoin));
        quoted("BTC-USD", "60000", "USD", AS_OF);

        RefreshPricesResponse response = service.refreshPrices(user, PriceSource.CRYPTO);

        assertThat(response.getAssets()).hasSize(1);
        assertThat(response.getAssets().get(0).getValue()).isEqualByComparingTo("30000.00");
        // the Shares page's holdings were never asked for, let alone priced
        verify(assetRepository, never()).findLivePricedByUserOrdered(any());
    }

    @Test
    void twoHoldingsOfTheSameTickerAreBothPricedFromOneLookup() {
        Asset mine = unpriced(crypto, "BTC-USD", "0.5");
        Asset cold = unpriced(crypto, "BTC-USD", "1.5");
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(mine, cold));
        quoted("BTC-USD", "60000", "USD", AS_OF);

        RefreshPricesResponse response = service.refreshPrices(user, null);

        assertThat(response.getAssets()).extracting(AssetResponse::getValue)
                .containsExactly(new BigDecimal("30000.00"), new BigDecimal("90000.00"));
        // PriceService dedupes and caches by symbol; it is asked once, with both rows'
        // tickers, rather than once per row
        verify(priceService).quotes(List.of("BTC-USD", "BTC-USD"));
    }

    @Test
    void aRefreshWithNoHoldingsIsAnEmptyRefreshNotAnError() {
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of());
        when(priceService.quotes(List.of())).thenReturn(Map.of());

        RefreshPricesResponse response = service.refreshPrices(user, null);

        assertThat(response.getAssets()).isEmpty();
        assertThat(response.getFailures()).isEmpty();
        assertThat(response.getRefreshedAt()).isNotNull();
    }

    @Test
    void aFeedThatIsDownKeepsTheLastPriceAndIsReportedAsUnavailable() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        when(assetRepository.findLivePricedByUserOrdered(user)).thenReturn(List.of(apple));
        feedAnswers("AAPL", new PriceResult.Unavailable("AAPL"));

        RefreshPricesResponse response = service.refreshPrices(user, null);

        assertThat(response.getFailures().get(0).getReason())
                .isEqualTo(PriceFailureReason.UNAVAILABLE);
        assertThat(response.getAssets().get(0).getLastLivePrice()).isEqualByComparingTo("349.08");
        verify(assetRepository, never()).save(any());
    }

    @Test
    void aPriceSourceNarrowsTheListToThatPagesHoldings() {
        Asset apple = holding(shares, "AAPL", "10", "349.08", "USD");
        when(assetRepository.findByUserAndPriceSourceOrdered(user, PriceSource.STOCK))
                .thenReturn(List.of(apple));

        List<AssetResponse> responses = service.findAll(user, PriceSource.STOCK);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getTickerSymbol()).isEqualTo("AAPL");
        verify(assetRepository, never()).findByUserOrdered(user);
    }

    @Test
    void noPriceSourceListsEveryAssetWhicheverWayItIsValued() {
        when(assetRepository.findByUserOrdered(user)).thenReturn(
                List.of(manual(cash, "100.00", "AUD"), holding(shares, "AAPL", "10", "349.08", "USD")));

        List<AssetResponse> responses = service.findAll(user, null);

        assertThat(responses).extracting(AssetResponse::getName).containsExactly("Savings", "AAPL");
    }

    // ---- helpers ----

    // a holding as 5.2 creates one: ticker and quantity, no price yet, the
    // preferred currency as a placeholder
    private Asset unpriced(AssetCategory category, String ticker, String quantity) {
        Asset asset = holding(category, ticker, quantity, "1", user.getPreferredCurrency());
        asset.setLastLivePrice(null);
        return asset;
    }

    private void quoted(String symbol, String price, String currency, Instant asOf) {
        feedAnswers(symbol, new PriceResult.Found(
                new PriceQuote(symbol, new BigDecimal(price), currency, asOf)));
    }

    // what the feed comes back with for one symbol, found or not
    private void feedAnswers(String symbol, PriceResult result) {
        quotes.put(symbol, result);
        lenient().when(priceService.quotes(any())).thenReturn(quotes);
    }

    // the row under update: findByIdAndUser returns it, and any category the request
    // names resolves
    private UpdateAssetRequest own(Asset asset, UpdateAssetRequest request) {
        when(assetRepository.findByIdAndUser(7, user)).thenReturn(Optional.of(asset));
        for (AssetCategory category : List.of(cash, shares, crypto)) {
            lenient().when(assetCategoryRepository.findById(category.getId())).thenReturn(Optional.of(category));
        }
        return request;
    }

    private Asset holding(AssetCategory category, String ticker, String quantity, String price, String currency) {
        Asset asset = new Asset();
        asset.setUser(user);
        asset.setName(ticker);
        asset.setCategory(category);
        asset.setTickerSymbol(ticker);
        asset.setQuantity(new BigDecimal(quantity));
        asset.setLastLivePrice(new BigDecimal(price));
        asset.setCurrency(currency);
        return asset;
    }

    private Asset manual(AssetCategory category, String value, String currency) {
        Asset asset = new Asset();
        asset.setUser(user);
        asset.setName("Savings");
        asset.setCategory(category);
        asset.setManualValue(new BigDecimal(value));
        asset.setCurrency(currency);
        return asset;
    }

    private CreateAssetRequest createRequest(String name, AssetCategory category) {
        lenient().when(assetCategoryRepository.findById(category.getId())).thenReturn(Optional.of(category));
        CreateAssetRequest request = new CreateAssetRequest();
        request.setName(name);
        request.setCategoryId(category.getId());
        return request;
    }

    private void rate(String code, String unitsPerUsd) {
        lenient().when(fxRateRepository.findById(new FxRateId(code, RATE_DAY)))
                .thenReturn(Optional.of(new FxRate(new FxRateId(code, RATE_DAY), new BigDecimal(unitsPerUsd))));
    }

    private static AssetCategory category(int id, String name, PriceSource priceSource) {
        AssetCategory category = new AssetCategory();
        category.setId(id);
        category.setName(name);
        category.setPriceSource(priceSource);
        return category;
    }
}
