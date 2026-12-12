package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.domain.OperationYield;
import com.ozerler.marble.domain.WorkshopOrderCost;
import com.ozerler.marble.dto.WorkshopReceiptDto;
import com.ozerler.marble.dto.view.MachineRef;
import com.ozerler.marble.dto.view.PartyView;
import com.ozerler.marble.dto.view.StockItemView;
import com.ozerler.marble.dto.view.WorkshopOperationView;
import com.ozerler.marble.exception.RejectedInputException;
import com.ozerler.marble.mapper.MachineMapper;
import com.ozerler.marble.mapper.StockItemMapper;
import com.ozerler.marble.mapper.SupplierMapper;
import com.ozerler.marble.mapper.WorkshopOperationMapper;
import com.ozerler.marble.model.Block;
import com.ozerler.marble.model.CostCenter;
import com.ozerler.marble.model.CostTransaction;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.CutOrder;
import com.ozerler.marble.model.Machine;
import com.ozerler.marble.model.MaterialLot;
import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.PurchaseOrderItem;
import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.StockItem;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.WorkshopMaterialReceipt;
import com.ozerler.marble.model.WorkshopOperation;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.ChamferStatus;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.ExpenseType;
import com.ozerler.marble.model.enums.MaterialLotStatus;
import com.ozerler.marble.model.enums.OperationStatus;
import com.ozerler.marble.model.enums.ProductForm;
import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.StockLocationType;
import com.ozerler.marble.model.enums.StockProductType;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.model.enums.WorkshopProcessType;
import com.ozerler.marble.model.enums.WorkshopReceiptSource;
import com.ozerler.marble.model.enums.WorkshopWorkPurpose;
import com.ozerler.marble.repository.CostCenterRepository;
import com.ozerler.marble.repository.CostTransactionRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.CutItemRepository;
import com.ozerler.marble.repository.CutOrderRepository;
import com.ozerler.marble.repository.MachineRepository;
import com.ozerler.marble.repository.MaterialLotRepository;
import com.ozerler.marble.repository.ProjectRepository;
import com.ozerler.marble.repository.PurchaseOrderItemRepository;
import com.ozerler.marble.repository.SlabRepository;
import com.ozerler.marble.repository.StockItemRepository;
import com.ozerler.marble.repository.StockLocationRepository;
import com.ozerler.marble.repository.SupplierRepository;
import com.ozerler.marble.repository.WorkshopMaterialReceiptRepository;
import com.ozerler.marble.repository.WorkshopOperationRepository;
import com.ozerler.marble.util.MessageUtils;
import com.ozerler.marble.util.UniqueCodes;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WorkshopOperationService extends AbstractService {

    private static final BigDecimal CM2_PER_M2 = BigDecimal.valueOf(10000);

    private final WorkshopMaterialReceiptRepository receiptRepository;
    private final SupplierMapper supplierMapper;
    private final MachineMapper machineMapper;
    private final WorkshopOperationMapper workshopOperationMapper;
    private final StockItemMapper stockItemMapper;
    private final WorkshopOperationRepository operationRepository;
    private final CutOrderRepository cutOrderRepository;
    private final MachineRepository machineRepository;
    private final MaterialLotRepository materialLotRepository;
    private final StockLocationRepository stockLocationRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final CutItemRepository cutItemRepository;
    private final CostCenterRepository costCenterRepository;
    private final ExpenseService expenseService;
    private final StockItemRepository stockItemRepository;
    private final SlabRepository slabRepository;
    private final CustomerRepository customerRepository;
    private final ProjectRepository projectRepository;
    private final StockMovementService stockMovementService;
    private final CostTransactionRepository costTransactionRepository;

    @Transactional
    public WorkshopMaterialReceipt receiveMaterial(WorkshopReceiptSource source, Long supplierId,
                                                   Long purchaseOrderItemId, String stoneType,
                                                   BigDecimal quantity, BigDecimal areaM2, BigDecimal purchaseCost,
                                                   LocalDate receivedAt, String notes) {
        Objects.requireNonNull(source, MessageUtils.getMessage("error.workshop.receipt.source.required"));
        if (source == WorkshopReceiptSource.EXTERNAL_FACTORY && supplierId == null) {
            throw new IllegalArgumentException(MessageUtils.getMessage("error.workshop.receipt.supplier.required"));
        }
        Supplier supplier;
        if (supplierId != null) {
            supplier = supplierRepository.findById(supplierId).orElse(null);
        } else {
            supplier = null;
        }
        PurchaseOrderItem purchaseItem;
        if (purchaseOrderItemId != null) {
            purchaseItem = purchaseOrderItemRepository.findById(purchaseOrderItemId).orElse(null);
        } else {
            purchaseItem = null;
        }
        int quantityValue;
        if (quantity != null) {
            quantityValue = quantity.intValue();
        } else {
            quantityValue = 1;
        }
        BigDecimal unitCost;
        if (areaM2 != null && areaM2.compareTo(BigDecimal.ZERO) > 0 && purchaseCost != null) {
            unitCost = purchaseCost.divide(areaM2, 2, RoundingMode.HALF_UP);
        } else {
            if (purchaseCost != null) {
                unitCost = purchaseCost;
            } else {
                unitCost = BigDecimal.ZERO;
            }
        }
        MaterialLot lot =
                materialLotRepository.save(
                        MaterialLot.builder()
                                .lotCode(
                                        UniqueCodes.yearly(
                                                "WML", materialLotRepository::existsByLotCode))
                                .productForm(ProductForm.SLAB)
                                .stoneType(stoneType)
                                .quantity(quantityValue)
                                .totalAreaM2(Objects.requireNonNullElse(areaM2, BigDecimal.ZERO))
                                .chamferStatus(ChamferStatus.NOT_APPLICABLE)
                                .stockLocation(
                                        stockLocationRepository
                                                .findByLocationTypeAndActiveTrue(
                                                        StockLocationType.WORKSHOP_STOCK)
                                                .orElse(null))
                                .status(MaterialLotStatus.AVAILABLE)
                                .unitCost(unitCost)
                                .totalCost(
                                        Objects.requireNonNullElse(purchaseCost, BigDecimal.ZERO))
                                .build());
        LocalDate receivedAtValue;
        if (receivedAt != null) {
            receivedAtValue = receivedAt;
        } else {
            receivedAtValue = LocalDate.now();
        }
        WorkshopMaterialReceipt receipt = receiptRepository.save(WorkshopMaterialReceipt.builder()
                .receiptNo(UniqueCodes.yearly("WMR", receiptRepository::existsByReceiptNo))
                .source(source)
                .supplier(supplier)
                .purchaseOrderItem(purchaseItem)
                .materialLot(lot)
                .quantity(Objects.requireNonNullElse(quantity, BigDecimal.ONE))
                .areaM2(Objects.requireNonNullElse(areaM2, BigDecimal.ZERO))
                .purchaseCost(Objects.requireNonNullElse(purchaseCost, BigDecimal.ZERO))
                .receivedAt(receivedAtValue)
                .notes(notes)
                .build());
        if (purchaseCost != null && purchaseCost.compareTo(BigDecimal.ZERO) > 0) {
            costCenterRepository.findByCode("CC-004").ifPresent(center -> expenseService.recordExpense(
                    new ExpenseService.ExpenseDraft(center.getId(), ExpenseType.MATERIAL, null, BusinessUnit.WORKSHOP,
                            purchaseCost, "TRY", receipt.getReceiptNo(), receipt.getReceivedAt(), LocalDate.now(),
                            YearMonth.from(receipt.getReceivedAt()).toString(), YearMonth.now().toString(),
                            null, null, null, null, null, null, null, source.name(), "Atölye malzeme kabulü")));
        }
        return receipt;
    }

    @Transactional
    public WorkshopOperation recordOperation(Long cutOrderId, WorkshopProcessType processType, Long machineId,
                                             String operatorName, BigDecimal laborHours,
                                             BigDecimal inputAreaM2, BigDecimal outputAreaM2, BigDecimal wasteAreaM2,
                                             BigDecimal extraExpense, String notes) {
        CutOrder order =
                cutOrderRepository
                        .findById(cutOrderId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.cut_order.not_found", cutOrderId)));
        OperationYield.validateSameUnitBalance(inputAreaM2, outputAreaM2, wasteAreaM2);
        if (processType.requiresMachine() && machineId == null) {
            throw new IllegalArgumentException(MessageUtils.getMessage("error.workshop.machine.required"));
        }
        if (processType.requiresLaborHours() && (laborHours == null || laborHours.compareTo(BigDecimal.ZERO) <= 0)) {
            throw new IllegalArgumentException(MessageUtils.getMessage("error.workshop.labor.required"));
        }
        Machine machine;
        if (machineId != null) {
            machine = machineRepository.findById(machineId).orElse(null);
        } else {
            machine = null;
        }
        WorkshopOperation operation = operationRepository.save(WorkshopOperation.builder()
                .cutOrder(order)
                .processType(processType)
                .machine(machine)
                .operatorName(operatorName)
                .laborHours(laborHours)
                .startedAt(LocalDateTime.now())
                .finishedAt(LocalDateTime.now())
                .inputAreaM2(inputAreaM2)
                .outputAreaM2(outputAreaM2)
                .wasteAreaM2(wasteAreaM2)
                .extraExpense(Objects.requireNonNullElse(extraExpense, BigDecimal.ZERO))
                .status(OperationStatus.COMPLETED)
                .notes(notes)
                .build());
        if (order.getPurpose() == null) {
            order.setPurpose(WorkshopWorkPurpose.AFTER_PROCESSING_SALE);
        }
        if (machine != null) {
            order.setMachine(machine);
            order.setMachineName(machine.getName());
        }
        if (extraExpense != null && extraExpense.compareTo(BigDecimal.ZERO) > 0) {
            costCenterRepository
                    .findByCode("CC-004")
                    .ifPresent(
                            center ->
                                    expenseService.recordExpense(
                                            new ExpenseService.ExpenseDraft(
                                                    center.getId(),
                                                    ExpenseType.CONSUMABLES,
                                                    null,
                                                    BusinessUnit.WORKSHOP,
                                                    extraExpense,
                                                    "TRY",
                                                    order.getCutOrderNo(),
                                                    LocalDate.now(),
                                                    LocalDate.now(),
                                                    YearMonth.now().toString(),
                                                    YearMonth.now().toString(),
                                                    null,
                                                    null,
                                                    null,
                                                    order.getProject(),
                                                    machine,
                                                    null,
                                                    operation,
                                                    processType.name(),
                                                    processType.getLabel())));
        }
        return operation;
    }

    @Transactional(readOnly = true)
    public BigDecimal orderCost(Long cutOrderId) {
        cutOrderRepository
                .findById(cutOrderId)
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        MessageUtils.getMessage(
                                                "error.cut_order.not_found", cutOrderId)));
        BigDecimal material = cutItemRepository.findByCutOrderId(cutOrderId).stream()
                .map(item -> {
                    if (item.getUnitCost() != null && item.getAreaM2() != null) {
                        return item.getUnitCost().multiply(item.getAreaM2());
                    }
                    return BigDecimal.ZERO;
                })
                .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        BigDecimal extra = operationRepository.findByCutOrderIdOrderByIdAsc(cutOrderId).stream()
                .map(op -> {
                    if (op.getExtraExpense() != null) {
                        return op.getExtraExpense();
                    }
                    return BigDecimal.ZERO;
                })
                .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        return WorkshopOrderCost.total(
                material,
                extra,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public List<WorkshopReceiptDto> listReceipts() {
        return receiptRepository.findAllWithLotAndSupplier().stream()
                .map(WorkshopReceiptDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Supplier> suppliers() {
        return BoundedReads.all(supplierRepository);
    }

    @Transactional(readOnly = true)
    public List<Machine> workshopMachines() {
        return machineRepository.findByBusinessUnitAndActiveTrueOrderByNameAsc(BusinessUnit.WORKSHOP);
    }

    @Transactional(readOnly = true)
    public List<WorkshopOperation> operationsFor(Long cutOrderId) {
        return operationRepository.findByCutOrderIdOrderByIdAsc(cutOrderId);
    }

    @Transactional
    public CutOrder assignPurposeAndMachine(Long cutOrderId, WorkshopWorkPurpose purpose, Long machineId) {
        CutOrder order =
                cutOrderRepository
                        .findById(cutOrderId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.cut_order.not_found", cutOrderId)));
        if (purpose != null) {
            order.setPurpose(purpose);
        }
        if (machineId != null) {
            Machine machine =
                    machineRepository
                            .findById(machineId)
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    MessageUtils.getMessage(
                                                            "error.machine.not_found", machineId)));
            order.setMachine(machine);
            order.setMachineName(machine.getName());
        }
        return cutOrderRepository.save(order);
    }

    @Transactional
    public List<StockItem> produceWorkshopSizedItemsBatch(
            String sourceType, // "SLAB", "SIZED", "NONE"
            Long slabId,
            Long sourceStockItemId,
            BigDecimal consumedQuantity,
            BigDecimal wasteQuantity,
            Long customerId,
            Long projectId,
            String defaultDescription,
            String qualityGradeStr,
            String surfaceFinishStr,
            String edgeFinish,
            String notes,
            List<String> descriptions,
            List<BigDecimal> thicknesses,
            List<BigDecimal> widths,
            List<BigDecimal> lengths,
            List<Integer> pieceCounts,
            List<BigDecimal> quantities,
            List<String> rowSurfaceFinishes,
            List<String> rowEdgeFinishes
    ) {
        return produceWorkshopSizedItemsBatch(
                sourceType,
                slabId,
                sourceStockItemId,
                null,
                consumedQuantity,
                wasteQuantity,
                customerId,
                projectId,
                defaultDescription,
                qualityGradeStr,
                surfaceFinishStr,
                edgeFinish,
                notes,
                descriptions,
                thicknesses,
                widths,
                lengths,
                pieceCounts,
                quantities,
                rowSurfaceFinishes,
                rowEdgeFinishes);
    }

    @Transactional
    public List<StockItem> produceWorkshopSizedItemsBatch(
            String sourceType, // "SLAB", "SIZED", "NONE"
            Long slabId,
            Long sourceStockItemId,
            Integer consumedPieces,
            BigDecimal consumedQuantity,
            BigDecimal wasteQuantity,
            Long customerId,
            Long projectId,
            String defaultDescription,
            String qualityGradeStr,
            String surfaceFinishStr,
            String edgeFinish,
            String notes,
            List<String> descriptions,
            List<BigDecimal> thicknesses,
            List<BigDecimal> widths,
            List<BigDecimal> lengths,
            List<Integer> pieceCounts,
            List<BigDecimal> quantities,
            List<String> rowSurfaceFinishes,
            List<String> rowEdgeFinishes
    ) {
        List<StockItem> created = new ArrayList<>();
        int widthCount = 0;
        if (widths != null) {
            widthCount = widths.size();
        }
        int qtyCount = 0;
        if (quantities != null) {
            qtyCount = quantities.size();
        }
        int rowCount = Math.max(widthCount, qtyCount);
        if (rowCount == 0) {
            throw new RejectedInputException("Lütfen en az bir üretilen / çıkan ürün satırı giriniz.");
        }

        Customer customer;
        if (customerId != null) {
            customer = customerRepository.findById(customerId).orElse(null);
        } else {
            customer = null;
        }
        Project project;
        if (projectId != null) {
            project = projectRepository.findById(projectId).orElse(null);
        } else {
            project = null;
        }

        if (project != null && customer == null) {
            throw new RejectedInputException("Proje seçildiğinde ilgili müşteri seçimi zorunludur.", "customerId");
        }
        if (customer != null && isSiteCustomer(customer) && project == null) {
            throw new RejectedInputException("Şantiye tipindeki müşteri için proje seçimi zorunludur.", "projectId");
        }
        if (customer != null && project != null && !projectBelongsToCustomer(project, customer)) {
            throw new RejectedInputException(
                    "Seçilen proje bu müşteriye ait değil. Lütfen müşteriye ait bir proje seçiniz.",
                    "projectId");
        }

        Slab sourceSlab = null;
        StockItem sourceStockItem = null;
        Block sourceBlock = null;
        String stoneType = "Mermer";

        if ("SLAB".equalsIgnoreCase(sourceType)) {
            if (slabId == null) {
                throw new RejectedInputException("Lütfen stoktan alınacak kaynak plakayı seçiniz.", "slabId");
            }
            sourceSlab = slabRepository.findById(slabId)
                    .orElseThrow(() -> new RejectedInputException("Seçilen kaynak plaka bulunamadı.", "slabId"));
            if (sourceSlab.getStockLocation() == null
                    || sourceSlab.getStockLocation().getLocationType() != StockLocationType.WORKSHOP_STOCK) {
                throw new RejectedInputException(
                        "Atölye ebatlama işleminde yalnızca atölye stoğundaki plakalar seçilebilir.",
                        "slabId");
            }
            sourceBlock = sourceSlab.getBlock();
            if (sourceSlab.getStoneType() != null && !sourceSlab.getStoneType().isBlank()) {
                stoneType = sourceSlab.getStoneType();
            } else if (sourceBlock != null && sourceBlock.getStoneType() != null) {
                stoneType = sourceBlock.getStoneType();
            }
        } else if ("SIZED".equalsIgnoreCase(sourceType)) {
            if (sourceStockItemId == null) {
                throw new RejectedInputException(
                        "Lütfen stoktan alınacak kaynak ebatlı ürünü seçiniz.", "sourceStockItemId");
            }
            sourceStockItem = stockItemRepository.findById(sourceStockItemId)
                    .orElseThrow(() -> new RejectedInputException(
                            "Seçilen kaynak ürün bulunamadı.", "sourceStockItemId"));
            if (sourceStockItem.getStockLocation() != null
                    && sourceStockItem.getStockLocation().getLocationType() != StockLocationType.WORKSHOP_STOCK) {
                throw new RejectedInputException(
                        "Atölye yeniden ebatlama işleminde yalnızca atölye stoğundaki ürünler seçilebilir.",
                        "sourceStockItemId");
            }
            sourceBlock = sourceStockItem.getSourceBlock();
            if (sourceStockItem.getStoneType() != null && !sourceStockItem.getStoneType().isBlank()) {
                stoneType = sourceStockItem.getStoneType();
            } else if (sourceBlock != null && sourceBlock.getStoneType() != null) {
                stoneType = sourceBlock.getStoneType();
            }
        }

        // 1. Önce üretilecek m² toplamını ve stoktan düşülecek m² miktarını hesapla & doğrula
        BigDecimal plannedProducedM2 = BigDecimal.ZERO;
        List<Integer> validRowIndices = new ArrayList<>();
        for (int i = 0; i < rowCount; i++) {
            BigDecimal w = null;
            if (widths != null && i < widths.size()) {
                w = widths.get(i);
            }
            BigDecimal l = null;
            if (lengths != null && i < lengths.size()) {
                l = lengths.get(i);
            }
            Integer c = null;
            if (pieceCounts != null && i < pieceCounts.size()) {
                c = pieceCounts.get(i);
            }
            BigDecimal explicitQty = null;
            if (quantities != null && i < quantities.size()) {
                explicitQty = quantities.get(i);
            }

            BigDecimal rowM2 = resolveWorkshopRowAreaM2(w, l, c, explicitQty);
            if (rowM2.compareTo(BigDecimal.ZERO) > 0) {
                validRowIndices.add(i);
                plannedProducedM2 = plannedProducedM2.add(rowM2);
            }
        }

        if (validRowIndices.isEmpty()) {
            throw new RejectedInputException(
                    "Lütfen geçerli ölçü (en × boy × adet) veya çıkan ürün m² değeri giriniz.");
        }

        validateConsumedPiecesAvailability(sourceSlab, sourceStockItem, consumedPieces);

        BigDecimal explicitWaste = BigDecimal.ZERO;
        if (wasteQuantity != null && wasteQuantity.compareTo(BigDecimal.ZERO) > 0) {
            explicitWaste = wasteQuantity;
        }
        BigDecimal resolvedConsumedQuantity = consumedQuantity;
        if ((resolvedConsumedQuantity == null || resolvedConsumedQuantity.compareTo(BigDecimal.ZERO) <= 0)
                && consumedPieces != null && consumedPieces > 0) {
            resolvedConsumedQuantity = computeConsumedAreaFromPieces(sourceSlab, sourceStockItem, consumedPieces);
        }
        BigDecimal effectiveConsumed;
        if (resolvedConsumedQuantity != null && resolvedConsumedQuantity.compareTo(BigDecimal.ZERO) > 0) {
            effectiveConsumed = resolvedConsumedQuantity;
        } else {
            effectiveConsumed = plannedProducedM2.add(explicitWaste);
        }
        BigDecimal effectiveWaste = explicitWaste;
        if (effectiveWaste.compareTo(BigDecimal.ZERO) == 0
                && resolvedConsumedQuantity != null
                && resolvedConsumedQuantity.compareTo(plannedProducedM2) > 0) {
            effectiveWaste = resolvedConsumedQuantity.subtract(plannedProducedM2)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        // Kaynak stok yeterlilik kontrolü (m² bazlı)
        if (sourceSlab != null && effectiveConsumed.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentArea = Objects.requireNonNullElse(sourceSlab.getSurfaceAreaM2(), BigDecimal.ZERO);
            if (effectiveConsumed.subtract(currentArea).compareTo(new BigDecimal("0.01")) > 0) {
                String availText = currentArea.setScale(2, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString();
                String reqText = effectiveConsumed.setScale(2, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString();
                throw new RejectedInputException(
                        String.format(
                                "Yetersiz plaka stoğu. Mevcut stok: %s m², Stoktan alınmak istenen: %s m².",
                                availText,
                                reqText),
                        "consumedQuantity");
            }
        } else if (sourceStockItem != null && effectiveConsumed.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentQty = Objects.requireNonNullElse(sourceStockItem.getQuantity(), BigDecimal.ZERO);
            if (effectiveConsumed.subtract(currentQty).compareTo(new BigDecimal("0.01")) > 0) {
                String availText = currentQty.setScale(2, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString();
                String reqText = effectiveConsumed.setScale(2, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString();
                throw new RejectedInputException(
                        String.format(
                                "Yetersiz kaynak ürün stoğu. Mevcut stok: %s m², Stoktan alınmak istenen: %s m².",
                                availText,
                                reqText),
                        "consumedQuantity");
            }
        }
        StockLocation workshopLoc = stockLocationRepository
                .findByLocationTypeAndActiveTrue(StockLocationType.WORKSHOP_STOCK)
                .orElseGet(() -> stockLocationRepository.save(StockLocation.builder()
                        .code("ATLY-MAML-01")
                        .name("Atölye Mamul / Ebatlı Stok Sahası")
                        .businessUnit(BusinessUnit.WORKSHOP)
                        .locationType(StockLocationType.WORKSHOP_STOCK)
                        .active(true)
                        .build()));

        QualityGrade grade = QualityGrade.A;
        if (qualityGradeStr != null && !qualityGradeStr.isBlank()) {
            try {
                grade = QualityGrade.valueOf(qualityGradeStr);
            } catch (Exception ignored) {
                // not a known constant: keep the default
            }
        }
        SurfaceFinish surface = SurfaceFinish.POLISHED;
        if (surfaceFinishStr != null && !surfaceFinishStr.isBlank()) {
            try {
                surface = SurfaceFinish.valueOf(surfaceFinishStr);
            } catch (Exception ignored) {
                // not a known constant: keep the default
            }
        }

        for (int i : validRowIndices) {
            BigDecimal w = null;
            if (widths != null && i < widths.size()) {
                w = widths.get(i);
            }
            BigDecimal l = w;
            if (lengths != null && i < lengths.size() && lengths.get(i) != null) {
                l = lengths.get(i);
            }
            BigDecimal t = new BigDecimal("2.0");
            if (thicknesses != null && i < thicknesses.size() && thicknesses.get(i) != null) {
                t = thicknesses.get(i);
            }
            int count = 1;
            if (pieceCounts != null && i < pieceCounts.size() && pieceCounts.get(i) != null && pieceCounts.get(i) > 0) {
                count = pieceCounts.get(i);
            }
            BigDecimal explicitQty = null;
            if (quantities != null && i < quantities.size()) {
                explicitQty = quantities.get(i);
            }
            BigDecimal qty = resolveWorkshopRowAreaM2(w, l, count, explicitQty);

            String dimLabel;
            if (w != null && l != null) {
                dimLabel = t + "x" + w + "x" + l;
            } else {
                dimLabel = qty.setScale(2, RoundingMode.HALF_UP) + " m²";
            }
            String desc;
            if (descriptions != null
                    && i < descriptions.size()
                    && descriptions.get(i) != null
                    && !descriptions.get(i).isBlank()) {
                desc = descriptions.get(i).trim();
            } else if (defaultDescription != null && !defaultDescription.isBlank()) {
                desc = defaultDescription.trim();
            } else {
                desc = "Atölye Ebatlı " + dimLabel;
            }

            String rowSurfaceStr = surfaceFinishStr;
            if (rowSurfaceFinishes != null
                    && i < rowSurfaceFinishes.size()
                    && rowSurfaceFinishes.get(i) != null
                    && !rowSurfaceFinishes.get(i).isBlank()) {
                rowSurfaceStr = rowSurfaceFinishes.get(i).trim();
            }
            SurfaceFinish rowSurface = surface;
            if (rowSurfaceStr != null && !rowSurfaceStr.isBlank()) {
                try {
                    rowSurface = SurfaceFinish.valueOf(rowSurfaceStr);
                } catch (Exception ignored) {
                    // not a known constant: keep the default
                }
            }

            String rowEdge;
            if (rowEdgeFinishes != null
                    && i < rowEdgeFinishes.size()
                    && rowEdgeFinishes.get(i) != null
                    && !rowEdgeFinishes.get(i).isBlank()) {
                rowEdge = rowEdgeFinishes.get(i).trim();
            } else if (edgeFinish != null && !edgeFinish.isBlank()) {
                rowEdge = edgeFinish.trim();
            } else {
                rowEdge = "DUZ";
            }

            String itemCode = UniqueCodes.yearly("ATL-EBT", stockItemRepository::existsByItemCode);

            String combinedNotes = notes;
            if (sourceSlab != null) {
                String slabInfo = "[Kaynak Plaka: " + sourceSlab.getSlabCode() + "]";
                if (combinedNotes != null && !combinedNotes.isBlank()) {
                    combinedNotes = combinedNotes + " " + slabInfo;
                } else {
                    combinedNotes = slabInfo;
                }
            } else if (sourceStockItem != null) {
                String srcInfo = "[Yeniden Ebatlama - Kaynak Ürün: " + sourceStockItem.getItemCode() + "]";
                if (combinedNotes != null && !combinedNotes.isBlank()) {
                    combinedNotes = combinedNotes + " " + srcInfo;
                } else {
                    combinedNotes = srcInfo;
                }
            }

            StockItem item = StockItem.builder()
                    .itemCode(itemCode)
                    .productType(StockProductType.SIZED)
                    .sourceBlock(sourceBlock)
                    .stoneType(stoneType)
                    .description(desc)
                    .thicknessCm(t)
                    .widthCm(w)
                    .lengthCm(l)
                    .quantity(qty.setScale(2, RoundingMode.HALF_UP))
                    .unit("m2")
                    .pieceCount(count)
                    .actualProducedQuantity(qty.setScale(2, RoundingMode.HALF_UP))
                    .customer(customer)
                    .project(project)
                    .stockLocation(workshopLoc)
                    .qualityGrade(grade)
                    .surfaceFinish(rowSurface)
                    .edgeFinish(rowEdge)
                    .status("AVAILABLE")
                    .productionDate(LocalDate.now())
                    .notes(combinedNotes)
                    .build();

            StockItem saved = stockItemRepository.save(item);
            stockMovementService.recordWorkshopSizedProduction(saved, sourceSlab, sourceStockItem, customer);
            created.add(saved);
        }

        // 2. Kaynak hammadde m² bazlı otomatik stok düşümü + stok hareketi
        if (sourceSlab != null && effectiveConsumed.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentArea = Objects.requireNonNullElse(sourceSlab.getSurfaceAreaM2(), BigDecimal.ZERO);
            BigDecimal remainingArea = currentArea.subtract(effectiveConsumed);
            int currentPieces = sourceSlab.getEffectivePieceCount();
            boolean allPiecesConsumed = consumedPieces != null && consumedPieces >= currentPieces;
            if (allPiecesConsumed || remainingArea.compareTo(new BigDecimal("0.01")) <= 0) {
                sourceSlab.setStatus(SlabStatus.IN_CUTTING);
                sourceSlab.setSurfaceAreaM2(BigDecimal.ZERO);
                sourceSlab.setPieceCount(0);
            } else {
                sourceSlab.setSurfaceAreaM2(remainingArea.setScale(4, RoundingMode.HALF_UP));
                if (consumedPieces != null && consumedPieces > 0) {
                    sourceSlab.setPieceCount(Math.max(1, currentPieces - consumedPieces));
                } else {
                    BigDecimal singleArea = sourceSlab.getSinglePieceAreaM2();
                    if (singleArea.compareTo(BigDecimal.ZERO) > 0 && currentPieces > 1) {
                        int remainingPieces = Math.max(1, Math.min(currentPieces,
                                remainingArea.divide(singleArea, 0, RoundingMode.CEILING).intValue()));
                        sourceSlab.setPieceCount(remainingPieces);
                    }
                }
            }
            slabRepository.save(sourceSlab);
            stockMovementService.recordWorkshopSourceConsumption(
                    sourceSlab,
                    null,
                    effectiveConsumed.setScale(2, RoundingMode.HALF_UP),
                    "Atölye üretimi: "
                            + effectiveConsumed.setScale(2, RoundingMode.HALF_UP)
                            + " m² kaynak plakadan düşüldü (Üretilen: "
                            + plannedProducedM2.setScale(2, RoundingMode.HALF_UP)
                            + " m²)");
        } else if (sourceStockItem != null && effectiveConsumed.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentQty = Objects.requireNonNullElse(sourceStockItem.getQuantity(), BigDecimal.ZERO);
            BigDecimal remainingQty = currentQty.subtract(effectiveConsumed);
            int currentPieces = 1;
            if (sourceStockItem.getPieceCount() != null && sourceStockItem.getPieceCount() > 0) {
                currentPieces = sourceStockItem.getPieceCount();
            }
            boolean allPiecesConsumed = consumedPieces != null && consumedPieces >= currentPieces;
            if (allPiecesConsumed || remainingQty.compareTo(new BigDecimal("0.01")) <= 0) {
                sourceStockItem.setQuantity(BigDecimal.ZERO);
                sourceStockItem.setPieceCount(0);
                sourceStockItem.setStatus("CONSUMED");
            } else {
                sourceStockItem.setQuantity(remainingQty.setScale(2, RoundingMode.HALF_UP));
                if (consumedPieces != null && consumedPieces > 0) {
                    sourceStockItem.setPieceCount(Math.max(1, currentPieces - consumedPieces));
                } else if (currentPieces > 1 && currentQty.compareTo(BigDecimal.ZERO) > 0) {
                    int remainingPieces = Math.max(1, Math.min(currentPieces,
                            remainingQty.multiply(BigDecimal.valueOf(currentPieces))
                                    .divide(currentQty, 0, RoundingMode.CEILING).intValue()));
                    sourceStockItem.setPieceCount(remainingPieces);
                }
            }
            stockItemRepository.save(sourceStockItem);
            stockMovementService.recordWorkshopSourceConsumption(
                    null,
                    sourceStockItem,
                    effectiveConsumed.setScale(2, RoundingMode.HALF_UP),
                    "Atölye üretimi: "
                            + effectiveConsumed.setScale(2, RoundingMode.HALF_UP)
                            + " m² kaynak stoktan düşüldü (Üretilen: "
                            + plannedProducedM2.setScale(2, RoundingMode.HALF_UP)
                            + " m²)");
        }

        // 3. Fire miktarı ve maliyeti
        if (effectiveWaste.compareTo(BigDecimal.ZERO) > 0) {
            StockItem refItem;
            if (!created.isEmpty()) {
                refItem = created.get(0);
            } else {
                refItem = sourceStockItem;
            }
            stockMovementService.recordWorkshopWaste(
                    refItem,
                    project,
                    effectiveWaste,
                    "m2",
                    "Atölyede kesim firesi zayi olarak düşüldü");

            if (project != null) {
                CostCenter cc = costCenterRepository.findFirstByBusinessUnitOrderByCodeAsc(BusinessUnit.SITE)
                        .or(() -> costCenterRepository.findByCode("CC-005")).orElse(null);
                if (cc != null) {
                    BigDecimal unitPrice;
                    if (sourceStockItem != null && sourceStockItem.getUnitPrice() != null) {
                        unitPrice = sourceStockItem.getUnitPrice();
                    } else {
                        unitPrice = new BigDecimal("400.00");
                    }
                    BigDecimal wasteCost = effectiveWaste.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
                    String itemCodeValue;
                    if (refItem != null) {
                        itemCodeValue = refItem.getItemCode();
                    } else {
                        itemCodeValue = "Hammadde";
                    }
                    CostTransaction wasteTx =
                            CostTransaction.builder()
                                    .costCenter(cc)
                                    .project(project)
                                    .constructionSite(project)
                                    .expenseType(ExpenseType.DIRECT_RAW)
                                    .amount(wasteCost)
                                    .businessUnit(BusinessUnit.SITE)
                                    .documentNo("ATL-FIRE-" + LocalDate.now())
                                    .invoiceDate(LocalDate.now())
                                    .entryDate(LocalDate.now())
                                    .expensePeriod(YearMonth.now().toString())
                                    .description(
                                            "Atölye Kesim/Ebatlama Fire Maliyeti ("
                                                    + effectiveWaste
                                                    + " m²): "
                                                    + itemCodeValue)
                                    .build();
                    costTransactionRepository.save(wasteTx);
                    BigDecimal totalCosts = costTransactionRepository.sumByProjectId(project.getId());
                    project.setActualCost(Objects.requireNonNullElse(totalCosts, BigDecimal.ZERO));
                    projectRepository.save(project);
                }
            }
        }

        return created;
    }

    /**
     * Same as {@code produceWorkshopSizedItemsBatch}, copied into a view inside the transaction.
     *
     * @param sourceType see {@code produceWorkshopSizedItemsBatch}
     * @param slabId see {@code produceWorkshopSizedItemsBatch}
     * @param sourceStockItemId see {@code produceWorkshopSizedItemsBatch}
     * @param consumedQuantity see {@code produceWorkshopSizedItemsBatch}
     * @param wasteQuantity see {@code produceWorkshopSizedItemsBatch}
     * @param customerId see {@code produceWorkshopSizedItemsBatch}
     * @param projectId see {@code produceWorkshopSizedItemsBatch}
     * @param defaultDescription see {@code produceWorkshopSizedItemsBatch}
     * @param qualityGradeStr see {@code produceWorkshopSizedItemsBatch}
     * @param surfaceFinishStr see {@code produceWorkshopSizedItemsBatch}
     * @param edgeFinish see {@code produceWorkshopSizedItemsBatch}
     * @param notes see {@code produceWorkshopSizedItemsBatch}
     * @param descriptions see {@code produceWorkshopSizedItemsBatch}
     * @param thicknesses see {@code produceWorkshopSizedItemsBatch}
     * @param widths see {@code produceWorkshopSizedItemsBatch}
     * @param lengths see {@code produceWorkshopSizedItemsBatch}
     * @param pieceCounts see {@code produceWorkshopSizedItemsBatch}
     * @param quantities see {@code produceWorkshopSizedItemsBatch}
     * @param rowSurfaceFinishes see {@code produceWorkshopSizedItemsBatch}
     * @param rowEdgeFinishes see {@code produceWorkshopSizedItemsBatch}
     * @return the view
     */
    @Transactional
    public List<StockItemView> produceWorkshopSizedItemsBatchViews(
            String sourceType, // "SLAB", "SIZED", "NONE"
            Long slabId,
            Long sourceStockItemId,
            BigDecimal consumedQuantity,
            BigDecimal wasteQuantity,
            Long customerId,
            Long projectId,
            String defaultDescription,
            String qualityGradeStr,
            String surfaceFinishStr,
            String edgeFinish,
            String notes,
            List<String> descriptions,
            List<BigDecimal> thicknesses,
            List<BigDecimal> widths,
            List<BigDecimal> lengths,
            List<Integer> pieceCounts,
            List<BigDecimal> quantities,
            List<String> rowSurfaceFinishes,
            List<String> rowEdgeFinishes
    ) {
        return produceWorkshopSizedItemsBatchViews(
                sourceType,
                slabId,
                sourceStockItemId,
                null,
                consumedQuantity,
                wasteQuantity,
                customerId,
                projectId,
                defaultDescription,
                qualityGradeStr,
                surfaceFinishStr,
                edgeFinish,
                notes,
                descriptions,
                thicknesses,
                widths,
                lengths,
                pieceCounts,
                quantities,
                rowSurfaceFinishes,
                rowEdgeFinishes);
    }

    @Transactional
    public List<StockItemView> produceWorkshopSizedItemsBatchViews(
            String sourceType, // "SLAB", "SIZED", "NONE"
            Long slabId,
            Long sourceStockItemId,
            Integer consumedPieces,
            BigDecimal consumedQuantity,
            BigDecimal wasteQuantity,
            Long customerId,
            Long projectId,
            String defaultDescription,
            String qualityGradeStr,
            String surfaceFinishStr,
            String edgeFinish,
            String notes,
            List<String> descriptions,
            List<BigDecimal> thicknesses,
            List<BigDecimal> widths,
            List<BigDecimal> lengths,
            List<Integer> pieceCounts,
            List<BigDecimal> quantities,
            List<String> rowSurfaceFinishes,
            List<String> rowEdgeFinishes
    ) {
        return produceWorkshopSizedItemsBatch(
                        sourceType,
                        slabId,
                        sourceStockItemId,
                        consumedPieces,
                        consumedQuantity,
                        wasteQuantity,
                        customerId,
                        projectId,
                        defaultDescription,
                        qualityGradeStr,
                        surfaceFinishStr,
                        edgeFinish,
                        notes,
                        descriptions,
                        thicknesses,
                        widths,
                        lengths,
                        pieceCounts,
                        quantities,
                        rowSurfaceFinishes,
                        rowEdgeFinishes)
                .stream()
                .map(stockItemMapper::toDto)
                .toList();
    }

    private static void validateConsumedPiecesAvailability(
            Slab sourceSlab,
            StockItem sourceStockItem,
            Integer consumedPieces) {
        if (consumedPieces == null || consumedPieces <= 0) {
            return;
        }
        if (sourceSlab != null) {
            int availablePieces = sourceSlab.getEffectivePieceCount();
            if (consumedPieces > availablePieces) {
                throw new RejectedInputException(
                        String.format(
                                "Yetersiz plaka adedi. Mevcut stok: %d adet, Stoktan alınmak istenen: %d adet.",
                                availablePieces,
                                consumedPieces),
                        "consumedPieces");
            }
        } else if (sourceStockItem != null) {
            int availablePieces = 1;
            if (sourceStockItem.getPieceCount() != null && sourceStockItem.getPieceCount() > 0) {
                availablePieces = sourceStockItem.getPieceCount();
            }
            if (consumedPieces > availablePieces) {
                throw new RejectedInputException(
                        String.format(
                                "Yetersiz ürün adedi. Mevcut stok: %d adet, Stoktan alınmak istenen: %d adet.",
                                availablePieces,
                                consumedPieces),
                        "consumedPieces");
            }
        }
    }

    private static BigDecimal computeConsumedAreaFromPieces(
            Slab sourceSlab,
            StockItem sourceStockItem,
            int consumedPieces) {
        if (sourceSlab != null) {
            int availablePieces = sourceSlab.getEffectivePieceCount();
            BigDecimal availableArea = Objects.requireNonNullElse(sourceSlab.getSurfaceAreaM2(), BigDecimal.ZERO);
            if (consumedPieces >= availablePieces && availableArea.compareTo(BigDecimal.ZERO) > 0) {
                return availableArea.setScale(2, RoundingMode.HALF_UP);
            }
            BigDecimal singleArea = sourceSlab.getSinglePieceAreaM2();
            if (singleArea.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal calc = singleArea.multiply(BigDecimal.valueOf(consumedPieces));
                if (availableArea.compareTo(BigDecimal.ZERO) > 0 && calc.compareTo(availableArea) > 0) {
                    return availableArea.setScale(2, RoundingMode.HALF_UP);
                }
                return calc.setScale(2, RoundingMode.HALF_UP);
            }
            if (availableArea.compareTo(BigDecimal.ZERO) > 0 && availablePieces > 0) {
                return availableArea.multiply(BigDecimal.valueOf(consumedPieces))
                        .divide(BigDecimal.valueOf(availablePieces), 2, RoundingMode.HALF_UP);
            }
        } else if (sourceStockItem != null) {
            int availablePieces = 1;
            if (sourceStockItem.getPieceCount() != null && sourceStockItem.getPieceCount() > 0) {
                availablePieces = sourceStockItem.getPieceCount();
            }
            BigDecimal availableQty = Objects.requireNonNullElse(sourceStockItem.getQuantity(), BigDecimal.ZERO);
            if (consumedPieces >= availablePieces && availableQty.compareTo(BigDecimal.ZERO) > 0) {
                return availableQty.setScale(2, RoundingMode.HALF_UP);
            }
            BigDecimal w = sourceStockItem.getWidthCm();
            BigDecimal l = sourceStockItem.getLengthCm();
            if (w != null && l != null
                    && w.compareTo(BigDecimal.ZERO) > 0
                    && l.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal calc = w.multiply(l)
                        .multiply(BigDecimal.valueOf(consumedPieces))
                        .divide(CM2_PER_M2, 2, RoundingMode.HALF_UP);
                if (availableQty.compareTo(BigDecimal.ZERO) > 0 && calc.compareTo(availableQty) > 0) {
                    return availableQty.setScale(2, RoundingMode.HALF_UP);
                }
                return calc;
            }
            if (availableQty.compareTo(BigDecimal.ZERO) > 0 && availablePieces > 0) {
                return availableQty.multiply(BigDecimal.valueOf(consumedPieces))
                        .divide(BigDecimal.valueOf(availablePieces), 2, RoundingMode.HALF_UP);
            }
        }
        return BigDecimal.ZERO;
    }

    /**
     * Same as {@code operationsFor}, copied into a view inside the transaction.
     *
     * @param cutOrderId see {@code operationsFor}
     * @return the view
     */
    @Transactional(readOnly = true)
    public List<WorkshopOperationView> operationViewsFor(Long cutOrderId) {
        return operationsFor(cutOrderId).stream().map(workshopOperationMapper::toDto).toList();
    }

    /**
     * Same as {@code workshopMachines}, copied into a view inside the transaction.
     *
     * @return the view
     */
    @Transactional(readOnly = true)
    public List<MachineRef> workshopMachineViews() {
        return workshopMachines().stream().map(machineMapper::toDto).toList();
    }

    /**
     * Same as {@code suppliers}, copied into a view inside the transaction.
     *
     * @return the view
     */
    @Transactional(readOnly = true)
    public List<PartyView> supplierViews() {
        return suppliers().stream().map(supplierMapper::toDto).toList();
    }

    private static boolean isSiteCustomer(Customer customer) {
        return customer.getBusinessUnit() == BusinessUnit.SITE
                || customer.getCustomerType() == CustomerType.CONSTRUCTION;
    }

    private static boolean projectBelongsToCustomer(Project project, Customer customer) {
        if (project.getCustomer() != null && project.getCustomer().getId() != null) {
            return project.getCustomer().getId().equals(customer.getId());
        }
        return project.getCustomerName() != null
                && customer.getCompanyName() != null
                && project.getCustomerName().trim().equalsIgnoreCase(customer.getCompanyName().trim());
    }

    private static BigDecimal resolveWorkshopRowAreaM2(
            BigDecimal widthCm, BigDecimal lengthCm, Integer pieceCount, BigDecimal explicitQtyM2) {
        if (explicitQtyM2 != null && explicitQtyM2.compareTo(BigDecimal.ZERO) > 0) {
            return explicitQtyM2.setScale(4, RoundingMode.HALF_UP);
        }
        if (widthCm != null && widthCm.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal length = widthCm;
            if (lengthCm != null && lengthCm.compareTo(BigDecimal.ZERO) > 0) {
                length = lengthCm;
            }
            int count = 1;
            if (pieceCount != null && pieceCount > 0) {
                count = pieceCount;
            }
            return widthCm.multiply(length)
                    .multiply(BigDecimal.valueOf(count))
                    .divide(CM2_PER_M2, 4, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }
}
