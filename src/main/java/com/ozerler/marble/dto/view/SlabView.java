package com.ozerler.marble.dto.view;

import java.math.BigDecimal;

import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.util.TurkishNumbers;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SlabView extends AuditView {
    private Long id;
    private String slabCode;
    private String stoneType;
    private BigDecimal thicknessCm;
    private BigDecimal widthCm;
    private BigDecimal lengthCm;
    private Integer pieceCount;
    private BigDecimal surfaceAreaM2;
    private BigDecimal costPerM2;
    private Integer glossLevel;
    private QualityGrade qualityGrade;
    private SurfaceFinish surfaceFinish;
    private SlabStatus status;
    private PartyView customer;
    private BlockView block;
    private BlockView.LocationView stockLocation;
    private PalletRef pallet;
    private OrderRef productionOrder;

    public int getEffectivePieceCount() {
        if (pieceCount != null && pieceCount > 0) {
            return pieceCount;
        }
        return 1;
    }

    public String getCustomerName() {
        return ViewLabels.customerName(customer);
    }

    public Long getCustomerId() {
        if (customer == null) {
            return null;
        }
        return customer.getId();
    }

    public String getDisplayStoneType() {
        return ViewLabels.displayStoneType(stoneType, block, ViewLabels.DEFAULT_STONE_TYPE);
    }

    public String getBlockQuarryName() {
        return ViewLabels.displayQuarryName(block);
    }

    public String getPrefillStoneType() {
        return ViewLabels.displayStoneType(stoneType, block, ViewLabels.DEFAULT_SLAB_DESCRIPTION);
    }

    public String getFactorySizedOptionLabel() {
        return sizedBaseLabel() + " | " + getCustomerName();
    }

    public String getWorkshopSizedOptionLabel() {
        return sizedBaseLabel() + " | Alan: " + getAreaLabel() + " | " + getCustomerName();
    }

    public String getDimensionsLabel() {
        return measure(thicknessCm) + " × " + measure(widthCm) + " × " + measure(lengthCm) + " cm";
    }

    public String getAreaLabel() {
        return measure(surfaceAreaM2) + " m²";
    }

    private String sizedBaseLabel() {
        return nullSafe(slabCode)
                + " | "
                + getDisplayStoneType()
                + " | "
                + measure(thicknessCm)
                + " cm ("
                + measure(widthCm)
                + "x"
                + measure(lengthCm)
                + " cm)";
    }

    private static String measure(BigDecimal value) {
        return TurkishNumbers.quantity(value);
    }

    private static String nullSafe(Object value) {
        if (value == null) {
            return "";
        }
        return String.valueOf(value);
    }
}

