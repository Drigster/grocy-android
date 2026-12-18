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
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.net.Uri;
import android.text.Html;
import android.text.Spanned;
import android.text.SpannedString;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.load.model.LazyHeaders;
import com.google.android.material.chip.Chip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import xyz.zedler.patrick.grocy.Constants.PREF;
import xyz.zedler.patrick.grocy.Constants.SETTINGS.STOCK;
import xyz.zedler.patrick.grocy.Constants.SETTINGS_DEFAULT;
import xyz.zedler.patrick.grocy.R;
import xyz.zedler.patrick.grocy.api.GrocyApi;
import xyz.zedler.patrick.grocy.databinding.RowShoppingListBottomNotesBinding;
import xyz.zedler.patrick.grocy.databinding.RowShoppingListGroupBinding;
import xyz.zedler.patrick.grocy.databinding.RowShoppingListItemBinding;
import xyz.zedler.patrick.grocy.model.FilterChipLiveDataGroupingShoppingList;
import xyz.zedler.patrick.grocy.model.GroupHeader;
import xyz.zedler.patrick.grocy.model.GroupedListItem;
import xyz.zedler.patrick.grocy.model.Product;
import xyz.zedler.patrick.grocy.model.ProductGroup;
import xyz.zedler.patrick.grocy.model.ProductLastPurchased;
import xyz.zedler.patrick.grocy.model.QuantityUnit;
import xyz.zedler.patrick.grocy.model.QuantityUnitConversionResolved;
import xyz.zedler.patrick.grocy.model.ShoppingListBottomNotes;
import xyz.zedler.patrick.grocy.model.ShoppingListItem;
import xyz.zedler.patrick.grocy.model.Store;
import xyz.zedler.patrick.grocy.model.StorePrice;
import xyz.zedler.patrick.grocy.model.Userfield;
import xyz.zedler.patrick.grocy.util.ArrayUtil;
import xyz.zedler.patrick.grocy.util.NumUtil;
import xyz.zedler.patrick.grocy.util.PictureUtil;
import xyz.zedler.patrick.grocy.util.PluralUtil;
import xyz.zedler.patrick.grocy.util.ResUtil;
import xyz.zedler.patrick.grocy.util.SortUtil;
import xyz.zedler.patrick.grocy.util.TextUtil;
import xyz.zedler.patrick.grocy.viewmodel.ShoppingListViewModel;
import xyz.zedler.patrick.grocy.viewmodel.StockOverviewViewModel;
import xyz.zedler.patrick.grocy.web.RequestHeaders;

public class ShoppingListItemAdapter extends
    RecyclerView.Adapter<ShoppingListItemAdapter.ViewHolder> {

  private final static String TAG = ShoppingListItemAdapter.class.getSimpleName();

  private final ArrayList<GroupedListItem> groupedListItems;
  private final HashMap<Integer, Product> productHashMap;
  private final HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap;
  private final HashMap<Integer, QuantityUnit> quantityUnitHashMap;
  private final List<QuantityUnitConversionResolved> unitConversions;
  private final HashMap<Integer, Double> shoppingListItemAmountsHashMap;
  private final ArrayList<Integer> missingProductIds;
  private final HashMap<String, Userfield> userfieldHashMap;
  private final ShoppingListItemAdapterListener listener;
  private final GrocyApi grocyApi;
  private final LazyHeaders grocyAuthHeaders;
  private final PluralUtil pluralUtil;
  private String groupingMode;
  private final List<String> activeFields;
  private final int maxDecimalPlacesAmount;
  private final int decimalPlacesPriceDisplay;
  private final String currency;
  private final boolean priceTrackingEnabled;

  public ShoppingListItemAdapter(
      Context context,
      ShoppingListItemAdapterListener listener
  ) {
    SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(context);
    this.maxDecimalPlacesAmount = sharedPrefs.getInt(
        STOCK.DECIMAL_PLACES_AMOUNT,
        SETTINGS_DEFAULT.STOCK.DECIMAL_PLACES_AMOUNT
    );
    this.decimalPlacesPriceDisplay = sharedPrefs.getInt(
        STOCK.DECIMAL_PLACES_PRICES_DISPLAY,
        SETTINGS_DEFAULT.STOCK.DECIMAL_PLACES_PRICES_DISPLAY
    );
    this.currency = sharedPrefs.getString(PREF.CURRENCY, "");
    this.priceTrackingEnabled = sharedPrefs
        .getBoolean(PREF.FEATURE_STOCK_PRICE_TRACKING, true);
    this.productHashMap = new HashMap<>();
    this.productLastPurchasedHashMap = new HashMap<>();
    this.quantityUnitHashMap = new HashMap<>();
    this.unitConversions = new ArrayList<>();
    this.shoppingListItemAmountsHashMap = new HashMap<>();
    this.missingProductIds = new ArrayList<>();
    this.userfieldHashMap = new HashMap<>();
    this.listener = listener;
    this.grocyApi = new GrocyApi((Application) context.getApplicationContext());
    this.grocyAuthHeaders = RequestHeaders.getGlideGrocyAuthHeaders(context);
    this.pluralUtil = new PluralUtil(context);
    this.activeFields = new ArrayList<>();
    this.groupedListItems = new ArrayList<>();
  }

  static ArrayList<GroupedListItem> getGroupedListItems(
      Context context,
      ArrayList<ShoppingListItem> shoppingListItems,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, String> productNamesHashMap,
      HashMap<Integer, Store> storeHashMap,
      HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap,
      HashMap<Integer, Double> shoppingListItemAmountsHashMap,
      String shoppingListNotes,
      String groupingMode,
      boolean priceTrackingEnabled,
      int decimalPlacesPriceDisplay,
      String currency
  ) {
    if (groupingMode.equals(FilterChipLiveDataGroupingShoppingList.GROUPING_NONE)) {
      SortUtil.sortShoppingListItemsByName(shoppingListItems, productNamesHashMap, true);
      ArrayList<GroupedListItem> groupedListItems = new ArrayList<>(shoppingListItems);
      addBottomNotes(
          context,
          shoppingListNotes,
          groupedListItems,
          !shoppingListItems.isEmpty()
      );
      if (!shoppingListItems.isEmpty() && priceTrackingEnabled) {
        addTotalPrice(context, shoppingListItems, groupedListItems, productLastPurchasedHashMap,
            shoppingListItemAmountsHashMap, decimalPlacesPriceDisplay, currency);
      }
      return groupedListItems;
    }
    HashMap<String, ArrayList<ShoppingListItem>> shoppingListItemsGroupedHashMap = new HashMap<>();
    ArrayList<ShoppingListItem> ungroupedItems = new ArrayList<>();
    for (ShoppingListItem shoppingListItem : shoppingListItems) {
      String groupName = getGroupName(shoppingListItem, productHashMap, productGroupHashMap,
          storeHashMap, groupingMode);
      if (groupName != null && !groupName.isEmpty()) {
        ArrayList<ShoppingListItem> itemsFromGroup = shoppingListItemsGroupedHashMap.get(groupName);
        if (itemsFromGroup == null) {
          itemsFromGroup = new ArrayList<>();
          shoppingListItemsGroupedHashMap.put(groupName, itemsFromGroup);
        }
        itemsFromGroup.add(shoppingListItem);
      } else {
        ungroupedItems.add(shoppingListItem);
      }
    }
    ArrayList<GroupedListItem> groupedListItems = new ArrayList<>();
    ArrayList<String> groupsSorted = new ArrayList<>(shoppingListItemsGroupedHashMap.keySet());
    SortUtil.sortStringsByName(groupsSorted, true);
    if (!ungroupedItems.isEmpty()) {
      groupedListItems.add(new GroupHeader(context.getString(R.string.property_ungrouped)));
      SortUtil.sortShoppingListItemsByName(ungroupedItems, productNamesHashMap, true);
      groupedListItems.addAll(ungroupedItems);
    }
    for (String group : groupsSorted) {
      ArrayList<ShoppingListItem> itemsFromGroup = shoppingListItemsGroupedHashMap.get(group);
      if (itemsFromGroup == null) continue;
      GroupHeader groupHeader = new GroupHeader(group);
      groupHeader.setDisplayDivider(!ungroupedItems.isEmpty() || !groupsSorted.get(0).equals(group));
      groupedListItems.add(groupHeader);
      SortUtil.sortShoppingListItemsByName(itemsFromGroup, productNamesHashMap, true);
      groupedListItems.addAll(itemsFromGroup);
    }
    addBottomNotes(
        context,
        shoppingListNotes,
        groupedListItems,
        !ungroupedItems.isEmpty() || !groupsSorted.isEmpty()
    );
    if ((!ungroupedItems.isEmpty() || !groupsSorted.isEmpty()) && priceTrackingEnabled) {
      addTotalPrice(context, shoppingListItems, groupedListItems, productLastPurchasedHashMap,
          shoppingListItemAmountsHashMap, decimalPlacesPriceDisplay, currency);
    }
    return groupedListItems;
  }

  static String getGroupName(
      ShoppingListItem shoppingListItem,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Store> storeHashMap,
      String groupingMode
  ) {
    String groupName = null;
    if (groupingMode.equals(FilterChipLiveDataGroupingShoppingList.GROUPING_PRODUCT_GROUP)
        && shoppingListItem.hasProduct()) {
      Product product = productHashMap.get(shoppingListItem.getProductIdInt());
      Integer productGroupId = product != null && NumUtil.isStringInt(product.getProductGroupId())
          ? Integer.parseInt(product.getProductGroupId())
          : null;
      ProductGroup productGroup = productGroupId != null
          ? productGroupHashMap.get(productGroupId)
          : null;
      groupName = productGroup != null ? productGroup.getName() : null;
    } else if (groupingMode.equals(FilterChipLiveDataGroupingShoppingList.GROUPING_STORE)
        && shoppingListItem.hasProduct()) {
      Product product = productHashMap.get(shoppingListItem.getProductIdInt());
      Integer storeId = product != null && NumUtil.isStringInt(product.getStoreId())
          ? Integer.parseInt(product.getStoreId())
          : null;
      Store store = storeId != null
          ? storeHashMap.get(storeId)
          : null;
      groupName = store != null ? store.getName() : null;
    }
    return groupName;
  }

  static void addBottomNotes(
      Context context,
      String shoppingListNotes,
      ArrayList<GroupedListItem> groupedListItems,
      boolean displayDivider
  ) {
    if (shoppingListNotes == null) {
      return;
    }
    Spanned spanned = Html.fromHtml(shoppingListNotes.trim());
    Spanned notes = (Spanned) TextUtil.trimCharSequence(spanned);
    if (notes != null && !notes.toString().trim().isEmpty()) {
      GroupHeader h = new GroupHeader(context.getString(R.string.property_notes));
      h.setDisplayDivider(displayDivider);
      groupedListItems.add(h);
      groupedListItems.add(new ShoppingListBottomNotes(notes));
    }
  }

  static void addTotalPrice(
      Context context,
      List<ShoppingListItem> shoppingListItems,
      ArrayList<GroupedListItem> groupedListItems,
      HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap,
      HashMap<Integer, Double> shoppingListItemAmountsHashMap,
      int decimalPlacesPriceDisplay,
      String currency
  ) {
    double priceTotal = 0;
    for (ShoppingListItem shoppingListItem : shoppingListItems) {
      ProductLastPurchased p = shoppingListItem.hasProduct()
          ? productLastPurchasedHashMap.get(shoppingListItem.getProductIdInt()) : null;
      if (p == null || p.getPrice() == null || p.getPrice().isEmpty()) continue;
      double amount = shoppingListItem.getAmountDouble();
      if (NumUtil.isStringDouble(p.getPrice())) priceTotal += NumUtil.toDouble(p.getPrice()) * amount;
    }
    if (priceTotal == 0) return;  // no last prices known: "0.00" would be misleading

    GroupHeader h = new GroupHeader();
    h.setDisplayDivider(true);
    groupedListItems.add(h);
    ShoppingListBottomNotes priceText = new ShoppingListBottomNotes(
        new SpannedString(context.getString(
            R.string.subtitle_total_price,
            NumUtil.trimPrice(priceTotal, decimalPlacesPriceDisplay),
            currency
        ))
    );
    priceText.setClickable(false);
    groupedListItems.add(priceText);
  }

  public static class ViewHolder extends RecyclerView.ViewHolder {

    public ViewHolder(View view) {
      super(view);
    }
  }

  public static class ShoppingListItemViewHolder extends ViewHolder {

    private final RowShoppingListItemBinding binding;

    public ShoppingListItemViewHolder(RowShoppingListItemBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }

  public static class ShoppingListGroupViewHolder extends ViewHolder {

    private final RowShoppingListGroupBinding binding;

    public ShoppingListGroupViewHolder(RowShoppingListGroupBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }

  public static class ShoppingListNotesViewHolder extends ViewHolder {

    private final RowShoppingListBottomNotesBinding binding;

    public ShoppingListNotesViewHolder(RowShoppingListBottomNotesBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }

  @Override
  public int getItemViewType(int position) {
    return GroupedListItem.getType(
        groupedListItems.get(position),
        GroupedListItem.CONTEXT_SHOPPING_LIST
    );
  }

  @NonNull
  @Override
  public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    if (viewType == GroupedListItem.TYPE_HEADER) {
      return new ShoppingListGroupViewHolder(
          RowShoppingListGroupBinding.inflate(
              LayoutInflater.from(parent.getContext()),
              parent,
              false
          )
      );
    } else if (viewType == GroupedListItem.TYPE_ENTRY) {
      return new ShoppingListItemViewHolder(
          RowShoppingListItemBinding.inflate(
              LayoutInflater.from(parent.getContext()),
              parent,
              false
          )
      );
    } else {
      return new ShoppingListNotesViewHolder(
          RowShoppingListBottomNotesBinding.inflate(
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
      ShoppingListGroupViewHolder holder = (ShoppingListGroupViewHolder) viewHolder;
      if (((GroupHeader) groupedListItem).getDisplayDivider() == 1) {
        holder.binding.divider.setVisibility(View.VISIBLE);
      } else {
        holder.binding.divider.setVisibility(View.GONE);
      }
      if (((GroupHeader) groupedListItem).getGroupName() != null) {
        holder.binding.name.setText(((GroupHeader) groupedListItem).getGroupName());
        holder.binding.name.setVisibility(View.VISIBLE);
      } else {
        holder.binding.name.setVisibility(View.GONE);
      }
      return;
    }
    if (type == GroupedListItem.TYPE_BOTTOM_NOTES) {
      ShoppingListNotesViewHolder holder = (ShoppingListNotesViewHolder) viewHolder;
      holder.binding.notes.setText(
          ((ShoppingListBottomNotes) groupedListItem).getNotes()
      );
      if (((ShoppingListBottomNotes) groupedListItem).isClickable()) {
        holder.binding.container.setOnClickListener(
            view -> listener.onItemRowClicked(groupedListItem)
        );
        holder.binding.container.setClickable(true);
      } else {
        holder.binding.container.setClickable(false);
      }
      return;
    }

    ShoppingListItem item = (ShoppingListItem) groupedListItem;
    RowShoppingListItemBinding binding = ((ShoppingListItemViewHolder) viewHolder).binding;

    Context context = binding.getRoot().getContext();

    // NAME

    Product product = null;
    if (item.hasProduct()) {
      product = productHashMap.get(item.getProductIdInt());
    }

    if (product != null) {
      binding.name.setText(product.getName());
      binding.name.setVisibility(View.VISIBLE);
    } else {
      binding.name.setText(null);
      binding.name.setVisibility(View.GONE);
    }
    if (item.isUndone()) {
      binding.name.setPaintFlags(
          binding.name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
      );
      binding.name.setAlpha(1.0f);
    } else {
      binding.name.setPaintFlags(
          binding.name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
      );
      binding.name.setAlpha(0.6f);
    }

    // NOTE AS NAME

    if (binding.name.getVisibility() == View.VISIBLE) {
      binding.noteAsName.setVisibility(View.GONE);
      binding.noteAsName.setText(null);
    }

    binding.flexboxLayout.removeAllViews();

    // AMOUNT

    Double amountInItemUnit = shoppingListItemAmountsHashMap.get(item.getId());
    if (activeFields.contains(ShoppingListViewModel.FIELD_AMOUNT)) {
      StringBuilder stringBuilderAmount = new StringBuilder();
      if (product != null && amountInItemUnit != null) {
        QuantityUnit quantityUnit = quantityUnitHashMap.get(item.getQuIdInt());
        String quStr = pluralUtil.getQuantityUnitPlural(quantityUnit, amountInItemUnit);
        if (quStr != null) {
          stringBuilderAmount.append(context.getString(
              R.string.subtitle_amount,
              NumUtil.trimAmount(amountInItemUnit, maxDecimalPlacesAmount),
              quStr
          ));
        } else {
          stringBuilderAmount.append(NumUtil.trimAmount(amountInItemUnit, maxDecimalPlacesAmount));
        }
      } else if (product != null) {
        QuantityUnit quantityUnit = quantityUnitHashMap.get(product.getQuIdStockInt());
        String quStr = pluralUtil.getQuantityUnitPlural(quantityUnit, item.getAmountDouble());
        if (quStr != null) {
          stringBuilderAmount.append(context.getString(
              R.string.subtitle_amount,
              NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount),
              quStr
          ));
        } else {
          stringBuilderAmount.append(NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount));
        }
      } else {
        stringBuilderAmount.append(NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount));
      }
      Chip chipAmount = createChip(context, stringBuilderAmount.toString());
      if (item.hasProduct() && missingProductIds.contains(item.getProductIdInt())) {
        chipAmount.setTextColor(ResUtil.getColor(context, R.attr.colorOnCustomBlueContainer));
        chipAmount.setChipBackgroundColor(ColorStateList.valueOf(
            ResUtil.getColor(context, R.attr.colorCustomBlueContainer)
        ));
      }
      if (item.isUndone()) {
        chipAmount.setPaintFlags(chipAmount.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
        chipAmount.setAlpha(1);
      } else {
        chipAmount.setPaintFlags(chipAmount.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        chipAmount.setAlpha(0.61f);
      }
      binding.flexboxLayout.addView(chipAmount);
    }

    // NOTE

    if (item.getNote() != null && !item.getNote().trim().isEmpty()) {
      if (binding.name.getVisibility() == View.VISIBLE) {
        if (activeFields.contains(ShoppingListViewModel.FIELD_NOTES)) {
          binding.note.setVisibility(View.VISIBLE);
          binding.note.setText(item.getNote().trim());
        } else {
          binding.note.setVisibility(View.GONE);
        }
      } else {
        binding.noteAsName.setVisibility(View.VISIBLE);
        binding.noteAsName.setText(item.getNote().trim());
        binding.note.setVisibility(View.GONE);
        binding.note.setText(null);
      }
    } else {
      if (binding.name.getVisibility() == View.VISIBLE) {
        binding.note.setVisibility(View.GONE);
        binding.note.setText(null);
      }
    }
    if (binding.noteAsName.getVisibility() == View.VISIBLE) {
      if (item.isUndone()) {
        binding.noteAsName.setPaintFlags(
            binding.noteAsName.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
        );
        binding.noteAsName.setAlpha(1.0f);
      } else {
        binding.noteAsName.setPaintFlags(
            binding.noteAsName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
        );
        binding.noteAsName.setAlpha(0.6f);
      }
    } else {
      if (item.isUndone()) {
        binding.note.setPaintFlags(
            binding.note.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
        );
        binding.note.setAlpha(1.0f);
      } else {
        binding.note.setPaintFlags(
            binding.note.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
        );
        binding.note.setAlpha(0.6f);
      }
    }

    double conversionFactor = 1.0;
    if ((activeFields.contains(ShoppingListViewModel.FIELD_PRICE_LAST_TOTAL)
        || activeFields.contains(ShoppingListViewModel.FIELD_PRICE_LAST_UNIT)) && product != null) {
      QuantityUnitConversionResolved c = QuantityUnitConversionResolved.findConversion(
          unitConversions,
          product.getId(),
          item.getQuIdInt(),
          product.getQuIdStockInt()
      );
      if (c != null) {
        conversionFactor = c.getFactor();
      }
    }
    if (activeFields.contains(ShoppingListViewModel.FIELD_PRICE_LAST_TOTAL)) {
      ProductLastPurchased p = product != null
          ? productLastPurchasedHashMap.get(product.getId()) : null;
      if (p != null && p.getPrice() != null && !p.getPrice().isEmpty()) {
        double amount = item.getAmountDouble();
        String price = NumUtil.isStringDouble(p.getPrice())
            ? NumUtil.trimPrice(NumUtil.toDouble(p.getPrice()) * amount,
            decimalPlacesPriceDisplay)
            : p.getPrice();
        Chip chipValue = createChip(context, context.getString(
            R.string.property_insert_total,
            context.getString(R.string.property_price_with_currency, price, currency)
        ));
        binding.flexboxLayout.addView(chipValue);
      }
    }
    if (activeFields.contains(ShoppingListViewModel.FIELD_PRICE_LAST_UNIT)) {
      ProductLastPurchased p = product != null
          ? productLastPurchasedHashMap.get(product.getId()) : null;
      if (p != null && p.getPrice() != null && !p.getPrice().isEmpty()) {
        String price = NumUtil.isStringDouble(p.getPrice())
            ? NumUtil.trimPrice(NumUtil.toDouble(p.getPrice()) * conversionFactor,
            decimalPlacesPriceDisplay)
            : p.getPrice();
        Chip chipValue = createChip(context, context.getString(
            R.string.property_insert_per_unit,
            context.getString(R.string.property_price_with_currency, price, currency)
        ));
        binding.flexboxLayout.addView(chipValue);
      }
    }
    if (activeFields.contains(ShoppingListViewModel.FIELD_STORE_PRICES) && product != null) {
      addStorePriceChips(context, binding, product, item.isUndone());
    }
    for (String activeField : activeFields) {
      if (product == null || !activeField.startsWith(Userfield.NAME_PREFIX)) continue;
      String userfieldName = activeField.substring(Userfield.NAME_PREFIX.length());
      Userfield userfield = userfieldHashMap.get(userfieldName);
      if (userfield == null || product.getUserfields() == null) continue;
      Chip chipFilled = Userfield.fillChipWithUserfield(
          createChip(context, null),
          userfield,
          product.getUserfields().get(userfieldName)
      );
      if (chipFilled != null) binding.flexboxLayout.addView(chipFilled);
    }

    binding.flexboxLayout.setVisibility(
        binding.flexboxLayout.getChildCount() > 0 ? View.VISIBLE : View.GONE
    );

    String pictureFileName = product != null ? product.getPictureFileName() : null;
    if (activeFields.contains(StockOverviewViewModel.FIELD_PICTURE)
        && pictureFileName != null && !pictureFileName.isEmpty()) {
      binding.picture.layout(0, 0, 0, 0);

      PictureUtil.loadPicture(
          binding.picture,
          null,
          null,
          grocyApi.getProductPictureServeSmall(pictureFileName),
          grocyAuthHeaders,
          false
      );
    } else {
      binding.picture.setVisibility(View.GONE);
    }

    // CONTAINER

    binding.containerRow.setOnClickListener(
        view -> listener.onItemRowClicked(groupedListItem)
    );

  }

  private void addStorePriceChips(
      Context context,
      RowShoppingListItemBinding binding,
      Product product,
      boolean isUndone
  ) {
    List<StorePrice> prices = StorePrice.fromProduct(product, productHashMap.values());
    if (prices.isEmpty()) return;
    StorePrice cheapest = StorePrice.getCheapestByUnit(prices);
    for (StorePrice price : prices) {
      Product source = price.getSourceProduct() != null ? price.getSourceProduct() : product;
      String unit = getUnitLabel(context, StorePrice.guessUnit(
          source, quantityUnitHashMap.get(source.getQuIdStockInt())
      ));
      String text;
      if (price.getEffectiveUnitPrice() != null) {
        text = context.getString(
            R.string.property_store_unit_price,
            price.getStoreName(),
            NumUtil.trimPrice(price.getEffectiveUnitPrice(), decimalPlacesPriceDisplay),
            currency,
            unit
        );
      } else {
        text = context.getString(
            R.string.property_store_price,
            price.getStoreName(),
            NumUtil.trimPrice(price.getEffectivePrice(), decimalPlacesPriceDisplay),
            currency
        );
      }
      if (price.isOnSale()) {
        text = context.getString(R.string.property_store_price_sale, text);
      }
      Chip chip = createChip(context, text.trim());
      if (price == cheapest) {
        chip.setTextColor(ResUtil.getColor(context, R.attr.colorOnCustomGreenContainer));
        chip.setChipBackgroundColor(ColorStateList.valueOf(
            ResUtil.getColor(context, R.attr.colorCustomGreenContainer)
        ));
      }
      if (price.isStale()) {
        chip.setChipIcon(ContextCompat.getDrawable(context, R.drawable.ic_round_schedule));
        chip.setChipIconTint(ColorStateList.valueOf(chip.getCurrentTextColor()));
        chip.setChipIconVisible(true);
      }
      if (!isUndone) chip.setAlpha(0.61f);
      String link = price.getLink();
      if (link != null) {
        chip.setEnabled(true);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> {
          try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
          } catch (Exception ignored) {
          }
        });
      }
      binding.flexboxLayout.addView(chip);
    }
  }

  private static String getUnitLabel(Context context, String unit) {
    if (StorePrice.UNIT_KG.equals(unit)) {
      return context.getString(R.string.property_store_unit_kg);
    } else if (StorePrice.UNIT_L.equals(unit)) {
      return context.getString(R.string.property_store_unit_l);
    } else if (StorePrice.UNIT_PC.equals(unit)) {
      return context.getString(R.string.property_store_unit_pc);
    }
    return context.getString(R.string.property_store_unit_unknown);
  }

  /**
   * Adds a total per shop and for the cheapest mix (each item at the shop that is cheaper by
   * unit price). An item costs the shop's effective package price × amount in stock units.
   */
  static void addStoreTotals(
      Context context,
      List<ShoppingListItem> shoppingListItems,
      ArrayList<GroupedListItem> groupedListItems,
      HashMap<Integer, Product> productHashMap,
      int decimalPlacesPriceDisplay,
      String currency
  ) {
    int productItems = 0;
    int mixCount = 0;
    double mixTotal = 0;
    HashMap<String, Double> totals = new HashMap<>();
    HashMap<String, Integer> counts = new HashMap<>();
    for (ShoppingListItem item : shoppingListItems) {
      if (!item.hasProduct()) continue;
      productItems++;
      List<StorePrice> prices = StorePrice.fromProduct(
          productHashMap.get(item.getProductIdInt()), productHashMap.values()
      );
      if (prices.isEmpty()) continue;
      double amount = item.getAmountDouble();
      for (StorePrice price : prices) {
        String name = price.getStoreName();
        Double total = totals.get(name);
        Integer count = counts.get(name);
        totals.put(name, (total != null ? total : 0) + price.getEffectivePrice() * amount);
        counts.put(name, (count != null ? count : 0) + 1);
      }
      StorePrice cheapest = StorePrice.getCheapestByUnit(prices);
      if (cheapest == null) {
        // Not comparable by unit: use the cheaper package price
        for (StorePrice price : prices) {
          if (cheapest == null || price.getEffectivePrice() < cheapest.getEffectivePrice()) {
            cheapest = price;
          }
        }
      }
      mixTotal += cheapest.getEffectivePrice() * amount;
      mixCount++;
    }
    if (totals.isEmpty()) return;

    StringBuilder text = new StringBuilder();
    for (String[] store : StorePrice.STORES) {
      Double total = totals.get(store[0]);
      Integer count = counts.get(store[0]);
      if (total == null || count == null) continue;
      if (text.length() > 0) text.append("\n");
      text.append(context.getString(
          R.string.subtitle_store_total,
          store[0],
          NumUtil.trimPrice(total, decimalPlacesPriceDisplay),
          currency,
          count,
          productItems
      ).trim());
    }
    if (totals.size() > 1) {
      text.append("\n").append(context.getString(
          R.string.subtitle_store_total_cheapest,
          NumUtil.trimPrice(mixTotal, decimalPlacesPriceDisplay),
          currency,
          mixCount,
          productItems
      ).trim());
    }

    GroupHeader h = new GroupHeader();
    h.setDisplayDivider(true);
    groupedListItems.add(h);
    ShoppingListBottomNotes totalsText = new ShoppingListBottomNotes(
        new SpannedString(text.toString())
    );
    totalsText.setClickable(false);
    groupedListItems.add(totalsText);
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

  public interface ShoppingListItemAdapterListener {

    void onItemRowClicked(GroupedListItem groupedListItem);
  }

  // Only for PurchaseFragment
  public static void fillShoppingListItem(
      Context context,
      ShoppingListItem item,
      RowShoppingListItemBinding binding,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, QuantityUnit> quantityUnitHashMap,
      HashMap<Integer, Double> shoppingListItemAmountsHashMap,
      int maxDecimalPlacesAmount,
      PluralUtil pluralUtil
  ) {

    // NAME

    Product product = null;
    if(item.hasProduct()) product = productHashMap.get(item.getProductIdInt());

    if (product != null) {
      binding.name.setText(product.getName());
      binding.name.setVisibility(View.VISIBLE);
    } else {
      binding.name.setText(null);
      binding.name.setVisibility(View.GONE);
    }
    if (item.isUndone()) {
      binding.name.setPaintFlags(
          binding.name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
      );
    } else {
      binding.name.setPaintFlags(
          binding.name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
      );
    }

    // NOTE AS NAME

    if (binding.name.getVisibility() == View.VISIBLE) {
      binding.noteAsName.setVisibility(View.GONE);
      binding.noteAsName.setText(null);
    }

    // AMOUNT

    StringBuilder stringBuilderAmount = new StringBuilder();
    Double amountInQuUnit = shoppingListItemAmountsHashMap.get(item.getId());
    if (product != null && amountInQuUnit != null) {
      QuantityUnit quantityUnit = quantityUnitHashMap.get(item.getQuIdInt());
      String quStr = pluralUtil.getQuantityUnitPlural(quantityUnit, amountInQuUnit);
      if (quStr != null) {
        stringBuilderAmount.append(context.getString(
            R.string.subtitle_amount,
            NumUtil.trimAmount(amountInQuUnit, maxDecimalPlacesAmount),
            quStr
        ));
      } else {
        stringBuilderAmount.append(NumUtil.trimAmount(amountInQuUnit, maxDecimalPlacesAmount));
      }
    } else if (product != null) {
      QuantityUnit quantityUnit = quantityUnitHashMap.get(product.getQuIdStockInt());
      String quStr = pluralUtil.getQuantityUnitPlural(quantityUnit, item.getAmountDouble());
      if (quStr != null) {
        stringBuilderAmount.append(context.getString(
            R.string.subtitle_amount,
            NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount),
            quStr
        ));
      } else {
        stringBuilderAmount.append(NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount));
      }
    } else {
      stringBuilderAmount.append(NumUtil.trimAmount(item.getAmountDouble(), maxDecimalPlacesAmount));
    }

    binding.flexboxLayout.removeAllViews();
    Chip chipAmount = createChip(context, stringBuilderAmount.toString());
    if (item.isUndone()) {
      chipAmount.setPaintFlags(chipAmount.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
      chipAmount.setAlpha(1);
    } else {
      chipAmount.setPaintFlags(chipAmount.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
      chipAmount.setAlpha(0.61f);
    }
    binding.flexboxLayout.addView(chipAmount);

    // NOTE

    if (item.getNote() != null && !item.getNote().isEmpty()) {
      if (binding.name.getVisibility() == View.VISIBLE) {
        binding.note.setVisibility(View.VISIBLE);
        binding.note.setText(item.getNote().trim());
      } else {
        binding.noteAsName.setVisibility(View.VISIBLE);
        binding.noteAsName.setText(item.getNote().trim());
      }
    } else {
      if (binding.name.getVisibility() == View.VISIBLE) {
        binding.note.setVisibility(View.GONE);
        binding.note.setText(null);
      }
    }
    if (binding.noteAsName.getVisibility() == View.VISIBLE) {
      if (item.isUndone()) {
        binding.noteAsName.setPaintFlags(
            binding.noteAsName.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
        );
      } else {
        binding.noteAsName.setPaintFlags(
            binding.noteAsName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
        );
      }
    } else {
      if (item.isUndone()) {
        binding.note.setPaintFlags(
            binding.note.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG)
        );
      } else {
        binding.note.setPaintFlags(
            binding.note.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
        );
      }
    }
  }

  public void updateData(
      Context context,
      ArrayList<ShoppingListItem> shoppingListItems,
      HashMap<Integer, Product> productHashMap,
      HashMap<Integer, String> productNamesHashMap,
      HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMap,
      HashMap<Integer, QuantityUnit> quantityUnitHashMap,
      List<QuantityUnitConversionResolved> unitConversions,
      HashMap<Integer, ProductGroup> productGroupHashMap,
      HashMap<Integer, Store> storeHashMap,
      HashMap<Integer, Double> shoppingListItemAmountsHashMap,
      ArrayList<Integer> missingProductIds,
      HashMap<String, Userfield> userfieldHashMap,
      String shoppingListNotes,
      String groupingMode,
      List<String> activeFields,
      Runnable onListFilled
  ) {
    ArrayList<GroupedListItem> newGroupedListItems = getGroupedListItems(context, shoppingListItems,
        productGroupHashMap, productHashMap, productNamesHashMap, storeHashMap,
        productLastPurchasedHashMap, shoppingListItemAmountsHashMap,
        shoppingListNotes, groupingMode, priceTrackingEnabled, decimalPlacesPriceDisplay, currency);
    if (activeFields.contains(ShoppingListViewModel.FIELD_STORE_PRICES)
        && !shoppingListItems.isEmpty()) {
      addStoreTotals(context, shoppingListItems, newGroupedListItems, productHashMap,
          decimalPlacesPriceDisplay, currency);
    }
    ShoppingListItemAdapter.DiffCallback diffCallback = new ShoppingListItemAdapter.DiffCallback(
        this.groupedListItems,
        newGroupedListItems,
        this.productHashMap,
        productHashMap,
        this.productLastPurchasedHashMap,
        productLastPurchasedHashMap,
        this.quantityUnitHashMap,
        quantityUnitHashMap,
        this.unitConversions,
        unitConversions,
        this.shoppingListItemAmountsHashMap,
        shoppingListItemAmountsHashMap,
        this.missingProductIds,
        missingProductIds,
        this.groupingMode,
        groupingMode,
        this.activeFields,
        activeFields
    );

    if (onListFilled != null && !newGroupedListItems.isEmpty() && groupedListItems.isEmpty()) {
      onListFilled.run();
    }

    DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(diffCallback);
    this.groupedListItems.clear();
    this.groupedListItems.addAll(newGroupedListItems);
    this.productHashMap.clear();
    this.productHashMap.putAll(productHashMap);
    this.quantityUnitHashMap.clear();
    this.quantityUnitHashMap.putAll(quantityUnitHashMap);
    this.unitConversions.clear();
    this.unitConversions.addAll(unitConversions);
    this.productLastPurchasedHashMap.clear();
    this.productLastPurchasedHashMap.putAll(productLastPurchasedHashMap);
    this.shoppingListItemAmountsHashMap.clear();
    this.shoppingListItemAmountsHashMap.putAll(shoppingListItemAmountsHashMap);
    this.missingProductIds.clear();
    this.missingProductIds.addAll(missingProductIds);
    this.userfieldHashMap.clear();
    if (userfieldHashMap != null) this.userfieldHashMap.putAll(userfieldHashMap);
    this.groupingMode = groupingMode;
    this.activeFields.clear();
    this.activeFields.addAll(activeFields);
    diffResult.dispatchUpdatesTo(this);
  }

  static class DiffCallback extends DiffUtil.Callback {

    ArrayList<GroupedListItem> oldItems;
    ArrayList<GroupedListItem> newItems;
    HashMap<Integer, Product> productHashMapOld;
    HashMap<Integer, Product> productHashMapNew;
    HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapOld;
    HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapNew;
    HashMap<Integer, QuantityUnit> quantityUnitHashMapOld;
    HashMap<Integer, QuantityUnit> quantityUnitHashMapNew;
    List<QuantityUnitConversionResolved> unitConversionsOld;
    List<QuantityUnitConversionResolved> unitConversionsNew;
    HashMap<Integer, Double> shoppingListItemAmountsHashMapOld;
    HashMap<Integer, Double> shoppingListItemAmountsHashMapNew;
    ArrayList<Integer> missingProductIdsOld;
    ArrayList<Integer> missingProductIdsNew;
    String groupingModeOld;
    String groupingModeNew;
    List<String> activeFieldsOld;
    List<String> activeFieldsNew;

    public DiffCallback(
        ArrayList<GroupedListItem> oldItems,
        ArrayList<GroupedListItem> newItems,
        HashMap<Integer, Product> productHashMapOld,
        HashMap<Integer, Product> productHashMapNew,
        HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapOld,
        HashMap<Integer, ProductLastPurchased> productLastPurchasedHashMapNew,
        HashMap<Integer, QuantityUnit> quantityUnitHashMapOld,
        HashMap<Integer, QuantityUnit> quantityUnitHashMapNew,
        List<QuantityUnitConversionResolved> unitConversionsOld,
        List<QuantityUnitConversionResolved> unitConversionsNew,
        HashMap<Integer, Double> shoppingListItemAmountsHashMapOld,
        HashMap<Integer, Double> shoppingListItemAmountsHashMapNew,
        ArrayList<Integer> missingProductIdsOld,
        ArrayList<Integer> missingProductIdsNew,
        String groupingModeOld,
        String groupingModeNew,
        List<String> activeFieldsOld,
        List<String> activeFieldsNew
    ) {
      this.oldItems = oldItems;
      this.newItems = newItems;
      this.productHashMapOld = productHashMapOld;
      this.productHashMapNew = productHashMapNew;
      this.productLastPurchasedHashMapOld = productLastPurchasedHashMapOld;
      this.productLastPurchasedHashMapNew = productLastPurchasedHashMapNew;
      this.quantityUnitHashMapOld = quantityUnitHashMapOld;
      this.quantityUnitHashMapNew = quantityUnitHashMapNew;
      this.unitConversionsOld = unitConversionsOld;
      this.unitConversionsNew = unitConversionsNew;
      this.shoppingListItemAmountsHashMapOld = shoppingListItemAmountsHashMapOld;
      this.shoppingListItemAmountsHashMapNew = shoppingListItemAmountsHashMapNew;
      this.missingProductIdsOld = missingProductIdsOld;
      this.missingProductIdsNew = missingProductIdsNew;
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
          GroupedListItem.CONTEXT_SHOPPING_LIST
      );
      int newItemType = GroupedListItem.getType(
          newItems.get(newItemPos),
          GroupedListItem.CONTEXT_SHOPPING_LIST
      );
      if (oldItemType != newItemType) {
        return false;
      }
      if (oldItemType == GroupedListItem.TYPE_ENTRY) {
        ShoppingListItem newItem = (ShoppingListItem) newItems.get(newItemPos);
        ShoppingListItem oldItem = (ShoppingListItem) oldItems.get(oldItemPos);
        if (!compareContent) {
          return newItem.getId() == oldItem.getId();
        }
        if (!ArrayUtil.areListsEqualIgnoreOrder(activeFieldsOld, activeFieldsNew)) {
          return false;
        }

        Integer productIdOld =
            NumUtil.isStringInt(oldItem.getProductId()) ? Integer.parseInt(oldItem.getProductId())
                : null;
        Product productOld = productIdOld != null ? productHashMapOld.get(productIdOld) : null;

        Integer productIdNew =
            NumUtil.isStringInt(newItem.getProductId()) ? Integer.parseInt(newItem.getProductId())
                : null;
        Product productNew = productIdNew != null ? productHashMapNew.get(productIdNew) : null;

        Integer quIdOld =
            NumUtil.isStringInt(oldItem.getQuId()) ? Integer.parseInt(oldItem.getQuId()) : null;
        QuantityUnit quOld = quIdOld != null ? quantityUnitHashMapOld.get(quIdOld) : null;

        Integer quIdNew =
            NumUtil.isStringInt(newItem.getQuId()) ? Integer.parseInt(newItem.getQuId()) : null;
        QuantityUnit quNew = quIdNew != null ? quantityUnitHashMapNew.get(quIdNew) : null;

        Double amountOld = shoppingListItemAmountsHashMapOld.get(oldItem.getId());
        Double amountNew = shoppingListItemAmountsHashMapNew.get(newItem.getId());

        Boolean missingOld =
            productIdOld != null ? missingProductIdsOld.contains(productIdOld) : null;
        Boolean missingNew =
            productIdNew != null ? missingProductIdsNew.contains(productIdNew) : null;

        if (activeFieldsNew.contains(ShoppingListViewModel.FIELD_PRICE_LAST_UNIT)
            || activeFieldsNew.contains(ShoppingListViewModel.FIELD_PRICE_LAST_TOTAL)) {
          ProductLastPurchased purchasedOld = productIdOld != null
              ? productLastPurchasedHashMapOld.get(productIdOld) : null;
          ProductLastPurchased purchasedNew = productIdNew != null
              ? productLastPurchasedHashMapNew.get(productIdNew) : null;
          if (purchasedOld == null && purchasedNew != null
              || purchasedOld != null && purchasedNew != null && !purchasedOld.equals(purchasedNew)) {
            return false;
          }

          if (productOld != null && productNew != null) {
            QuantityUnitConversionResolved oldCon = QuantityUnitConversionResolved.findConversion(
                unitConversionsOld,
                productOld.getId(),
                oldItem.getQuIdInt(),
                productOld.getQuIdStockInt()
            );
            QuantityUnitConversionResolved newCon = QuantityUnitConversionResolved.findConversion(
                unitConversionsNew,
                productNew.getId(),
                newItem.getQuIdInt(),
                productNew.getQuIdStockInt()
            );
            if (oldCon == null && newCon != null || newCon != null && !newCon.equals(oldCon)) {
              return false;
            }
          }
        }

        if (productOld != null && productNew != null
            && !Objects.equals(productOld.getUserfields(), productNew.getUserfields())) {
          return false;
        }

        if (productOld == null && productNew != null
            || productOld != null && productNew != null && productOld.getId() != productNew.getId()
            || quOld == null && quNew != null
            || quOld != null && quNew != null && quOld.getId() != quNew.getId()
            || !Objects.equals(amountOld, amountNew)
            || missingOld == null && missingNew != null
            || missingOld != null && missingNew != null && missingOld != missingNew
        ) {
          return false;
        }

        return newItem.equals(oldItem);
      } else if (oldItemType == GroupedListItem.TYPE_HEADER) {
        GroupHeader newGroup = (GroupHeader) newItems.get(newItemPos);
        GroupHeader oldGroup = (GroupHeader) oldItems.get(oldItemPos);
        return newGroup.equals(oldGroup);
      } else { // Type: Bottom notes
        ShoppingListBottomNotes newNotes = (ShoppingListBottomNotes) newItems.get(newItemPos);
        ShoppingListBottomNotes oldNotes = (ShoppingListBottomNotes) oldItems.get(oldItemPos);
        return newNotes.equals(oldNotes);
      }
    }
  }
}
