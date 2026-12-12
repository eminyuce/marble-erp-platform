package com.ozerler.marble.dto.view;

import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.SupplierType;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PartyView {
    private Long id;
    private String companyName;
    private String phone;
    private String customerCode;
    private String supplierCode;
    private String email;
    private String taxNumber;
    private String taxOffice;
    private CustomerType customerType;
    private String customerTypeCode;
    private String customerTypeLabel;
    private boolean siteCustomerType;
    private SupplierType supplierType;
    private BusinessUnit businessUnit;

    public String getEffectiveCustomerTypeCode() {
        if (customerTypeCode != null && !customerTypeCode.isBlank()) {
            return customerTypeCode;
        }
        if (customerType != null) {
            return customerType.name();
        }
        return "";
    }

    public String getEffectiveCustomerTypeLabel() {
        if (customerTypeLabel != null && !customerTypeLabel.isBlank()) {
            return customerTypeLabel;
        }
        if (customerType != null) {
            return customerType.getLabel();
        }
        return "";
    }
}
