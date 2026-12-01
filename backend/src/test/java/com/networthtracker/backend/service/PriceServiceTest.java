package com.networthtracker.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.GET;

/**
 * The seam is quote / quotes, with Yahoo's HTTP mocked and a clock the test can
 * move forward, so parsing, normalising and the 15-minute cache are all observed
 * from outside.
 */
class PriceServiceTest {

    private static final String BASE = "http://yahoo.test";
    private static final Instant NOW = Instant.parse("2026-11-24T00:00:00Z");

    private MockRestServiceServer yahoo;
    private MovableClock clock;
    private PriceService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        yahoo = MockRestServiceServer.bindTo(builder).build();
        clock = new MovableClock(NOW);
        service = new PriceService(builder, BASE, clock);
    }

    @Test
    void readsPriceCurrencyAndYahoosOwnPriceTime() {
        expectChart("AAPL", chart("USD", "349.08", 1795467601L));

        PriceResult result = service.quote("AAPL");

        assertThat(result).isInstanceOf(PriceResult.Found.class);
        PriceQuote quote = ((PriceResult.Found) result).quote();
        assertThat(quote.symbol()).isEqualTo("AAPL");
        assertThat(quote.price()).isEqualByComparingTo("349.08");
        assertThat(quote.currency()).isEqualTo("USD");
        assertThat(quote.asOf()).isEqualTo(Instant.ofEpochSecond(1795467601L));
        yahoo.verify();
    }

    @Test
    void londonPenceAreNormalisedToPounds() {
        expectChart("VOD.L", chart("GBp", "102.85", 1795452957L));

        PriceQuote quote = found(service.quote("VOD.L"));

        assertThat(quote.currency()).isEqualTo("GBP");
        assertThat(quote.price()).isEqualByComparingTo("1.0285");
    }

    @Test
    void johannesburgCentsAreNormalisedToRand() {
        expectChart("NPN.JO", chart("ZAc", "450000", 1795452957L));

        PriceQuote quote = found(service.quote("NPN.JO"));

        assertThat(quote.currency()).isEqualTo("ZAR");
        assertThat(quote.price()).isEqualByComparingTo("4500");
    }

    @Test
    void unknownTickerIsNotFound() {
        yahoo.expect(requestTo(chartUrl("NOPE123")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON).body(
                        "{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\","
                                + "\"description\":\"No data found, symbol may be delisted\"}}}"));

        assertThat(service.quote("NOPE123")).isEqualTo(new PriceResult.NotFound("NOPE123"));
    }

    @Test
    void serverErrorIsUnavailable() {
        yahoo.expect(requestTo(chartUrl("AAPL")))
                .andRespond(withServerError());

        assertThat(service.quote("AAPL")).isEqualTo(new PriceResult.Unavailable("AAPL"));
    }

    @Test
    void aTimeoutIsUnavailable() {
        yahoo.expect(requestTo(chartUrl("AAPL")))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThat(service.quote("AAPL")).isEqualTo(new PriceResult.Unavailable("AAPL"));
    }

    @Test
    void aMissingTickerIsNotFoundWithoutAskingYahoo() {
        assertThat(service.quote(null)).isEqualTo(new PriceResult.NotFound(""));
        assertThat(service.quote("  ")).isEqualTo(new PriceResult.NotFound(""));
        yahoo.verify(); // no request was made
    }

    @Test
    void rateLimitIsUnavailableNotNotFound() {
        yahoo.expect(requestTo(chartUrl("AAPL")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThat(service.quote("AAPL")).isEqualTo(new PriceResult.Unavailable("AAPL"));
    }

    @Test
    void aPriceThatIsNotPositiveIsUnavailable() {
        expectChart("AAPL", chart("USD", "0", 1795467601L));

        assertThat(service.quote("AAPL")).isEqualTo(new PriceResult.Unavailable("AAPL"));
    }

    @Test
    void aBodyWithoutAPriceIsUnavailable() {
        expectChart("AAPL", "{\"chart\":{\"result\":[{\"meta\":{\"currency\":\"USD\"}}]}}");

        assertThat(service.quote("AAPL")).isEqualTo(new PriceResult.Unavailable("AAPL"));
    }

    @Test
    void aRepeatWithinFifteenMinutesIsServedFromTheCache() {
        expectChart("AAPL", chart("USD", "349.08", 1795467601L)); // exactly one request

        service.quote("AAPL");
        clock.advance(Duration.ofMinutes(14));
        PriceQuote again = found(service.quote(" aapl "));

        assertThat(again.price()).isEqualByComparingTo("349.08");
        yahoo.verify();
    }

    @Test
    void afterFifteenMinutesTheFeedIsAskedAgain() {
        expectChart("AAPL", chart("USD", "349.08", 1795467601L));
        expectChart("AAPL", chart("USD", "350.00", 1795468500L));

        service.quote("AAPL");
        clock.advance(Duration.ofMinutes(15));
        PriceQuote fresh = found(service.quote("AAPL"));

        assertThat(fresh.price()).isEqualByComparingTo("350.00");
        yahoo.verify();
    }

    @Test
    void aFailureIsNotCachedSoTheNextCallRetries() {
        yahoo.expect(requestTo(chartUrl("AAPL")))
                .andRespond(withServerError());
        expectChart("AAPL", chart("USD", "349.08", 1795467601L));

        service.quote("AAPL");
        PriceQuote retried = found(service.quote("AAPL"));

        assertThat(retried.price()).isEqualByComparingTo("349.08");
        yahoo.verify();
    }

    @Test
    void quotesFetchesEachDistinctSymbolOnceAndKeysByNormalisedSymbol() {
        expectChart("AAPL", chart("USD", "349.08", 1795467601L));
        expectChart("BTC-USD", chart("USD", "60371.89", 1795506020L));

        Map<String, PriceResult> results = service.quotes(List.of("AAPL", "btc-usd", " aapl"));

        assertThat(results).containsOnlyKeys("AAPL", "BTC-USD");
        assertThat(found(results.get("BTC-USD")).price()).isEqualByComparingTo("60371.89");
        yahoo.verify();
    }

    // ---- helpers ----

    private static PriceQuote found(PriceResult result) {
        assertThat(result).isInstanceOf(PriceResult.Found.class);
        return ((PriceResult.Found) result).quote();
    }

    private static String chartUrl(String symbol) {
        return BASE + "/v8/finance/chart/" + symbol + "?range=1d&interval=1d";
    }

    private void expectChart(String symbol, String body) {
        yahoo.expect(requestTo(chartUrl(symbol)))
                .andExpect(method(GET))
                // without it yahoo answers every request with a 429
                .andExpect(header(HttpHeaders.USER_AGENT, "Moneta/1.0"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    /** The parts of a real v8 chart response the service reads, plus one it ignores. */
    private static String chart(String currency, String price, long time) {
        return """
                {"chart":{"result":[{"meta":{"currency":"%s","symbol":"X",
                "regularMarketPrice":%s,"regularMarketTime":%d,"instrumentType":"EQUITY"}}],
                "error":null}}
                """.formatted(currency, price, time);
    }

    /** A clock the test can move forward, to step past the cache lifetime. */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
