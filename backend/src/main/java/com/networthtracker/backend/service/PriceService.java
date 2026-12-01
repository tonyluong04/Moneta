package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.YahooChartResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live prices for shares and crypto from Yahoo Finance's v8 chart endpoint — the
 * one provider for both (PRD §4.3.7), so this is the only class a provider swap
 * would touch.
 */
@Service
public class PriceService {

    private static final Logger log = LoggerFactory.getLogger(PriceService.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String USER_AGENT = "Moneta/1.0";

    /**
     * Quotes Yahoo gives in a currency's hundredth: London in pence, Tel Aviv in
     * agorot, Johannesburg in cents. Each maps to its whole-unit currency, and the
     * price is divided by 100 (PRD §4.3.7). Every other code passes through as is.
     */
    private static final Map<String, String> SUB_UNIT_TO_CURRENCY = Map.of(
            "GBp", "GBP",
            "ILA", "ILS",
            "ZAc", "ZAR");
    private static final BigDecimal SUB_UNITS_PER_UNIT = BigDecimal.valueOf(100);
    // matches last_live_price's 10 decimal places (task 5.2): small coins trade at fractions of a cent
    private static final int PRICE_SCALE = 10;

    // PRD §4.3.7: keeps repeated refreshes off Yahoo's rate limit
    private static final Duration CACHE_LIFETIME = Duration.ofMinutes(15);

    private final RestClient yahooClient;
    private final Clock clock;

    // successes only, keyed by normalised symbol; a failure is retried next time.
    // in memory, so a restart simply starts cold
    private final Map<String, CachedQuote> cache = new ConcurrentHashMap<>();

    private record CachedQuote(PriceQuote quote, Instant fetchedAt) {
    }

    @Autowired
    public PriceService(@Value("${moneta.prices.url}") String baseUrl) {
        this(timeoutBuilder(), baseUrl, Clock.systemUTC());
    }

    // tests bind a mock server to the builder and pass a clock they can move
    PriceService(RestClient.Builder builder, String baseUrl, Clock clock) {
        this.yahooClient = builder
                .baseUrl(baseUrl)
                // yahoo answers java's default agent with a 429; naming the app is enough
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .build();
        this.clock = clock;
    }

    /**
     * The latest price for one ticker, from the cache when it was fetched under 15
     * minutes ago. Never throws: every failure is logged and comes back as
     * NotFound or Unavailable.
     */
    public PriceResult quote(String symbol) {
        String normalised = normalise(symbol);
        if (normalised.isEmpty()) {
            return new PriceResult.NotFound(normalised); // nothing to ask Yahoo for
        }
        Instant now = clock.instant();

        CachedQuote cached = cache.get(normalised);
        if (cached != null && now.isBefore(cached.fetchedAt().plus(CACHE_LIFETIME))) {
            return new PriceResult.Found(cached.quote());
        }

        PriceResult result = fetch(normalised);
        if (result instanceof PriceResult.Found found) {
            cache.put(normalised, new CachedQuote(found.quote(), now));
        }
        return result;
    }

    /**
     * Prices for several tickers, for a refresh: each distinct symbol once, one
     * after another — Yahoo answers bursts of parallel requests with 429s. Keyed
     * by the normalised symbol, in first-seen order.
     */
    public Map<String, PriceResult> quotes(Collection<String> symbols) {
        Map<String, PriceResult> results = new LinkedHashMap<>();
        for (String symbol : symbols) {
            String normalised = normalise(symbol);
            if (!results.containsKey(normalised)) {
                results.put(normalised, quote(normalised));
            }
        }
        return results;
    }

    // yahoo symbols are case-insensitive; one spelling means one cache entry and one request.
    // null becomes "" so it is NotFound, like a blank ticker, rather than a thrown NPE
    private static String normalise(String symbol) {
        return symbol == null ? "" : symbol.trim().toUpperCase(Locale.ROOT);
    }

    private PriceResult fetch(String normalised) {
        YahooChartResponse response;
        try {
            response = yahooClient.get()
                    .uri("/v8/finance/chart/{symbol}?range=1d&interval=1d", normalised)
                    .retrieve()
                    .body(YahooChartResponse.class);
        } catch (HttpClientErrorException.NotFound e) {
            log.info("Yahoo has no symbol {}", normalised);
            return new PriceResult.NotFound(normalised);
        } catch (RuntimeException e) {
            // 5xx, 429, timeouts, unparseable bodies — the feed, not the ticker
            log.warn("Price fetch for {} failed: {}", normalised, e.getMessage());
            return new PriceResult.Unavailable(normalised);
        }
        return toResult(normalised, response);
    }

    private PriceResult toResult(String symbol, YahooChartResponse response) {
        List<YahooChartResponse.Result> results =
                response == null || response.getChart() == null ? null : response.getChart().getResult();
        if (results == null || results.isEmpty()) {
            // Yahoo answered without a result for the symbol: the same answer as a 404
            log.info("Yahoo returned no result for {}", symbol);
            return new PriceResult.NotFound(symbol);
        }

        YahooChartResponse.Meta meta = results.get(0).getMeta();
        if (meta == null || meta.getRegularMarketPrice() == null || meta.getCurrency() == null
                || meta.getRegularMarketTime() == null || meta.getRegularMarketPrice().signum() <= 0) {
            log.warn("Yahoo returned no usable price for {}", symbol);
            return new PriceResult.Unavailable(symbol);
        }

        BigDecimal price = meta.getRegularMarketPrice();
        String currency = meta.getCurrency();
        String wholeUnit = SUB_UNIT_TO_CURRENCY.get(currency);
        if (wholeUnit != null) {
            price = price.divide(SUB_UNITS_PER_UNIT, PRICE_SCALE, RoundingMode.HALF_EVEN);
            currency = wholeUnit;
        }
        return new PriceResult.Found(new PriceQuote(
                symbol, price, currency, Instant.ofEpochSecond(meta.getRegularMarketTime())));
    }

    // a hung feed must not hold up a refresh request
    private static RestClient.Builder timeoutBuilder() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
