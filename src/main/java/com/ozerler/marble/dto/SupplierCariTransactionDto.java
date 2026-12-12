package com.ozerler.marble.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ozerler.marble.model.enums.CariTransactionType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplierCariTransactionDto {
    private Long id;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private LocalDate transactionDate;
    private String formattedDate;
    private CariTransactionType transactionType;
    private String transactionTypeLabel;
    private String documentNo;
    private String description;
    private BigDecimal debitAmount;
    private BigDecimal creditAmount;
    private BigDecimal runningBalance;
    private Long invoiceId;
    private Long paymentId;
    private String notes;
}
