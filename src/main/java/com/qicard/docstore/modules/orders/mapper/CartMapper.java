package com.qicard.docstore.modules.orders.mapper;

import com.qicard.docstore.modules.orders.dto.*;
import com.qicard.docstore.modules.orders.dto.response.CartItemResponse;
import com.qicard.docstore.modules.orders.entity.CartItem;
import org.mapstruct.*;

import java.math.BigDecimal;

/**
 * MapStruct mapper for Cart-related conversions.
 *
 * CartResponse requires merchant grouping logic that goes beyond simple field mapping,
 * so the top-level toCartResponse method is implemented manually in CartService
 * using the helper methods defined here.
 */
@Mapper(componentModel = "spring")
public interface CartMapper {

    /**
     * Maps a CartItem to CartItemResponse.
     * currentPrice is fetched from the live ProductUnit and passed in explicitly.
     */
    @Mapping(target = "cartItemId",      source = "item.id")
    @Mapping(target = "productUnitId",   source = "item.productUnit.id")
    @Mapping(target = "productId",       source = "item.productUnit.product.id")
    @Mapping(target = "nameAr",   source = "item.productUnit.product.nameAr")
    @Mapping(target = "nameEn",   source = "item.productUnit.product.nameEn")
    @Mapping(target = "unitType",        expression = "java(item.getProductUnit().getUnitType().name())")
    @Mapping(target = "qty",             source = "item.qty")
    @Mapping(target = "snapshotPrice",   source = "item.snapshotPrice")
    @Mapping(target = "currentPrice",    source = "currentPrice")
    @Mapping(target = "lineTotal",       expression = "java(item.getSnapshotPrice().multiply(java.math.BigDecimal.valueOf(item.getQty())))")
    @Mapping(target = "buyerNote",       source = "item.buyerNote")
    @Mapping(target = "availableStock",  source = "item.productUnit.quantityInStock")
    @Mapping(target = "paymentType",  source = "item.paymentType")
    @Mapping(target = "installmentType",  source = "item.installmentType")
    @Mapping(target = "installmentPrice",  source = "item.installmentPrice")
    @Mapping(target = "installmentMonths",  source = "item.installmentMonths")
    CartItemResponse toCartItemResponse(CartItem item, BigDecimal currentPrice);

    /**
     * Maps a PriceChangeDto — called during cart validation when drift is detected.
     */
    @Mapping(target = "cartItemId",         source = "item.id")
    @Mapping(target = "productUnitId",      source = "item.productUnit.id")
    @Mapping(target = "nameAr",      source = "item.productUnit.product.nameAr")
    @Mapping(target = "nameEn",      source = "item.productUnit.product.nameEn")
    @Mapping(target = "oldPrice",           source = "item.snapshotPrice")
    @Mapping(target = "newPrice",           source = "newPrice")
    @Mapping(target = "qty",                source = "item.qty")
    @Mapping(target = "lineTotalDifference", expression = "java(newPrice.subtract(item.getSnapshotPrice()).multiply(java.math.BigDecimal.valueOf(item.getQty())))")
    PriceChangeDto toPriceChangeDto(CartItem item, BigDecimal newPrice);

    /**
     * Maps an OutOfStockItemDto — called during cart validation when stock is insufficient.
     */
    @Mapping(target = "cartItemId",     source = "item.id")
    @Mapping(target = "productUnitId",  source = "item.productUnit.id")
    @Mapping(target = "nameAr",  source = "item.productUnit.product.nameAr")
    @Mapping(target = "nameEn",  source = "item.productUnit.product.nameEn")
    @Mapping(target = "requestedQty",   source = "item.qty")
    @Mapping(target = "availableStock", source = "item.productUnit.quantityInStock")
    OutOfStockItemDto toOutOfStockItemDto(CartItem item);
}
