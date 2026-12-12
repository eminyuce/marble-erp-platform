package com.ozerler.marble.dto.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.OperationWorkOrderStatus;
import com.ozerler.marble.util.TurkishNumbers;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WorkOrderView {
    private static final int METRIC_SCALE = 2;
    private static final String EMPTY_MARK = "—";

    private Long id;
    private String orderNo;
    private String orderNumber;
    private LocalDate orderDate;
    private LocalDate dueDate;
    private BusinessUnit department;
    private String responsiblePerson;
    private String stoneType;
    private String colorQuality;
    private BigDecimal thicknessCm;
    private BigDecimal widthCm;
    private BigDecimal lengthCm;
    private BigDecimal plannedQuantity;
    private String quantityUnit;
    private String surfaceOperation;
    private String edgeOperation;
    private BigDecimal usedQuantity;
    private String notes;
    private String customerNameForView;
    private String customerDisplayName;
    private BigDecimal quantity;
    private String unit;
    private OperationWorkOrderStatus status;
    private BlockRef sourceBlock;
    private SlabRef sourceSlab;
    private StockRef sourceStockItem;
    private List<ItemView> items;
    private List<HistoryView> statusHistory;

    public List<HistoryView> getStatusHistories() {
        return statusHistory;
    }

    public boolean isHasItems() {
        return items != null && !items.isEmpty();
    }

    public boolean isHasSingleDimensionFallback() {
        if (isHasItems()) {
            return false;
        }
        return thicknessCm != null
                || widthCm != null
                || lengthCm != null
                || plannedQuantity != null;
    }

    public int getTotalItemCount() {
        if (isHasItems()) {
            return items.size();
        }
        if (isHasSingleDimensionFallback()) {
            return 1;
        }
        return 0;
    }

    public int getTotalPieces() {
        if (!isHasItems()) {
            return 0;
        }
        int total = 0;
        for (ItemView item : items) {
            if (item == null) {
                continue;
            }
            if (item.getPieceCount() != null && item.getPieceCount() > 0) {
                total += item.getPieceCount();
            } else {
                total += 1;
            }
        }
        return total;
    }

    public BigDecimal getTotalM2() {
        if (!isHasItems()) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (ItemView item : items) {
            if (item != null && item.getCalculatedM2() != null) {
                total = total.add(item.getCalculatedM2());
            }
        }
        return total;
    }

    public BigDecimal getTotalMt() {
        if (!isHasItems()) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (ItemView item : items) {
            if (item != null && item.getCalculatedMt() != null) {
                total = total.add(item.getCalculatedMt());
            }
        }
        return total;
    }

    public String getFormattedTotalPieces() {
        return TurkishNumbers.integer(getTotalPieces());
    }

    public String getFormattedTotalM2() {
        return TurkishNumbers.fixed(getTotalM2(), METRIC_SCALE);
    }

    public String getFormattedTotalMt() {
        return TurkishNumbers.fixed(getTotalMt(), METRIC_SCALE);
    }

    public String getFormattedThicknessCm() {
        return formatQuantityOrDash(thicknessCm);
    }

    public String getFormattedWidthCm() {
        return formatQuantityOrDash(widthCm);
    }

    public String getFormattedLengthCm() {
        return formatQuantityOrDash(lengthCm);
    }

    public String getFormattedPlannedQuantity() {
        if (plannedQuantity == null) {
            return EMPTY_MARK;
        }
        return TurkishNumbers.fixed(plannedQuantity, METRIC_SCALE);
    }

    public String getDisplayQuantityUnit() {
        return normalizeUnit(quantityUnit, "m²");
    }

    public String getFormattedUsedQuantity() {
        if (usedQuantity == null) {
            return EMPTY_MARK;
        }
        return TurkishNumbers.fixed(usedQuantity, METRIC_SCALE);
    }

    public String getEditableNotes() {
        if (notes == null || notes.isBlank()) {
            return "";
        }
        String trimmed = notes.trim();
        String autoHeader = "=== SİPARİŞ ÖLÇÜ & İŞLEM LİSTESİ ===";
        if (trimmed.startsWith(autoHeader)) {
            String marker = "Ek Notlar:";
            int idx = trimmed.indexOf(marker);
            if (idx >= 0) {
                return trimmed.substring(idx + marker.length()).trim();
            }
            return "";
        }
        return trimmed;
    }

    private static String formatQuantityOrDash(BigDecimal value) {
        if (value == null) {
            return EMPTY_MARK;
        }
        return TurkishNumbers.quantity(value);
    }

    private static String normalizeUnit(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String trimmed = raw.trim();
        if ("m2".equalsIgnoreCase(trimmed)) {
            return "m²";
        }
        if ("mt".equalsIgnoreCase(trimmed) || "m.t".equalsIgnoreCase(trimmed)
                || "m.t.".equalsIgnoreCase(trimmed)) {
            return "m.t.";
        }
        return trimmed;
    }

    @Getter
    @Setter
    public static class ItemView {
        private BigDecimal thicknessCm;
        private BigDecimal widthCm;
        private BigDecimal lengthCm;
        private Integer pieceCount;
        private BigDecimal calculatedM2;
        private BigDecimal calculatedMt;
        private String surfaceOperation;
        private String edgeOperation;
        private String surfaceUnit;
        private String notes;

        public String getFormattedThicknessCm() {
            return formatQuantityOrDash(thicknessCm);
        }

        public String getFormattedWidthCm() {
            return formatQuantityOrDash(widthCm);
        }

        public String getFormattedLengthCm() {
            return formatQuantityOrDash(lengthCm);
        }

        public String getFormattedPieceCount() {
            int count;
            if (pieceCount != null && pieceCount > 0) {
                count = pieceCount;
            } else {
                count = 1;
            }
            return TurkishNumbers.integer(count);
        }

        public String getFormattedM2() {
            if (calculatedM2 == null) {
                return EMPTY_MARK;
            }
            return TurkishNumbers.fixed(calculatedM2, METRIC_SCALE);
        }

        public String getFormattedMt() {
            if (calculatedMt == null) {
                return EMPTY_MARK;
            }
            return TurkishNumbers.fixed(calculatedMt, METRIC_SCALE);
        }

        public String getDisplaySurfaceUnit() {
            return normalizeUnit(surfaceUnit, "");
        }
    }

    @Getter
    @Setter
    public static class HistoryView {
        private OperationWorkOrderStatus newStatus;
        private String notes;
        private LocalDateTime changedAt;
    }
}
