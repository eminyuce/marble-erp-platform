package com.ozerler.marble.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;

import com.ozerler.marble.dto.view.OutgoingCheckView;
import com.ozerler.marble.dto.view.SupplierPaymentView;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;

public final class SupplierPaymentGrid {

    private SupplierPaymentGrid() {
    }

    public static DataGridView view(
            Page<SupplierPaymentView> page,
            int number,
            int size,
            String sort,
            String direction) {
        return OperationGridSupport.pageOf(
                page, number, size, sort, direction, "payments-table", columns(), SupplierPaymentGrid::row);
    }

    static GridRow row(SupplierPaymentView payment) {
        OutgoingCheckView check = payment.getOutgoingCheck();
        String methodBadge;
        if (payment.getPaymentMethod() == null) {
            methodBadge = "";
        } else if (payment.getPaymentMethod() == CollectionMethod.CHECK
                && check != null
                && check.getStatus() != null) {
            methodBadge = "Kendi Çekimiz · " + check.getStatus().getLabel();
        } else {
            methodBadge = payment.getPaymentMethod().getDisplayName();
        }

        GridCell payeeCell;
        if (payment.getSupplierId() != null) {
            payeeCell = GridCell.link(
                    payment.getEffectivePayeeName(),
                    "/admin/definitions/suppliers/" + payment.getSupplierId() + "/transactions");
        } else {
            payeeCell = GridCell.text(payment.getEffectivePayeeName());
        }

        GridCell invoiceCell;
        if (payment.getInvoiceId() != null && payment.getInvoiceNo() != null) {
            invoiceCell = GridCell.link(payment.getInvoiceNo(), "/invoices/" + payment.getInvoiceId());
        } else {
            invoiceCell = GridCell.text("—");
        }

        String bankDetail = buildBankDetail(payment, check);
        String docSubtext = "";
        if (check != null && check.getCheckNo() != null) {
            docSubtext = "Çek: " + check.getCheckNo() + " · Vade: " + OperationGridSupport.day(check.getDueDate());
        }

        String unitLabel;
        BusinessUnit unit = payment.getBusinessUnit();
        if (unit == null) {
            unitLabel = "Genel";
        } else {
            unitLabel = unit.getDisplayName();
        }

        String editUrl = "/payments/" + payment.getId() + "/edit";
        List<GridAction> actions = new ArrayList<>();
        actions.add(GridAction.link("Ödemeyi Düzenle", "edit-3", editUrl));
        if (check != null && check.getId() != null) {
            actions.add(GridAction.link(
                    "Çeki Düzenle",
                    "calendar-check",
                    "/payments/checks/" + check.getId() + "/edit?returnTo=/payments"));
            if (check.getStatus() != OutgoingCheckStatus.PAID) {
                actions.add(GridAction.command(
                        "Ödendi İşaretle",
                        "check-circle",
                        GridAction.jsCall("markOutgoingCheckPaid", check.getId(), check.getCheckNo(), "/payments")));
            } else {
                actions.add(GridAction.link(
                        "Ödenen Çeklerde Gör",
                        "archive",
                        "/payments/checks/paid"));
            }
        }
        actions.add(GridAction.command(
                "Ödemeyi Sil",
                "trash-2",
                GridAction.jsCall("deleteSupplierPayment", payment.getId(), payment.getPaymentNo())));

        GridCell docCell;
        if (docSubtext.isEmpty()) {
            docCell = GridCell.link(payment.getPaymentNo(), editUrl);
        } else {
            docCell = GridCell.link(payment.getPaymentNo(), editUrl, docSubtext, null);
        }

        return GridRow.of(actions, List.of(
                GridCell.text(OperationGridSupport.day(payment.getPaymentDate())),
                docCell,
                payeeCell,
                GridCell.badge(methodBadge),
                GridCell.text(bankDetail),
                GridCell.badge(unitLabel),
                invoiceCell,
                GridCell.text(GridTexts.money(Objects.requireNonNullElse(payment.getAmount(), BigDecimal.ZERO)))));
    }

    private static String buildBankDetail(SupplierPaymentView payment, OutgoingCheckView check) {
        List<String> parts = new ArrayList<>();
        if (payment.getBankName() != null && !payment.getBankName().isBlank()) {
            parts.add(payment.getBankName());
        } else if (check != null && check.getBankName() != null && !check.getBankName().isBlank()) {
            parts.add(check.getBankName());
        }
        if (payment.getCardOrAccountInfo() != null && !payment.getCardOrAccountInfo().isBlank()) {
            parts.add(payment.getCardOrAccountInfo());
        }
        if (parts.isEmpty()) {
            return "—";
        }
        return String.join(" · ", parts);
    }

    private static List<GridColumn> columns() {
        return List.of(
                GridColumn.text("paymentDate", "Tarih", false, GridWidth.PX_120),
                GridColumn.text("paymentNo", "Ödeme No", false, GridWidth.PX_200),
                GridColumn.text("payeeName", "Tedarikçi / Alıcı", false, GridWidth.PX_220),
                GridColumn.filtered("paymentMethod", "Ödeme Yöntemi", false, GridWidth.PX_180, "method",
                        OperationGridSupport.choices(CollectionMethod.values(), CollectionMethod::getDisplayName)),
                GridColumn.text("bankName", "Banka / Kart / Hesap", false, GridWidth.PX_200),
                GridColumn.text("businessUnit", "Birim", false, GridWidth.PX_120),
                GridColumn.text("invoiceNo", "Fatura No", false, GridWidth.PX_150),
                GridColumn.text("amount", "Tutar", false, GridWidth.PX_150));
    }
}
