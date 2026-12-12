package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.dto.option.PartyOption;
import com.ozerler.marble.dto.view.InvoiceRef;
import com.ozerler.marble.dto.view.InvoiceView;
import com.ozerler.marble.exception.InvoiceNotFoundException;
import com.ozerler.marble.mapper.InvoiceMapper;
import com.ozerler.marble.model.Block;
import com.ozerler.marble.model.BlockLocationMovement;
import com.ozerler.marble.model.CostCenter;
import com.ozerler.marble.model.CostTransaction;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.Invoice;
import com.ozerler.marble.model.InvoiceItem;
import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.StockItem;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.StockMovement;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.enums.BlockMarkStatus;
import com.ozerler.marble.model.enums.BlockStatus;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.ExpenseCategory;
import com.ozerler.marble.model.enums.ExpenseType;
import com.ozerler.marble.model.enums.InvoiceStatus;
import com.ozerler.marble.model.enums.InvoiceType;
import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.QuarryCategory;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.StockLocationType;
import com.ozerler.marble.model.enums.StockMovementType;
import com.ozerler.marble.model.enums.StockProductType;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.repository.BlockCustomerMarkRepository;
import com.ozerler.marble.repository.BlockLocationMovementRepository;
import com.ozerler.marble.repository.BlockRepository;
import com.ozerler.marble.repository.CostCenterRepository;
import com.ozerler.marble.repository.CostTransactionRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.InvoiceRepository;
import com.ozerler.marble.repository.ProjectRepository;
import com.ozerler.marble.repository.SlabRepository;
import com.ozerler.marble.repository.StockItemRepository;
import com.ozerler.marble.repository.StockLocationRepository;
import com.ozerler.marble.repository.StockMovementRepository;
import com.ozerler.marble.repository.SupplierRepository;
import com.ozerler.marble.util.TurkishNumbers;
import com.ozerler.marble.util.UniqueCodes;
import com.ozerler.marble.web.GridColumnFilterContext;
import com.ozerler.marble.web.GridFilterCatalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService extends AbstractService {

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final BlockRepository blockRepository;
    private final StockItemRepository stockItemRepository;
    private final SlabRepository slabRepository;
    private final ProjectRepository projectRepository;
    private final StockLocationRepository stockLocationRepository;
    private final BlockLocationMovementRepository movementRepository;
    private final CostTransactionRepository costTransactionRepository;
    private final CostCenterRepository costCenterRepository;
    private final StockMovementRepository stockMovementRepository;
    private final QuarryInventoryService quarryInventoryService;
    private final FactoryInventoryService factoryInventoryService;
    private final BlockCustomerMarkRepository blockCustomerMarkRepository;
    private final CariTransactionService cariTransactionService;
    private final SupplierCariService supplierCariService;
    private final InvoiceMapper invoiceMapper;

    public record InvoiceItemForm(String productName, String description, BigDecimal quantity, String unit,
                                  BigDecimal unitPrice, Long blockId, Long slabId, Long stockItemId,
                                  BigDecimal widthCm, BigDecimal calculatedM2, BigDecimal wasteQuantity) {
        public InvoiceItemForm(
                String productName,
                String description,
                BigDecimal quantity,
                String unit,
                BigDecimal unitPrice,
                Long blockId,
                Long stockItemId) {
            this(
                    productName,
                    description,
                    quantity,
                    unit,
                    unitPrice,
                    blockId,
                    null,
                    stockItemId,
                    null,
                    null,
                    BigDecimal.ZERO);
        }

        public InvoiceItemForm(
                String productName,
                String description,
                BigDecimal quantity,
                String unit,
                BigDecimal unitPrice,
                Long blockId,
                Long slabId,
                Long stockItemId,
                BigDecimal widthCm,
                BigDecimal calculatedM2) {
            this(
                    productName,
                    description,
                    quantity,
                    unit,
                    unitPrice,
                    blockId,
                    slabId,
                    stockItemId,
                    widthCm,
                    calculatedM2,
                    BigDecimal.ZERO);
        }
    }

    @Transactional
    public Invoice createInvoice(String invoiceNo, LocalDate invoiceDate, LocalDate dueDate,
                                 InvoiceType invoiceType, BusinessUnit department, Long customerId,
                                 Long supplierId, BusinessUnit targetDepartment, Long projectId,
                                 BigDecimal taxRate, Boolean directExpense, InvoiceStatus status,
                                 String partyName, String notes,
                                 List<InvoiceItemForm> itemForms,
                                 QuarryCategory quarryCategory) {

        Objects.requireNonNull(invoiceType, "Fatura tipi seçilmelidir.");
        Objects.requireNonNull(department, "Departman seçilmelidir.");

        String no;
        if (invoiceNo != null && !invoiceNo.isBlank()) {
            no = invoiceNo.trim().toUpperCase();
        } else {
            String yearly;
            if (invoiceType == InvoiceType.PURCHASE) {
                yearly = "ALF";
            } else {
                yearly = "STF";
            }
            no = UniqueCodes.yearly(yearly, invoiceRepository::existsByInvoiceNo);
        }

        Customer customer;
        if (customerId != null) {
            customer = customerRepository.findById(customerId).orElse(null);
        } else {
            customer = null;
        }
        Supplier supplier;
        if (supplierId != null) {
            supplier = supplierRepository.findById(supplierId).orElse(null);
        } else {
            supplier = null;
        }
        Project project;
        if (projectId != null) {
            project = projectRepository.findById(projectId).orElse(null);
        } else {
            project = null;
        }
        validateCustomerProjectSelection(invoiceType, targetDepartment, customer, project);

        String resolvedParty = partyName;
        if (resolvedParty == null || resolvedParty.isBlank()) {
            if (targetDepartment != null) {
                resolvedParty = "Dahili Transfer: " + targetDepartment.getDisplayName();
            } else if (customer != null) {
                resolvedParty = customer.getCompanyName();
            } else if (supplier != null) {
                resolvedParty = supplier.getCompanyName();
            } else {
                resolvedParty = "—";
            }
        }

        BigDecimal effectiveTaxRate;
        if (taxRate != null) {
            effectiveTaxRate = taxRate;
        } else {
            effectiveTaxRate = new BigDecimal("20.00");
        }
        InvoiceStatus effectiveStatus;
        if (status != null) {
            effectiveStatus = status;
        } else {
            effectiveStatus = InvoiceStatus.ISSUED;
        }

        // Kategori çıkarımı (infer category if null for Quarry invoices)
        QuarryCategory resolvedCategory = quarryCategory;
        if (resolvedCategory == null && department == BusinessUnit.QUARRY && itemForms != null) {
            for (InvoiceItemForm f : itemForms) {
                if (f.productName() != null) {
                    String pLower = f.productName().toLowerCase();
                    if (pLower.contains("mazot") || pLower.contains("motorin")) {
                        resolvedCategory = QuarryCategory.MAZOT;
                        break;
                    } else if (pLower.contains("elektrik")) {
                        resolvedCategory = QuarryCategory.ELEKTRIK;
                        break;
                    }
                }
            }
        }

        LocalDate invoiceDateValue;
        if (invoiceDate != null) {
            invoiceDateValue = invoiceDate;
        } else {
            invoiceDateValue = LocalDate.now();
        }
        Invoice invoice = Invoice.builder()
                .invoiceNo(no)
                .invoiceDate(invoiceDateValue)
                .dueDate(dueDate)
                .invoiceType(invoiceType)
                .department(department)
                .quarryCategory(resolvedCategory)
                .targetDepartment(targetDepartment)
                .customer(customer)
                .supplier(supplier)
                .project(project)
                .partyName(resolvedParty)
                .taxRate(effectiveTaxRate)
                .status(effectiveStatus)
                .directExpense(Boolean.TRUE.equals(directExpense))
                .stockProcessed(false)
                .notes(notes)
                .items(new ArrayList<>())
                .build();

        BigDecimal subtotal = BigDecimal.ZERO;

        if (itemForms != null && !itemForms.isEmpty()) {
            for (InvoiceItemForm f : itemForms) {
                if (f.productName() == null || f.productName().isBlank()) {
                    continue;
                }
                BigDecimal qty;
                if (f.quantity() != null) {
                    qty = f.quantity().setScale(2, RoundingMode.HALF_UP);
                } else {
                    qty = BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
                }
                BigDecimal price;
                if (f.unitPrice() != null) {
                    price = f.unitPrice().setScale(2, RoundingMode.HALF_UP);
                } else {
                    price = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                }
                BigDecimal lineTot = qty.multiply(price).setScale(2, RoundingMode.HALF_UP);

                Block block;
                if (f.blockId() != null) {
                    block = blockRepository.findById(f.blockId()).orElse(null);
                } else {
                    block = null;
                }
                Slab slab;
                if (f.slabId() != null) {
                    slab = slabRepository.findById(f.slabId()).orElse(null);
                } else {
                    slab = null;
                }
                StockItem stockItem;
                if (f.stockItemId() != null) {
                    stockItem = stockItemRepository.findById(f.stockItemId()).orElse(null);
                } else {
                    stockItem = null;
                }

                BigDecimal width = f.widthCm();
                if ((width == null || width.compareTo(BigDecimal.ZERO) <= 0)
                        && stockItem != null
                        && stockItem.getWidthCm() != null) {
                    width = stockItem.getWidthCm();
                }
                if ((width == null || width.compareTo(BigDecimal.ZERO) <= 0)
                        && slab != null
                        && slab.getWidthCm() != null) {
                    width = slab.getWidthCm();
                }
                if ((width == null || width.compareTo(BigDecimal.ZERO) <= 0)
                        && block != null
                        && block.getWidthCm() != null) {
                    width = BigDecimal.valueOf(block.getWidthCm());
                }

                BigDecimal calcM2 = f.calculatedM2();
                String unit;
                if (f.unit() != null && !f.unit().isBlank()) {
                    unit = f.unit();
                } else {
                    unit = "m2";
                }
                boolean isRunningMeter = InvoiceItem.isRunningMeterUnit(unit);

                if (isRunningMeter && width != null && width.compareTo(BigDecimal.ZERO) > 0) {
                    calcM2 = qty.multiply(width).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                } else if ("m2".equalsIgnoreCase(unit) || "m²".equalsIgnoreCase(unit)) {
                    calcM2 = qty.setScale(2, RoundingMode.HALF_UP);
                } else if (slab != null
                        && isPieceUnit(unit)
                        && slab.getSinglePieceAreaM2().compareTo(BigDecimal.ZERO) > 0) {
                    calcM2 = slab.getSinglePieceAreaM2().multiply(qty).setScale(2, RoundingMode.HALF_UP);
                } else if (stockItem != null
                        && stockItem.getProductType() == StockProductType.SIZED
                        && isPieceUnit(unit)) {
                    BigDecimal singleSizedArea = resolveSingleSizedPieceAreaM2(stockItem);
                    if (singleSizedArea.compareTo(BigDecimal.ZERO) > 0) {
                        calcM2 = singleSizedArea.multiply(qty).setScale(2, RoundingMode.HALF_UP);
                    } else if (calcM2 != null) {
                        calcM2 = calcM2.setScale(2, RoundingMode.HALF_UP);
                    }
                } else if (calcM2 != null) {
                    calcM2 = calcM2.setScale(2, RoundingMode.HALF_UP);
                }

                BigDecimal wasteQty;
                if (f.wasteQuantity() != null) {
                    wasteQty = f.wasteQuantity().setScale(2, RoundingMode.HALF_UP);
                } else {
                    wasteQty = BigDecimal.ZERO;
                }

                InvoiceItem item = InvoiceItem.builder()
                        .invoice(invoice)
                        .productName(f.productName().trim())
                        .description(f.description())
                        .quantity(qty)
                        .unit(unit)
                        .widthCm(width)
                        .calculatedM2(calcM2)
                        .wasteQuantity(wasteQty)
                        .unitPrice(price)
                        .lineTotal(lineTot)
                        .block(block)
                        .slab(slab)
                        .stockItem(stockItem)
                        .build();

                invoice.getItems().add(item);
                subtotal = subtotal.add(lineTot);
            }
        }

        invoice.setSubtotalAmount(subtotal);
        if (effectiveTaxRate != null && effectiveTaxRate.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal taxAmount =
                    subtotal.multiply(effectiveTaxRate)
                            .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            invoice.setTaxAmount(taxAmount);
            invoice.setTotalAmount(subtotal.add(taxAmount));
        } else {
            invoice.setTaxAmount(BigDecimal.ZERO);
            invoice.setTotalAmount(subtotal);
        }

        Invoice saved = invoiceRepository.save(invoice);

        // Taslak ise stoktan düşme (Madde 10: Fatura taslak durumundayken stok değişmemeli)
        if (effectiveStatus == InvoiceStatus.ISSUED) {
            processStockForInvoice(saved);
            saved.setStockProcessed(true);
            saved = invoiceRepository.save(saved);
        }

        if (saved.getCustomer() != null && saved.getStatus() != InvoiceStatus.CANCELLED) {
            cariTransactionService.syncInvoice(saved);
        }
        if (saved.getSupplier() != null && saved.getStatus() != InvoiceStatus.CANCELLED) {
            supplierCariService.syncPurchaseInvoice(saved);
        }

        return saved;
    }

    @Transactional
    public Invoice createInvoice(String invoiceNo, LocalDate invoiceDate, LocalDate dueDate,
                                 InvoiceType invoiceType, BusinessUnit department, Long customerId,
                                 Long supplierId, BusinessUnit targetDepartment, Long projectId,
                                 BigDecimal taxRate, Boolean directExpense, InvoiceStatus status,
                                 String partyName, String notes,
                                 List<InvoiceItemForm> itemForms) {
        return createInvoice(
                invoiceNo,
                invoiceDate,
                dueDate,
                invoiceType,
                department,
                customerId,
                supplierId,
                targetDepartment,
                projectId,
                taxRate,
                directExpense,
                status,
                partyName,
                notes,
                itemForms,
                null);
    }

    @Transactional
    public Invoice createInvoice(String invoiceNo, LocalDate invoiceDate, LocalDate dueDate,
                                 InvoiceType invoiceType, BusinessUnit department, Long customerId,
                                 Long supplierId, BusinessUnit targetDepartment, Long projectId,
                                 BigDecimal taxRate, Boolean directExpense, String partyName, String notes,
                                 List<InvoiceItemForm> itemForms) {
        return createInvoice(
                invoiceNo,
                invoiceDate,
                dueDate,
                invoiceType,
                department,
                customerId,
                supplierId,
                targetDepartment,
                projectId,
                taxRate,
                directExpense,
                InvoiceStatus.ISSUED,
                partyName,
                notes,
                itemForms,
                null);
    }

    /**
     * Faturayı kesinleştirir ve stok düşümünü/girişini gerçekleştirir (Madde 10 & 11).
     * Zaten işlenmiş bir fatura tekrar işlenmez (Madde 12 & 25 çift işleme koruması).
     */
    @Transactional
    public Invoice finalizeInvoice(Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura bulunamadı: " + invoiceId));

        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new IllegalStateException("İptal edilmiş bir fatura kesinleştirilemez.");
        }

        if (Boolean.TRUE.equals(invoice.getStockProcessed())) {
            log.warn("Fatura {} zaten stok düşümü yapılmış. Çift işlem engellendi.", invoice.getInvoiceNo());
            return invoice;
        }

        processStockForInvoice(invoice);
        invoice.setStatus(InvoiceStatus.ISSUED);
        invoice.setStockProcessed(true);
        Invoice saved = invoiceRepository.save(invoice);
        if (saved.getCustomer() != null) {
            cariTransactionService.syncInvoice(saved);
        }
        if (saved.getSupplier() != null) {
            supplierCariService.syncPurchaseInvoice(saved);
        }
        return saved;
    }

    private record StockDemand(BigDecimal deduction, BigDecimal wasteQty) {
    }

    private StockDemand stockDemand(InvoiceItem item, StockItem st) {
        BigDecimal deduction = getEffectiveStockQuantity(item, st);
        if (deduction == null || deduction.compareTo(BigDecimal.ZERO) <= 0) {
            deduction = BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal wasteQty;
        if (item.getWasteQuantity() != null && item.getWasteQuantity().compareTo(BigDecimal.ZERO) > 0) {
            wasteQty = item.getWasteQuantity().setScale(2, RoundingMode.HALF_UP);
        } else {
            wasteQty = BigDecimal.ZERO;
        }
        return new StockDemand(deduction, wasteQty);
    }

    private boolean isFuelPurchase(Invoice saved, InvoiceItem item) {
        String pName;
        if (item.getProductName() != null) {
            pName = item.getProductName().toLowerCase();
        } else {
            pName = "";
        }
        String unit;
        if (item.getUnit() != null) {
            unit = item.getUnit().toLowerCase();
        } else {
            unit = "";
        }
        return (saved.getQuarryCategory() == QuarryCategory.MAZOT)
                || (item.getStockItem() != null && (item.getStockItem().getQuarryCategory() == QuarryCategory.MAZOT
                    || item.getStockItem().getProductType() == StockProductType.FUEL))
                || pName.contains("mazot") || pName.contains("dizel") || pName.contains("diesel")
                || unit.contains("lt") || unit.contains("litre");
    }

    private BigDecimal getEffectiveStockQuantity(InvoiceItem item, StockItem st) {
        if (item == null) {
            return BigDecimal.ZERO;
        }
        if (item.getCalculatedM2() != null && item.getCalculatedM2().compareTo(BigDecimal.ZERO) > 0) {
            return item.getCalculatedM2().setScale(2, RoundingMode.HALF_UP);
        }
        if (item.isRunningMeter()) {
            BigDecimal w;
            if (item.getWidthCm() != null && item.getWidthCm().compareTo(BigDecimal.ZERO) > 0) {
                w = item.getWidthCm();
            } else {
                if (st != null) {
                    w = st.getWidthCm();
                } else {
                    w = null;
                }
            }
            if (w != null && w.compareTo(BigDecimal.ZERO) > 0 && item.getQuantity() != null) {
                return item.getQuantity().multiply(w).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            }
        }
        if (item.getQuantity() != null) {
            return item.getQuantity().setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Fatura kesinleştiğinde stok hareketlerini ve kontrollerini icra eder.
     * Yetersiz stok varsa kesinleşme iptal edilir ve stok eksiye düşürülmez (Madde 11).
     */
    private void processStockForInvoice(Invoice saved) {
        InvoiceType invoiceType = saved.getInvoiceType();
        BusinessUnit department = saved.getDepartment();
        BusinessUnit targetDepartment = saved.getTargetDepartment();
        Customer customer = saved.getCustomer();
        Project project = saved.getProject();
        BigDecimal subtotal;
        if (saved.getSubtotalAmount() != null) {
            subtotal = saved.getSubtotalAmount();
        } else {
            subtotal = BigDecimal.ZERO;
        }
        Boolean directExpense = saved.getDirectExpense();

        // 1. ÖNCE STOK KONTROLÜ (Pre-check) - Yetersiz stok varsa hiçbir işlem yapma (Madde 11)
        if (invoiceType == InvoiceType.SALES) {
            for (InvoiceItem item : saved.getItems()) {
                if (item.getBlock() != null) {
                    Block b = item.getBlock();
                    if (b.getStatus() == BlockStatus.SOLD) {
                        throw new IllegalArgumentException(
                                "Hata: "
                                        + b.getBlockCode()
                                        + " kodlu blok zaten satılmış veya stokta bulunmuyor.");
                    }
                }
                if (item.getSlab() != null) {
                    Slab s = item.getSlab();
                    List<Slab> slabGroup = resolveMatchingSlabsForInvoice(s, department);
                    if (slabGroup.isEmpty()) {
                        if (s.getStatus() == SlabStatus.SOLD) {
                            throw new IllegalArgumentException(
                                    "Hata: " + s.getSlabCode() + " kodlu plaka zaten satılmış.");
                        }
                        throw new IllegalArgumentException(
                                "Hata: " + s.getSlabCode() + " kodlu plaka stokta bulunmuyor.");
                    }
                    int availablePieces = slabGroup.stream().mapToInt(sl -> sl.getEffectivePieceCount()).sum();
                    BigDecimal availableArea = slabGroup.stream()
                            .map(sl -> Objects.requireNonNullElse(sl.getSurfaceAreaM2(), BigDecimal.ZERO))
                            .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
                    if (isPieceUnit(item.getUnit())) {
                        int requestedPieces = 1;
                        if (item.getQuantity() != null) {
                            requestedPieces = item.getQuantity().setScale(0, RoundingMode.HALF_UP).intValue();
                        }
                        if (requestedPieces <= 0) {
                            throw new IllegalArgumentException("Plaka satış/sevk adedi en az 1 olmalıdır.");
                        }
                        if (availablePieces < requestedPieces) {
                            throw new IllegalArgumentException(String.format(
                                    "Yetersiz plaka stoğu. Mevcut: %d adet, İstenen: %d adet.",
                                    availablePieces, requestedPieces));
                        }
                    } else {
                        BigDecimal requestedM2 = getEffectiveStockQuantity(item, null);
                        BigDecimal wasteQty = BigDecimal.ZERO;
                        if (item.getWasteQuantity() != null
                                && item.getWasteQuantity().compareTo(BigDecimal.ZERO) > 0) {
                            wasteQty = item.getWasteQuantity();
                        }
                        BigDecimal totalNeededM2 = requestedM2.add(wasteQty);
                        if (totalNeededM2.subtract(availableArea).compareTo(new BigDecimal("0.01")) > 0) {
                            String availText = availableArea.setScale(2, RoundingMode.HALF_UP)
                                    .stripTrailingZeros().toPlainString();
                            String reqText = totalNeededM2.setScale(2, RoundingMode.HALF_UP)
                                    .stripTrailingZeros().toPlainString();
                            throw new IllegalArgumentException(String.format(
                                    "Yetersiz plaka stoğu. Mevcut: %s m², İstenen: %s m².",
                                    availText, reqText));
                        }
                    }
                }
                if (item.getStockItem() != null) {
                    StockItem st = item.getStockItem();
                    StockDemand demand = stockDemand(item, st);
                    BigDecimal deduction = demand.deduction();
                    BigDecimal wasteQty = demand.wasteQty();
                    BigDecimal totalNeeded = deduction.add(wasteQty);

                    BigDecimal currentQty;
                    if (st.getQuantity() != null) {
                        currentQty = st.getQuantity().setScale(2, RoundingMode.HALF_UP);
                    } else {
                        currentQty = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    }
                    if (currentQty.compareTo(totalNeeded) < 0
                            && totalNeeded.subtract(currentQty).compareTo(new BigDecimal("0.01")) > 0) {
                        throw new IllegalArgumentException(String.format(
                                    "Yetersiz stok. Mevcut stok: %s %s (İstenen Satış: %s, Fire: %s).",
                                    TurkishNumbers.quantity(currentQty),
                                    Objects.requireNonNullElse(st.getUnit(), "adet"),
                                    TurkishNumbers.quantity(deduction),
                                    TurkishNumbers.quantity(wasteQty)
                            ));
                    }
                }
            }
        }

        // 2. STOK HAREKETLERİ VE TRANSFERLERİN İCRASI
        if (invoiceType == InvoiceType.SALES) {
            for (InvoiceItem item : saved.getItems()) {
                if (targetDepartment != null) {
                    // Dahili departman transferi
                    if (item.getBlock() != null) {
                        Block b = item.getBlock();
                        StockLocation prevLoc = b.getCurrentLocation();
                        if (targetDepartment == BusinessUnit.FACTORY) {
                            // Ocaktan Fabrikaya sevkiyat: blok ocak stoğundan düşer, Yolda (IN_TRANSIT) olur.
                            b.setStatus(BlockStatus.IN_TRANSIT);
                            b.setCurrentLocation(null);
                            recordBlockMovement(
                                    b,
                                    prevLoc,
                                    null,
                                    "Dahili Transfer Faturası ("
                                            + saved.getInvoiceNo()
                                            + ") ile Fabrikaya sevk edildi (Yolda)");
                        } else if (targetDepartment == BusinessUnit.WORKSHOP) {
                            b.setStatus(BlockStatus.AT_FACTORY);
                            StockLocation wsYard =
                                    StockLocations.require(
                                            stockLocationRepository,
                                            StockLocationType.WORKSHOP_STOCK);
                            recordBlockMovement(
                                    b,
                                    prevLoc,
                                    wsYard,
                                    "Dahili Transfer Faturası ("
                                            + saved.getInvoiceNo()
                                            + ") ile Atölyeye sevk edildi");
                            b.setCurrentLocation(wsYard);
                        } else if (targetDepartment == BusinessUnit.SITE) {
                            b.setStatus(BlockStatus.AT_FACTORY);
                            StockLocation siteYard =
                                    StockLocations.require(
                                            stockLocationRepository, StockLocationType.SITE_STOCK);
                            recordBlockMovement(
                                    b,
                                    prevLoc,
                                    siteYard,
                                    "Dahili Transfer Faturası ("
                                            + saved.getInvoiceNo()
                                            + ") ile Şantiyeye sevk edildi");
                            b.setCurrentLocation(siteYard);
                        }
                        blockRepository.save(b);

                        String movCode = UniqueCodes.yearly("MOV-TRF", stockMovementRepository::existsByMovementCode);
                        stockMovementRepository.save(StockMovement.builder()
                                .movementCode(movCode)
                                .movementDate(LocalDateTime.now())
                                .movementType(StockMovementType.TRANSFER)
                                .sourceDepartment(department)
                                .targetDepartment(targetDepartment)
                                .fromLocation(prevLoc)
                                .block(b)
                                .itemDescription("Dahili Sevk: " + b.getBlockCode())
                                .quantity(BigDecimal.ONE)
                                .quantityUnit("adet")
                                .tonnage(b.getEffectiveTonnage())
                                .invoice(saved)
                                .notes("Dahili Transfer Faturası: " + saved.getInvoiceNo())
                                .build());
                    }
                    if (item.getSlab() != null) {
                        Slab s = item.getSlab();
                        List<Slab> slabGroup = resolveMatchingSlabsForInvoice(s, department);
                        SlabDeductionPlan plan = computeSlabDeductionPlan(item, s, slabGroup);
                        deductFromInvoiceSlabGroup(
                                slabGroup, plan.pieces(), plan.areaM2(), SlabStatus.IN_CUTTING, null);

                        if (targetDepartment == BusinessUnit.WORKSHOP) {
                            StockLocation wsYard = stockLocationRepository
                                    .findByLocationTypeAndActiveTrue(StockLocationType.WORKSHOP_STOCK)
                                    .orElse(null);
                            Slab targetSlab = addOrMergeTransferredSlab(
                                    s, wsYard, plan.pieces(), plan.areaM2(), SlabStatus.AVAILABLE, s.getCustomer());
                            String movCode = UniqueCodes.yearly(
                                    "MOV-TRF", stockMovementRepository::existsByMovementCode);
                            BigDecimal planM2 = plan.areaM2().setScale(2, RoundingMode.HALF_UP);
                            stockMovementRepository.save(StockMovement.builder()
                                    .movementCode(movCode)
                                    .movementDate(LocalDateTime.now())
                                    .movementType(StockMovementType.TRANSFER)
                                    .sourceDepartment(department)
                                    .targetDepartment(targetDepartment)
                                    .fromLocation(s.getStockLocation())
                                    .toLocation(wsYard)
                                    .slab(targetSlab)
                                    .itemDescription(
                                            "Atölyeye Plaka Sevki: "
                                                    + s.getEffectiveStoneType()
                                                    + " (" + plan.pieces() + " adet)")
                                    .quantity(planM2)
                                    .quantityUnit("m2")
                                    .invoice(saved)
                                    .notes(
                                            "Dahili Transfer Faturası: " + saved.getInvoiceNo()
                                                    + " (" + plan.pieces() + " adet / " + planM2 + " m²)")
                                    .build());
                        } else if (targetDepartment == BusinessUnit.SITE) {
                            StockLocation siteYard = stockLocationRepository
                                    .findByLocationTypeAndActiveTrue(StockLocationType.SITE_STOCK)
                                    .orElse(null);
                            Customer siteCustomer = s.getCustomer();
                            if (project != null && project.getCustomer() != null) {
                                siteCustomer = project.getCustomer();
                            }
                            Slab targetSlab = addOrMergeTransferredSlab(
                                    s, siteYard, plan.pieces(), plan.areaM2(), SlabStatus.RESERVED, siteCustomer);
                            String movCode = UniqueCodes.yearly(
                                    "MOV-TRF", stockMovementRepository::existsByMovementCode);
                            BigDecimal planM2 = plan.areaM2().setScale(2, RoundingMode.HALF_UP);
                            stockMovementRepository.save(StockMovement.builder()
                                    .movementCode(movCode)
                                    .movementDate(LocalDateTime.now())
                                    .movementType(StockMovementType.TRANSFER)
                                    .sourceDepartment(department)
                                    .targetDepartment(targetDepartment)
                                    .fromLocation(s.getStockLocation())
                                    .toLocation(siteYard)
                                    .slab(targetSlab)
                                    .itemDescription(
                                            "Şantiyeye Plaka Sevki: "
                                                    + s.getEffectiveStoneType()
                                                    + " (" + plan.pieces() + " adet)")
                                    .quantity(planM2)
                                    .quantityUnit("m2")
                                    .invoice(saved)
                                    .notes(
                                            "Dahili Transfer Faturası: " + saved.getInvoiceNo()
                                                    + " (" + plan.pieces() + " adet / " + planM2 + " m²)")
                                    .build());
                        }
                    }
                    if (item.getStockItem() != null) {
                        StockItem st = item.getStockItem();
                        StockLocation targetLoc = null;
                        if (targetDepartment == BusinessUnit.WORKSHOP) {
                            targetLoc = StockLocations.require(
                                    stockLocationRepository, StockLocationType.WORKSHOP_STOCK);
                        } else if (targetDepartment == BusinessUnit.SITE) {
                            targetLoc = StockLocations.require(
                                    stockLocationRepository, StockLocationType.SITE_STOCK);
                        }
                        if (targetLoc != null) {
                            BigDecimal transferQty = getEffectiveStockQuantity(item, st);
                            BigDecimal currentQty = Objects.requireNonNullElse(st.getQuantity(), BigDecimal.ZERO);
                            boolean isPartial = transferQty != null
                                    && transferQty.compareTo(BigDecimal.ZERO) > 0
                                    && currentQty.subtract(transferQty).compareTo(new BigDecimal("0.01")) > 0;
                            if (isPartial) {
                                int currentPieces = 1;
                                if (st.getPieceCount() != null && st.getPieceCount() > 0) {
                                    currentPieces = st.getPieceCount();
                                }
                                int transferPieces = 1;
                                if (currentQty.compareTo(BigDecimal.ZERO) > 0) {
                                    int computed = transferQty.multiply(BigDecimal.valueOf(currentPieces))
                                            .divide(currentQty, 0, RoundingMode.HALF_UP).intValue();
                                    transferPieces = Math.max(1, Math.min(currentPieces, computed));
                                }
                                st.setQuantity(currentQty.subtract(transferQty).setScale(2, RoundingMode.HALF_UP));
                                st.setPieceCount(Math.max(1, currentPieces - transferPieces));
                                stockItemRepository.save(st);

                                String trfPrefix;
                                if (targetDepartment == BusinessUnit.WORKSHOP) {
                                    trfPrefix = "ATL-TRF";
                                } else {
                                    trfPrefix = "SNT-TRF";
                                }
                                Customer trfCustomer = st.getCustomer();
                                if (targetDepartment == BusinessUnit.SITE
                                        && project != null
                                        && project.getCustomer() != null) {
                                    trfCustomer = project.getCustomer();
                                }
                                Project trfProject = st.getProject();
                                if (targetDepartment == BusinessUnit.SITE) {
                                    trfProject = project;
                                }
                                StockItem transferred = StockItem.builder()
                                        .itemCode(UniqueCodes.yearly(trfPrefix, stockItemRepository::existsByItemCode))
                                        .productType(st.getProductType())
                                        .sourceBlock(st.getSourceBlock())
                                        .stoneType(st.getStoneType())
                                        .description(st.getDescription())
                                        .thicknessCm(st.getThicknessCm())
                                        .widthCm(st.getWidthCm())
                                        .lengthCm(st.getLengthCm())
                                        .quantity(transferQty.setScale(2, RoundingMode.HALF_UP))
                                        .unit(st.getUnit())
                                        .pieceCount(transferPieces)
                                        .actualProducedQuantity(transferQty.setScale(2, RoundingMode.HALF_UP))
                                        .unitPrice(st.getUnitPrice())
                                        .customer(trfCustomer)
                                        .project(trfProject)
                                        .stockLocation(targetLoc)
                                        .qualityGrade(st.getQualityGrade())
                                        .surfaceFinish(st.getSurfaceFinish())
                                        .edgeFinish(st.getEdgeFinish())
                                        .status("AVAILABLE")
                                        .productionDate(LocalDate.now())
                                        .notes(
                                                "Dahili Transfer Faturası ("
                                                        + saved.getInvoiceNo()
                                                        + ") - Kaynak: "
                                                        + st.getItemCode())
                                        .build();
                                stockItemRepository.save(transferred);
                            } else {
                                st.setStockLocation(targetLoc);
                                if (targetDepartment == BusinessUnit.SITE && project != null) {
                                    st.setProject(project);
                                    if (project.getCustomer() != null) {
                                        st.setCustomer(project.getCustomer());
                                    }
                                }
                                stockItemRepository.save(st);
                            }
                        }
                    }
                } else {
                    // Dış Müşteriye Satış: Stoktan düş
                    if (item.getBlock() != null) {
                        Block b = item.getBlock();
                        StockLocation prevLoc = b.getCurrentLocation();
                        b.setStatus(BlockStatus.SOLD);
                        if (customer != null) {
                            b.setSoldCustomer(customer);
                        }
                        recordBlockMovement(
                                b,
                                prevLoc,
                                null,
                                "Satış Faturası (" + saved.getInvoiceNo() + ") ile satıldı");
                        blockRepository.save(b);

                        blockCustomerMarkRepository
                                .findFirstByBlockIdAndStatus(b.getId(), BlockMarkStatus.ACTIVE)
                                .ifPresent(
                                        m -> {
                                            m.setStatus(BlockMarkStatus.CONVERTED_TO_SALE);
                                            blockCustomerMarkRepository.save(m);
                                        });

                        String movCode = UniqueCodes.yearly("MOV-SLS", stockMovementRepository::existsByMovementCode);
                        stockMovementRepository.save(StockMovement.builder()
                                .movementCode(movCode)
                                .movementDate(LocalDateTime.now())
                                .movementType(StockMovementType.OUTGOING)
                                .sourceDepartment(department)
                                .fromLocation(prevLoc)
                                .block(b)
                                .customer(customer)
                                .itemDescription("Blok Satışı: " + b.getBlockCode())
                                .quantity(BigDecimal.ONE)
                                .quantityUnit("adet")
                                .tonnage(b.getEffectiveTonnage())
                                .invoice(saved)
                                .notes("Satış Faturası: " + saved.getInvoiceNo() + ", Alıcı: " + saved.getPartyName())
                                .build());
                    }
                    if (item.getSlab() != null) {
                        Slab s = item.getSlab();
                        List<Slab> slabGroup = resolveMatchingSlabsForInvoice(s, department);
                        SlabDeductionPlan plan = computeSlabDeductionPlan(item, s, slabGroup);
                        deductFromInvoiceSlabGroup(slabGroup, plan.pieces(), plan.areaM2(), SlabStatus.SOLD, customer);

                        BigDecimal planM2 = plan.areaM2().setScale(2, RoundingMode.HALF_UP);
                        String movCode = UniqueCodes.yearly("MOV-SLS", stockMovementRepository::existsByMovementCode);
                        stockMovementRepository.save(StockMovement.builder()
                                .movementCode(movCode)
                                .movementDate(LocalDateTime.now())
                                .movementType(StockMovementType.OUTGOING)
                                .sourceDepartment(department)
                                .fromLocation(s.getStockLocation())
                                .slab(s)
                                .customer(customer)
                                .itemDescription(
                                        "Plaka Satışı: " + s.getEffectiveStoneType() + " (" + plan.pieces() + " adet)")
                                .quantity(planM2)
                                .quantityUnit("m2")
                                .invoice(saved)
                                .notes(
                                        "Satış Faturası: " + saved.getInvoiceNo()
                                                + ", Alıcı: " + saved.getPartyName()
                                                + " (" + plan.pieces() + " adet / " + planM2 + " m²)")
                                .build());
                    }
                    if (item.getStockItem() != null) {
                        StockItem st = item.getStockItem();
                        StockDemand demand = stockDemand(item, st);
                        BigDecimal deduction = demand.deduction();
                        BigDecimal wasteQty = demand.wasteQty();
                        BigDecimal totalDeduction = deduction.add(wasteQty).setScale(2, RoundingMode.HALF_UP);

                        BigDecimal currentQty;
                        if (st.getQuantity() != null) {
                            currentQty = st.getQuantity().setScale(2, RoundingMode.HALF_UP);
                        } else {
                            currentQty = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                        }
                        if (totalDeduction.compareTo(currentQty) > 0
                                && totalDeduction
                                                .subtract(currentQty)
                                                .compareTo(new BigDecimal("0.01"))
                                        <= 0) {
                            totalDeduction = currentQty;
                        }
                        BigDecimal newQty = currentQty.subtract(totalDeduction).setScale(2, RoundingMode.HALF_UP);
                        if (newQty.compareTo(BigDecimal.ZERO) <= 0) {
                            newQty = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                            st.setStatus("SOLD");
                            if (st.getProductType() == StockProductType.SIZED) {
                                st.setPieceCount(0);
                            }
                        } else if (st.getProductType() == StockProductType.SIZED
                                && st.getPieceCount() != null && st.getPieceCount() > 0
                                && currentQty.compareTo(BigDecimal.ZERO) > 0) {
                            int remainingPieces = Math.max(1,
                                    newQty.multiply(BigDecimal.valueOf(st.getPieceCount()))
                                            .divide(currentQty, 0, RoundingMode.HALF_UP).intValue());
                            st.setPieceCount(Math.min(st.getPieceCount(), remainingPieces));
                        }
                        st.setQuantity(newQty);
                        stockItemRepository.save(st);

                        String movCode = UniqueCodes.yearly("MOV-SLS", stockMovementRepository::existsByMovementCode);
                        String description;
                        if (st.getDescription() != null) {
                            description = st.getDescription();
                        } else {
                            description = st.getItemCode();
                        }
                        String value;
                        if (wasteQty.compareTo(BigDecimal.ZERO) > 0) {
                            value = " (Fire: " + wasteQty + ")";
                        } else {
                            value = "";
                        }
                        String movementUnit;
                        if (st.getProductType() == StockProductType.SIZED) {
                            movementUnit = "m2";
                        } else {
                            movementUnit = Objects.requireNonNullElse(st.getUnit(), "adet");
                        }
                        stockMovementRepository.save(
                                StockMovement.builder()
                                        .movementCode(movCode)
                                        .movementDate(LocalDateTime.now())
                                        .movementType(StockMovementType.OUTGOING)
                                        .sourceDepartment(department)
                                        .fromLocation(st.getStockLocation())
                                        .stockItem(st)
                                        .customer(customer)
                                        .itemDescription("Fatura Satışı: " + description)
                                        .quantity(deduction)
                                        .quantityUnit(movementUnit)
                                        .invoice(saved)
                                        .notes(
                                                "Fatura no: "
                                                        + saved.getInvoiceNo()
                                                        + ", Alıcı: "
                                                        + saved.getPartyName()
                                                        + value)
                                        .build());

                        if (wasteQty.compareTo(BigDecimal.ZERO) > 0) {
                            String scrapMovCode =
                                    UniqueCodes.yearly(
                                            "MOV-SCR",
                                            stockMovementRepository::existsByMovementCode);
                            String descriptionValue;
                            if (st.getDescription() != null) {
                                descriptionValue = st.getDescription();
                            } else {
                                descriptionValue = st.getItemCode();
                            }
                            stockMovementRepository.save(StockMovement.builder()
                                    .movementCode(scrapMovCode)
                                    .movementDate(LocalDateTime.now())
                                    .movementType(StockMovementType.SCRAP)
                                    .sourceDepartment(department)
                                    .fromLocation(st.getStockLocation())
                                    .stockItem(st)
                                    .customer(customer)
                                    .itemDescription("Fatura Fire Düşümü: " + descriptionValue)
                                    .quantity(wasteQty)
                                    .quantityUnit(Objects.requireNonNullElse(st.getUnit(), "adet"))
                                    .invoice(saved)
                                    .notes("Fatura no: " + saved.getInvoiceNo() + " kapsamında oluşan fire miktarı")
                                    .build());

                            BigDecimal unitCost;
                            if (st.getUnitPrice() != null && st.getUnitPrice().compareTo(BigDecimal.ZERO) > 0) {
                                unitCost = st.getUnitPrice();
                            } else {
                                if (item.getUnitPrice() != null) {
                                    unitCost = item.getUnitPrice();
                                } else {
                                    unitCost = BigDecimal.ZERO;
                                }
                            }
                            BigDecimal wasteCost = wasteQty.multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
                            if (wasteCost.compareTo(BigDecimal.ZERO) > 0) {
                                CostCenter wasteCc;
                                if (project != null) {
                                    wasteCc =
                                            costCenterRepository
                                                    .findFirstByBusinessUnitOrderByCodeAsc(
                                                            BusinessUnit.SITE)
                                                    .or(
                                                            () ->
                                                                    costCenterRepository.findByCode(
                                                                            "CC-005"))
                                                    .orElse(null);
                                } else {
                                    wasteCc =
                                            costCenterRepository
                                                    .findFirstByBusinessUnitOrderByCodeAsc(
                                                            department)
                                                    .orElse(null);
                                }
                                if (wasteCc != null) {
                                    BusinessUnit businessUnit;
                                    if (project != null) {
                                        businessUnit = BusinessUnit.SITE;
                                    } else {
                                        businessUnit = department;
                                    }
                                    String descriptionValue2;
                                    if (st.getDescription() != null) {
                                        descriptionValue2 = st.getDescription();
                                    } else {
                                        descriptionValue2 = st.getItemCode();
                                    }
                                    CostTransaction wasteTx =
                                            CostTransaction.builder()
                                                    .costCenter(wasteCc)
                                                    .project(project)
                                                    .constructionSite(project)
                                                    .expenseType(ExpenseType.DIRECT_RAW)
                                                    .expenseCategory(ExpenseCategory.MATERIAL)
                                                    .amount(wasteCost)
                                                    .businessUnit(businessUnit)
                                                    .documentNo(saved.getInvoiceNo())
                                                    .invoiceDate(saved.getInvoiceDate())
                                                    .entryDate(LocalDate.now())
                                                    .expensePeriod(
                                                            YearMonth.from(saved.getInvoiceDate())
                                                                    .toString())
                                                    .description(
                                                            "Fatura Fire Maliyeti ("
                                                                    + saved.getInvoiceNo()
                                                                    + "): "
                                                                    + descriptionValue2
                                                                    + " ("
                                                                    + wasteQty
                                                                    + " "
                                                                    + Objects.requireNonNullElse(
                                                                            st.getUnit(), "m2")
                                                                    + ")")
                                                    .build();
                                    costTransactionRepository.save(wasteTx);
                                    if (project != null) {
                                        BigDecimal totalCosts =
                                                costTransactionRepository.sumByProjectId(
                                                        project.getId());
                                        project.setActualCost(Objects.requireNonNullElse(totalCosts, BigDecimal.ZERO));
                                        projectRepository.save(project);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dahili Transfer Faturası: Hedef birime (Fabrika, Şantiye vb.) hammadde gideri/maliyeti olarak yansıt
            if (targetDepartment != null && subtotal.compareTo(BigDecimal.ZERO) > 0) {
                CostCenter targetCc =
                        costCenterRepository
                                .findFirstByBusinessUnitOrderByCodeAsc(targetDepartment)
                                .or(
                                        () ->
                                                BoundedReads.all(costCenterRepository).stream()
                                                        .filter(
                                                                c ->
                                                                        targetDepartment.equals(
                                                                                c
                                                                                        .getBusinessUnit()))
                                                        .findFirst())
                                .or(() -> costCenterRepository.findByCode("CC-001"))
                                .or(
                                        () ->
                                                BoundedReads.all(costCenterRepository).stream()
                                                        .findFirst())
                                .orElse(null);
                if (targetCc != null) {
                    String valueValue;
                    if (project != null) {
                        valueValue = " / " + project.getName();
                    } else {
                        valueValue = "";
                    }
                    CostTransaction tx =
                            CostTransaction.builder()
                                    .costCenter(targetCc)
                                    .project(project)
                                    .constructionSite(project)
                                    .expenseType(ExpenseType.DIRECT_RAW)
                                    .expenseCategory(ExpenseCategory.MATERIAL)
                                    .amount(subtotal)
                                    .businessUnit(targetDepartment)
                                    .documentNo(saved.getInvoiceNo())
                                    .invoiceDate(saved.getInvoiceDate())
                                    .entryDate(LocalDate.now())
                                    .expensePeriod(
                                            YearMonth.from(saved.getInvoiceDate()).toString())
                                    .description(
                                            "Dahili Transfer Faturası ("
                                                    + department.getDisplayName()
                                                    + " -> "
                                                    + targetDepartment.getDisplayName()
                                                    + valueValue
                                                    + "): Hammadde Maliyeti — "
                                                    + saved.getInvoiceNo())
                                    .build();
                    costTransactionRepository.save(tx);
                    if (project != null) {
                        BigDecimal totalCosts = costTransactionRepository.sumByProjectId(project.getId());
                        project.setActualCost(Objects.requireNonNullElse(totalCosts, BigDecimal.ZERO));
                        projectRepository.save(project);
                    }
                }
            }
        }

        // 3. Alış Faturalarında Doğrudan Gider veya Stok Girişi (Madde 3 & 4 & 6 & 10)
        if (invoiceType == InvoiceType.PURCHASE) {
            if (Boolean.TRUE.equals(directExpense)) {
                // Doğrudan Giderleştir (KDV Hariç Net Tutar - Madde 3.A & Madde 10)
                if (subtotal.compareTo(BigDecimal.ZERO) > 0) {
                    CostCenter cc = costCenterRepository.findFirstByBusinessUnitOrderByCodeAsc(department)
                            .or(() -> costCenterRepository.findByCode("CC-001"))
                            .or(() -> BoundedReads.all(costCenterRepository).stream().findFirst())
                            .orElse(null);
                    if (cc != null) {
                        String valueValue2;
                        if (saved.getNotes() != null && !saved.getNotes().isBlank()) {
                            valueValue2 = " — " + saved.getNotes();
                        } else {
                            valueValue2 = "";
                        }
                        CostTransaction tx = CostTransaction.builder()
                                .costCenter(cc)
                                .project(project)
                                .expenseType(ExpenseType.OVERHEAD)
                                .expenseCategory(ExpenseCategory.OTHER)
                                .amount(subtotal)
                                .businessUnit(department)
                                .documentNo(saved.getInvoiceNo())
                                .invoiceDate(saved.getInvoiceDate())
                                .entryDate(LocalDate.now())
                                .expensePeriod(YearMonth.from(saved.getInvoiceDate()).toString())
                                .description("Doğrudan Alış Faturası Gideri: " + saved.getInvoiceNo() + valueValue2)
                                .build();
                        costTransactionRepository.save(tx);
                    }
                }
            } else {
                // Stok Alımı (Madde 3.B & 4): Gider henüz yazılmaz; depoya/stoğa alınır
                if (department == BusinessUnit.QUARRY) {
                    for (InvoiceItem item : saved.getItems()) {
                        if (isFuelPurchase(saved, item)) {
                            quarryInventoryService.addFuelStock(
                                    item.getQuantity(),
                                    item.getUnitPrice(),
                                    saved,
                                    saved.getNotes());
                        } else {
                            quarryInventoryService.addConsumableStock(
                                    null,
                                    item.getProductName(),
                                    item.getQuantity(),
                                    item.getUnit(),
                                    item.getUnitPrice(),
                                    saved,
                                    saved.getNotes());
                        }
                    }
                } else if (department == BusinessUnit.FACTORY) {
                    for (InvoiceItem item : saved.getItems()) {
                        if (isFuelPurchase(saved, item)) {
                            factoryInventoryService.addFuelStock(
                                    item.getQuantity(),
                                    item.getUnitPrice(),
                                    saved,
                                    saved.getNotes());
                        } else {
                            factoryInventoryService.addConsumableStock(
                                    null,
                                    item.getProductName(),
                                    item.getQuantity(),
                                    item.getUnit(),
                                    item.getUnitPrice(),
                                    saved,
                                    saved.getNotes());
                        }
                    }
                }

                // Ebatlı / Plaka vb. stok kalemine alış faturasından m² / m.tül bazında giriş
                for (InvoiceItem item : saved.getItems()) {
                    if (item.getStockItem() != null
                            && (item.getStockItem().getProductType() == null
                                || (item.getStockItem().getProductType() != StockProductType.FUEL
                                    && item.getStockItem().getProductType() != StockProductType.CONSUMABLE))) {
                        StockItem st = item.getStockItem();
                        BigDecimal qtyToAdd = getEffectiveStockQuantity(item, st);
                        BigDecimal cur;
                        if (st.getQuantity() != null) {
                            cur = st.getQuantity();
                        } else {
                            cur = BigDecimal.ZERO;
                        }
                        st.setQuantity(cur.add(qtyToAdd).setScale(2, RoundingMode.HALF_UP));
                        if ("SOLD".equalsIgnoreCase(st.getStatus())) {
                            st.setStatus("AVAILABLE");
                        }
                        stockItemRepository.save(st);
                    }
                }
            }
        }

        // 4. Şantiye / Proje Maliyet Takibi (KDV Hariç Net Tutar)
        if (project != null && subtotal.compareTo(BigDecimal.ZERO) > 0 && targetDepartment == null) {
            CostCenter cc = costCenterRepository.findFirstByBusinessUnitOrderByCodeAsc(BusinessUnit.SITE)
                    .or(() -> costCenterRepository.findByCode("CC-005"))
                    .or(() -> BoundedReads.all(costCenterRepository).stream().findFirst())
                    .orElse(null);
            if (cc != null) {
                String valueValue3;
                if (saved.getNotes() != null && !saved.getNotes().isBlank()) {
                    valueValue3 = " — " + saved.getNotes();
                } else {
                    valueValue3 = "";
                }
                CostTransaction tx = CostTransaction.builder()
                        .costCenter(cc)
                        .project(project)
                        .constructionSite(project)
                        .expenseType(ExpenseType.MATERIAL)
                        .expenseCategory(ExpenseCategory.MATERIAL)
                        .amount(subtotal)
                        .businessUnit(Objects.requireNonNullElse(department, BusinessUnit.SITE))
                        .documentNo(saved.getInvoiceNo())
                        .invoiceDate(saved.getInvoiceDate())
                        .entryDate(LocalDate.now())
                        .expensePeriod(YearMonth.from(saved.getInvoiceDate()).toString())
                        .description("Fatura Malzeme Çıkışı: " + saved.getInvoiceNo() + valueValue3)
                        .build();
                costTransactionRepository.save(tx);
            }
        }

        // 5. Dahili Transfer Alış & Maliyet Kaydı (Birimler arası satış: Çıkış biriminde Satış,
        // Giriş biriminde Alış & Maliyet)
        if (invoiceType == InvoiceType.SALES && targetDepartment != null) {
            handleInternalTransferPurchaseAndCost(saved);
        }
    }

    private void handleInternalTransferPurchaseAndCost(Invoice salesInvoice) {
        if (salesInvoice == null || salesInvoice.getTargetDepartment() == null) {
            return;
        }
        if (salesInvoice.getNotes() != null && salesInvoice.getNotes().contains("Dahili Transfer Alış Kaydı")) {
            return; // Çift işlem / döngü koruması
        }

        BusinessUnit targetDept = salesInvoice.getTargetDepartment();
        BusinessUnit sourceDept = salesInvoice.getDepartment();
        Project project = salesInvoice.getProject();
        BigDecimal totalAmt;
        if (salesInvoice.getTotalAmount() != null) {
            totalAmt = salesInvoice.getTotalAmount();
        } else {
            totalAmt = BigDecimal.ZERO;
        }
        BigDecimal subtotal;
        if (salesInvoice.getSubtotalAmount() != null) {
            subtotal = salesInvoice.getSubtotalAmount();
        } else {
            subtotal = totalAmt;
        }

        // 1. Hedef birim için karşı ALIŞ faturası oluştur
        String inInvoiceNo = salesInvoice.getInvoiceNo() + "-IN";
        if (invoiceRepository.existsByInvoiceNo(inInvoiceNo)) {
            inInvoiceNo = UniqueCodes.yearly("DH-GIR", invoiceRepository::existsByInvoiceNo);
        }

        String displayName;
        if (sourceDept != null) {
            displayName = sourceDept.getDisplayName();
        } else {
            displayName = "Merkez";
        }
        Invoice purchaseInv = Invoice.builder()
                .invoiceNo(inInvoiceNo)
                .invoiceDate(salesInvoice.getInvoiceDate())
                .dueDate(salesInvoice.getDueDate())
                .invoiceType(InvoiceType.PURCHASE)
                .department(targetDept)
                .targetDepartment(sourceDept)
                .project(project)
                .partyName("Dahili Transfer: " + displayName)
                .taxRate(salesInvoice.getTaxRate())
                .subtotalAmount(subtotal)
                .taxAmount(salesInvoice.getTaxAmount())
                .totalAmount(totalAmt)
                .status(InvoiceStatus.ISSUED)
                .stockProcessed(true)
                .directExpense(targetDept == BusinessUnit.SITE)
                .notes("Dahili Transfer Alış Kaydı (Kaynak Çıkış Faturası: " + salesInvoice.getInvoiceNo() + ")")
                .build();

        if (salesInvoice.getItems() != null) {
            for (InvoiceItem sItem : salesInvoice.getItems()) {
                InvoiceItem pItem = InvoiceItem.builder()
                        .invoice(purchaseInv)
                        .productName(sItem.getProductName())
                        .description(sItem.getDescription())
                        .quantity(sItem.getQuantity())
                        .unit(sItem.getUnit())
                        .widthCm(sItem.getWidthCm())
                        .calculatedM2(sItem.getCalculatedM2())
                        .wasteQuantity(sItem.getWasteQuantity())
                        .unitPrice(sItem.getUnitPrice())
                        .lineTotal(sItem.getLineTotal())
                        .block(sItem.getBlock())
                        .slab(sItem.getSlab())
                        .stockItem(sItem.getStockItem())
                        .build();
                purchaseInv.getItems().add(pItem);
            }
        }
        invoiceRepository.save(purchaseInv);

        // 2. Giriş yapan birimde maliyete ekleme
        // A) Şantiye ise projenin gerçekleşen maliyetine (actualCost) ekle
        if (targetDept == BusinessUnit.SITE && project != null) {
            BigDecimal currentActual;
            if (project.getActualCost() != null) {
                currentActual = project.getActualCost();
            } else {
                currentActual = BigDecimal.ZERO;
            }
            project.setActualCost(currentActual.add(totalAmt));
            projectRepository.save(project);
        }

        // B) Masraf Merkezi / CostTransaction oluştur
        CostCenter targetCc;
        if (targetDept == BusinessUnit.SITE) {
            targetCc = costCenterRepository.findFirstByBusinessUnitOrderByCodeAsc(BusinessUnit.SITE)
                            .or(() -> costCenterRepository.findByCode("CC-005")).orElse(null);
        } else {
            targetCc = costCenterRepository.findFirstByBusinessUnitOrderByCodeAsc(targetDept).orElse(null);
        }

        if (targetCc != null && totalAmt.compareTo(BigDecimal.ZERO) > 0) {
            String expensePeriod;
            if (salesInvoice.getInvoiceDate() != null) {
                expensePeriod = YearMonth.from(salesInvoice.getInvoiceDate()).toString();
            } else {
                expensePeriod = YearMonth.now().toString();
            }
            String displayNameValue;
            if (sourceDept != null) {
                displayNameValue = sourceDept.getDisplayName();
            } else {
                displayNameValue = "";
            }
            String value;
            if (project != null) {
                value = " (" + project.getName() + ")";
            } else {
                value = "";
            }
            CostTransaction costTx =
                    CostTransaction.builder()
                            .costCenter(targetCc)
                            .project(project)
                            .constructionSite(project)
                            .expenseType(ExpenseType.DIRECT_RAW)
                            .expenseCategory(ExpenseCategory.MATERIAL)
                            .amount(totalAmt)
                            .businessUnit(targetDept)
                            .documentNo(purchaseInv.getInvoiceNo())
                            .invoiceDate(salesInvoice.getInvoiceDate())
                            .entryDate(LocalDate.now())
                            .expensePeriod(expensePeriod)
                            .description(
                                    "Dahili Transfer Alış & Maliyet: "
                                            + displayNameValue
                                            + " -> "
                                            + targetDept.getDisplayName()
                                            + value)
                            .build();
            costTransactionRepository.save(costTx);
        }
    }

    /**
     * Fatura İptali ve Stok İadesi (Madde 12).
     * Kesinleşmiş faturanın düşülen stoklarını iade eder veya doğrudan giderini geri alır.
     * İki kez iptal veya çift stok iadesi engellenir (idempotent).
     */
    @Transactional
    public Invoice cancelInvoice(Long invoiceId, String reason) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Fatura bulunamadı: " + invoiceId));

        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            log.warn("Fatura {} zaten iptal edilmiş durumda.", invoice.getInvoiceNo());
            return invoice;
        }

        if (Boolean.TRUE.equals(invoice.getStockProcessed())) {
            // 1. Satış Faturalarının Stoklarını İade Et
            if (invoice.getInvoiceType() == InvoiceType.SALES) {
                for (InvoiceItem item : invoice.getItems()) {
                    if (item.getBlock() != null) {
                        Block b = item.getBlock();
                        b.setStatus(BlockStatus.PRODUCED);
                        b.setSoldCustomer(null);
                        StockLocation yard =
                                stockLocationRepository
                                        .findByLocationTypeAndActiveTrue(
                                                StockLocationType.DISPATCH_YARD)
                                        .or(
                                                () ->
                                                        stockLocationRepository
                                                                .findByLocationTypeAndActiveTrue(
                                                                        StockLocationType
                                                                                .PRODUCTION_YARD))
                                        .orElse(null);
                        b.setCurrentLocation(yard);
                        blockRepository.save(b);

                        String movCode = UniqueCodes.yearly("MOV-REV", stockMovementRepository::existsByMovementCode);
                        stockMovementRepository.save(StockMovement.builder()
                                .movementCode(movCode)
                                .movementDate(LocalDateTime.now())
                                .movementType(StockMovementType.INCOMING)
                                .sourceDepartment(invoice.getDepartment())
                                .block(b)
                                .itemDescription("Fatura İptali Blok İadesi: " + b.getBlockCode())
                                .quantity(BigDecimal.ONE)
                                .quantityUnit("adet")
                                .tonnage(b.getEffectiveTonnage())
                                .invoice(invoice)
                                .notes("Fatura İptali (" + invoice.getInvoiceNo() + ") - Blok stoğa iade edildi")
                                .build());
                    }
                    if (item.getSlab() != null) {
                        Slab s = item.getSlab();
                        int restorePieces;
                        BigDecimal restoreArea;
                        BigDecimal singleArea = s.getSinglePieceAreaM2();
                        if (isPieceUnit(item.getUnit())) {
                            restorePieces = 1;
                            if (item.getQuantity() != null) {
                                restorePieces = Math.max(
                                        1, item.getQuantity().setScale(0, RoundingMode.HALF_UP).intValue());
                            }
                            if (item.getCalculatedM2() != null
                                    && item.getCalculatedM2().compareTo(BigDecimal.ZERO) > 0) {
                                restoreArea = item.getCalculatedM2();
                            } else {
                                restoreArea = singleArea.multiply(BigDecimal.valueOf(restorePieces));
                            }
                        } else {
                            restoreArea = getEffectiveStockQuantity(item, null);
                            restorePieces = 1;
                            if (singleArea.compareTo(BigDecimal.ZERO) > 0) {
                                restorePieces = Math.max(
                                        1, restoreArea.divide(singleArea, 0, RoundingMode.HALF_UP).intValue());
                            }
                        }
                        int curPieces = 0;
                        BigDecimal curArea = BigDecimal.ZERO;
                        if (s.getStatus() != SlabStatus.SOLD && s.getStatus() != SlabStatus.IN_CUTTING) {
                            curPieces = Objects.requireNonNullElse(s.getPieceCount(), 0);
                            curArea = Objects.requireNonNullElse(s.getSurfaceAreaM2(), BigDecimal.ZERO);
                        }
                        s.setPieceCount(curPieces + restorePieces);
                        s.setSurfaceAreaM2(curArea.add(restoreArea).setScale(4, RoundingMode.HALF_UP));
                        s.setStatus(SlabStatus.AVAILABLE);
                        slabRepository.save(s);

                        BigDecimal restoredM2 = restoreArea.setScale(2, RoundingMode.HALF_UP);
                        String movCode = UniqueCodes.yearly("MOV-REV", stockMovementRepository::existsByMovementCode);
                        stockMovementRepository.save(StockMovement.builder()
                                .movementCode(movCode)
                                .movementDate(LocalDateTime.now())
                                .movementType(StockMovementType.INCOMING)
                                .sourceDepartment(invoice.getDepartment())
                                .slab(s)
                                .itemDescription(
                                        "Fatura İptali Plaka İadesi: "
                                                + s.getSlabCode() + " (" + restorePieces + " adet)")
                                .quantity(restoredM2)
                                .quantityUnit("m2")
                                .invoice(invoice)
                                .notes(
                                        "Fatura İptali (" + invoice.getInvoiceNo() + ") - "
                                                + restorePieces + " adet (" + restoredM2 + " m²) stoğa iade edildi")
                                .build());
                    }
                    if (item.getStockItem() != null) {
                        StockItem st = item.getStockItem();
                        BigDecimal deduction = getEffectiveStockQuantity(item, st);
                        if (deduction == null || deduction.compareTo(BigDecimal.ZERO) <= 0) {
                            deduction = BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
                        }
                        BigDecimal current;
                        if (st.getQuantity() != null) {
                            current = st.getQuantity();
                        } else {
                            current = BigDecimal.ZERO;
                        }
                        st.setQuantity(current.add(deduction).setScale(2, RoundingMode.HALF_UP));
                        st.setStatus("AVAILABLE");
                        stockItemRepository.save(st);

                        String movCode = UniqueCodes.yearly("MOV-REV", stockMovementRepository::existsByMovementCode);
                        String description;
                        if (st.getDescription() != null) {
                            description = st.getDescription();
                        } else {
                            description = st.getItemCode();
                        }
                        stockMovementRepository.save(
                                StockMovement.builder()
                                        .movementCode(movCode)
                                        .movementDate(LocalDateTime.now())
                                        .movementType(StockMovementType.INCOMING)
                                        .sourceDepartment(invoice.getDepartment())
                                        .stockItem(st)
                                        .itemDescription(
                                                "Fatura İptali Stok İadesi: " + description)
                                        .quantity(deduction)
                                        .quantityUnit(
                                                Objects.requireNonNullElse(st.getUnit(), "adet"))
                                        .invoice(invoice)
                                        .notes(
                                                "Fatura İptali ("
                                                        + invoice.getInvoiceNo()
                                                        + ") - Satış miktarı stoğa iade edildi")
                                        .build());
                    }
                }
            } else if (invoice.getInvoiceType() == InvoiceType.PURCHASE) {
                // 2. Alış Faturalarında Stok Girişi veya Doğrudan Gider İptali
                if (Boolean.TRUE.equals(invoice.getDirectExpense())) {
                    costTransactionRepository
                            .findByBusinessUnitAndExpensePeriod(
                                    invoice.getDepartment(),
                                    YearMonth.from(invoice.getInvoiceDate()).toString())
                            .stream()
                            .filter(tx -> invoice.getInvoiceNo().equals(tx.getDocumentNo()))
                            .forEach(costTransactionRepository::delete);
                } else {
                    for (InvoiceItem item : invoice.getItems()) {
                        String pName;
                        if (item.getProductName() != null) {
                            pName = item.getProductName().toLowerCase();
                        } else {
                            pName = "";
                        }
                        boolean isFuel = pName.contains("mazot") || pName.contains("dizel") || pName.contains("diesel");
                        if (isFuel) {
                            StockItem tank;
                            if (invoice.getDepartment() == BusinessUnit.FACTORY) {
                                tank = factoryInventoryService.getOrCreateFactoryFuelTankStockItem();
                            } else {
                                tank = quarryInventoryService.getOrCreateFuelTankStockItem();
                            }
                            BigDecimal cur;
                            if (tank.getQuantity() != null) {
                                cur = tank.getQuantity();
                            } else {
                                cur = BigDecimal.ZERO;
                            }
                            BigDecimal quantity;
                            if (cur.compareTo(item.getQuantity()) >= 0) {
                                quantity = cur.subtract(item.getQuantity());
                            } else {
                                quantity = BigDecimal.ZERO;
                            }
                            tank.setQuantity(quantity);
                            stockItemRepository.save(tank);
                        } else if (item.getStockItem() != null) {
                            StockItem st = item.getStockItem();
                            BigDecimal effectiveQty = getEffectiveStockQuantity(item, st);
                            BigDecimal cur;
                            if (st.getQuantity() != null) {
                                cur = st.getQuantity();
                            } else {
                                cur = BigDecimal.ZERO;
                            }
                            BigDecimal quantityValue;
                            if (cur.compareTo(effectiveQty) >= 0) {
                                quantityValue = cur.subtract(effectiveQty).setScale(2, RoundingMode.HALF_UP);
                            } else {
                                quantityValue = BigDecimal.ZERO;
                            }
                            st.setQuantity(quantityValue);
                            stockItemRepository.save(st);
                        }
                    }
                }
            }

            invoice.setStockProcessed(false);
        }

        invoice.setStatus(InvoiceStatus.CANCELLED);
        if (reason != null && !reason.isBlank()) {
            String value;
            if (invoice.getNotes() != null) {
                value = invoice.getNotes() + " | ";
            } else {
                value = "";
            }
            invoice.setNotes(value + "İptal Nedeni: " + reason);
        }

        log.info("Fatura {} başarıyla iptal edildi ve stok/maliyet hareketleri geri alındı.", invoice.getInvoiceNo());
        Invoice cancelled = invoiceRepository.save(invoice);
        cariTransactionService.removeInvoiceSync(cancelled.getId());
        supplierCariService.removeInvoiceSync(cancelled.getId());
        return cancelled;
    }

    @Transactional
    public Invoice createInvoice(String invoiceNo, LocalDate invoiceDate, LocalDate dueDate,
                                 InvoiceType invoiceType, BusinessUnit department, Long customerId,
                                 Long supplierId, String partyName, String notes,
                                 List<InvoiceItemForm> itemForms) {
        return createInvoice(
                invoiceNo,
                invoiceDate,
                dueDate,
                invoiceType,
                department,
                customerId,
                supplierId,
                null,
                null,
                new BigDecimal("20.00"),
                false,
                partyName,
                notes,
                itemForms);
    }

    private record SlabDeductionPlan(int pieces, BigDecimal areaM2) {
    }

    private static boolean isPieceUnit(String unit) {
        if (unit == null) {
            return false;
        }
        String u = unit.trim().toLowerCase(Locale.ROOT);
        return u.equals("adet") || u.equals("piece") || u.equals("pieces") || u.equals("pcs") || u.equals("ad");
    }

    private static BigDecimal resolveSingleSizedPieceAreaM2(StockItem st) {
        if (st == null) {
            return BigDecimal.ZERO;
        }
        if (st.getWidthCm() != null && st.getLengthCm() != null
                && st.getWidthCm().compareTo(BigDecimal.ZERO) > 0
                && st.getLengthCm().compareTo(BigDecimal.ZERO) > 0) {
            return st.getWidthCm().multiply(st.getLengthCm())
                    .divide(new BigDecimal("10000"), 4, RoundingMode.HALF_UP);
        }
        if (st.getQuantity() != null && st.getQuantity().compareTo(BigDecimal.ZERO) > 0
                && st.getPieceCount() != null && st.getPieceCount() > 0) {
            return st.getQuantity().divide(BigDecimal.valueOf(st.getPieceCount()), 4, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    private List<Slab> resolveMatchingSlabsForInvoice(Slab ref, BusinessUnit sourceDepartment) {
        if (ref == null) {
            return List.of();
        }
        StockLocationType locType = StockLocationType.SLAB_STOCK_YARD;
        if (sourceDepartment == BusinessUnit.WORKSHOP) {
            locType = StockLocationType.WORKSHOP_STOCK;
        } else if (ref.getStockLocation() != null && ref.getStockLocation().getLocationType() != null) {
            locType = ref.getStockLocation().getLocationType();
        }
        boolean includeNull = locType == StockLocationType.SLAB_STOCK_YARD;
        List<Slab> candidates = slabRepository.findSlabsForLocation(
                locType, includeNull, null, true, null, false, null);
        if (candidates != null && !candidates.isEmpty()) {
            FactoryStockService.SlabGroupKey key = FactoryStockService.SlabGroupKey.from(ref);
            List<Slab> matching = candidates.stream()
                    .filter(sl -> FactoryStockService.SlabGroupKey.from(sl).equals(key))
                    .toList();
            if (!matching.isEmpty()) {
                return matching;
            }
        }
        if (ref.getStatus() != SlabStatus.SOLD && ref.getStatus() != SlabStatus.SCRAPPED
                && ref.getEffectivePieceCount() > 0) {
            return List.of(ref);
        }
        return List.of();
    }

    private SlabDeductionPlan computeSlabDeductionPlan(InvoiceItem item, Slab ref, List<Slab> slabGroup) {
        int availablePieces = slabGroup.stream().mapToInt(sl -> sl.getEffectivePieceCount()).sum();
        BigDecimal availableArea = slabGroup.stream()
                .map(sl -> Objects.requireNonNullElse(sl.getSurfaceAreaM2(), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        BigDecimal singleArea = ref.getSinglePieceAreaM2();

        if (isPieceUnit(item.getUnit())) {
            int reqPieces = 1;
            if (item.getQuantity() != null) {
                reqPieces = Math.max(1, item.getQuantity().setScale(0, RoundingMode.HALF_UP).intValue());
            }
            int pieces = Math.min(reqPieces, availablePieces);
            BigDecimal area;
            if (pieces >= availablePieces) {
                area = availableArea;
            } else if (singleArea.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal calc = singleArea.multiply(BigDecimal.valueOf(pieces)).setScale(4, RoundingMode.HALF_UP);
                if (calc.compareTo(availableArea) > 0) {
                    area = availableArea;
                } else {
                    area = calc;
                }
            } else if (availablePieces > 0) {
                area = availableArea
                        .multiply(BigDecimal.valueOf(pieces))
                        .divide(BigDecimal.valueOf(availablePieces), 4, RoundingMode.HALF_UP);
            } else {
                area = BigDecimal.ZERO;
            }
            return new SlabDeductionPlan(pieces, area);
        }

        BigDecimal reqM2 = getEffectiveStockQuantity(item, null);
        BigDecimal waste = BigDecimal.ZERO;
        if (item.getWasteQuantity() != null && item.getWasteQuantity().compareTo(BigDecimal.ZERO) > 0) {
            waste = item.getWasteQuantity();
        }
        BigDecimal totalM2 = reqM2.add(waste);
        BigDecimal area;
        if (totalM2.compareTo(availableArea) >= 0) {
            area = availableArea;
        } else {
            area = totalM2.setScale(4, RoundingMode.HALF_UP);
        }
        int pieces;
        if (area.compareTo(availableArea) >= 0) {
            pieces = availablePieces;
        } else if (singleArea.compareTo(BigDecimal.ZERO) > 0) {
            int est = Math.max(1, area.divide(singleArea, 0, RoundingMode.HALF_UP).intValue());
            if (availablePieces > 1) {
                pieces = Math.min(availablePieces - 1, est);
            } else {
                pieces = 1;
            }
        } else {
            pieces = 1;
        }
        return new SlabDeductionPlan(pieces, area);
    }

    private void deductFromInvoiceSlabGroup(List<Slab> groupSlabs, int piecesToDeduct, BigDecimal areaToDeduct,
                                            SlabStatus depletedStatus, Customer soldCustomer) {
        int remainingPieces = Math.max(0, piecesToDeduct);
        BigDecimal remainingArea = BigDecimal.ZERO;
        if (areaToDeduct != null) {
            remainingArea = areaToDeduct.max(BigDecimal.ZERO);
        }

        for (Slab slab : groupSlabs) {
            if (remainingPieces <= 0 && remainingArea.compareTo(new BigDecimal("0.0001")) <= 0) {
                break;
            }
            int currentPieces = slab.getEffectivePieceCount();
            BigDecimal currentArea = Objects.requireNonNullElse(slab.getSurfaceAreaM2(), BigDecimal.ZERO);

            boolean consumesAll = (remainingPieces >= currentPieces)
                    || (currentArea.subtract(remainingArea).compareTo(new BigDecimal("0.01")) <= 0);
            if (consumesAll) {
                slab.setPieceCount(0);
                slab.setSurfaceAreaM2(BigDecimal.ZERO);
                slab.setStatus(depletedStatus);
                if (soldCustomer != null && depletedStatus == SlabStatus.SOLD) {
                    slab.setCustomer(soldCustomer);
                }
                slabRepository.save(slab);
                remainingPieces = Math.max(0, remainingPieces - currentPieces);
                remainingArea = remainingArea.subtract(currentArea).max(BigDecimal.ZERO);
            } else {
                int takePieces = Math.min(remainingPieces, currentPieces);
                BigDecimal takeArea = remainingArea;
                if (remainingArea.compareTo(currentArea) > 0) {
                    takeArea = currentArea;
                }
                int newPieces = Math.max(1, currentPieces - takePieces);
                BigDecimal newArea = currentArea
                        .subtract(takeArea)
                        .max(BigDecimal.ZERO)
                        .setScale(4, RoundingMode.HALF_UP);
                slab.setPieceCount(newPieces);
                slab.setSurfaceAreaM2(newArea);
                slabRepository.save(slab);
                remainingPieces = Math.max(0, remainingPieces - takePieces);
                remainingArea = remainingArea.subtract(takeArea).max(BigDecimal.ZERO);
            }
        }
    }

    private Slab addOrMergeTransferredSlab(Slab template, StockLocation targetLocation, int pieces,
                                           BigDecimal areaM2, SlabStatus targetStatus, Customer targetCustomer) {
        Long targetCustomerId = null;
        if (targetCustomer != null) {
            targetCustomerId = targetCustomer.getId();
        }
        SurfaceFinish finish = Objects.requireNonNullElse(template.getSurfaceFinish(), SurfaceFinish.RAW);
        QualityGrade grade = Objects.requireNonNullElse(template.getQualityGrade(), QualityGrade.A);
        if (targetLocation != null) {
            List<Slab> targetExisting = slabRepository.findSlabsForLocation(
                    targetLocation.getLocationType(), false, targetStatus, true,
                    targetCustomerId,
                    targetCustomer == null, null);
            if (targetExisting != null) {
                BigDecimal normWidth = BigDecimal.ZERO;
                if (template.getWidthCm() != null) {
                    normWidth = template.getWidthCm().stripTrailingZeros();
                }
                BigDecimal normLength = BigDecimal.ZERO;
                if (template.getLengthCm() != null) {
                    normLength = template.getLengthCm().stripTrailingZeros();
                }
                BigDecimal normThickness = BigDecimal.ZERO;
                if (template.getThicknessCm() != null) {
                    normThickness = template.getThicknessCm().stripTrailingZeros();
                }
                FactoryStockService.SlabGroupKey key = new FactoryStockService.SlabGroupKey(
                        template.getEffectiveStoneType().toLowerCase(Locale.ROOT),
                        normWidth,
                        normLength,
                        normThickness,
                        finish,
                        grade,
                        targetCustomerId,
                        targetStatus,
                        targetLocation.getLocationType()
                );
                Slab match = targetExisting.stream()
                        .filter(sl -> FactoryStockService.SlabGroupKey.from(sl).equals(key))
                        .findFirst()
                        .orElse(null);
                if (match != null) {
                    match.setPieceCount(match.getEffectivePieceCount() + Math.max(1, pieces));
                    BigDecimal cur = Objects.requireNonNullElse(match.getSurfaceAreaM2(), BigDecimal.ZERO);
                    match.setSurfaceAreaM2(cur.add(areaM2).setScale(4, RoundingMode.HALF_UP));
                    return slabRepository.save(match);
                }
            }
        }
        String prefix = "SNT-SLB";
        if (targetLocation != null && targetLocation.getLocationType() == StockLocationType.WORKSHOP_STOCK) {
            prefix = "ATL-SLB";
        }
        Slab created = Slab.builder()
                .slabCode(UniqueCodes.yearly(prefix, slabRepository::existsBySlabCode))
                .productionOrder(template.getProductionOrder())
                .block(template.getBlock())
                .stoneType(template.getEffectiveStoneType())
                .stockLocation(targetLocation)
                .thicknessCm(template.getThicknessCm())
                .widthCm(template.getWidthCm())
                .lengthCm(template.getLengthCm())
                .pieceCount(Math.max(1, pieces))
                .surfaceAreaM2(areaM2.setScale(4, RoundingMode.HALF_UP))
                .surfaceFinish(finish)
                .qualityGrade(grade)
                .glossLevel(template.getGlossLevel())
                .costPerM2(Objects.requireNonNullElse(template.getCostPerM2(), BigDecimal.ZERO))
                .customer(targetCustomer)
                .status(targetStatus)
                .build();
        return slabRepository.save(created);
    }

    private void recordBlockMovement(Block block, StockLocation from, StockLocation to, String desc) {
        if (movementRepository != null && block != null && to != null) {
            movementRepository.save(BlockLocationMovement.builder()
                    .block(block)
                    .fromLocation(from)
                    .toLocation(to)
                    .description(desc)
                    .build());
        }
    }

    @Transactional(readOnly = true)
    public Page<Invoice> searchInvoices(InvoiceType type, BusinessUnit dept, InvoiceStatus status,
                                        Long customerId, LocalDate startDate, LocalDate endDate,
                                        String search, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.max(1, size));
        try (GridColumnFilterContext _ =
                     GridColumnFilterContext.open(GridFilterCatalog.aliases("invoices-table"))) {
            return invoiceRepository.searchInvoices(
                    type, dept, status, customerId, startDate, endDate, search, pageable);
        }
    }

    @Transactional(readOnly = true)
    public InvoiceView getInvoice(Long id) {
        Invoice invoice;
        try {
            invoice = getInvoiceById(id);
        } catch (IllegalArgumentException ex) {
            throw new InvoiceNotFoundException(id);
        }
        InvoiceView view = invoiceMapper.toDto(invoice);
        view.setInternalTransfer(invoice.isInternalTransfer());
        if (view.getItems() != null && invoice.getItems() != null) {
            int count = Math.min(view.getItems().size(), invoice.getItems().size());
            for (int i = 0; i < count; i++) {
                view.getItems().get(i).setUnitLabel(invoice.getItems().get(i).getUnitLabel());
            }
        }
        return view;
    }

    public Invoice getInvoiceById(Long id) {
        Invoice invoice = invoiceRepository.findByIdWithDetails(id)
                .or(() -> invoiceRepository.findById(id))
                .orElseThrow(() -> new IllegalArgumentException("Fatura bulunamadı: " + id));

        // Lazy collections & associations initialization within transactional boundary
        // to prevent LazyInitializationException in Thymeleaf views (open-in-view: false)
        if (invoice.getItems() != null) {
            log.trace("Initialized {} invoice items", invoice.getItems().size());
            for (InvoiceItem item : invoice.getItems()) {
                if (item.getBlock() != null) {
                    item.getBlock().getBlockCode();
                }
                if (item.getSlab() != null) {
                    item.getSlab().getSlabCode();
                }
                if (item.getStockItem() != null) {
                    item.getStockItem().getItemCode();
                }
            }
        }
        if (invoice.getCollections() != null) {
            log.trace("Initialized {} invoice collections", invoice.getCollections().size());
        }
        if (invoice.getCustomer() != null) {
            invoice.getCustomer().getCompanyName();
        }
        if (invoice.getSupplier() != null) {
            invoice.getSupplier().getCompanyName();
        }
        if (invoice.getProject() != null) {
            invoice.getProject().getName();
        }

        return invoice;
    }

    @Transactional(readOnly = true)
    public List<PartyOption> getAllCustomers() {
        return BoundedReads.all(customerRepository).stream()
                .map(customer -> new PartyOption(customer.getId(), customer.getCompanyName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PartyOption> getAllSuppliers() {
        return BoundedReads.all(supplierRepository).stream()
                .map(supplier -> new PartyOption(supplier.getId(), supplier.getCompanyName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public BigDecimal getMonthlyTotal(InvoiceType type) {
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end = LocalDate.now().plusMonths(1).withDayOfMonth(1).minusDays(1);
        return invoiceRepository.sumAmountByTypeThisMonth(type, start, end);
    }

    @Transactional
    public InvoiceRef createInvoiceRef(String invoiceNo, LocalDate invoiceDate, LocalDate dueDate,
                                       InvoiceType invoiceType, BusinessUnit department, Long customerId,
                                       Long supplierId, BusinessUnit targetDepartment, Long projectId,
                                       BigDecimal taxRate, Boolean directExpense, InvoiceStatus status,
                                       String partyName, String notes,
                                       List<InvoiceItemForm> itemForms,
                                       QuarryCategory quarryCategory) {
        return invoiceMapper.toRef(createInvoice(invoiceNo, invoiceDate, dueDate, invoiceType, department, customerId,
                supplierId, targetDepartment, projectId, taxRate, directExpense, status, partyName, notes, itemForms,
                quarryCategory));
    }

    @Transactional
    public InvoiceRef finalizeInvoiceRef(Long invoiceId) {
        return invoiceMapper.toRef(finalizeInvoice(invoiceId));
    }

    @Transactional
    public InvoiceRef cancelInvoiceRef(Long invoiceId, String reason) {
        return invoiceMapper.toRef(cancelInvoice(invoiceId, reason));
    }

    /**
     * Same as {@code searchInvoices}, copied into a view inside the transaction.
     *
     * @param type see {@code searchInvoices}
     * @param dept see {@code searchInvoices}
     * @param status see {@code searchInvoices}
     * @param customerId see {@code searchInvoices}
     * @param startDate see {@code searchInvoices}
     * @param endDate see {@code searchInvoices}
     * @param search see {@code searchInvoices}
     * @param page see {@code searchInvoices}
     * @param size see {@code searchInvoices}
     * @return the view
     */
    @Transactional(readOnly = true)
    public Page<InvoiceView> searchInvoiceRows(InvoiceType type, BusinessUnit dept, InvoiceStatus status,
                                        Long customerId, LocalDate startDate, LocalDate endDate,
                                        String search, int page, int size) {
        return searchInvoices(
                        type, dept, status, customerId, startDate, endDate, search, page, size)
                .map(invoiceMapper::toRow);
    }

    private void validateCustomerProjectSelection(
            InvoiceType invoiceType,
            BusinessUnit targetDepartment,
            Customer customer,
            Project project) {
        if (invoiceType != InvoiceType.SALES
                || targetDepartment != null
                || customer == null
                || project == null) {
            return;
        }
        boolean isSiteOrProjectCustomer =
                customer.getBusinessUnit() == BusinessUnit.SITE
                        || customer.getCustomerType() == CustomerType.CONSTRUCTION
                        || projectRepository.countByCustomerId(customer.getId()) > 0;
        if (!isSiteOrProjectCustomer) {
            return;
        }
        if (!projectBelongsToCustomer(project, customer)) {
            throw new IllegalArgumentException(
                    "Seçilen şantiye / proje bu müşteriye ait değil. "
                            + "Lütfen seçili müşteriye bağlı bir şantiye / proje seçin.");
        }
    }

    private static boolean projectBelongsToCustomer(Project project, Customer customer) {
        if (project.getCustomer() != null && project.getCustomer().getId() != null) {
            return Objects.equals(project.getCustomer().getId(), customer.getId());
        }
        if (project.getCustomerName() == null || customer.getCompanyName() == null) {
            return false;
        }
        Locale tr = Locale.forLanguageTag("tr-TR");
        return project.getCustomerName().trim().toLowerCase(tr)
                .equals(customer.getCompanyName().trim().toLowerCase(tr));
    }
}
