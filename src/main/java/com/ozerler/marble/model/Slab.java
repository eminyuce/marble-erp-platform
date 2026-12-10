package com.ozerler.marble.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.SurfaceFinish;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "slabs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(callSuper = false, of = "id")
public class Slab extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "slab_code", nullable = false, unique = true, length = 60)
    private String slabCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private ProductionOrder productionOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "block_id", nullable = false)
    private Block block;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pallet_id")
    private Pallet pallet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_location_id")
    private StockLocation stockLocation;

    @Column(name = "stone_type", length = 100)
    private String stoneType;

    @Column(name = "piece_count", nullable = false, columnDefinition = "integer default 1")
    @Builder.Default
    private Integer pieceCount = 1;

    @Column(name = "thickness_cm", nullable = false, precision = 5, scale = 2)
    private BigDecimal thicknessCm;

    @Column(name = "width_cm", nullable = false, precision = 8, scale = 2)
    private BigDecimal widthCm;

    @Column(name = "length_cm", nullable = false, precision = 8, scale = 2)
    private BigDecimal lengthCm;

    @Column(name = "surface_area_m2", nullable = false, precision = 10, scale = 4)
    private BigDecimal surfaceAreaM2;

    @Enumerated(EnumType.STRING)
    @Column(name = "surface_finish", nullable = false, length = 50)
    @Builder.Default
    private SurfaceFinish surfaceFinish = SurfaceFinish.RAW;

    @Enumerated(EnumType.STRING)
    @Column(name = "quality_grade", nullable = false, length = 20)
    @Builder.Default
    private QualityGrade qualityGrade = QualityGrade.A;

    @Column(name = "gloss_level")
    @Builder.Default
    private Integer glossLevel = 0;

    @Column(name = "cost_per_m2", nullable = false, precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal costPerM2 = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private SlabStatus status = SlabStatus.AVAILABLE;


    public void calculateArea() {
        BigDecimal single = getSinglePieceAreaM2();
        if (single.compareTo(BigDecimal.ZERO) > 0) {
            this.surfaceAreaM2 = single.multiply(BigDecimal.valueOf(getEffectivePieceCount()))
                    .setScale(4, RoundingMode.HALF_UP);
        }
    }

    @Transient
    public int getEffectivePieceCount() {
        if (pieceCount != null && pieceCount > 0) {
            return pieceCount;
        }
        return 1;
    }

    @Transient
    public BigDecimal getSinglePieceAreaM2() {
        if (widthCm != null && lengthCm != null
                && widthCm.compareTo(BigDecimal.ZERO) > 0
                && lengthCm.compareTo(BigDecimal.ZERO) > 0) {
            return widthCm.multiply(lengthCm)
                    .divide(new BigDecimal("10000"), 4, RoundingMode.HALF_UP);
        }
        if (surfaceAreaM2 != null && surfaceAreaM2.compareTo(BigDecimal.ZERO) > 0) {
            return surfaceAreaM2.divide(BigDecimal.valueOf(getEffectivePieceCount()), 4, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    @Transient
    public Block getSourceBlock() {
        return block;
    }

    @Transient
    public BigDecimal getAreaM2() {
        return surfaceAreaM2;
    }

    @Transient
    public String getStoneType() {
        if (stoneType != null && !stoneType.isBlank()) {
            return stoneType;
        }
        if (block != null) {
            return block.getStoneType();
        }
        return null;
    }

    @Transient
    public String getEffectiveStoneType() {
        String resolved = getStoneType();
        if (resolved != null && !resolved.isBlank()) {
            return resolved;
        }
        return "Mermer";
    }
}
