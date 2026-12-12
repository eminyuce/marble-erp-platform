package com.ozerler.marble.dto.view;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CustomerTypeOption {
    private Long id;
    private String code;
    private String name;
    private boolean siteCustomer;
    private boolean builtIn;
    private boolean active;

    public String getLabel() {
        return name;
    }
}
