package com.networthtracker.backend.repository;

import com.networthtracker.backend.entity.Asset;
import com.networthtracker.backend.entity.PriceSource;
import com.networthtracker.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Integer> {

    /**
     * Every asset the user owns, in card order.
     *
     * display_order is a column on asset_categories now, so the ordering happens in
     * SQL. While categories were a java enum it could not, and AssetService had to
     * re-sort the list by hand.
     */
    @Query("SELECT a FROM Asset a JOIN a.category c "
            + "WHERE a.user = :user "
            + "ORDER BY c.displayOrder ASC, a.name ASC")
    List<Asset> findByUserOrdered(@Param("user") User user);

    /**
     * The user's live-priced holdings — Shares and Crypto — for a refresh of the lot.
     *
     * price_source NOT NULL is the same test AssetCategory.isLivePriced() makes, so
     * a category added to the seeded set later is picked up without touching this.
     */
    @Query("SELECT a FROM Asset a JOIN a.category c "
            + "WHERE a.user = :user AND c.priceSource IS NOT NULL "
            + "ORDER BY c.displayOrder ASC, a.name ASC")
    List<Asset> findLivePricedByUserOrdered(@Param("user") User user);

    /**
     * The same, narrowed to one source, for a single holdings page: Shares refreshes
     * Shares, Crypto refreshes Crypto. Kept as a second method rather than a nullable
     * parameter on the one above — an untyped null against an enum in JPQL needs a
     * CAST to bind, and two plain queries read better than one with a hint in it.
     */
    @Query("SELECT a FROM Asset a JOIN a.category c "
            + "WHERE a.user = :user AND c.priceSource = :priceSource "
            + "ORDER BY c.displayOrder ASC, a.name ASC")
    List<Asset> findByUserAndPriceSourceOrdered(@Param("user") User user,
                                                @Param("priceSource") PriceSource priceSource);

    // by id AND user, so another account's row is simply not found
    Optional<Asset> findByIdAndUser(Integer id, User user);
}
