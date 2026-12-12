package com.ozerler.marble.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;

import com.ozerler.marble.dto.view.OutgoingCheckView;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;

public final class OutgoingCheckGrid {

    private OutgoingCheckGrid() {
    }

    public static DataGridView view(
            Page<OutgoingCheckView> page,
            int number,
            int size,
            String sort,
            String direction,
            String returnTo) {
        String safeReturn;
        if (returnTo == null || returnTo.isBlank()) {
            safeReturn = "/payments/checks";
        } else {
            safeReturn = returnTo;
        }
        return OperationGridSupport.pageOf(
                page, number, size, sort, direction, "outgoing-checks-table", columns(),
                check -> row(check, safeReturn));
    }

    static GridRow row(OutgoingCheckView check, String returnTo) {
        String statusBadge;
        if (check.getStatus() == null) {
            statusBadge = "";
        } else {
            statusBadge = check.getStatus().getLabel();
        }
        BusinessUnit unit = check.getBusinessUnit();
        String unitLabel;
        if (unit == null) {
            unitLabel = "Genel";
        } else {
            unitLabel = unit.getDisplayName();
        }
        String editHref = "/payments/checks/" + check.getId() + "/edit?returnTo=" + returnTo;
        List<GridAction> actions = new ArrayList<>();
        actions.add(GridAction.link("Çeki Düzenle", "edit-3", editHref));
        if (check.getStatus() != OutgoingCheckStatus.PAID) {
            actions.add(GridAction.command(
                    "Ödendi İşaretle",
                    "check-circle",
                    GridAction.jsCall("markOutgoingCheckPaid", check.getId(), check.getCheckNo(), returnTo)));
        } else {
            actions.add(GridAction.command(
                    "Ödeneceğe Geri Al",
                    "rotate-ccw",
                    GridAction.jsCall("reopenOutgoingCheck", check.getId(), check.getCheckNo(), returnTo)));
        }

        GridCell payeeCell;
        if (check.getSupplierId() != null) {
            payeeCell = GridCell.link(
                    check.getEffectivePayeeName(),
                    "/admin/definitions/suppliers/" + check.getSupplierId() + "/transactions");
        } else {
            payeeCell = GridCell.text(check.getEffectivePayeeName());
        }

        return GridRow.of(actions, List.of(
                GridCell.badge(statusBadge),
                GridCell.chip(check.getId()),
                GridCell.link(check.getCheckNo(), editHref),
                payeeCell,
                GridCell.text(unitLabel),
                GridCell.text(check.getBankName()),
                GridCell.text(OperationGridSupport.day(check.getDueDate())),
                GridCell.text(GridTexts.money(Objects.requireNonNullElse(check.getAmount(), BigDecimal.ZERO)))));
    }

    private static List<GridColumn> columns() {
        return List.of(
                GridColumn.filtered("status", "Durum", false, GridWidth.PX_150, "status",
                        OperationGridSupport.choices(OutgoingCheckStatus.values(), OutgoingCheckStatus::getLabel)),
                GridColumn.text("id", "Id", false, GridWidth.PX_110),
                GridColumn.text("checkNo", "Çek No", false, GridWidth.PX_160),
                GridColumn.text("payeeName", "Lehtar / Tedarikçi", false, GridWidth.PX_220),
                GridColumn.text("businessUnitLabel", "İşletme Birimi", false, GridWidth.PX_140),
                GridColumn.text("bankName", "Banka", false, GridWidth.PX_160),
                GridColumn.text("dueDate", "Vade Tarihi", false, GridWidth.PX_140),
                GridColumn.text("amount", "Tutar", false, GridWidth.PX_140));
    }
}
