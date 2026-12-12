package com.ozerler.marble.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "supplier_payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(callSuper = false, of = "id")
public class SupplierPayment extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Integer version = 0;

    @Column(name = "payment_no", nullable = false, unique = true, length = 60)
    private String paymentNo;

    @Column(name = "payment_date", nullable = false)
    @Builder.Default
    private LocalDate paymentDate = LocalDate.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Column(name = "payee_name", length = 200)
    private String payeeName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id")
    private Invoice invoice;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 30)
    @Builder.Default
    private CollectionMethod paymentMethod = CollectionMethod.BANK_TRANSFER;

    @Column(nullable = false, precision = 16, scale = 2)
    private BigDecimal amount;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    @Column(name = "card_or_account_info", length = 100)
    private String cardOrAccountInfo;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_unit", length = 30)
    private BusinessUnit businessUnit;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @OneToOne(mappedBy = "payment", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private OutgoingCheck outgoingCheck;

    @Transient
    public String getEffectivePayeeName() {
        if (supplier != null && supplier.getCompanyName() != null && !supplier.getCompanyName().isBlank()) {
            return supplier.getCompanyName();
        }
        if (payeeName != null && !payeeName.isBlank()) {
            return payeeName;
        }
        return "Genel Ödeme";
    }

    @Transient
    public BusinessUnit getEffectiveBusinessUnit() {
        if (businessUnit != null) {
            return businessUnit;
        }
        if (supplier != null) {
            return supplier.getBusinessUnit();
        }
        return BusinessUnit.FACTORY;
    }
}
