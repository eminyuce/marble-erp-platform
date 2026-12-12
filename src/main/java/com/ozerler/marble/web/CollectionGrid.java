package com.ozerler.marble.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;

import com.ozerler.marble.dto.view.CheckRef;
import com.ozerler.marble.dto.view.CollectionRef;
import com.ozerler.marble.model.enums.CheckStatus;
import com.ozerler.marble.model.enums.CollectionMethod;

/**
 * Tahsilat listesi. Method is the existing filter. There is no separate detail route.
 */
public final class CollectionGrid {

    private CollectionGrid() {
    }

    public static DataGridView view(Page<CollectionRef> page, int number, int size, String sort, String direction) {
        return OperationGridSupport.pageOf(page, number, size, sort, direction,
                "collections-table", columns(), CollectionGrid::row);
    }

    static GridRow row(CollectionRef record) {
        String invoiceNo;
        if (record.getInvoice() == null) {
            invoiceNo = "";
        } else {
            invoiceNo = record.getInvoice().getInvoiceNo();
        }
        String invoiceUrl;
        if (record.getInvoice() == null) {
            invoiceUrl = null;
        } else {
            invoiceUrl = "/invoices/" + record.getInvoice().getId();
        }
        CheckRef check = record.getCheckRecord();
        String badge;
        if (record.getCollectionMethod() == null) {
            badge = "";
        } else if (record.getCollectionMethod() == CollectionMethod.CHECK
                && check != null
                && check.getStatus() != null) {
            badge = record.getCollectionMethod().getDisplayName() + " · " + check.getStatus().getLabel();
        } else {
            badge = record.getCollectionMethod().getDisplayName();
        }
        String value;
        if (record.getCustomer() == null) {
            value = "";
        } else {
            value = record.getCustomer().getCompanyName();
        }
        GridCell valueValue;
        if (invoiceUrl == null) {
            valueValue = GridCell.text(invoiceNo);
        } else {
            valueValue = GridCell.link(invoiceNo, invoiceUrl);
        }

        List<GridAction> actions = new ArrayList<>();
        if (check != null && check.getId() != null) {
            actions.add(GridAction.link(
                    "Çeki Düzenle",
                    "edit-3",
                    "/collections/checks/" + check.getId() + "/edit?returnTo=/collections"));
            if (check.getStatus() != CheckStatus.COLLECTED) {
                actions.add(GridAction.command(
                        "Tahsil Edildi İşaretle",
                        "check-circle",
                        GridAction.jsCall("markCheckCollected", check.getId(), check.getCheckNo(), "/collections")));
            } else {
                actions.add(GridAction.link(
                        "Tahsil Deposunda Gör",
                        "archive",
                        "/collections/checks/collected"));
                actions.add(GridAction.command(
                        "Portföye Geri Al",
                        "rotate-ccw",
                        GridAction.jsCall(
                                "revertCheckToPortfolio", check.getId(), check.getCheckNo(), "/collections")));
            }
        }

        String docText = record.getCollectionNo();
        String docSubtext = "";
        if (check != null && check.getCheckNo() != null && !check.getCheckNo().isBlank()) {
            docSubtext = "Çek: " + check.getCheckNo();
            if (check.getDueDate() != null) {
                docSubtext = docSubtext + " · Vade: " + OperationGridSupport.day(check.getDueDate());
            }
        }
        GridCell docCell;
        if (check != null && check.getId() != null) {
            String editHref = "/collections/checks/" + check.getId() + "/edit?returnTo=/collections";
            docCell = GridCell.link(docText, editHref, docSubtext, editHref);
        } else {
            docCell = GridCell.text(docText);
        }

        return GridRow.of(actions, List.of(
                GridCell.badge(badge),
                GridCell.chip(record.getId()),
                docCell,
                GridCell.text(OperationGridSupport.day(record.getCollectionDate())),
                GridCell.text(value),
                GridCell.text(record.getBankName()),
                valueValue,
                GridCell.text(GridTexts.money(Objects.requireNonNullElse(record.getAmount(), BigDecimal.ZERO))),
                GridCell.text(record.getNotes())
        ));
    }

    private static List<GridColumn> columns() {
        return List.of(
                GridColumn.filtered("method", "Yöntem", false, GridWidth.PX_150, "method",
                        OperationGridSupport.choices(CollectionMethod.values(), method -> method.getDisplayName())),
                GridColumn.text("id", "Id", false, GridWidth.PX_110),
                GridColumn.text("collectionNo", "Makbuz / Belge No", false, GridWidth.PX_180),
                GridColumn.text("collectionDate", "Tarih", false, GridWidth.PX_130),
                GridColumn.text("customerName", "Müşteri / Cari", false, GridWidth.PX_200),
                GridColumn.text("bankName", "Banka / Kasa", false, GridWidth.PX_160),
                GridColumn.text("invoiceNo", "İlişkili Fatura", false, GridWidth.PX_160),
                GridColumn.text("amount", "Tahsilat Tutarı", false, GridWidth.PX_150),
                GridColumn.text("notes", "Açıklama", false, GridWidth.PX_200)
        );
    }
}
