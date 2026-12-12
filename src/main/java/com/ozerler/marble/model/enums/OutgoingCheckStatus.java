package com.ozerler.marble.model.enums;

public enum OutgoingCheckStatus {
    ISSUED("Ödenecek"),
    PAID("Ödendi"),
    CANCELLED("İptal"),
    RETURNED("İade Alındı");

    private final String label;

    OutgoingCheckStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String getDisplayName() {
        return label;
    }
}
