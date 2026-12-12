package com.ozerler.marble.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.ozerler.marble.dto.SupplierDto;
import com.ozerler.marble.dto.TabulatorResponse;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.SupplierType;

/**
 * Tedarikçi listesi. Sort keys match {@code GridPages.SUPPLIER_SORTS}. Type and unit filters already exist.
 */
public final class SupplierGrid {

    private static final BigDecimal BALANCE_STEP = new BigDecimal("0.009");

    private SupplierGrid() {
    }

    public static DataGridView view(TabulatorResponse<SupplierDto> response, int page, int size,
                                    String sort, String direction) {
        List<GridRow> rows = new ArrayList<>();
        if (response != null && response.getData() != null) {
            for (SupplierDto supplier : response.getData()) {
                if (supplier != null) {
                    rows.add(row(supplier));
                }
            }
        }
        return GridAssembler.from(response, page, size, sort, direction, "suppliers-table",
                GridAssembler.NO_FROZEN_COLUMNS, columns(), rows);
    }

    public static GridRow row(SupplierDto supplier) {
        String id;
        if (supplier.getId() == null) {
            id = "";
        } else {
            id = supplier.getId().toString();
        }
        String transactionsUrl;
        String editUrl;
        String payUrl;
        if (id.isEmpty()) {
            transactionsUrl = "";
            editUrl = "";
            payUrl = "";
        } else {
            transactionsUrl = "/admin/definitions/suppliers/" + id + "/transactions";
            editUrl = "/admin/definitions/suppliers/" + id + "/edit";
            payUrl = "/payments/create?supplierId=" + id;
        }
        List<GridAction> actions = new ArrayList<>();
        if (!transactionsUrl.isEmpty()) {
            actions.add(GridAction.link("Cari Ekstre", "book-open", transactionsUrl));
            actions.add(GridAction.link("Ödeme Yap", "credit-card", payUrl));
            actions.add(GridAction.link("Düzenle", "edit-3", editUrl));
            actions.add(GridAction.delete("Sil", supplier.getId(), supplier.getCompanyName()));
        }
        return new GridRow(
                transactionsUrl,
                editUrl,
                id,
                supplier.getCompanyName(),
                actions,
                List.of(
                        GridCell.chip(supplier.getId()),
                        GridCell.link(supplier.getSupplierCode(), transactionsUrl),
                        company(supplier.getCompanyName(), supplier.getAddress(), transactionsUrl),
                        GridCell.badge(unitText(supplier.getBusinessUnitLabel())),
                        GridCell.badge(supplier.getSupplierTypeLabel()),
                        contactCell(supplier.getContactPerson(), supplier.getPhone(), supplier.getEmail()),
                        GridCell.text(money(supplier.getTotalPurchases())),
                        GridCell.text(money(supplier.getTotalPayments())),
                        GridCell.text(balance(supplier.getBalance()))));
    }

    private static List<GridColumn> columns() {
        return List.of(
                GridColumn.text("id", "Id", true, GridWidth.PX_110),
                GridColumn.text("supplierCode", "Tedarikçi Kodu", true, GridWidth.PX_150),
                GridColumn.text("companyName", "Firma / Ünvan", true, GridWidth.PX_220),
                GridColumn.filtered(
                        "businessUnitLabel",
                        "İşletme Birimi",
                        false,
                        GridWidth.PX_150,
                        "unit",
                        unitChoices()),
                GridColumn.filtered(
                        "supplierTypeLabel",
                        "Tedarik Tipi",
                        true,
                        GridWidth.PX_150,
                        "type",
                        typeChoices()),
                GridColumn.text("contactPerson", "Yetkili / İletişim", true, GridWidth.PX_200),
                GridColumn.text("totalPurchases", "Toplam Alış", false, GridWidth.PX_150),
                GridColumn.text("totalPayments", "Toplam Ödeme", false, GridWidth.PX_150),
                GridColumn.text("balance", "Güncel Bakiye", false, GridWidth.PX_170));
    }

    private static GridCell company(String name, String address, String href) {
        String title = GridTexts.text(name);
        String detail = GridTexts.text(address);
        if (title.isBlank()) {
            return GridCell.text(detail);
        }
        return GridCell.link(title, href, detail, null);
    }

    private static String unitText(String label) {
        String text = GridTexts.text(label);
        if (text.isBlank()) {
            return "Genel";
        }
        return text;
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return "0,00 ₺";
        }
        return GridTexts.money(value);
    }

    private static String balance(BigDecimal value) {
        BigDecimal amount;
        if (value == null) {
            amount = BigDecimal.ZERO;
        } else {
            amount = value;
        }
        if (amount.compareTo(BALANCE_STEP) > 0) {
            return GridTexts.money(amount) + " (Borç)";
        }
        if (amount.compareTo(BALANCE_STEP.negate()) < 0) {
            return GridTexts.money(amount.abs()) + " (Alacak)";
        }
        return "0,00 ₺";
    }

    private static GridCell contactCell(String person, String phone, String email) {
        String name = GridTexts.text(person);
        String line = contactLine(phone, email);
        if (name.isBlank()) {
            return GridCell.text(line);
        }
        return GridCell.link(name, null, line, null);
    }

    private static String contactLine(String phone, String email) {
        List<String> parts = new ArrayList<>();
        String phoneText = GridTexts.text(phone);
        String emailText = GridTexts.text(email);
        if (!phoneText.isBlank()) {
            parts.add(phoneText);
        }
        if (!emailText.isBlank()) {
            parts.add(emailText);
        }
        return String.join(" ", parts);
    }

    private static List<GridColumn.FilterChoice> unitChoices() {
        List<GridColumn.FilterChoice> choices = new ArrayList<>();
        choices.add(new GridColumn.FilterChoice("", "Tümü"));
        for (BusinessUnit unit : BusinessUnit.values()) {
            choices.add(new GridColumn.FilterChoice(unit.name(), unit.getDisplayName()));
        }
        return choices;
    }

    private static List<GridColumn.FilterChoice> typeChoices() {
        List<GridColumn.FilterChoice> choices = new ArrayList<>();
        choices.add(new GridColumn.FilterChoice("", "Tümü"));
        for (SupplierType type : SupplierType.values()) {
            choices.add(new GridColumn.FilterChoice(type.name(), type.getLabel()));
        }
        return choices;
    }
}
