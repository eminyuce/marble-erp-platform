package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.util.ArrayList;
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
import com.ozerler.marble.mapper.SlabMapper;
import com.ozerler.marble.mapper.StockItemMapper;
import com.ozerler.marble.model.Block;
import com.ozerler.marble.model.ProductionOrder;
import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.enums.BlockStatus;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.StockLocationType;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.repository.BlockRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.ProductionOrderRepository;
import com.ozerler.marble.repository.SlabRepository;
import com.ozerler.marble.repository.StockItemRepository;
import com.ozerler.marble.repository.StockLocationRepository;

@ExtendWith(MockitoExtension.class)
class FactoryStockServiceTest {

    @Mock
    private BlockRepository blockRepository;
    @Mock
    private BlockViews blockViews;
    @Mock
    private StockItemMapper stockItemMapper;
    @Mock
    private SlabMapper slabMapper;
    @Mock
    private SlabRepository slabRepository;
    @Mock
    private StockItemRepository stockItemRepository;
    @Mock
    private StockLocationRepository stockLocationRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private ProductionOrderRepository productionOrderRepository;

    private FactoryStockService service;

    @BeforeEach
    void setUp() {
        service = new FactoryStockService(
                blockRepository,
                blockViews,
                stockItemMapper,
                slabMapper,
                slabRepository,
                stockItemRepository,
                stockLocationRepository,
                customerRepository,
                stockMovementService,
                productionOrderRepository
        );
    }

    @Test
    @DisplayName("dispatchBlockToCutting marks block IN_PROCESS and clears factory yard location")
    void dispatchBlockToCuttingClearsFactoryLocationAndStatus() {
        StockLocation factoryYard = StockLocation.builder()
                .id(10L)
                .code("FAB-BLOK")
                .locationType(StockLocationType.FACTORY_BLOCK_YARD)
                .businessUnit(BusinessUnit.FACTORY)
                .build();
        Block block = Block.builder()
                .id(1L)
                .blockCode("BLK-2026-001")
                .status(BlockStatus.AT_FACTORY)
                .currentLocation(factoryYard)
                .build();

        Mockito.when(blockRepository.findById(1L)).thenReturn(Optional.of(block));
        Mockito.when(blockRepository.save(ArgumentMatchers.any(Block.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        Block updated = service.dispatchBlockToCutting(1L, "Katrak 1 kesim");

        Assertions.assertThat(updated.getStatus()).isEqualTo(BlockStatus.IN_PROCESS);
        Assertions.assertThat(updated.getCurrentLocation()).isNull();
        Assertions.assertThat(updated.isAtFactory()).isFalse();
        Mockito.verify(stockMovementService).recordBlockCuttingStart(updated, factoryYard, "Katrak 1 kesim");
    }

    @Test
    @DisplayName("createSlabsBatch stores identical slabs as one grouped row and merges matching batches")
    void createSlabsBatchCreatesSingleGroupedRowAndMergesMatching() {
        Block block = Block.builder().id(5L).blockCode("BLK-05").stoneType("Bej Mermer").build();
        StockLocation slabYard = StockLocation.builder()
                .id(20L)
                .code("FAB-PLAKA")
                .locationType(StockLocationType.SLAB_STOCK_YARD)
                .businessUnit(BusinessUnit.FACTORY)
                .build();

        Mockito.when(blockRepository.findById(5L)).thenReturn(Optional.of(block));
        Mockito.when(stockLocationRepository.findByLocationTypeAndActiveTrue(StockLocationType.SLAB_STOCK_YARD))
                .thenReturn(Optional.of(slabYard));
        Mockito.when(productionOrderRepository.save(ArgumentMatchers.any(ProductionOrder.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(slabRepository.save(ArgumentMatchers.any(Slab.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // 1st production: 10 pieces of 120x80x2 cm POLISHED -> 1 single Slab row (9.60 m2)
        Mockito.when(slabRepository.findSlabsForLocation(
                        ArgumentMatchers.eq(StockLocationType.SLAB_STOCK_YARD),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(SlabStatus.AVAILABLE),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null)))
                .thenReturn(new ArrayList<>());

        List<Slab> firstBatch = service.createSlabsBatch(
                5L, new BigDecimal("2"), QualityGrade.A, SurfaceFinish.POLISHED, null, "İlk parti",
                List.of(new BigDecimal("2")),
                List.of(new BigDecimal("120")),
                List.of(new BigDecimal("80")),
                List.of(10)
        );

        Assertions.assertThat(firstBatch).hasSize(1);
        Slab created = firstBatch.get(0);
        created.setId(100L);
        Assertions.assertThat(created.getPieceCount()).isEqualTo(10);
        Assertions.assertThat(created.getSurfaceAreaM2()).isEqualByComparingTo("9.6000");
        Assertions.assertThat(created.getStockLocation()).isEqualTo(slabYard);

        // 2nd production: 5 more pieces of identical 120x80x2 cm POLISHED -> merges into existing row
        Mockito.when(slabRepository.findSlabsForLocation(
                        ArgumentMatchers.eq(StockLocationType.SLAB_STOCK_YARD),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(SlabStatus.AVAILABLE),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null)))
                .thenReturn(new ArrayList<>(List.of(created)));

        List<Slab> secondBatch = service.createSlabsBatch(
                5L, new BigDecimal("2"), QualityGrade.A, SurfaceFinish.POLISHED, null, "İkinci parti",
                List.of(new BigDecimal("2")),
                List.of(new BigDecimal("120")),
                List.of(new BigDecimal("80")),
                List.of(5)
        );

        Assertions.assertThat(secondBatch).hasSize(1);
        Assertions.assertThat(secondBatch.get(0).getId()).isEqualTo(100L);
        Assertions.assertThat(created.getPieceCount()).isEqualTo(15);
        Assertions.assertThat(created.getSurfaceAreaM2()).isEqualByComparingTo("14.4000");
    }

    @Test
    @DisplayName("groupSlabs aggregates legacy single-row slabs with identical dimensions and finish")
    void groupSlabsAggregatesLegacyRows() {
        StockLocation slabYard = StockLocation.builder()
                .id(20L)
                .locationType(StockLocationType.SLAB_STOCK_YARD)
                .build();
        Slab s1 = Slab.builder().id(1L).slabCode("SLB-1").stoneType("Traverten")
                .widthCm(new BigDecimal("120")).lengthCm(new BigDecimal("80")).thicknessCm(new BigDecimal("2.00"))
                .pieceCount(1).surfaceAreaM2(new BigDecimal("0.9600"))
                .surfaceFinish(SurfaceFinish.POLISHED).qualityGrade(QualityGrade.A)
                .status(SlabStatus.AVAILABLE).stockLocation(slabYard).build();
        Slab s2 = Slab.builder().id(2L).slabCode("SLB-2").stoneType("Traverten")
                .widthCm(new BigDecimal("120.00")).lengthCm(new BigDecimal("80.00")).thicknessCm(new BigDecimal("2"))
                .pieceCount(1).surfaceAreaM2(new BigDecimal("0.9600"))
                .surfaceFinish(SurfaceFinish.POLISHED).qualityGrade(QualityGrade.A)
                .status(SlabStatus.AVAILABLE).stockLocation(slabYard).build();

        List<FactoryStockService.GroupedSlabStock> grouped = FactoryStockService.groupSlabs(List.of(s1, s2));

        Assertions.assertThat(grouped).hasSize(1);
        Assertions.assertThat(grouped.get(0).pieceCount()).isEqualTo(2);
        Assertions.assertThat(grouped.get(0).surfaceAreaM2()).isEqualByComparingTo("1.92");
        Assertions.assertThat(grouped.get(0).getDimensionsLabel()).isEqualTo("120×80 cm");
    }

    @Test
    @DisplayName("transferSlabToWorkshop transfers only requested pieces and keeps remainder in factory")
    void transferSlabToWorkshopPartialByPiecesKeepsRemainderInFactory() {
        StockLocation factoryYard = StockLocation.builder()
                .id(20L)
                .code("FAB-PLAKA")
                .locationType(StockLocationType.SLAB_STOCK_YARD)
                .businessUnit(BusinessUnit.FACTORY)
                .build();
        StockLocation workshopYard = StockLocation.builder()
                .id(30L)
                .code("ATL-STOK")
                .locationType(StockLocationType.WORKSHOP_STOCK)
                .businessUnit(BusinessUnit.WORKSHOP)
                .build();

        Slab factorySlab = Slab.builder()
                .id(10L)
                .slabCode("SLB-2026-010")
                .stoneType("Bej Mermer")
                .widthCm(new BigDecimal("120"))
                .lengthCm(new BigDecimal("80"))
                .thicknessCm(new BigDecimal("2"))
                .pieceCount(20)
                .surfaceAreaM2(new BigDecimal("19.2000"))
                .surfaceFinish(SurfaceFinish.POLISHED)
                .qualityGrade(QualityGrade.A)
                .status(SlabStatus.AVAILABLE)
                .stockLocation(factoryYard)
                .build();

        Mockito.when(slabRepository.findById(10L)).thenReturn(Optional.of(factorySlab));
        Mockito.when(slabRepository.findSlabsForLocation(
                        ArgumentMatchers.eq(StockLocationType.SLAB_STOCK_YARD),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(false),
                        ArgumentMatchers.eq(null)))
                .thenReturn(List.of(factorySlab));
        Mockito.when(slabRepository.findSlabsForLocation(
                        ArgumentMatchers.eq(StockLocationType.WORKSHOP_STOCK),
                        ArgumentMatchers.eq(false),
                        ArgumentMatchers.any(),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.any(),
                        ArgumentMatchers.anyBoolean(),
                        ArgumentMatchers.eq(null)))
                .thenReturn(List.of());
        Mockito.when(stockLocationRepository.findByLocationTypeAndActiveTrue(StockLocationType.SLAB_STOCK_YARD))
                .thenReturn(Optional.of(factoryYard));
        Mockito.when(stockLocationRepository.findByLocationTypeAndActiveTrue(StockLocationType.WORKSHOP_STOCK))
                .thenReturn(Optional.of(workshopYard));
        Mockito.when(slabRepository.save(ArgumentMatchers.any(Slab.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        FactoryStockService.SlabTransferResult result =
                service.transferSlabToWorkshop(10L, "PIECES", 5, null, "Atölye kesim");

        Assertions.assertThat(result.transferredPieces()).isEqualTo(5);
        Assertions.assertThat(result.transferredAreaM2()).isEqualByComparingTo("4.80");
        Assertions.assertThat(result.remainingFactoryPieces()).isEqualTo(15);
        Assertions.assertThat(result.remainingFactoryAreaM2()).isEqualByComparingTo("14.40");

        Assertions.assertThat(factorySlab.getPieceCount()).isEqualTo(15);
        Assertions.assertThat(factorySlab.getSurfaceAreaM2()).isEqualByComparingTo("14.4000");
        Assertions.assertThat(factorySlab.getStatus()).isEqualTo(SlabStatus.AVAILABLE);

        Assertions.assertThat(result.workshopSlab().getPieceCount()).isEqualTo(5);
        Assertions.assertThat(result.workshopSlab().getSurfaceAreaM2()).isEqualByComparingTo("4.8000");
        Assertions.assertThat(result.workshopSlab().getStockLocation()).isEqualTo(workshopYard);
    }

    @Test
    @DisplayName("transferSlabToWorkshop rejects requests exceeding available factory stock")
    void transferSlabToWorkshopExceedingPiecesThrowsRejectedInput() {
        StockLocation factoryYard = StockLocation.builder()
                .id(20L)
                .locationType(StockLocationType.SLAB_STOCK_YARD)
                .build();
        Slab factorySlab = Slab.builder()
                .id(10L).slabCode("SLB-10").stoneType("Bej")
                .widthCm(new BigDecimal("120")).lengthCm(new BigDecimal("80")).thicknessCm(new BigDecimal("2"))
                .pieceCount(4).surfaceAreaM2(new BigDecimal("3.8400"))
                .surfaceFinish(SurfaceFinish.POLISHED).qualityGrade(QualityGrade.A)
                .status(SlabStatus.AVAILABLE).stockLocation(factoryYard).build();

        Mockito.when(slabRepository.findById(10L)).thenReturn(Optional.of(factorySlab));
        Mockito.when(slabRepository.findSlabsForLocation(
                        ArgumentMatchers.eq(StockLocationType.SLAB_STOCK_YARD),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(true),
                        ArgumentMatchers.eq(null),
                        ArgumentMatchers.eq(false),
                        ArgumentMatchers.eq(null)))
                .thenReturn(List.of(factorySlab));

        Assertions.assertThatThrownBy(() -> service.transferSlabToWorkshop(10L, "PIECES", 10, null, null))
                .isInstanceOf(RejectedInputException.class)
                .hasMessageContaining("Yetersiz fabrika plaka stoğu");
    }
}
