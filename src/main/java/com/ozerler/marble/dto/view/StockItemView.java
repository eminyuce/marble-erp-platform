package com.ozerler.marble.dto.view;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.ozerler.marble.model.enums.QuarryCategory;
import com.ozerler.marble.model.enums.StockProductType;
import com.ozerler.marble.model.enums.SurfaceFinish;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockItemView {
    private static final BigDecimal CM2_PER_M2 = new BigDecimal("10000");
    private static final int AREA_SCALE = 4;

    private Long id;
    private String itemCode;
    private String productCode;
    private String description;
    private String stoneType;
    private String status;
    private String unit;
    private String edgeFinish;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal actualProducedQuantity;
    private LocalDate productionDate;
    private LocalDateTime createdDate;
    private BlockRef sourceBlock;
    private BlockView.LocationView stockLocation;
    private String notes;
    private QuarryCategory quarryCategory;
    private StockProductType productType;
    private Boolean directExpense;
    private BigDecimal thicknessCm;
    private BigDecimal widthCm;
    private BigDecimal lengthCm;
    private Integer pieceCount;
    private SurfaceFinish surfaceFinish;
    private PartyView customer;

    public String getCustomerName() {
        return ViewLabels.customerName(customer);
    }

    public int getEffectivePieceCount() {
        if (pieceCount != null && pieceCount > 0) {
            return pieceCount;
        }
        return 1;
    }

    public BigDecimal getSinglePieceAreaM2() {
        if (widthCm != null && lengthCm != null
                && widthCm.compareTo(BigDecimal.ZERO) > 0
                && lengthCm.compareTo(BigDecimal.ZERO) > 0) {
            return widthCm.multiply(lengthCm).divide(CM2_PER_M2, AREA_SCALE, RoundingMode.HALF_UP);
        }
        if (quantity != null && quantity.compareTo(BigDecimal.ZERO) > 0) {
            return quantity.divide(
                    BigDecimal.valueOf(getEffectivePieceCount()), AREA_SCALE, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    public String getWorkshopSizedOptionLabel() {
        String pieces = "1";
        if (pieceCount != null) {
            pieces = String.valueOf(pieceCount);
        }
        return nullSafe(itemCode)
                + " | "
                + nullSafe(description)
                + " | "
                + nullSafe(thicknessCm)
                + "x"
                + nullSafe(widthCm)
                + "x"
                + nullSafe(lengthCm)
                + " cm | Stok: "
                + nullSafe(quantity)
                + " "
                + nullSafe(unit)
                + " ("
                + pieces
                + " adet) | "
                + getCustomerName();
    }

    private static String nullSafe(Object value) {
        if (value == null) {
            return "";
        }
        return String.valueOf(value);
    }
}

