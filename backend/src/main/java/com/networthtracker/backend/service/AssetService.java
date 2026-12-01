package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.AssetCategorySummary;
import com.networthtracker.backend.dto.AssetResponse;
import com.networthtracker.backend.dto.CreateAssetRequest;
import com.networthtracker.backend.dto.UpdateAssetRequest;
import com.networthtracker.backend.entity.Asset;
import com.networthtracker.backend.entity.AssetCategory;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.AssetCategoryRepository;
import com.networthtracker.backend.repository.AssetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AssetService {

    private final AssetRepository assetRepository;
    private final AssetCategoryRepository assetCategoryRepository;
    private final CurrencyConverter currencyConverter;

    public AssetService(AssetRepository assetRepository,
                        AssetCategoryRepository assetCategoryRepository,
                        CurrencyConverter currencyConverter) {
        this.assetRepository = assetRepository;
        this.assetCategoryRepository = assetCategoryRepository;
        this.currencyConverter = currencyConverter;
    }

    /** Every asset the user owns, in card order — ordered by the query, not here. */
    public List<AssetResponse> findAll(User user) {
        List<AssetResponse> responses = new ArrayList<>();
        for (Asset asset : assetRepository.findByUserOrdered(user)) {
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
