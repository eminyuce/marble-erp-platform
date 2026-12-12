package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ozerler.marble.exception.RejectedInputException;
import com.ozerler.marble.mapper.MachineMapper;
import com.ozerler.marble.mapper.StockItemMapper;
import com.ozerler.marble.mapper.SupplierMapper;
import com.ozerler.marble.mapper.WorkshopOperationMapper;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.StockItem;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.StockLocationType;
import com.ozerler.marble.model.enums.StockProductType;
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

@ExtendWith(MockitoExtension.class)
class WorkshopOperationServiceTest {

    @Mock private WorkshopMaterialReceiptRepository receiptRepository;
    @Mock private SupplierMapper supplierMapper;
    @Mock private MachineMapper machineMapper;
    @Mock private WorkshopOperationMapper workshopOperationMapper;
    @Mock private StockItemMapper stockItemMapper;
    @Mock private WorkshopOperationRepository operationRepository;
    @Mock private CutOrderRepository cutOrderRepository;
    @Mock private MachineRepository machineRepository;
    @Mock private MaterialLotRepository materialLotRepository;
    @Mock private StockLocationRepository stockLocationRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private PurchaseOrderItemRepository purchaseOrderItemRepository;
    @Mock private CutItemRepository cutItemRepository;
    @Mock private CostCenterRepository costCenterRepository;
    @Mock private ExpenseService expenseService;
    @Mock private StockItemRepository stockItemRepository;
    @Mock private SlabRepository slabRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private StockMovementService stockMovementService;
    @Mock private CostTransactionRepository costTransactionRepository;

    private WorkshopOperationService service;

    @BeforeEach
    void setUp() {
        service = new WorkshopOperationService(
                receiptRepository,
                supplierMapper,
                machineMapper,
                workshopOperationMapper,
                stockItemMapper,
                operationRepository,
                cutOrderRepository,
                machineRepository,
                materialLotRepository,
                stockLocationRepository,
                supplierRepository,
                purchaseOrderItemRepository,
                cutItemRepository,
                costCenterRepository,
                expenseService,
                stockItemRepository,
                slabRepository,
                customerRepository,
                projectRepository,
                stockMovementService,
                costTransactionRepository
        );
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch automatically deducts m2 from source slab")
    void produceWorkshopSizedItemsBatchDeductsM2FromSourceSlab() {
        StockLocation workshopLoc = StockLocation.builder()
                .id(30L)
                .code("ATL-STOK")
                .locationType(StockLocationType.WORKSHOP_STOCK)
                .businessUnit(BusinessUnit.WORKSHOP)
                .build();
        Slab sourceSlab = Slab.builder()
                .id(5L)
                .slabCode("ATL-SLB-005")
                .stoneType("Bej Mermer")
                .widthCm(new BigDecimal("120"))
                .lengthCm(new BigDecimal("80"))
                .thicknessCm(new BigDecimal("2"))
                .pieceCount(20)
                .surfaceAreaM2(new BigDecimal("19.2000"))
                .status(SlabStatus.AVAILABLE)
                .stockLocation(workshopLoc)
                .build();

        Mockito.when(slabRepository.findById(5L)).thenReturn(Optional.of(sourceSlab));
        Mockito.when(stockLocationRepository.findByLocationTypeAndActiveTrue(StockLocationType.WORKSHOP_STOCK))
                .thenReturn(Optional.of(workshopLoc));
        Mockito.when(stockItemRepository.save(ArgumentMatchers.any(StockItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(slabRepository.save(ArgumentMatchers.any(Slab.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        List<StockItem> created = service.produceWorkshopSizedItemsBatch(
                "SLAB", 5L, null,
                new BigDecimal("6.00"),
                null,
                null, null,
                "Merdiven Basamağı", "A", "POLISHED", "PAHLI", "Test",
                List.of("Basamak"),
                List.of(new BigDecimal("3")),
                List.of(new BigDecimal("30")),
                List.of(new BigDecimal("120")),
                List.of(15),
                List.of(new BigDecimal("5.40")),
                List.of("POLISHED"),
                List.of("PAHLI")
        );

        Assertions.assertThat(created).hasSize(1);
        Assertions.assertThat(created.get(0).getQuantity()).isEqualByComparingTo("5.40");
        Assertions.assertThat(sourceSlab.getSurfaceAreaM2()).isEqualByComparingTo("13.2000");
        Assertions.assertThat(sourceSlab.getStatus()).isEqualTo(SlabStatus.AVAILABLE);
        Assertions.assertThat(sourceSlab.getPieceCount()).isEqualTo(14);
        Mockito.verify(stockMovementService).recordWorkshopSourceConsumption(
                ArgumentMatchers.eq(sourceSlab),
                ArgumentMatchers.eq(null),
                ArgumentMatchers.eq(new BigDecimal("6.00")),
                ArgumentMatchers.any());
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch rejects production when consumed m2 exceeds source stock")
    void produceWorkshopSizedItemsBatchInsufficientStockThrowsRejectedInput() {
        StockItem sourceItem = StockItem.builder()
                .id(12L)
                .itemCode("EBT-012")
                .productType(StockProductType.SIZED)
                .quantity(new BigDecimal("5.00"))
                .pieceCount(5)
                .status("AVAILABLE")
                .build();

        Mockito.when(stockItemRepository.findById(12L)).thenReturn(Optional.of(sourceItem));

        Assertions.assertThatThrownBy(() -> service.produceWorkshopSizedItemsBatch(
                "SIZED", null, 12L,
                new BigDecimal("8.00"), null,
                null, null, "Test", "A", "POLISHED", "DUZ", null,
                List.of("Parça"), List.of(new BigDecimal("2")),
                List.of(new BigDecimal("50")), List.of(new BigDecimal("50")),
                List.of(20), List.of(new BigDecimal("5.00")),
                List.of("POLISHED"), List.of("DUZ")
        ))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("Yetersiz kaynak ürün stoğu");
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch requires a project belonging to the selected site customer")
    void produceWorkshopSizedItemsBatchSiteCustomerRequiresOwnProject() {
        Customer siteCustomer = Customer.builder()
                .id(10L)
                .companyName("Akdeniz İnşaat")
                .customerType(CustomerType.CONSTRUCTION)
                .businessUnit(BusinessUnit.SITE)
                .build();
        Customer otherCustomer = Customer.builder()
                .id(20L)
                .companyName("Diğer İnşaat")
                .customerType(CustomerType.CONSTRUCTION)
                .businessUnit(BusinessUnit.SITE)
                .build();
        Project otherProject = Project.builder()
                .id(99L)
                .projectCode("PRJ-99")
                .name("Başka Şantiye")
                .customer(otherCustomer)
                .build();

        Mockito.when(customerRepository.findById(10L)).thenReturn(Optional.of(siteCustomer));
        Mockito.when(projectRepository.findById(99L)).thenReturn(Optional.of(otherProject));

        Assertions.assertThatThrownBy(() -> service.produceWorkshopSizedItemsBatch(
                "NONE", null, null, null, null,
                10L, null, "Basamak", "A", "POLISHED", "DUZ", null,
                List.of("Basamak"), List.of(new BigDecimal("2")),
                List.of(new BigDecimal("30")), List.of(new BigDecimal("100")),
                List.of(5), List.of(new BigDecimal("1.50")),
                List.of("POLISHED"), List.of("DUZ")
        ))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("proje seçimi zorunludur");

        Assertions.assertThatThrownBy(() -> service.produceWorkshopSizedItemsBatch(
                "NONE", null, null, null, null,
                10L, 99L, "Basamak", "A", "POLISHED", "DUZ", null,
                List.of("Basamak"), List.of(new BigDecimal("2")),
                List.of(new BigDecimal("30")), List.of(new BigDecimal("100")),
                List.of(5), List.of(new BigDecimal("1.50")),
                List.of("POLISHED"), List.of("DUZ")
        ))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("bu müşteriye ait değil");
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch rejects factory slabs on workshop sizing screen")
    void produceWorkshopSizedItemsBatchRejectsFactorySlab() {
        StockLocation factoryLoc = StockLocation.builder()
                .id(20L)
                .code("FAB-PLAKA")
                .locationType(StockLocationType.SLAB_STOCK_YARD)
                .businessUnit(BusinessUnit.FACTORY)
                .build();
        Slab factorySlab = Slab.builder()
                .id(55L)
                .slabCode("FAB-SLB-055")
                .stoneType("Bej Mermer")
                .widthCm(new BigDecimal("120"))
                .lengthCm(new BigDecimal("80"))
                .thicknessCm(new BigDecimal("2"))
                .pieceCount(10)
                .surfaceAreaM2(new BigDecimal("9.6000"))
                .status(SlabStatus.AVAILABLE)
                .stockLocation(factoryLoc)
                .build();

        Mockito.when(slabRepository.findById(55L)).thenReturn(Optional.of(factorySlab));

        Assertions.assertThatThrownBy(() -> service.produceWorkshopSizedItemsBatch(
                "SLAB", 55L, null,
                new BigDecimal("2.00"), null,
                null, null, "Basamak", "A", "POLISHED", "DUZ", null,
                List.of("Basamak"), List.of(new BigDecimal("2")),
                List.of(new BigDecimal("30")), List.of(new BigDecimal("100")),
                List.of(5), List.of(new BigDecimal("1.50")),
                List.of("POLISHED"), List.of("DUZ")
        ))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("yalnızca atölye stoğundaki plakalar");
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch computes m2 automatically from consumedPieces")
    void produceWorkshopSizedItemsBatchCalculatesM2FromConsumedPieces() {
        StockLocation workshopLoc = StockLocation.builder()
                .id(21L)
                .code("ATLY-PLAKA")
                .locationType(StockLocationType.WORKSHOP_STOCK)
                .businessUnit(BusinessUnit.WORKSHOP)
                .build();
        Slab workshopSlab = Slab.builder()
                .id(61L)
                .slabCode("WS-SLB-061")
                .stoneType("Bej Mermer")
                .widthCm(new BigDecimal("80"))
                .lengthCm(new BigDecimal("120"))
                .thicknessCm(new BigDecimal("2"))
                .pieceCount(10)
                .surfaceAreaM2(new BigDecimal("9.6000"))
                .status(SlabStatus.AVAILABLE)
                .stockLocation(workshopLoc)
                .build();

        Mockito.when(slabRepository.findById(61L)).thenReturn(Optional.of(workshopSlab));
        Mockito.when(stockLocationRepository.findByLocationTypeAndActiveTrue(StockLocationType.WORKSHOP_STOCK))
                .thenReturn(Optional.of(workshopLoc));
        Mockito.when(stockItemRepository.save(ArgumentMatchers.any(StockItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(slabRepository.save(ArgumentMatchers.any(Slab.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        List<StockItem> created = service.produceWorkshopSizedItemsBatch(
                "SLAB", 61L, null,
                3, null, null,
                null, null, "Basamak", "A", "POLISHED", "DUZ", null,
                List.of("Basamak"), List.of(new BigDecimal("2")),
                List.of(new BigDecimal("30")), List.of(new BigDecimal("100")),
                List.of(8), List.of(new BigDecimal("2.40")),
                List.of("POLISHED"), List.of("DUZ"));

        Assertions.assertThat(created).hasSize(1);
        Assertions.assertThat(workshopSlab.getPieceCount()).isEqualTo(7);
        Assertions.assertThat(workshopSlab.getSurfaceAreaM2()).isEqualByComparingTo("6.7200");
        Mockito.verify(stockMovementService).recordWorkshopSourceConsumption(
                ArgumentMatchers.eq(workshopSlab),
                ArgumentMatchers.isNull(),
                ArgumentMatchers.eq(new BigDecimal("2.88")),
                ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("produceWorkshopSizedItemsBatch rejects consumedPieces exceeding available slab count")
    void produceWorkshopSizedItemsBatchRejectsExcessConsumedPieces() {
        StockLocation workshopLoc = StockLocation.builder()
                .id(21L)
                .code("ATLY-PLAKA")
                .locationType(StockLocationType.WORKSHOP_STOCK)
                .businessUnit(BusinessUnit.WORKSHOP)
                .build();
        Slab workshopSlab = Slab.builder()
                .id(62L)
                .slabCode("WS-SLB-062")
                .stoneType("Bej Mermer")
                .widthCm(new BigDecimal("80"))
                .lengthCm(new BigDecimal("120"))
                .thicknessCm(new BigDecimal("2"))
                .pieceCount(10)
                .surfaceAreaM2(new BigDecimal("9.6000"))
                .status(SlabStatus.AVAILABLE)
                .stockLocation(workshopLoc)
                .build();

        Mockito.when(slabRepository.findById(62L)).thenReturn(Optional.of(workshopSlab));

        Assertions.assertThatThrownBy(() -> service.produceWorkshopSizedItemsBatch(
                        "SLAB", 62L, null,
                        12, null, null,
                        null, null, "Basamak", "A", "POLISHED", "DUZ", null,
                        List.of("Basamak"), List.of(new BigDecimal("2")),
                        List.of(new BigDecimal("30")), List.of(new BigDecimal("100")),
                        List.of(8), List.of(new BigDecimal("2.40")),
                        List.of("POLISHED"), List.of("DUZ")))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("Yetersiz plaka adedi");
    }
}
