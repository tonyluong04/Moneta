package com.networthtracker.backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

/**
 * The slice of Yahoo's v8 chart response that PriceService reads:
 * {@code chart.result[0].meta}. Everything else in the payload is ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class YahooChartResponse {

    private Chart chart;

    public YahooChartResponse() {}

    public Chart getChart() {
        return chart;
    }

    public void setChart(Chart chart) {
        this.chart = chart;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Chart {
        private List<Result> result;

        public Chart() {}

        public List<Result> getResult() {
            return result;
        }

        public void setResult(List<Result> result) {
            this.result = result;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Result {
        private Meta meta;

        public Result() {}

        public Meta getMeta() {
            return meta;
        }

        public void setMeta(Meta meta) {
            this.meta = meta;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Meta {
        private String currency;
        private BigDecimal regularMarketPrice;
        private Long regularMarketTime; // unix seconds

        public Meta() {}

        public String getCurrency() {
            return currency;
        }

        public void setCurrency(String currency) {
            this.currency = currency;
        }

        public BigDecimal getRegularMarketPrice() {
            return regularMarketPrice;
        }

        public void setRegularMarketPrice(BigDecimal regularMarketPrice) {
            this.regularMarketPrice = regularMarketPrice;
        }

        public Long getRegularMarketTime() {
            return regularMarketTime;
        }

        public void setRegularMarketTime(Long regularMarketTime) {
            this.regularMarketTime = regularMarketTime;
        }
    }
}
