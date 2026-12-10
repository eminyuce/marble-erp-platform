package com.ozerler.marble.web;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;

import com.ozerler.marble.dto.view.SlabView;
import com.ozerler.marble.service.FactoryStockService;

/**
 * Fabrika plaka sahası. Status filter already exists. The stock query has a fixed order.
 */
public final class FactorySlabGrid {

    private FactorySlabGrid() {
    }

    public static DataGridView view(Page<SlabView> page, int number, int size, String sort, String direction) {
        return OperationGridSupport.pageOf(page, number, size, sort, direction,
                "factory-slabs-table", columns(), FactorySlabGrid::row);
    }

    public static DataGridView viewGrouped(
            List<FactoryStockService.GroupedSlabStock> grouped,
            int number,
            int size,
            String sort,
            String direction) {
        int safeSize = Math.max(1, size);
        int totalElements = grouped.size();
        int totalPages = 1;
        if (totalElements > 0) {
            totalPages = (int) Math.ceil((double) totalElements / safeSize);
        }
        int fromIndex = Math.min(Math.max(0, number - 1) * safeSize, totalElements);
        int toIndex = Math.min(fromIndex + safeSize, totalElements);
        List<GridRow> rows = new ArrayList<>();
        for (FactoryStockService.GroupedSlabStock item : grouped.subList(fromIndex, toIndex)) {
            rows.add(groupedRow(item));
        }
        return GridAssembler.from(
                number,
                safeSize,
                totalPages,
                totalElements,
                sort,
                direction,
                "factory-slabs-table",
                GridAssembler.NO_FROZEN_COLUMNS,
                columns(),
                rows);
    }

    static GridRow groupedRow(FactoryStockService.GroupedSlabStock group) {
        String transferUrl = "/operations/factory/slabs/" + group.id() + "/transfer-workshop";
        String badge;
        if (group.status() == null) {
            badge = "Hazır";
        } else {
            badge = group.status().getDisplayName();
        }
        String quality;
        if (group.qualityGrade() == null) {
            quality = "1. Sınıf";
        } else {
            quality = group.qualityGrade().getDisplayName();
        }
        String surface;
        if (group.surfaceFinish() == null) {
            surface = "Cilalı";
        } else {
            surface = group.surfaceFinish().getDisplayName();
        }
        List<GridAction> actions = List.of(
                GridAction.link("Atölyeye Sevk", "send", transferUrl)
        );
        return GridRow.of(actions, List.of(
                GridCell.badge(badge),
                GridCell.chip(group.id()),
                GridCell.text(group.slabCode()),
                GridCell.text(OperationGridSupport.day(group.createdDate())),
                GridCell.text(group.sourceBlockCode()),
                GridCell.text(group.stoneType()),
                GridCell.text(OperationGridSupport.pair(quality, surface)),
                GridCell.text(OperationGridSupport.centimeters(group.thicknessCm())),
                GridCell.text(OperationGridSupport.rectangle(group.widthCm(), group.lengthCm())),
                GridCell.text(OperationGridSupport.amount(group.surfaceAreaM2(), "m²")),
                GridCell.text(group.pieceCount() + " adet"),
                GridCell.text(OperationGridSupport.customer(group.customerName()))
        ));
    }

    static GridRow row(SlabView slab) {
        return GridRow.of(null, null, null, null, List.of(
                SlabGridCells.status(slab),
                GridCell.chip(slab.getId()),
                SlabGridCells.code(slab),
                SlabGridCells.created(slab),
                SlabGridCells.block(slab),
                SlabGridCells.stone(slab),
                SlabGridCells.finish(slab),
                SlabGridCells.thickness(slab),
                SlabGridCells.dimensions(slab),
                SlabGridCells.area(slab),
                GridCell.text("1"),
                SlabGridCells.customer(slab)
        ));
    }

    private static List<GridColumn> columns() {
        return List.of(
                SlabGridCells.statusColumn(),
                SlabGridCells.idColumn(),
                SlabGridCells.codeColumn(),
                GridColumn.text("createdDate", "Oluşturma Tarihi", false, GridWidth.PX_150),
                SlabGridCells.blockColumn(),
                SlabGridCells.stoneColumn(),
                SlabGridCells.finishColumn(),
                SlabGridCells.thicknessColumn(),
                SlabGridCells.dimensionsColumn(),
                SlabGridCells.areaColumn(),
                GridColumn.text("pieceCount", "Adet", false, GridWidth.PX_90),
                GridColumn.text("customerName", "Müşteri", false, GridWidth.PX_180)
        );
    }
}
