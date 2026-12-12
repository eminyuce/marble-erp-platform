package com.ozerler.marble.dto.view;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplierPaymentView {
    private Long id;
    private String paymentNo;
    private LocalDate paymentDate;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private String payeeName;
    private Long invoiceId;
    private String invoiceNo;
    private CollectionMethod paymentMethod;
    private BigDecimal amount;
    private String bankName;
    private String cardOrAccountInfo;
    private BusinessUnit businessUnit;
    private String notes;
    private OutgoingCheckView outgoingCheck;

    public String getEffectivePayeeName() {
        if (supplierName != null && !supplierName.isBlank()) {
            return supplierName;
        }
        if (payeeName != null && !payeeName.isBlank()) {
            return payeeName;
        }
        return "Genel Ödeme";
    }
}
