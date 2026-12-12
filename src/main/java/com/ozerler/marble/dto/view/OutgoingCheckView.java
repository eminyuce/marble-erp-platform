package com.ozerler.marble.dto.view;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutgoingCheckView {
    private Long id;
    private Long paymentId;
    private String paymentNo;
    private String checkNo;
    private LocalDate checkDate;
    private LocalDate dueDate;
    private String bankName;
    private Long supplierId;
    private String supplierName;
    private String payeeName;
    private BigDecimal amount;
    private OutgoingCheckStatus status;
    private BusinessUnit businessUnit;
    private String notes;
    private boolean overdue;
    private boolean approaching;
    private long daysRemaining;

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
