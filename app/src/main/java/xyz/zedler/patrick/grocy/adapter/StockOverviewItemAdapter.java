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

package xyz.zedler.patrick.grocy.adapter;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.load.model.LazyHeaders;
import com.google.android.material.chip.Chip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import xyz.zedler.patrick.grocy.Constants;
import xyz.zedler.patrick.grocy.Constants.PREF;
import xyz.zedler.patrick.grocy.Constants.SETTINGS.STOCK;
import xyz.zedler.patrick.grocy.Constants.SETTINGS_DEFAULT;
import xyz.zedler.patrick.grocy.R;
import xyz.zedler.patrick.grocy.api.GrocyApi;
import xyz.zedler.patrick.grocy.databinding.RowShoppingListGroupBinding;
import xyz.zedler.patrick.grocy.databinding.RowStockItemBinding;
import xyz.zedler.patrick.grocy.model.FilterChipLiveDataGroupingStock;
import xyz.zedler.patrick.grocy.model.GroupHeader;
import xyz.zedler.patrick.grocy.model.GroupedListItem;
import xyz.zedler.patrick.grocy.model.Location;
import xyz.zedler.patrick.grocy.model.Product;
import xyz.zedler.patrick.grocy.model.ProductGroup;
import xyz.zedler.patrick.grocy.model.ProductLastPurchased;
import xyz.zedler.patrick.grocy.model.QuantityUnit;
import xyz.zedler.patrick.grocy.model.QuantityUnitConversionResolved;
import xyz.zedler.patrick.grocy.model.StockItem;
import xyz.zedler.patrick.grocy.model.Userfield;
import xyz.zedler.patrick.grocy.util.AmountUtil;
import xyz.zedler.patrick.grocy.util.ArrayUtil;
import xyz.zedler.patrick.grocy.util.DateUtil;
import xyz.zedler.patrick.grocy.util.NumUtil;
import xyz.zedler.patrick.grocy.util.PictureUtil;
import xyz.zedler.patrick.grocy.util.PluralUtil;
import xyz.zedler.patrick.grocy.util.ResUtil;
import xyz.zedler.patrick.grocy.util.SortUtil;
import xyz.zedler.patrick.grocy.util.UiUtil;
import xyz.zedler.patrick.grocy.viewmodel.StockOverviewViewModel;
import xyz.zedler.patrick.grocy.web.RequestHeaders;

public class StockOverviewItemAdapter extends
    RecyclerView.Adapter<StockOverviewItemAdapter.ViewHolder> {

  private final static String TAG = StockOverviewItemAdapter.class.getSimpleName();

  private final ArrayList<GroupedListItem> groupedListItems;
  private final ArrayList<String> shoppingListItemsProductIds;
  private final HashMap<Integer, QuantityUnit> quantityUnitHashMap;
  private final List<QuantityUnitConversionResolved> quantityUnitConversions;
  private final HashMap<Integer, String> productAveragePriceHashMap;
  private final HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap;
  private final PluralUtil pluralUtil;
  private final ArrayList<Integer> missingItemsProductIds;
  private final HashMap<String, Userfield> userfieldHashMap;
  private final StockOverviewItemAdapterListener listener;
  private final GrocyApi grocyApi;
  private final LazyHeaders grocyAuthHeaders;
  private final boolean showDateTracking;
  private final boolean shoppingListFeatureEnabled;
  private final int daysExpiringSoon;
  private String sortMode;
  private boolean sortAscending;
  private String groupingMode;
  private final List<String> activeFields;
  private final DateUtil dateUtil;
  private final String currency;
  private final int maxDecimalPlacesAmount;
  private final int decimalPlacesPriceDisplay;
  private final String energyUnit;
  private boolean containsPictures;

  public StockOverviewItemAdapter(
      Context context,
      StockOverviewItemAdapterListener listener,
      boolean showDateTracking,
      boolean shoppingListFeatureEnabled,
      int daysExpiringSoon,
      String currency
  ) {
    this.shoppingListItemsProductIds = new ArrayList<>();
    this.quantityUnitHashMap = new HashMap<>();
    this.quantityUnitConversions = new ArrayList<>();
    this.productAveragePriceHashMap = new HashMap<>();
    this.productLastPurchasedHashMap = new HashMap<>();
    this.pluralUtil = new PluralUtil(context);
    this.missingItemsProductIds = new ArrayList<>();
    this.userfieldHashMap = new HashMap<>();
    this.listener = listener;
    this.grocyApi = new GrocyApi((Application) context.getApplicationContext());
    this.grocyAuthHeaders = RequestHeaders.getGlideGrocyAuthHeaders(context);
    this.showDateTracking = showDateTracking;
    this.shoppingListFeatureEnabled = shoppingListFeatureEnabled;
    this.daysExpiringSoon = daysExpiringSoon;
    this.currency = currency;
    SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(context);
    this.maxDecimalPlacesAmount = sharedPrefs.getInt(
        STOCK.DECIMAL_PLACES_AMOUNT,
        SETTINGS_DEFAULT.STOCK.DECIMAL_PLACES_AMOUNT
    );
    this.decimalPlacesPriceDisplay = sharedPrefs.getInt(
        STOCK.DECIMAL_PLACES_PRICES_DISPLAY,
        SETTINGS_DEFAULT.STOCK.DECIMAL_PLACES_PRICES_DISPLAY
    );
    energyUnit = sharedPrefs.getString(PREF.ENERGY_UNIT, PREF.ENERGY_UNIT_DEFAULT);
    this.dateUtil = new DateUtil(context);
    this.activeFields = new ArrayList<>();
    this.groupedListItems = new ArrayList<>();
  }

  static ArrayList<GroupedListItem> getGroupedListItems(
      Context context,
      ArrayList<StockItem> stockItems,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, Location> locationHashMap,
      HashMap<String, Userfield> userfieldHashMap,
      String currency,
      DateUtil dateUtil,
      String sortMode,
      boolean sortAscending,
      String groupingMode,
      int maxDecimalPlacesAmount,
      int decimalPlacesPriceDisplay
  ) {
    if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_NONE)) {
      sortStockItems(stockItems, userfieldHashMap, sortMode, sortAscending);
      return new ArrayList<>(stockItems);
    }
    if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_PRODUCT_GROUP_PARENT)) {
      return getGroupedByProductGroupAndParent(context, stockItems, productGroupHashMap,
          productHashMap, userfieldHashMap, sortMode, sortAscending, maxDecimalPlacesAmount);
    }
    HashMap<String, ArrayList<StockItem>> stockItemsGroupedHashMap = new HashMap<>();
    ArrayList<StockItem> ungroupedItems = new ArrayList<>();
    for (StockItem stockItem : stockItems) {
      String groupName = null;
      if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_PRODUCT_GROUP)
          && NumUtil.isStringInt(stockItem.getProduct().getProductGroupId())
      ) {
        int productGroupId = Integer.parseInt(stockItem.getProduct().getProductGroupId());
        ProductGroup productGroup = productGroupHashMap.get(productGroupId);
        groupName = productGroup != null ? productGroup.getName() : null;
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_VALUE)) {
        groupName = NumUtil.trimPrice(stockItem.getValueDouble(), decimalPlacesPriceDisplay);
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_CALORIES_PER_STOCK)) {
        groupName = NumUtil.isStringDouble(stockItem.getProduct().getCalories())
            ? stockItem.getProduct().getCalories() : null;
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_CALORIES)) {
        groupName = NumUtil.isStringDouble(stockItem.getProduct().getCalories())
            ? NumUtil.trimAmount(NumUtil.toDouble(stockItem.getProduct().getCalories())
            * stockItem.getAmountDouble(), maxDecimalPlacesAmount) : null;
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_DUE_DATE)) {
        groupName = stockItem.getBestBeforeDate();
        if (groupName != null && !groupName.isEmpty()) {
          groupName += "  " + dateUtil.getHumanForDaysFromNow(groupName);
        }
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_MIN_STOCK_AMOUNT)) {
        groupName = stockItem.getProduct().getMinStockAmount();
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_PARENT_PRODUCT)
          && NumUtil.isStringInt(stockItem.getProduct().getParentProductId())) {
        // full path over all nesting levels, e.g. "Energy drink › Red Bull"
        groupName = getParentPath(productHashMap, stockItem.getProduct(), false);
      } else if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_DEFAULT_LOCATION)
          && NumUtil.isStringInt(stockItem.getProduct().getLocationId())) {
        int locationId = Integer.parseInt(stockItem.getProduct().getLocationId());
        Location location = locationHashMap.get(locationId);
        groupName = location != null ? location.getName() : null;
      } else if (groupingMode.startsWith(Userfield.NAME_PREFIX)) {
        String userfieldName = groupingMode.substring(
            Userfield.NAME_PREFIX.length()
        );
        Userfield userfield = userfieldHashMap.get(userfieldName);
        if (userfield != null) {
          groupName = stockItem.getProduct().getUserfields().get(userfieldName);
        }
      }
      if (groupName != null && !groupName.isEmpty()) {
        ArrayList<StockItem> itemsFromGroup = stockItemsGroupedHashMap.get(groupName);
        if (itemsFromGroup == null) {
          itemsFromGroup = new ArrayList<>();
          stockItemsGroupedHashMap.put(groupName, itemsFromGroup);
        }
        itemsFromGroup.add(stockItem);
      } else {
        ungroupedItems.add(stockItem);
      }
    }
    ArrayList<GroupedListItem> groupedListItems = new ArrayList<>();
    ArrayList<String> groupsSorted = new ArrayList<>(stockItemsGroupedHashMap.keySet());
    if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_VALUE)
        || groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_CALORIES)
        || groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_MIN_STOCK_AMOUNT)) {
      SortUtil.sortStringsByValue(groupsSorted);
    } else {
      SortUtil.sortStringsByName(groupsSorted, true);
    }
    if (!ungroupedItems.isEmpty()) {
      groupedListItems.add(new GroupHeader(context.getString(R.string.property_ungrouped)));
      sortStockItems(ungroupedItems, userfieldHashMap, sortMode, sortAscending);
      groupedListItems.addAll(ungroupedItems);
    }
    for (String group : groupsSorted) {
      ArrayList<StockItem> itemsFromGroup = stockItemsGroupedHashMap.get(group);
      if (itemsFromGroup == null) continue;
      String groupString;
      if (groupingMode.equals(FilterChipLiveDataGroupingStock.GROUPING_VALUE)) {
        groupString = group + " " + currency;
      } else {
        groupString = group;
      }
      GroupHeader groupHeader = new GroupHeader(groupString);
      groupHeader.setDisplayDivider(
          !ungroupedItems.isEmpty() || !groupsSorted.get(0).equals(group)
      );
      groupedListItems.add(groupHeader);
      sortStockItems(itemsFromGroup, userfieldHashMap, sortMode, sortAscending);
      groupedListItems.addAll(itemsFromGroup);
    }
    return groupedListItems;
  }

  /**
   * Returns the names of the parent products of the given product (over all nesting levels,
   * top level first) joined with " › ", optionally followed by the product itself.
   * Returns null when there are none.
   */
  static String getParentPath(
      HashMap<Integer, Product> productHashMap, Product product, boolean includeProduct
  ) {
    ArrayList<String> names = new ArrayList<>();
    if (includeProduct) {
      names.add(product.getName() != null ? product.getName() : "");
    }
    HashSet<Integer> visitedIds = new HashSet<>();
    visitedIds.add(product.getId());
    Product current = product;
    while (NumUtil.isStringInt(current.getParentProductId())) {
      Product parent = productHashMap.get(Integer.parseInt(current.getParentProductId()));
      if (parent == null || !visitedIds.add(parent.getId())) { // guards against cycles
        break;
      }
      names.add(0, parent.getName() != null ? parent.getName() : "");
      current = parent;
    }
    return names.isEmpty() ? null : String.join(PARENT_PATH_SEPARATOR, names);
  }

  static final String PARENT_PATH_SEPARATOR = " › ";

  /**
   * Returns the top level parent product of the given product (over all nesting levels),
   * or the product itself if it has no parent product.
   */
  static Product getTopLevelParent(HashMap<Integer, Product> productHashMap, Product product) {
    HashSet<Integer> visitedIds = new HashSet<>();
    visitedIds.add(product.getId());
    Product current = product;
    while (NumUtil.isStringInt(current.getParentProductId())) {
      Product parent = productHashMap.get(Integer.parseInt(current.getParentProductId()));
      if (parent == null || !visitedIds.add(parent.getId())) { // guards against cycles
        break;
      }
      current = parent;
    }
    return current;
  }

  /**
   * Groups by product group (of the top level parent product for sub products, so a product
   * family is never split), then within each product group by parent product: the sub
   * products of a parent get a subgroup named after the parent's path over all nesting levels
   * (e.g. "Energy drink › Red Bull") with its total amount in stock, in place of the parent's
   * own row. Sorted by name, so each subgroup is followed by the subgroups of its sub products.
   * A parent with no sub product in the list keeps its row (in the subgroup of its own parent,
   * if any). Products that are neither come first in each group.
   */
  private static ArrayList<GroupedListItem> getGroupedByProductGroupAndParent(
      Context context,
      ArrayList<StockItem> stockItems,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Product> productHashMap,
      HashMap<String, Userfield> userfieldHashMap,
      String sortMode,
      boolean sortAscending,
      int maxDecimalPlacesAmount
  ) {
    HashSet<Integer> parentIds = new HashSet<>();
    for (Product product : productHashMap.values()) {
      if (NumUtil.isStringInt(product.getParentProductId())) {
        parentIds.add(Integer.parseInt(product.getParentProductId()));
      }
    }
    // product group name ("" = ungrouped) -> parent name ("" = no parent) -> items
    HashMap<String, HashMap<String, ArrayList<StockItem>>> groups = new HashMap<>();
    HashMap<String, Integer> parentIdByName = new HashMap<>();
    for (StockItem stockItem : stockItems) {
      Product product = stockItem.getProduct();
      // The product group of the top level parent product is used for all its sub products,
      // so a parent product and its sub products (over all nesting levels) stay together
      Product groupProduct = getTopLevelParent(productHashMap, product);
      String groupName = null;
      if (NumUtil.isStringInt(groupProduct.getProductGroupId())) {
        ProductGroup productGroup = productGroupHashMap.get(
            Integer.parseInt(groupProduct.getProductGroupId()));
        groupName = productGroup != null ? productGroup.getName() : null;
      }
      // A parent product goes into its own subgroup (its row is replaced by the subgroup
      // header), any other product into the subgroup of its parent product
      Product parent = null;
      if (parentIds.contains(product.getId())) {
        parent = product;
      } else if (NumUtil.isStringInt(product.getParentProductId())) {
        parent = productHashMap.get(Integer.parseInt(product.getParentProductId()));
      }
      String parentName = parent != null ? getParentPath(productHashMap, parent, true) : "";
      if (parent != null) {
        parentIdByName.put(parentName, parent.getId());
      }
      HashMap<String, ArrayList<StockItem>> subgroups = groups.get(
          groupName != null ? groupName : "");
      if (subgroups == null) {
        subgroups = new HashMap<>();
        groups.put(groupName != null ? groupName : "", subgroups);
      }
      ArrayList<StockItem> items = subgroups.get(parentName);
      if (items == null) {
        items = new ArrayList<>();
        subgroups.put(parentName, items);
      }
      items.add(stockItem);
    }

    // A parent product with nothing of its sub products in the list (e.g. only missing) has a
    // subgroup with only its own row: show that row in the subgroup of its own parent instead
    for (HashMap<String, ArrayList<StockItem>> subgroups : groups.values()) {
      ArrayList<String> parentNamesLongestFirst = new ArrayList<>(subgroups.keySet());
      parentNamesLongestFirst.sort((a, b) -> b.length() - a.length());
      for (String parentName : parentNamesLongestFirst) {
        ArrayList<StockItem> items = subgroups.get(parentName);
        Integer parentId = parentIdByName.get(parentName);
        if (parentName.isEmpty() || items == null || items.size() != 1 || parentId == null
            || items.get(0).getProductId() != parentId) {
          continue;
        }
        int separatorIndex = parentName.lastIndexOf(PARENT_PATH_SEPARATOR);
        if (separatorIndex < 0) {
          continue; // top level parent: keeps its row (handled below)
        }
        String parentsParentName = parentName.substring(0, separatorIndex);
        ArrayList<StockItem> parentsParentItems = subgroups.get(parentsParentName);
        if (parentsParentItems == null) {
          parentsParentItems = new ArrayList<>();
          subgroups.put(parentsParentName, parentsParentItems);
        }
        parentsParentItems.add(items.get(0));
        subgroups.remove(parentName);
      }
    }

    ArrayList<String> groupNames = new ArrayList<>(groups.keySet());
    groupNames.remove("");
    SortUtil.sortStringsByName(groupNames, true);
    if (groups.containsKey("")) {
      groupNames.add(0, "");
    }
    ArrayList<GroupedListItem> groupedListItems = new ArrayList<>();
    for (String groupName : groupNames) {
      HashMap<String, ArrayList<StockItem>> subgroups = groups.get(groupName);
      if (subgroups == null) continue;
      GroupHeader groupHeader = new GroupHeader(groupName.isEmpty()
          ? context.getString(R.string.property_ungrouped) : groupName);
      groupHeader.setDisplayDivider(!groupedListItems.isEmpty());
      groupedListItems.add(groupHeader);

      ArrayList<String> parentNames = new ArrayList<>(subgroups.keySet());
      parentNames.remove("");
      SortUtil.sortStringsByName(parentNames, true);
      ArrayList<StockItem> withoutParent = subgroups.get("");
      if (withoutParent != null) {
        sortStockItems(withoutParent, userfieldHashMap, sortMode, sortAscending);
        groupedListItems.addAll(withoutParent);
      }
      for (String parentName : parentNames) {
        ArrayList<StockItem> items = subgroups.get(parentName);
        if (items == null) continue;
        Integer parentId = parentIdByName.get(parentName);
        StockItem parentItem = null;
        for (StockItem item : items) {
          if (parentId != null && item.getProductId() == parentId) {
            parentItem = item;
          }
        }
        if (parentItem != null && items.size() == 1) {
          // nothing of it in stock (e.g. only missing): show the parent's row, no subgroup
          groupedListItems.add(parentItem);
          continue;
        }
        // the subgroup header names the parent, so its own row would only repeat it
        items.remove(parentItem);
        // with the parent's total in stock, e.g. "Egg (6)"
        GroupHeader subgroupHeader = new GroupHeader(parentItem == null ? parentName
            : parentName + " (" + NumUtil.trimAmount(
                parentItem.getAmountAggregatedDouble(), maxDecimalPlacesAmount) + ")");
        subgroupHeader.setSubgroup(true);
        groupedListItems.add(subgroupHeader);
        sortStockItems(items, userfieldHashMap, sortMode, sortAscending);
        groupedListItems.addAll(items);
      }
    }
    return groupedListItems;
  }

  static boolean isInSubgroup(List<GroupedListItem> items, int position) {
    for (int i = position - 1; i >= 0; i--) {
      if (items.get(i) instanceof GroupHeader) {
        return ((GroupHeader) items.get(i)).isSubgroup();
      }
    }
    return false;
  }

  static void sortStockItems(
      ArrayList<StockItem> stockItems,
      HashMap<String, Userfield> userfieldHashMap,
      String sortMode,
      boolean sortAscending
  ) {
    if (sortMode.equals(StockOverviewViewModel.SORT_DUE_DATE)) {
      SortUtil.sortStockItemsByBBD(stockItems, sortAscending);
    } else if (sortMode.equals(StockOverviewViewModel.SORT_CREATED_TIMESTAMP)) {
      SortUtil.sortStockItemsByCreatedTimestamp(stockItems, sortAscending);
    } else if (sortMode.startsWith(Userfield.NAME_PREFIX)) {
      String userfieldName = sortMode.substring(Userfield.NAME_PREFIX.length());
      Userfield userfield = userfieldHashMap.get(userfieldName);
      if (userfield != null) {
        SortUtil.sortStockItemsByUserfieldValue(
            stockItems,
            userfield,
            sortAscending
        );
      } else {
        SortUtil.sortStockItemsByName(stockItems, sortAscending);
      }
    } else {
      SortUtil.sortStockItemsByName(stockItems, sortAscending);
    }
  }

  public static class ViewHolder extends RecyclerView.ViewHolder {

    public ViewHolder(View view) {
      super(view);
    }
  }

  public static class StockItemViewHolder extends ViewHolder {

    private final RowStockItemBinding binding;

    public StockItemViewHolder(RowStockItemBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }

  public static class GroupViewHolder extends ViewHolder {

    private final RowShoppingListGroupBinding binding;

    public GroupViewHolder(RowShoppingListGroupBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }

  @Override
  public int getItemViewType(int position) {
    return GroupedListItem.getType(
        groupedListItems.get(position),
        GroupedListItem.CONTEXT_STOCK_OVERVIEW
    );
  }

  @NonNull
  @Override
  public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    if (viewType == GroupedListItem.TYPE_ENTRY) {
      return new StockItemViewHolder(RowStockItemBinding.inflate(
          LayoutInflater.from(parent.getContext()),
          parent,
          false
      ));
    } else {
      return new GroupViewHolder(
          RowShoppingListGroupBinding.inflate(
              LayoutInflater.from(parent.getContext()),
              parent,
              false
          )
      );
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  @Override
  public void onBindViewHolder(@NonNull final ViewHolder viewHolder, int positionDoNotUse) {
    GroupedListItem groupedListItem = groupedListItems.get(viewHolder.getAdapterPosition());

    int type = getItemViewType(viewHolder.getAdapterPosition());
    if (type == GroupedListItem.TYPE_HEADER) {
      GroupViewHolder holder = (GroupViewHolder) viewHolder;
      if (((GroupHeader) groupedListItem).getDisplayDivider() == 1) {
        holder.binding.divider.setVisibility(View.VISIBLE);
      } else {
        holder.binding.divider.setVisibility(View.GONE);
      }
      GroupHeader header = (GroupHeader) groupedListItem;
      holder.binding.name.setText(header.getGroupName());
      Context context = holder.binding.name.getContext();
      holder.binding.name.setPaddingRelative(
          header.isSubgroup() ? UiUtil.dpToPx(context, 16) : 0,
          holder.binding.name.getPaddingTop(),
          holder.binding.name.getPaddingEnd(),
          holder.binding.name.getPaddingBottom()
      );
      holder.binding.name.setTextColor(ResUtil.getColor(
          context, header.isSubgroup() ? R.attr.colorOnSurfaceVariant : R.attr.colorSecondary
      ));
      return;
    }

    StockItem stockItem = (StockItem) groupedListItem;
    StockItemViewHolder holder = (StockItemViewHolder) viewHolder;

    Context context = holder.binding.getRoot().getContext();

    // rows in a parent product's subgroup are indented like its header
    boolean inSubgroup = isInSubgroup(groupedListItems, viewHolder.getAdapterPosition());
    holder.binding.linearContainer.setPaddingRelative(
        UiUtil.dpToPx(context, inSubgroup ? 32 : 16),
        holder.binding.linearContainer.getPaddingTop(),
        holder.binding.linearContainer.getPaddingEnd(),
        holder.binding.linearContainer.getPaddingBottom()
    );

    holder.binding.flexboxLayout.removeAllViews();

    // NAME

    holder.binding.textName.setText(stockItem.getProduct().getName());

    // IS ON SHOPPING LIST

    if (shoppingListItemsProductIds.contains(String.valueOf(stockItem.getProduct().getId()))
        && shoppingListFeatureEnabled) {
      holder.binding.viewOnShoppingList.setVisibility(View.VISIBLE);
      holder.binding.viewOnShoppingList.setBackgroundTintList(
          ColorStateList.valueOf(ResUtil.getColor(context, R.attr.colorCustomBlue))
      );
    } else {
      holder.binding.viewOnShoppingList.setVisibility(View.GONE);
    }

    // AMOUNT

    QuantityUnit quantityUnitStock = quantityUnitHashMap.get(
        stockItem.getProduct().getQuIdStockInt()
    );

    if (activeFields.contains(StockOverviewViewModel.FIELD_AMOUNT)) {
      int colorBlueContainer = ResUtil.getColor(context, R.attr.colorCustomBlueContainer);
      int colorOnBlueContainer = ResUtil.getColor(context, R.attr.colorOnCustomBlueContainer);
      StringBuilder stringBuilderAmount = new StringBuilder();
      if (!stockItem.getProduct().getNoOwnStockBoolean()) {
        AmountUtil.addStockAmountNormalInfo(context, pluralUtil, stringBuilderAmount, stockItem,
            quantityUnitStock, maxDecimalPlacesAmount);
        Chip chipAmount = createChip(context, stringBuilderAmount.toString());
        if (missingItemsProductIds.contains(stockItem.getProductId())) {
          chipAmount.setTextColor(colorOnBlueContainer);
          chipAmount.setChipBackgroundColor(ColorStateList.valueOf(colorBlueContainer));
        }
        holder.binding.flexboxLayout.addView(chipAmount);
      }
      StringBuilder stringBuilderAmountAggregated = new StringBuilder();
      AmountUtil.addStockAmountAggregatedInfo(context, pluralUtil, stringBuilderAmountAggregated,
          stockItem, quantityUnitStock, maxDecimalPlacesAmount, false);
      if (!stringBuilderAmountAggregated.toString().isBlank()) {
        Chip chipAmountAggregated = createChip(context, stringBuilderAmountAggregated.toString());
        if (missingItemsProductIds.contains(stockItem.getProductId())) {
          chipAmountAggregated.setTextColor(colorOnBlueContainer);
          chipAmountAggregated.setChipBackgroundColor(ColorStateList.valueOf(colorBlueContainer));
        }
        holder.binding.flexboxLayout.addView(chipAmountAggregated);
      }
    }

    // BEST BEFORE

    String date = stockItem.getBestBeforeDate();
    String days = null;
    if (date != null) {
      days = String.valueOf(DateUtil.getDaysFromNow(date));
    }

    if (activeFields.contains(StockOverviewViewModel.FIELD_DUE_DATE) && showDateTracking
        && days != null && (sortMode.equals(StockOverviewViewModel.SORT_DUE_DATE)
        || Integer.parseInt(days) <= daysExpiringSoon
        && !date.equals(Constants.DATE.NEVER_OVERDUE))
    ) {
      Chip chipDate = createChip(context, dateUtil.getHumanForDaysFromNow(date));
      if (Integer.parseInt(days) <= daysExpiringSoon
          && !stockItem.getProduct().getNoOwnStockBoolean()) {  // don't color days text if product has no own stock (children will be colored)
        if (Integer.parseInt(days) >= 0) {
          chipDate.setTextColor(ResUtil.getColor(context, R.attr.colorOnCustomYellowContainer));
          chipDate.setChipBackgroundColor(ColorStateList.valueOf(
              ResUtil.getColor(context, R.attr.colorCustomYellowContainer)
          ));
        } else if (stockItem.getDueTypeInt() == StockItem.DUE_TYPE_BEST_BEFORE) {
          chipDate.setTextColor(ResUtil.getColor(context, R.attr.colorOnCustomOrangeContainer));
          chipDate.setChipBackgroundColor(ColorStateList.valueOf(
              ResUtil.getColor(context, R.attr.colorCustomOrangeContainer)
          ));
        } else {
          chipDate.setTextColor(ResUtil.getColor(context, R.attr.colorOnErrorContainer));
          chipDate.setChipBackgroundColor(
              ColorStateList.valueOf(ResUtil.getColor(context, R.attr.colorErrorContainer))
          );
        }
      }
      holder.binding.flexboxLayout.addView(chipDate);
    }

    if (activeFields.contains(StockOverviewViewModel.FIELD_VALUE)
        && NumUtil.isStringDouble(stockItem.getValue())) {
      String value = NumUtil.trimPrice(
          NumUtil.toDouble(stockItem.getValue()), decimalPlacesPriceDisplay
      );
      if (currency != null && !currency.isEmpty()) {
        value = context.getString(R.string.property_price_with_currency, value, currency);
      }
      Chip chipValue = createChip(context, value);
      holder.binding.flexboxLayout.addView(chipValue);
    }
    if (activeFields.contains(StockOverviewViewModel.FIELD_CALORIES_UNIT)
        && NumUtil.isStringDouble(stockItem.getProduct().getCalories())) {
      Chip chipValue = createChip(context, context.getString(
          R.string.property_insert_per_unit,
          stockItem.getProduct().getCalories() + " " + energyUnit
      ));
      holder.binding.flexboxLayout.addView(chipValue);
    }
    if (activeFields.contains(StockOverviewViewModel.FIELD_CALORIES_TOTAL)
        && NumUtil.isStringDouble(stockItem.getProduct().getCalories())) {
      Chip chipValue = createChip(context, context.getString(
          R.string.property_insert_total,
          NumUtil.trimAmount(NumUtil.toDouble(stockItem.getProduct()
              .getCalories()) * stockItem.getAmountDouble(), maxDecimalPlacesAmount)
              + " " + energyUnit
      ));
      holder.binding.flexboxLayout.addView(chipValue);
    }
    double factorPriceToStock = 1.0;
    QuantityUnitConversionResolved c = QuantityUnitConversionResolved.findConversion(
            quantityUnitConversions,
            stockItem.getProduct().getId(),
            stockItem.getProduct().getQuIdPriceInt(),
            stockItem.getProduct().getQuIdStockInt()
    );
    if (c != null) {
      factorPriceToStock = c.getFactor();
    }
    if (activeFields.contains(StockOverviewViewModel.FIELD_AVERAGE_PRICE)) {
      String avg = productAveragePriceHashMap.get(stockItem.getProductId());
      if (NumUtil.isStringDouble(avg)) {
        Chip chipValue = createChip(context, context.getString(
            R.string.property_insert_average,
            context.getString(R.string.property_price_with_currency, NumUtil.trimPrice(
                NumUtil.toDouble(avg) * factorPriceToStock, decimalPlacesPriceDisplay
            ), currency)
        ));
        holder.binding.flexboxLayout.addView(chipValue);
      }
    }
    if (activeFields.contains(StockOverviewViewModel.FIELD_LAST_PRICE)) {
      ProductLastPurchased p = productLastPurchasedHashMap.get(stockItem.getProductId());
      if (p != null && NumUtil.isStringDouble(p.getPrice())) {
        Chip chipValue = createChip(context, context.getString(
            R.string.property_insert_last,
            context.getString(R.string.property_price_with_currency,
                NumUtil.trimPrice(NumUtil.toDouble(p.getPrice())
                * factorPriceToStock, decimalPlacesPriceDisplay), currency)
        ));
        holder.binding.flexboxLayout.addView(chipValue);
      }
    }
    for (String activeField : activeFields) {
      if (activeField.startsWith(Userfield.NAME_PREFIX)) {
        String userfieldName = activeField.substring(
            Userfield.NAME_PREFIX.length()
        );
        Userfield userfield = userfieldHashMap.get(userfieldName);
        if (userfield == null) continue;
        Chip chipUserfield = createChip(context, null);
        Chip chipFilled = Userfield.fillChipWithUserfield(
            chipUserfield,
            userfield,
            stockItem.getProduct().getUserfields().get(userfieldName)
        );
        if (chipFilled != null) holder.binding.flexboxLayout.addView(chipFilled);
      }
    }

    holder.binding.flexboxLayout.setVisibility(
        holder.binding.flexboxLayout.getChildCount() > 0 ? View.VISIBLE : View.GONE
    );

    String pictureFileName = stockItem.getProduct().getPictureFileName();
    if (activeFields.contains(StockOverviewViewModel.FIELD_PICTURE)
        && pictureFileName != null && !pictureFileName.isEmpty()) {
      holder.binding.picture.layout(0, 0, 0, 0);

      PictureUtil.loadPicture(
          holder.binding.picture,
          null,
          holder.binding.picturePlaceholder,
          grocyApi.getProductPictureServeSmall(pictureFileName),
          grocyAuthHeaders,
          false
      );
    } else if (activeFields.contains(StockOverviewViewModel.FIELD_PICTURE) && containsPictures) {
      holder.binding.picture.setVisibility(View.GONE);
      holder.binding.picturePlaceholder.setVisibility(View.VISIBLE);
    } else {
      holder.binding.picture.setVisibility(View.GONE);
      holder.binding.picturePlaceholder.setVisibility(View.GONE);
    }

    // CONTAINER

    holder.binding.linearContainer.setOnClickListener(
        view -> listener.onItemRowClicked(stockItem)
    );
  }

  private static Chip createChip(Context ctx, String text) {
    @SuppressLint("InflateParams")
    Chip chip = (Chip) LayoutInflater.from(ctx).inflate(
        R.layout.view_info_chip, null, false
    );
    chip.setText(text);
    chip.setEnabled(false);
    chip.setClickable(false);
    chip.setFocusable(false);
    return chip;
  }

  @Override
  public int getItemCount() {
    return groupedListItems.size();
  }

  public GroupedListItem getGroupedListItemForPos(int position) {
    if (groupedListItems == null || position < 0
        || position >= groupedListItems.size()) {
      return null;
    }
    return groupedListItems.get(position);
  }

  public interface StockOverviewItemAdapterListener {

    void onItemRowClicked(StockItem stockItem);
  }

  public void updateData(
      Context context,
      ArrayList<StockItem> newList,
      ArrayList<String> shoppingListItemsProductIds,
      HashMap<Integer, QuantityUnit> quantityUnitHashMap,
      List<QuantityUnitConversionResolved> quantityUnitConversions,
      HashMap<Integer, String> productAveragePriceHashMap,
      HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, Location> locationHashMap,
      ArrayList<Integer> missingItemsProductIds,
      HashMap<String, Userfield> userfieldHashMap,
      String sortMode,
      boolean sortAscending,
      String groupingMode,
      List<String> activeFields,
      Runnable onListFilled
  ) {
    ArrayList<GroupedListItem> newGroupedListItems = getGroupedListItems(context, newList,
        productGroupHashMap, productHashMap, locationHashMap, userfieldHashMap, this.currency,
        this.dateUtil, sortMode, sortAscending, groupingMode, maxDecimalPlacesAmount,
        decimalPlacesPriceDisplay);
    StockOverviewItemAdapter.DiffCallback diffCallback = new StockOverviewItemAdapter.DiffCallback(
        this.groupedListItems,
        newGroupedListItems,
        this.shoppingListItemsProductIds,
        shoppingListItemsProductIds,
        this.quantityUnitHashMap,
        quantityUnitHashMap,
        this.quantityUnitConversions,
        quantityUnitConversions,
        this.productAveragePriceHashMap,
        productAveragePriceHashMap,
        this.productLastPurchasedHashMap,
        productLastPurchasedHashMap,
        this.missingItemsProductIds,
        missingItemsProductIds,
        this.userfieldHashMap,
        userfieldHashMap,
        this.sortMode,
        sortMode,
        this.sortAscending,
        sortAscending,
        this.groupingMode,
        groupingMode,
        this.activeFields,
        activeFields
    );

    containsPictures = false;
    for (StockItem stockItem : newList) {
      if (stockItem.getProduct() == null) continue;
      String pictureFileName = stockItem.getProduct().getPictureFileName();
      if (pictureFileName != null && !pictureFileName.isEmpty()) {
        containsPictures = true;
        break;
      }
    }

    if (onListFilled != null && !newGroupedListItems.isEmpty() && groupedListItems.isEmpty()) {
      onListFilled.run();
    }

    DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(diffCallback);
    this.groupedListItems.clear();
    this.groupedListItems.addAll(newGroupedListItems);
    this.shoppingListItemsProductIds.clear();
    this.shoppingListItemsProductIds.addAll(shoppingListItemsProductIds);
    this.quantityUnitHashMap.clear();
    this.quantityUnitHashMap.putAll(quantityUnitHashMap);
    this.quantityUnitConversions.clear();
    this.quantityUnitConversions.addAll(quantityUnitConversions);
    this.productAveragePriceHashMap.clear();
    this.productAveragePriceHashMap.putAll(productAveragePriceHashMap);
    this.productLastPurchasedHashMap.clear();
    this.productLastPurchasedHashMap.putAll(productLastPurchasedHashMap);
    this.missingItemsProductIds.clear();
    this.missingItemsProductIds.addAll(missingItemsProductIds);
    this.userfieldHashMap.clear();
    this.userfieldHashMap.putAll(userfieldHashMap);
    this.sortMode = sortMode;
    this.sortAscending = sortAscending;
    this.groupingMode = groupingMode;
    this.activeFields.clear();
    this.activeFields.addAll(activeFields);
    diffResult.dispatchUpdatesTo(this);
  }

  static class DiffCallback extends DiffUtil.Callback {

    ArrayList<GroupedListItem> oldItems;
    ArrayList<GroupedListItem> newItems;
    ArrayList<String> shoppingListItemsProductIdsOld;
    ArrayList<String> shoppingListItemsProductIdsNew;
    HashMap<Integer, QuantityUnit> quantityUnitHashMapOld;
    HashMap<Integer, QuantityUnit> quantityUnitHashMapNew;
    List<QuantityUnitConversionResolved> unitConversionsOld;
    List<QuantityUnitConversionResolved> unitConversionsNew;
    HashMap<Integer, String> productAveragePriceHashMapOld;
    HashMap<Integer, String> productAveragePriceHashMapNew;
    HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapOld;
    HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapNew;
    ArrayList<Integer> missingProductIdsOld;
    ArrayList<Integer> missingProductIdsNew;
    HashMap<String, Userfield> userfieldHashMapOld;
    HashMap<String, Userfield> userfieldHashMapNew;
    String sortModeOld;
    String sortModeNew;
    boolean sortAscendingOld;
    boolean sortAscendingNew;
    String groupingModeOld;
    String groupingModeNew;
    List<String> activeFieldsOld;
    List<String> activeFieldsNew;

    public DiffCallback(
        ArrayList<GroupedListItem> oldItems,
        ArrayList<GroupedListItem> newItems,
        ArrayList<String> shoppingListItemsProductIdsOld,
        ArrayList<String> shoppingListItemsProductIdsNew,
        HashMap<Integer, QuantityUnit> quantityUnitHashMapOld,
        HashMap<Integer, QuantityUnit> quantityUnitHashMapNew,
        List<QuantityUnitConversionResolved> unitConversionsOld,
        List<QuantityUnitConversionResolved> unitConversionsNew,
        HashMap<Integer, String> productAveragePriceHashMapOld,
        HashMap<Integer, String> productAveragePriceHashMapNew,
        HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapOld,
        HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapNew,
        ArrayList<Integer> missingProductIdsOld,
        ArrayList<Integer> missingProductIdsNew,
        HashMap<String, Userfield> userfieldHashMapOld,
        HashMap<String, Userfield> userfieldHashMapNew,
        String sortModeOld,
        String sortModeNew,
        boolean sortAscendingOld,
        boolean sortAscendingNew,
        String groupingModeOld,
        String groupingModeNew,
        List<String> activeFieldsOld,
        List<String> activeFieldsNew
    ) {
      this.newItems = newItems;
      this.oldItems = oldItems;
      this.shoppingListItemsProductIdsOld = shoppingListItemsProductIdsOld;
      this.shoppingListItemsProductIdsNew = shoppingListItemsProductIdsNew;
      this.quantityUnitHashMapOld = quantityUnitHashMapOld;
      this.quantityUnitHashMapNew = quantityUnitHashMapNew;
      this.unitConversionsOld = unitConversionsOld;
      this.unitConversionsNew = unitConversionsNew;
      this.productAveragePriceHashMapOld = productAveragePriceHashMapOld;
      this.productAveragePriceHashMapNew = productAveragePriceHashMapNew;
      this.productLastPurchasedHashMapOld = productLastPurchasedHashMapOld;
      this.productLastPurchasedHashMapNew = productLastPurchasedHashMapNew;
      this.missingProductIdsOld = missingProductIdsOld;
      this.missingProductIdsNew = missingProductIdsNew;
      this.userfieldHashMapOld = userfieldHashMapOld;
      this.userfieldHashMapNew = userfieldHashMapNew;
      this.sortModeOld = sortModeOld;
      this.sortModeNew = sortModeNew;
      this.sortAscendingOld = sortAscendingOld;
      this.sortAscendingNew = sortAscendingNew;
      this.groupingModeOld = groupingModeOld;
      this.groupingModeNew = groupingModeNew;
      this.activeFieldsOld = activeFieldsOld;
      this.activeFieldsNew = activeFieldsNew;
    }

    @Override
    public int getOldListSize() {
      return oldItems.size();
    }

    @Override
    public int getNewListSize() {
      return newItems.size();
    }

    @Override
    public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
      return compare(oldItemPosition, newItemPosition, false);
    }

    @Override
    public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
      return compare(oldItemPosition, newItemPosition, true);
    }

    private boolean compare(int oldItemPos, int newItemPos, boolean compareContent) {
      int oldItemType = GroupedListItem.getType(
          oldItems.get(oldItemPos),
          GroupedListItem.CONTEXT_STOCK_OVERVIEW
      );
      int newItemType = GroupedListItem.getType(
          newItems.get(newItemPos),
          GroupedListItem.CONTEXT_STOCK_OVERVIEW
      );
      if (oldItemType != newItemType) {
        return false;
      }
      if (oldItemType == GroupedListItem.TYPE_ENTRY) {
        if (!userfieldHashMapNew.equals(userfieldHashMapOld)) {
          return false;
        }
        StockItem newItem = (StockItem) newItems.get(newItemPos);
        StockItem oldItem = (StockItem) oldItems.get(oldItemPos);
        if (!compareContent) {
          return newItem.getProductId() == oldItem.getProductId();
        }
        if (isInSubgroup(oldItems, oldItemPos) != isInSubgroup(newItems, newItemPos)) {
          return false;  // indented differently
        }
        if (!newItem.getProduct().equals(oldItem.getProduct())) {
          return false;
        }
        if (!ArrayUtil.areListsEqualIgnoreOrder(activeFieldsOld, activeFieldsNew)) {
          return false;
        }
        QuantityUnit quOld = quantityUnitHashMapOld.get(oldItem.getProduct().getQuIdStockInt());
        QuantityUnit quNew = quantityUnitHashMapNew.get(newItem.getProduct().getQuIdStockInt());
        if (quOld == null && quNew != null
            || quOld != null && quNew != null && quOld.getId() != quNew.getId()
        ) {
          return false;
        }

        boolean isOnShoppingListOld = shoppingListItemsProductIdsOld
            .contains(String.valueOf(oldItem.getProduct().getId()));
        boolean isOnShoppingListNew = shoppingListItemsProductIdsNew
            .contains(String.valueOf(newItem.getProduct().getId()));
        if (isOnShoppingListNew != isOnShoppingListOld) {
          return false;
        }

        if (activeFieldsNew.contains(StockOverviewViewModel.FIELD_AVERAGE_PRICE)) {
          String priceOld = productAveragePriceHashMapOld.get(oldItem.getProductId());
          String priceNew = productAveragePriceHashMapNew.get(newItem.getProductId());
          if (priceOld == null && priceNew != null
              || priceOld != null && priceNew != null && !priceOld.equals(priceNew)) {
            return false;
          }
        } else if (activeFieldsNew.contains(StockOverviewViewModel.FIELD_LAST_PRICE)) {
          ProductLastPurchased purchasedOld = productLastPurchasedHashMapOld
              .get(oldItem.getProductId());
          ProductLastPurchased purchasedNew = productLastPurchasedHashMapNew
              .get(newItem.getProductId());
          if (purchasedOld == null && purchasedNew != null
              || purchasedOld != null && purchasedNew != null
              && !purchasedOld.equals(purchasedNew)) {
            return false;
          }
        }

        boolean missingOld = missingProductIdsOld.contains(oldItem.getProductId());
        boolean missingNew = missingProductIdsNew.contains(newItem.getProductId());
        if (missingOld != missingNew) {
          return false;
        }

        QuantityUnitConversionResolved oldCon = QuantityUnitConversionResolved.findConversion(
                unitConversionsOld,
                oldItem.getProductId(),
                oldItem.getProduct().getQuIdPriceInt(),
                oldItem.getProduct().getQuIdStockInt()
        );
        QuantityUnitConversionResolved newCon = QuantityUnitConversionResolved.findConversion(
                unitConversionsNew,
                newItem.getProductId(),
                newItem.getProduct().getQuIdPriceInt(),
                newItem.getProduct().getQuIdStockInt()
        );
        if (oldCon == null && newCon != null || newCon != null && !newCon.equals(oldCon)) {
          return false;
        }

        return newItem.equals(oldItem);
      } else {
        GroupHeader newGroup = (GroupHeader) newItems.get(newItemPos);
        GroupHeader oldGroup = (GroupHeader) oldItems.get(oldItemPos);
        return newGroup.getGroupName().equals(oldGroup.getGroupName())
            && newGroup.getDisplayDivider() == oldGroup.getDisplayDivider();
      }
    }
  }
}
