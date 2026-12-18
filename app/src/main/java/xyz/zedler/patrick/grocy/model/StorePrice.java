/*
 * This file is part of Grocy Android.
 *
 * Grocy Android is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Grocy Android is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Grocy Android. If not, see http://www.gnu.org/licenses/.
 *
 * Copyright (c) 2020-2024 by Patrick Zedler and Dominic Zedler
 * Copyright (c) 2024-2026 by Patrick Zedler
 */

package xyz.zedler.patrick.grocy.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import xyz.zedler.patrick.grocy.util.DateUtil;
import xyz.zedler.patrick.grocy.util.NumUtil;

/**
 * A shop's current price for a product, read from product userfields that an external updater
 * fills in (e.g. selver_price, selver_card_price, selver_unit_price, selver_discount,
 * selver_link, selver_updated).
 *
 * The effective price is always the lowest one available (card price, else the shelf price,
 * which already includes a sale). Shops are compared by unit price (€/kg, €/l, €/pc).
 * The stored unit price is based on the shelf price, so it is scaled to the effective price.
 */
public class StorePrice {

  public final static String UNIT_KG = "kg";
  public final static String UNIT_L = "l";
  public final static String UNIT_PC = "pc";

  private final static long STALE_AFTER_MS = 2L * 24 * 60 * 60 * 1000;

  private final static Pattern SIZE_IN_NAME = Pattern.compile(
      "\\d+(?:[.,]\\d+)?\\s*(kg|g|ml|cl|dl|l|tk|pcs|pc)\\b",
      Pattern.CASE_INSENSITIVE
  );

  /** Shops with their userfield name prefix. Order is display order. */
  public final static String[][] STORES = {
      {"Selver", "selver_"},
      {"Rimi", "rimi_"}
  };

  private final String storeName;
  private final double effectivePrice;
  private final boolean isCardPrice;
  private final boolean isOnSale;
  @Nullable private final Double effectiveUnitPrice;
  @Nullable private final String link;
  @Nullable private final Date updated;
  @Nullable private Product sourceProduct;

  private StorePrice(
      String storeName,
      double effectivePrice,
      boolean isCardPrice,
      boolean isOnSale,
      @Nullable Double effectiveUnitPrice,
      @Nullable String link,
      @Nullable Date updated
  ) {
    this.storeName = storeName;
    this.effectivePrice = effectivePrice;
    this.isCardPrice = isCardPrice;
    this.isOnSale = isOnSale;
    this.effectiveUnitPrice = effectiveUnitPrice;
    this.link = link;
    this.updated = updated;
  }

  @Nullable
  public static StorePrice fromUserfields(
      @Nullable Map<String, String> userfields,
      String storeName,
      String prefix
  ) {
    if (userfields == null) return null;
    Double price = parse(userfields.get(prefix + "price"));
    Double cardPrice = parse(userfields.get(prefix + "card_price"));
    if (price == null && cardPrice == null) return null;

    double effective;
    boolean isCard = false;
    if (price == null) {
      effective = cardPrice;
      isCard = true;
    } else if (cardPrice != null && cardPrice > 0 && cardPrice < price) {
      effective = cardPrice;
      isCard = true;
    } else {
      effective = price;
    }

    Double unitPrice = parse(userfields.get(prefix + "unit_price"));
    Double effectiveUnit = null;
    if (unitPrice != null) {
      effectiveUnit = price != null && price > 0 ? unitPrice * effective / price : unitPrice;
    }

    String link = userfields.get(prefix + "link");
    return new StorePrice(
        storeName,
        effective,
        isCard,
        "1".equals(userfields.get(prefix + "discount")),
        effectiveUnit,
        link != null && !link.isEmpty() ? link : null,
        DateUtil.getDate(userfields.get(prefix + "updated"))
    );
  }

  /** All configured shops that have a price for this product, in display order. */
  @NonNull
  public static List<StorePrice> fromProduct(@Nullable Product product) {
    List<StorePrice> prices = new ArrayList<>();
    if (product == null) return prices;
    for (String[] store : STORES) {
      StorePrice p = fromUserfields(product.getUserfields(), store[0], store[1]);
      if (p != null) {
        p.sourceProduct = product;
        prices.add(p);
      }
    }
    return prices;
  }

  /**
   * Like {@link #fromProduct(Product)}, but a product without own shop prices (usually a parent
   * product) gets, for each shop, its cheapest sub product by unit price (searching its sub
   * products over all nesting levels).
   */
  @NonNull
  public static List<StorePrice> fromProduct(
      @Nullable Product product,
      @Nullable Collection<Product> allProducts
  ) {
    List<StorePrice> prices = fromProduct(product);
    if (!prices.isEmpty() || product == null || allProducts == null) return prices;
    List<Product> descendants = Product.getProductDescendants(
        new ArrayList<>(allProducts), product.getId());
    for (String[] store : STORES) {
      StorePrice best = null;
      for (Product descendant : descendants) {
        StorePrice p = fromUserfields(descendant.getUserfields(), store[0], store[1]);
        if (p == null) continue;
        p.sourceProduct = descendant;
        if (best == null || isCheaper(p, best)) best = p;
      }
      if (best != null) prices.add(best);
    }
    return prices;
  }

  private static boolean isCheaper(StorePrice a, StorePrice b) {
    if (a.effectiveUnitPrice != null && b.effectiveUnitPrice != null) {
      return a.effectiveUnitPrice < b.effectiveUnitPrice;
    }
    if (a.effectiveUnitPrice != null || b.effectiveUnitPrice != null) {
      return a.effectiveUnitPrice != null;  // prefer one that can be compared by unit
    }
    return a.effectivePrice < b.effectivePrice;
  }

  /**
   * The cheapest shop by unit price, or null if fewer than two shops can be compared or they
   * cost the same.
   */
  @Nullable
  public static StorePrice getCheapestByUnit(List<StorePrice> prices) {
    StorePrice cheapest = null;
    int comparable = 0;
    boolean tie = false;
    for (StorePrice p : prices) {
      if (p.effectiveUnitPrice == null) continue;
      comparable++;
      if (cheapest == null || p.effectiveUnitPrice < cheapest.effectiveUnitPrice - 0.0001) {
        cheapest = p;
        tie = false;
      } else if (Math.abs(p.effectiveUnitPrice - cheapest.effectiveUnitPrice) <= 0.0001) {
        tie = true;
      }
    }
    return comparable >= 2 && !tie ? cheapest : null;
  }

  /**
   * Unit the shops' unit price refers to, guessed from the size in the product name
   * ("Jogurt 1kg", "Red Bull 0,473l") or else from the product's stock unit name.
   */
  @Nullable
  public static String guessUnit(@Nullable Product product, @Nullable QuantityUnit stockUnit) {
    if (product != null && product.getName() != null) {
      Matcher m = SIZE_IN_NAME.matcher(product.getName());
      String found = null;
      while (m.find()) found = m.group(1);  // last size wins ("2x150g" etc.)
      String unit = unitFromSymbol(found);
      if (unit != null) return unit;
    }
    if (stockUnit != null) {
      String unit = unitFromSymbol(stockUnit.getName());
      if (unit != null) return unit;
    }
    return null;
  }

  @Nullable
  private static String unitFromSymbol(@Nullable String symbol) {
    if (symbol == null) return null;
    String s = symbol.trim().toLowerCase(Locale.ROOT);
    switch (s) {
      case "kg": case "g": case "kilogram": case "kilogramm": case "gram": case "gramm":
        return UNIT_KG;
      case "l": case "ml": case "cl": case "dl": case "liter": case "litre": case "liitri":
        return UNIT_L;
      case "tk": case "pc": case "pcs": case "piece": case "tükk":
        return UNIT_PC;
      default:
        return null;
    }
  }

  @Nullable
  private static Double parse(@Nullable String value) {
    if (value == null || value.isEmpty() || !NumUtil.isStringDouble(value)) return null;
    return NumUtil.toDouble(value);
  }

  /** The product the price belongs to: the product itself or one of its sub products. */
  @Nullable
  public Product getSourceProduct() {
    return sourceProduct;
  }

  public String getStoreName() {
    return storeName;
  }

  public double getEffectivePrice() {
    return effectivePrice;
  }

  public boolean isCardPrice() {
    return isCardPrice;
  }

  public boolean isOnSale() {
    return isOnSale;
  }

  @Nullable
  public Double getEffectiveUnitPrice() {
    return effectiveUnitPrice;
  }

  @Nullable
  public String getLink() {
    return link;
  }

  public boolean isStale() {
    return updated == null || System.currentTimeMillis() - updated.getTime() > STALE_AFTER_MS;
  }
}
