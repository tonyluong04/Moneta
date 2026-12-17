package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.AssetCategorySummary;
import com.networthtracker.backend.dto.AssetResponse;
import com.networthtracker.backend.dto.CreateAssetRequest;
import com.networthtracker.backend.dto.PriceFailure;
import com.networthtracker.backend.dto.PriceFailureReason;
import com.networthtracker.backend.dto.RefreshPricesResponse;
import com.networthtracker.backend.dto.UpdateAssetRequest;
import com.networthtracker.backend.entity.Asset;
import com.networthtracker.backend.entity.AssetCategory;
import com.networthtracker.backend.entity.PriceSource;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.AssetCategoryRepository;
import com.networthtracker.backend.repository.AssetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AssetService {

    private final AssetRepository assetRepository;
    private final AssetCategoryRepository assetCategoryRepository;
    private final CurrencyConverter currencyConverter;
    private final PriceService priceService;
    private final CurrencyService currencyService;

    public AssetService(AssetRepository assetRepository,
                        AssetCategoryRepository assetCategoryRepository,
                        CurrencyConverter currencyConverter,
                        PriceService priceService,
                        CurrencyService currencyService) {
        this.assetRepository = assetRepository;
        this.assetCategoryRepository = assetCategoryRepository;
        this.currencyConverter = currencyConverter;
        this.priceService = priceService;
        this.currencyService = currencyService;
    }

    /**
     * Every asset the user owns, in card order — ordered by the query, not here.
     * A priceSource narrows it to one holdings page's own (PRD §4.3.4); null is
     * the whole portfolio, the same shape of argument as refreshPrices takes.
     */
    public List<AssetResponse> findAll(User user, PriceSource priceSource) {
        List<Asset> assets = priceSource == null
                ? assetRepository.findByUserOrdered(user)
                : assetRepository.findByUserAndPriceSourceOrdered(user, priceSource);

        List<AssetResponse> responses = new ArrayList<>();
        for (Asset asset : assets) {
            responses.add(toResponse(asset, user));
        }
        return responses;
    }

    /** One asset, by id — only if it belongs to this user. */
    public AssetResponse findOne(User user, Integer id) {
        return toResponse(requireOwn(user, id), user);
    }

    /**
     * The category decides what the request must carry: a value for a category
     * valued by hand, a ticker and a quantity for Shares and Crypto (PRD §4.3.3).
     */
    @Transactional
    public AssetResponse create(User user, CreateAssetRequest request) {
        AssetCategory category = resolveCategory(request.getCategoryId());

        Asset asset = new Asset();
        asset.setUser(user);
        asset.setName(request.getName().trim());
        asset.setCategory(category);
        asset.setNotes(request.getNotes());

        if (category.isLivePriced()) {
            String ticker = normaliseTicker(request.getTickerSymbol());
            refuseManualValue(category, request.getManualValue());
            requireHolding(category, ticker, request.getQuantity());
            asset.setTickerSymbol(ticker);
            asset.setQuantity(request.getQuantity());
            // a placeholder: the request's currency is ignored and the first refresh
            // (5.3) sets the quote's. Until then the holding is worth 0, so the label
            // cannot skew a total
            asset.setCurrency(user.getPreferredCurrency());
        } else {
            refuseHolding(category, request.getTickerSymbol(), request.getQuantity());
            requireManualValue(request.getManualValue());
            asset.setManualValue(request.getManualValue());
            asset.setCurrency(user.currencyOrPreferred(request.getCurrency()));
        }

        asset = assetRepository.save(asset);
        return toResponse(asset, user);
    }

    /**
     * Partial update: only the fields actually sent are applied, within the rules of
     * the category the row ends up in. Moving between a manual category and Shares
     * or Crypto swaps one way of valuing for the other, so the request must carry
     * the new one and the old one is cleared.
     */
    @Transactional
    public AssetResponse update(User user, Integer id, UpdateAssetRequest request) {
        Asset asset = requireOwn(user, id);
        boolean wasLivePriced = asset.isLivePriced();

        if (request.getName() != null) {
            asset.setName(request.getName().trim());
        }
        if (request.getCategoryId() != null) {
            asset.setCategory(resolveCategory(request.getCategoryId()));
        }
        if (request.getNotes() != null) {
            asset.setNotes(request.getNotes());
        }

        if (asset.isLivePriced()) {
            updateHolding(user, asset, request, wasLivePriced);
        } else {
            updateManual(user, asset, request, wasLivePriced);
        }

        asset = assetRepository.save(asset);
        return toResponse(asset, user);
    }

    private void updateHolding(User user, Asset asset, UpdateAssetRequest request, boolean wasLivePriced) {
        AssetCategory category = asset.getCategory();
        refuseManualValue(category, request.getManualValue());

        String sentTicker = normaliseTicker(request.getTickerSymbol());
        String ticker = sentTicker != null ? sentTicker : asset.getTickerSymbol();
        BigDecimal quantity = request.getQuantity() != null ? request.getQuantity() : asset.getQuantity();
        requireHolding(category, ticker, quantity);

        if (!wasLivePriced) {
            // from a manual category: the typed value goes, and the currency becomes
            // the same placeholder a new holding gets
            asset.setManualValue(null);
            asset.setCurrency(user.getPreferredCurrency());
        }
        if (!ticker.equals(asset.getTickerSymbol())) {
            // the last price was another symbol's
            asset.setLastLivePrice(null);
            asset.setLastPriceUpdatedAt(null);
        }
        asset.setTickerSymbol(ticker);
        asset.setQuantity(quantity);
        // request.getCurrency() is ignored: the quote decides (PRD §4.3.3)
    }

    private void updateManual(User user, Asset asset, UpdateAssetRequest request, boolean wasLivePriced) {
        AssetCategory category = asset.getCategory();
        refuseHolding(category, request.getTickerSymbol(), request.getQuantity());

        if (wasLivePriced) {
            // from Shares or Crypto: the holding goes, and a value must replace it.
            // the old currency was the quote's, not the user's choice
            requireManualValue(request.getManualValue());
            asset.setTickerSymbol(null);
            asset.setQuantity(null);
            asset.setLastLivePrice(null);
            asset.setLastPriceUpdatedAt(null);
            asset.setCurrency(user.currencyOrPreferred(request.getCurrency()));
        } else if (request.getCurrency() != null) {
            asset.setCurrency(request.getCurrency());
        }
        if (request.getManualValue() != null) {
            asset.setManualValue(request.getManualValue());
        }
    }

    private static void requireHolding(AssetCategory category, String ticker, BigDecimal quantity) {
        if (ticker == null || quantity == null) {
            throw new IllegalArgumentException(category.getName() + " needs a ticker and a quantity");
        }
    }

    private static void refuseManualValue(AssetCategory category, BigDecimal manualValue) {
        if (manualValue != null) {
            throw new IllegalArgumentException(
                    category.getName() + " is valued from its ticker and quantity, not a typed value");
        }
    }

    private static void requireManualValue(BigDecimal manualValue) {
        if (manualValue == null) {
            throw new IllegalArgumentException("Value is required");
        }
    }

    // a blank ticker counts as not sent, as it does for a holding: a form may send ""
    // for a field it hides
    private static void refuseHolding(AssetCategory category, String ticker, BigDecimal quantity) {
        if (normaliseTicker(ticker) != null || quantity != null) {
            throw new IllegalArgumentException(
                    category.getName() + " is valued by hand, so it takes a value, not a ticker or quantity");
        }
    }

    // the spelling PriceService looks up and caches by; blank means not sent
    private static String normaliseTicker(String ticker) {
        if (ticker == null || ticker.isBlank()) {
            return null;
        }
        return ticker.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Fetch a live price for each of the user's holdings and write it down
     * (PRD §4.3.7). Shares and Crypto are worth quantity × last price, so until this
     * has run at least once they are worth nothing at all.
     *
     * @param priceSource one source only, for a single holdings page; null for every
     *                    live-priced holding, as the manage panel's button sends
     */
    @Transactional
    public RefreshPricesResponse refreshPrices(User user, PriceSource priceSource) {
        List<Asset> holdings = priceSource == null
                ? assetRepository.findLivePricedByUserOrdered(user)
                : assetRepository.findByUserAndPriceSourceOrdered(user, priceSource);

        List<String> symbols = new ArrayList<>();
        for (Asset holding : holdings) {
            symbols.add(holding.getTickerSymbol());
        }
        // one lookup per distinct symbol, however many rows hold it
        Map<String, PriceResult> quotes = priceService.quotes(symbols);

        List<AssetResponse> assets = new ArrayList<>();
        List<PriceFailure> failures = new ArrayList<>();
        for (Asset holding : holdings) {
            // by the normalised spelling: that is the key quotes() came back with
            PriceResult result = quotes.get(normaliseTicker(holding.getTickerSymbol()));
            PriceFailureReason reason = applyQuote(holding, result);
            if (reason != null) {
                failures.add(new PriceFailure(holding.getId(), holding.getTickerSymbol(), reason));
            } else {
                assetRepository.save(holding);
            }
            assets.add(toResponse(holding, user));
        }

        RefreshPricesResponse response = new RefreshPricesResponse();
        response.setRefreshedAt(LocalDateTime.now());
        response.setAssets(assets);
        response.setFailures(failures);
        return response;
    }

    /**
     * Write one quote onto one holding, or say why it could not be written. A
     * failure never clears what is already there: the row keeps its last price and
     * the page shows it with a warning (PRD §4.3.7).
     *
     * @return null when the price was written, otherwise the reason it was not
     */
    private PriceFailureReason applyQuote(Asset holding, PriceResult result) {
        if (result instanceof PriceResult.NotFound) {
            return PriceFailureReason.NOT_FOUND;
        }
        if (!(result instanceof PriceResult.Found found)) {
            // Unavailable, or no entry at all for a symbol we asked about
            return PriceFailureReason.UNAVAILABLE;
        }
        PriceQuote quote = found.quote();
        if (!currencyService.isSupportedCurrency(quote.currency())) {
            // storing it would break far more than this row: every later read of the
            // asset, the holdings page and the portfolio summary all convert through
            // CurrencyConverter, which throws on a currency with no rate
            return PriceFailureReason.CURRENCY_UNSUPPORTED;
        }
        holding.setLastLivePrice(quote.price());
        holding.setCurrency(quote.currency());
        // the quote's own time, not ours: see RefreshPricesResponse. Instant to
        // LocalDateTime in the server's zone, the same clock every other timestamp
        // in the schema is written on
        holding.setLastPriceUpdatedAt(LocalDateTime.ofInstant(quote.asOf(), ZoneId.systemDefault()));
        return null;
    }

    @Transactional
    public void delete(User user, Integer id) {
        assetRepository.delete(requireOwn(user, id));
    }

    /**
     * Turn an incoming categoryId into a category. No ownership check: the set is
     * seeded and shared, so any valid id is one this user may file an asset under.
     */
    private AssetCategory resolveCategory(Integer categoryId) {
        return assetCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found"));
    }

    /**
     * Load by id AND user, so another account's row is simply "not found" rather
     * than forbidden — the same guard the budget rows use.
     */
    private Asset requireOwn(User user, Integer id) {
        return assetRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new IllegalArgumentException("Asset not found"));
    }

    /**
     * The native value and currency go out untouched; displayValue is the same
     * worth in the user's preferred currency, rounded once (PRD §4.5.3).
     */
    private AssetResponse toResponse(Asset asset, User user) {
        String target = user.getPreferredCurrency();
        AssetCategory category = asset.getCategory();

        AssetCategorySummary categorySummary = new AssetCategorySummary();
        categorySummary.setId(category.getId());
        categorySummary.setName(category.getName());
        categorySummary.setPriceSource(category.getPriceSource());

        AssetResponse response = new AssetResponse();
        response.setId(asset.getId());
        response.setName(asset.getName());
        response.setCategory(categorySummary);
        response.setCurrency(asset.getCurrency());
        response.setManualValue(asset.getManualValue());
        response.setTickerSymbol(asset.getTickerSymbol());
        response.setQuantity(asset.getQuantity());
        response.setLastLivePrice(asset.getLastLivePrice());
        response.setLastPriceUpdatedAt(asset.getLastPriceUpdatedAt());
        // ask the entity what it is worth, never read manualValue here: for a holding
        // it is quantity x price, which can run to 20 decimal places
        response.setValue(currencyConverter.round(asset.getValue(), asset.getCurrency()));
        response.setDisplayValue(currencyConverter.convertAndRound(
                asset.getValue(), asset.getCurrency(), target));
        response.setDisplayCurrency(target);
        response.setNotes(asset.getNotes());
        response.setCreatedAt(asset.getCreatedAt());
        response.setUpdatedAt(asset.getUpdatedAt());
        return response;
    }
}
