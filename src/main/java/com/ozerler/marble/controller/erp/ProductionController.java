package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.springframework.context.MessageSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.domain.FactoryProcessRouting;
import com.ozerler.marble.dto.ProductionOrderDto;
import com.ozerler.marble.dto.SlabDto;
import com.ozerler.marble.dto.SlabLabelDto;
import com.ozerler.marble.dto.TabulatorResponse;
import com.ozerler.marble.dto.view.FactoryOperationView;
import com.ozerler.marble.dto.view.ProductionOrderView;
import com.ozerler.marble.dto.view.SlabView;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.ChamferStatus;
import com.ozerler.marble.model.enums.FactoryProcessType;
import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.QuantityUnit;
import com.ozerler.marble.model.enums.ScrapReasonCode;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.service.FactoryProductionService;
import com.ozerler.marble.service.PalletShipmentService;
import com.ozerler.marble.service.ProductionService;
import com.ozerler.marble.service.QuarryBlockService;
import com.ozerler.marble.web.FactoryAcceptGrid;
import com.ozerler.marble.web.ListQuery;
import com.ozerler.marble.web.PolishGrid;
import com.ozerler.marble.web.ProductionOrderGrid;
import com.ozerler.marble.web.SlabGrid;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/production")
@RequiredArgsConstructor
public class ProductionController extends AbstractController {

    private final ProductionService productionService;
    private final FactoryProductionService factoryProductionService;
    private final PalletShipmentService palletShipmentService;
    private final QuarryBlockService quarryBlockService;
    private final MessageSource messageSource;

    @GetMapping
    public String productionIndex(@RequestParam(value = "page", required = false) Integer page,
                                  @RequestParam(value = "status", required = false) String status,
                                  @ModelAttribute ListQuery query, Model model) {
        model.addAttribute("summary", productionService.getProductionSummary());
        model.addAttribute("selectedStatus", Objects.requireNonNullElse(status, ""));
        model.addAttribute(
                "grid",
                ProductionOrderGrid.view(
                        productionService.getOrdersPaged(
                                query.pageNumber(),
                                query.pageSize(),
                                query.getSearch(),
                                status,
                                query.sortKey(),
                                query.sortDirection()),
                        query.pageNumber(),
                        query.pageSize(),
                        query.sortKey(),
                        query.sortDirection()));
        return "erp/production/index";
    }

    @GetMapping("/api/orders")
    @ResponseBody
    public TabulatorResponse<ProductionOrderDto> getOrdersData(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "sortField", required = false) String sortField,
            @RequestParam(value = "sortDir", required = false) String sortDir) {

        return productionService.getOrdersPaged(page, size, search, status, sortField, sortDir);
    }

    @GetMapping("/create")
    public String showCreateForm(@RequestParam(value = "blockId", required = false) Long blockId,
                                 Locale locale, Model model) {
        populateProductionForm(model, locale);
        model.addAttribute("selectedBlockId", blockId);
        return "erp/production/order-form";
    }

    @PostMapping("/create")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String recordCutting(
            @RequestParam("blockId") Long blockId,
            @RequestParam(value = "orderNo", required = false) String orderNo,
            @RequestParam(value = "processType", defaultValue = "GANGSAW_CUTTING")
                    FactoryProcessType processType,
            @RequestParam(value = "machineId", required = false) Long machineId,
            @RequestParam("machineName") String machineName,
            @RequestParam("durationHours") BigDecimal durationHours,
            @RequestParam("electricityKwh") BigDecimal electricityKwh,
            @RequestParam("bladeWearMm") BigDecimal bladeWearMm,
            @RequestParam("directCuttingExpense") BigDecimal directCuttingExpense,
            @RequestParam("operatorName") String operatorName,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "slabCountGradeExtra", defaultValue = "0") int extraCount,
            @RequestParam(value = "slabCountGradeA", defaultValue = "0") int slabCountGradeA,
            @RequestParam(value = "slabCountGradeB", defaultValue = "0") int slabCountGradeB,
            @RequestParam(value = "slabCountGradeC", defaultValue = "0") int slabCountGradeC,
            @RequestParam("slabWidthCm") BigDecimal slabWidthCm,
            @RequestParam("slabLengthCm") BigDecimal slabLengthCm,
            @RequestParam("thicknessCm") BigDecimal thicknessCm,
            @RequestParam(value = "inputQuantity", required = false) BigDecimal inputQuantity,
            @RequestParam(value = "outputQuantity", required = false) BigDecimal outputQuantity,
            @RequestParam(value = "wasteQuantity", required = false) BigDecimal wasteQuantity,
            @RequestParam(value = "wasteUnit", required = false) QuantityUnit wasteUnit,
            @RequestParam(value = "scrapReason", required = false) ScrapReasonCode scrapReason,
            @RequestParam(value = "scrapWeightKg", required = false) BigDecimal scrapWeightKg,
            @RequestParam(value = "scrapNotes", required = false) String scrapNotes,
            Locale locale,
            Model model,
            RedirectAttributes redirectAttributes) {

        try {
            factoryProductionService.recordCutting(new FactoryProductionService.CuttingRequest(
                    blockId, orderNo, machineId, machineName, processType, durationHours, electricityKwh,
                    bladeWearMm, directCuttingExpense, operatorName, notes, extraCount,
                    slabCountGradeA, slabCountGradeB, slabCountGradeC, slabWidthCm, slabLengthCm, thicknessCm,
                    inputQuantity, outputQuantity, wasteQuantity, wasteUnit, scrapReason, scrapWeightKg, scrapNotes));

            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.production.gangsaw.cut.success", null, locale));
            return "redirect:/production";
        } catch (Exception e) {
            model.addAttribute("errorMessage",
                    messageSource.getMessage("common.error.prefix", new Object[]{e.getMessage()}, locale));
            populateProductionForm(model, locale);
            return "erp/production/order-form";
        }
    }

    @GetMapping("/accept")
    public String acceptPage(@ModelAttribute ListQuery query, Model model) {
        populateAcceptPage(model, query);
        return "erp/production/accept";
    }

    @PostMapping("/accept")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String acceptBlock(@RequestParam("blockId") Long blockId,
                              @RequestParam(value = "machineId", required = false) Long machineId,
                              @RequestParam(value = "responsibleName", required = false) String responsibleName,
                              Locale locale,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        try {
            factoryProductionService.acceptBlock(blockId, machineId, responsibleName);
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.production.accept.success", null, locale));
            return "redirect:/production/accept";
        } catch (Exception e) {
            model.addAttribute("errorMessage",
                    messageSource.getMessage("common.error.prefix", new Object[]{e.getMessage()}, locale));
            populateAcceptPage(model, new ListQuery());
            return "erp/production/accept";
        }
    }

    @GetMapping("/orders/{id}")
    public String orderDetail(@PathVariable("id") Long id, Model model) {
        model.addAttribute("order", productionService.getOrderView(id));
        return "erp/production/detail";
    }

    @GetMapping("/orders/{id}/edit")
    public String showEditForm(@PathVariable("id") Long id, Locale locale, Model model) {
        ProductionOrderView order = productionService.getOrderView(id);
        populateProductionForm(model, locale);
        model.addAttribute("record", order);
        model.addAttribute("isEdit", true);
        model.addAttribute("pageTitle", "Fabrika İş Emri Düzenle: " + order.getOrderNo());
        return "erp/production/order-form";
    }

    @PostMapping("/orders/{id}/edit")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String updateOrder(@PathVariable("id") Long id,
                              @RequestParam("machineName") String machineName,
                              @RequestParam("operatorName") String operatorName,
                              @RequestParam("durationHours") BigDecimal durationHours,
                              @RequestParam("electricityKwh") BigDecimal electricityKwh,
                              @RequestParam("bladeWearMm") BigDecimal bladeWearMm,
                              @RequestParam(value = "notes", required = false) String notes,
                              Locale locale,
                              RedirectAttributes redirectAttributes) {
        factoryProductionService.updateProductionOrder(id, machineName, operatorName, durationHours,
                electricityKwh, bladeWearMm, notes);
        redirectAttributes.addFlashAttribute("successMessage",
                messageSource.getMessage("erp.production.order.update.success", null, locale));
        return "redirect:/production/orders/" + id;
    }

    @GetMapping("/polish")
    public String polishForm(@RequestParam(value = "page", required = false) Integer page,
                             @ModelAttribute ListQuery query, Model model) {
        model.addAttribute("workOrders", factoryProductionService.listWorkOrderSummaries());
        model.addAttribute("factoryMachines", factoryProductionService.factoryMachineViews());
        model.addAttribute("processTypes", FactoryProcessRouting.SURFACE_TYPES.toArray(FactoryProcessType[]::new));
        model.addAttribute("chamferStatuses", ChamferStatus.values());
        model.addAttribute(
                "grid",
                PolishGrid.view(
                        factoryProductionService.surfaceOperationViews(),
                        query.pageNumber(),
                        query.pageSize(),
                        query.getSearch()));
        return "erp/production/polish";
    }

    @GetMapping("/api/allowed-surface-processes")
    @ResponseBody
    public List<String> allowedSurfaceProcesses(@RequestParam("workOrderId") Long workOrderId) {
        return factoryProductionService.allowedSurfaceProcesses(workOrderId).stream()
                .map(type -> type.name())
                .toList();
    }

    @GetMapping("/api/polish-operations")
    @ResponseBody
    public List<Map<String, Object>> polishOperationsApi() {
        return factoryProductionService.surfaceOperationRows();
    }

    @PostMapping("/polish")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String recordPolish(@RequestParam("workOrderId") Long workOrderId,
                               @RequestParam("processType") FactoryProcessType processType,
                               @RequestParam(value = "machineId", required = false) Long machineId,
                               @RequestParam("operatorName") String operatorName,
                               @RequestParam("inputM2") BigDecimal inputM2,
                               @RequestParam("outputM2") BigDecimal outputM2,
                               @RequestParam("wasteM2") BigDecimal wasteM2,
                               @RequestParam(value = "chamferStatus", required = false) ChamferStatus chamferStatus,
                               @RequestParam(value = "notes", required = false) String notes,
                               @RequestParam(value = "laborCost", required = false) BigDecimal laborCost,
                               @RequestParam(value = "electricityCost", required = false) BigDecimal electricityCost,
                               @RequestParam(value = "consumableCost", required = false) BigDecimal consumableCost,
                               Locale locale,
                               RedirectAttributes redirectAttributes) {
        try {
            factoryProductionService.recordSurfaceOperation(workOrderId, processType, machineId, operatorName,
                    inputM2, outputM2, wasteM2, chamferStatus, notes, laborCost, electricityCost, consumableCost);
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.production.polish.success", null, locale));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/production/polish";
    }

    @GetMapping("/polish/{id}/edit")
    public String editPolishForm(@PathVariable("id") Long id, Model model) {
        FactoryOperationView op = factoryProductionService.getOperationView(id);
        model.addAttribute("operation", op);
        model.addAttribute("factoryMachines", factoryProductionService.factoryMachineViews());
        model.addAttribute("chamferStatuses", ChamferStatus.values());
        return "erp/production/polish-edit";
    }

    @PostMapping("/polish/{id}/edit")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String updatePolish(@PathVariable("id") Long id,
                               @RequestParam(required = false, name = "machineId") Long machineId,
                               @RequestParam(name = "operatorName") String operatorName,
                               @RequestParam(name = "inputM2") BigDecimal inputM2,
                               @RequestParam(name = "outputM2") BigDecimal outputM2,
                               @RequestParam(name = "wasteM2") BigDecimal wasteM2,
                               @RequestParam(required = false, name = "chamferStatus") ChamferStatus chamferStatus,
                               @RequestParam(required = false, name = "notes") String notes,
                               @RequestParam(required = false, name = "laborCost") BigDecimal laborCost,
                               @RequestParam(required = false, name = "electricityCost") BigDecimal electricityCost,
                               @RequestParam(required = false, name = "consumableCost") BigDecimal consumableCost,
                               RedirectAttributes redirectAttributes) {
        try {
            factoryProductionService.updateSurfaceOperation(id, machineId, operatorName,
                    inputM2, outputM2, wasteM2, chamferStatus, notes, laborCost, electricityCost, consumableCost);
            redirectAttributes.addFlashAttribute("successMessage", "Silim operasyonu başarıyla güncellendi.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/production/polish/" + id + "/edit";
        }
        return "redirect:/production/polish";
    }

    @GetMapping("/api/shipments")
    @ResponseBody
    public TabulatorResponse<Map<String, Object>> shipmentsApi(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "25") int size,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "sortField", required = false) String sortField,
            @RequestParam(value = "sortDir", required = false) String sortDir) {
        return palletShipmentService.shipmentRows(page, size, search);
    }

    @GetMapping("/pallets")
    public String pallets() {
        return "redirect:/operations/factory/sized";
    }

    @PostMapping("/pallets")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String createPallet(@RequestParam(value = "palletCode", required = false) String palletCode,
                               @RequestParam(value = "customerId", required = false) Long customerId,
                               @RequestParam(value = "projectId", required = false) Long projectId,
                               @RequestParam(value = "department", required = false) BusinessUnit department,
                               @RequestParam(value = "warehouseLocation", required = false) String warehouseLocation,
                               Locale locale,
                               RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.createPallet(
                    palletCode,
                    customerId,
                    projectId,
                    warehouseLocation,
                    Objects.requireNonNullElse(department, BusinessUnit.FACTORY));
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.production.pallet.success", null, locale));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        String valueValue;
        if (department != null) {
            valueValue = "?department=" + department.name();
        } else {
            valueValue = "";
        }
        return "redirect:/production/pallets" + valueValue;
    }

    @PostMapping("/pallets/{id}/items")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String addPalletItem(@PathVariable("id") Long palletId,
                                @RequestParam(value = "materialLotId", required = false) Long materialLotId,
                                @RequestParam(value = "stockItemId", required = false) Long stockItemId,
                                @RequestParam(value = "productName", required = false) String productName,
                                @RequestParam(value = "widthCm", required = false) BigDecimal widthCm,
                                @RequestParam(value = "lengthCm", required = false) BigDecimal lengthCm,
                                @RequestParam(value = "thicknessCm", required = false) BigDecimal thicknessCm,
                                @RequestParam(value = "quantity", required = false) Integer quantity,
                                @RequestParam(value = "areaM2", required = false) BigDecimal areaM2,
                                @RequestParam(value = "department", required = false) BusinessUnit department,
                                RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.addItem(
                    palletId,
                    materialLotId,
                    stockItemId,
                    null,
                    productName,
                    widthCm,
                    lengthCm,
                    thicknessCm,
                    quantity,
                    areaM2);
            redirectAttributes.addFlashAttribute("successMessage", "Ürün başarıyla palete eklendi.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        String valueValue;
        if (department != null) {
            valueValue = "?department=" + department.name();
        } else {
            valueValue = "";
        }
        return "redirect:/production/pallets" + valueValue;
    }

    @PostMapping("/pallets/{id}/close")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String closePallet(@PathVariable("id") Long id,
                              @RequestParam(value = "department", required = false) BusinessUnit department,
                              RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.closePallet(id);
            redirectAttributes.addFlashAttribute("successMessage", "Palet başarıyla kapatıldı.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        String valueValue;
        if (department != null) {
            valueValue = "?department=" + department.name();
        } else {
            valueValue = "";
        }
        return "redirect:/production/pallets" + valueValue;
    }

    @PostMapping("/pallets/{id}/reopen")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String reopenPallet(@PathVariable("id") Long id,
                               @RequestParam(value = "department", required = false) BusinessUnit department,
                               RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.reopenPallet(id);
            redirectAttributes.addFlashAttribute("successMessage", "Palet tekrar kullanıma açıldı.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        String valueValue;
        if (department != null) {
            valueValue = "?department=" + department.name();
        } else {
            valueValue = "";
        }
        return "redirect:/production/pallets" + valueValue;
    }

    @PostMapping("/pallets/{id}/sell")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String sellFromPallet(@PathVariable("id") Long id,
                                 @RequestParam("palletItemId") Long palletItemId,
                                 @RequestParam("pieces") int pieces,
                                 @RequestParam(value = "customerId", required = false) Long customerId,
                                 @RequestParam(value = "unitPrice", required = false) BigDecimal unitPrice,
                                 @RequestParam(value = "notes", required = false) String notes,
                                 @RequestParam(value = "department", required = false) BusinessUnit department,
                                 RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.sellFromPallet(id, palletItemId, pieces, customerId, unitPrice, notes);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Paletten "
                            + pieces
                            + " adet satış başarıyla gerçekleştirildi ve stoktan düşüldü.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        String valueValue;
        if (department != null) {
            valueValue = "?department=" + department.name();
        } else {
            valueValue = "";
        }
        return "redirect:/production/pallets" + valueValue;
    }

    @PostMapping("/shipments")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String createShipment(@RequestParam("palletId") Long palletId,
                                 @RequestParam(value = "customerId", required = false) Long customerId,
                                 @RequestParam(value = "projectId", required = false) Long projectId,
                                 @RequestParam(value = "waybillNo", required = false) String waybillNo,
                                 @RequestParam("vehiclePlate") String vehiclePlate,
                                 @RequestParam("driverName") String driverName,
                                 @RequestParam(value = "freightCost", required = false) BigDecimal freightCost,
                                 Locale locale,
                                 RedirectAttributes redirectAttributes) {
        try {
            palletShipmentService.createShipment(
                    palletId,
                    customerId,
                    projectId,
                    waybillNo,
                    vehiclePlate,
                    driverName,
                    freightCost);
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.production.shipment.success", null, locale));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/production/pallets";
    }

    @GetMapping("/tablet")
    public String tablet(@RequestParam(value = "operatorName", required = false) String operatorName, Model model) {
        model.addAttribute("operations", factoryProductionService.tabletQueueViews(operatorName));
        model.addAttribute("operatorName", operatorName);
        model.addAttribute("workOrders", factoryProductionService.listWorkOrderSummaries());
        model.addAttribute("processTypes", FactoryProcessType.values());
        model.addAttribute("factoryMachines", factoryProductionService.factoryMachineViews());
        model.addAttribute("chamferStatuses", ChamferStatus.values());
        model.addAttribute("wasteUnits", QuantityUnit.values());
        return "erp/production/tablet";
    }

    @PostMapping("/tablet/plan")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String planTablet(@RequestParam("workOrderId") Long workOrderId,
                             @RequestParam("processType") FactoryProcessType processType,
                             @RequestParam(value = "machineId", required = false) Long machineId,
                             @RequestParam(value = "operatorName", required = false) String operatorName,
                             Locale locale,
                             RedirectAttributes redirectAttributes) {
        factoryProductionService.planOperation(workOrderId, processType, machineId, operatorName);
        redirectAttributes.addFlashAttribute("successMessage",
                messageSource.getMessage("erp.production.plan.success", null, locale));
        if (operatorName != null && !operatorName.isBlank()) {
            return "redirect:/production/tablet?operatorName="
                    + URLEncoder.encode(operatorName, StandardCharsets.UTF_8);
        }
        return "redirect:/production/tablet";
    }

    @PostMapping("/tablet/{id}/start")
    @PreAuthorize(Constants.PRE_AUTH_OPERATOR_WRITE)
    public String startOp(@PathVariable("id") Long id,
                          @RequestParam(value = "operatorName", required = false) String operatorName,
                          Locale locale,
                          RedirectAttributes redirectAttributes) {
        factoryProductionService.startAssignedOperation(id, operatorName);
        redirectAttributes.addFlashAttribute("successMessage",
                messageSource.getMessage("erp.production.tablet.start.success", null, locale));
        if (operatorName != null && !operatorName.isBlank()) {
            return "redirect:/production/tablet?operatorName="
                    + URLEncoder.encode(operatorName, StandardCharsets.UTF_8);
        }
        return "redirect:/production/tablet";
    }

    @PostMapping("/tablet/{id}/finish")
    @PreAuthorize(Constants.PRE_AUTH_OPERATOR_WRITE)
    public String finishOp(@PathVariable("id") Long id,
                           @RequestParam("inputQuantity") BigDecimal input,
                           @RequestParam("outputQuantity") BigDecimal output,
                           @RequestParam("wasteQuantity") BigDecimal waste,
                           @RequestParam(value = "wasteUnit", required = false) QuantityUnit wasteUnit,
                           @RequestParam(value = "chamferStatus", required = false) ChamferStatus chamferStatus,
                           @RequestParam(value = "operatorName", required = false) String operatorName,
                           Locale locale,
                           RedirectAttributes redirectAttributes) {
        factoryProductionService.finishAssignedOperation(id, input, output, waste, wasteUnit, chamferStatus);
        redirectAttributes.addFlashAttribute("successMessage",
                messageSource.getMessage("erp.production.tablet.finish.success", null, locale));
        if (operatorName != null && !operatorName.isBlank()) {
            return "redirect:/production/tablet?operatorName="
                    + URLEncoder.encode(operatorName, StandardCharsets.UTF_8);
        }
        return "redirect:/production/tablet";
    }

    @GetMapping("/slabs")
    public String slabsView(@RequestParam(value = "page", required = false) Integer page,
                            @RequestParam(value = "status", required = false) String status,
                            @RequestParam(value = "quality", required = false) String quality,
                            @ModelAttribute ListQuery query, Model model) {
        model.addAttribute("summary", productionService.getSlabSummary());
        model.addAttribute("selectedStatus", Objects.requireNonNullElse(status, ""));
        model.addAttribute(
                "grid",
                SlabGrid.view(
                        productionService.getSlabsPaged(
                                query.pageNumber(),
                                query.pageSize(),
                                query.getSearch(),
                                status,
                                quality,
                                query.sortKey(),
                                query.sortDirection()),
                        query.pageNumber(),
                        query.pageSize(),
                        query.sortKey(),
                        query.sortDirection()));
        return "erp/production/slabs";
    }

    @GetMapping("/api/slabs")
    @ResponseBody
    public TabulatorResponse<SlabDto> getSlabsData(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "quality", required = false) String quality,
            @RequestParam(value = "sortField", required = false) String sortField,
            @RequestParam(value = "sortDir", required = false) String sortDir) {

        return productionService.getSlabsPaged(page, size, search, status, quality, sortField, sortDir);
    }

    @GetMapping("/slabs/{id}")
    public String slabDetail(@PathVariable("id") Long id, Model model) {
        model.addAttribute("slab", productionService.getSlabView(id));
        return "erp/production/slab-detail";
    }

    @GetMapping("/slabs/{id}/edit")
    public String showSlabEditForm(@PathVariable("id") Long id, Locale locale, Model model) {
        populateSlabEditForm(model, productionService.getSlabView(id), locale);
        return "erp/production/slab-form";
    }

    @PostMapping("/slabs/{id}/edit")
    @PreAuthorize(Constants.PRE_AUTH_FACTORY_WRITE)
    public String updateSlab(@PathVariable("id") Long id,
                             @RequestParam("slabCode") String slabCode,
                             @RequestParam("thicknessCm") BigDecimal thicknessCm,
                             @RequestParam("widthCm") BigDecimal widthCm,
                             @RequestParam("lengthCm") BigDecimal lengthCm,
                             @RequestParam("surfaceFinish") SurfaceFinish surfaceFinish,
                             @RequestParam("qualityGrade") QualityGrade qualityGrade,
                             @RequestParam(value = "glossLevel", required = false) Integer glossLevel,
                             @RequestParam("costPerM2") BigDecimal costPerM2,
                             @RequestParam("status") SlabStatus status,
                             Locale locale,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        try {
            productionService.updateSlab(id, slabCode, thicknessCm, widthCm, lengthCm,
                    surfaceFinish, qualityGrade, glossLevel, costPerM2, status);
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("erp.slab.update.success", null, locale));
            return "redirect:/production/slabs";
        } catch (Exception e) {
            model.addAttribute("errorMessage",
                    messageSource.getMessage("common.error.prefix", new Object[]{e.getMessage()}, locale));
            try {
                populateSlabEditForm(model, productionService.getSlabView(id), locale);
            } catch (Exception ignored) {
                model.addAttribute("pageTitle", messageSource.getMessage("erp.slab.title.edit", null, locale));
            }
            return "erp/production/slab-form";
        }
    }

    @GetMapping("/slabs/{id}/label")
    public String slabLabel(@PathVariable("id") Long id, Model model) {
        SlabLabelDto label = productionService.getSlabLabelData(id, "http://localhost:8080/passport/");

        model.addAttribute("slab", label.getSlab());
        model.addAttribute("qrCodeBase64", label.getQrCodeBase64());
        model.addAttribute("blockCode", label.getBlockCode());
        model.addAttribute("stoneType", label.getStoneType());
        model.addAttribute("quarryName", label.getQuarryName());

        return "erp/production/slab-label";
    }

    private void populateAcceptPage(Model model, ListQuery query) {
        model.addAttribute(
                "grid",
                FactoryAcceptGrid.view(
                        factoryProductionService.listWorkOrderSummaries(),
                        query.pageNumber(),
                        query.pageSize(),
                        query.getSearch()));
        model.addAttribute("dispatchedBlocks", quarryBlockService.getDispatchedBlockViews());
        model.addAttribute("factoryMachines", factoryProductionService.factoryMachineViews());
    }

    private void populateProductionForm(Model model, Locale locale) {
        model.addAttribute("availableBlocks", quarryBlockService.getAvailableBlockViewsForProduction());
        model.addAttribute("scrapReasons", ScrapReasonCode.values());
        model.addAttribute("factoryMachines", factoryProductionService.factoryMachineViews());
        model.addAttribute("cuttingTypes", new FactoryProcessType[]{
                FactoryProcessType.GANGSAW_CUTTING, FactoryProcessType.ST_CUTTING});
        model.addAttribute("wasteUnits", QuantityUnit.values());
        model.addAttribute("pageTitle", messageSource.getMessage("erp.production.title.create", null, locale));
    }

    private void populateSlabEditForm(Model model, SlabView slab, Locale locale) {
        model.addAttribute("record", slab);
        model.addAttribute("slab", slab);
        model.addAttribute("qualityGrades", QualityGrade.values());
        model.addAttribute("surfaceFinishes", SurfaceFinish.values());
        model.addAttribute("slabStatuses", SlabStatus.values());
        model.addAttribute("pageTitle", messageSource.getMessage("erp.slab.title.edit", null, locale)
                + ": " + slab.getSlabCode());
    }
}
