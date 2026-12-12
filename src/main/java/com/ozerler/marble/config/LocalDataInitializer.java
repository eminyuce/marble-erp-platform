package com.ozerler.marble.config;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.model.Block;
import com.ozerler.marble.model.CostCenter;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.FactoryOperation;
import com.ozerler.marble.model.FactoryWorkOrder;
import com.ozerler.marble.model.Machine;
import com.ozerler.marble.model.MaterialLot;
import com.ozerler.marble.model.OperationDefinition;
import com.ozerler.marble.model.Pallet;
import com.ozerler.marble.model.PalletItem;
import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.Quarry;
import com.ozerler.marble.model.Role;
import com.ozerler.marble.model.Shipment;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.User;
import com.ozerler.marble.model.enums.BlockStatus;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.FactoryProcessType;
import com.ozerler.marble.model.enums.FactoryWorkOrderStatus;
import com.ozerler.marble.model.enums.MachineType;
import com.ozerler.marble.model.enums.MaterialLotStatus;
import com.ozerler.marble.model.enums.OperationStatus;
import com.ozerler.marble.model.enums.PackagingType;
import com.ozerler.marble.model.enums.ProductForm;
import com.ozerler.marble.model.enums.ProjectStatus;
import com.ozerler.marble.model.enums.QualityGrade;
import com.ozerler.marble.model.enums.QuantityUnit;
import com.ozerler.marble.model.enums.StockLocationType;
import com.ozerler.marble.repository.BlockRepository;
import com.ozerler.marble.repository.CostCenterRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.FactoryOperationRepository;
import com.ozerler.marble.repository.FactoryWorkOrderRepository;
import com.ozerler.marble.repository.MachineRepository;
import com.ozerler.marble.repository.MaterialLotRepository;
import com.ozerler.marble.repository.OperationDefinitionRepository;
import com.ozerler.marble.repository.PalletItemRepository;
import com.ozerler.marble.repository.PalletRepository;
import com.ozerler.marble.repository.ProjectRepository;
import com.ozerler.marble.repository.QuarryRepository;
import com.ozerler.marble.repository.RoleRepository;
import com.ozerler.marble.repository.ShipmentRepository;
import com.ozerler.marble.repository.StockLocationRepository;
import com.ozerler.marble.repository.UserRepository;
import com.ozerler.marble.service.BoundedReads;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Profile("local")
@RequiredArgsConstructor
public class LocalDataInitializer implements CommandLineRunner {

    private static final int DEMO_BLOCK1_AGE_DAYS = 20;
    private static final int DEMO_BLOCK1_HEIGHT_CM = 150;
    private static final int DEMO_BLOCK1_LENGTH_CM = 290;
    private static final int DEMO_BLOCK1_WIDTH_CM = 180;
    private static final int DEMO_BLOCK2_AGE_DAYS = 15;
    private static final int DEMO_BLOCK2_HEIGHT_CM = 140;
    private static final int DEMO_BLOCK2_LENGTH_CM = 280;
    private static final int DEMO_BLOCK2_WIDTH_CM = 170;
    private static final int DEMO_BLOCK3_HEIGHT_CM = 160;
    private static final int DEMO_BLOCK3_LENGTH_CM = 310;
    private static final int DEMO_BLOCK3_WIDTH_CM = 190;
    private static final double DEMO_LOT1_AREA_M2 = 45.50;
    private static final int DEMO_LOT1_QUANTITY = 20;
    private static final double DEMO_LOT1_TOTAL_COST = 34125.00;
    private static final double DEMO_LOT1_UNIT_COST = 750.00;
    private static final double DEMO_LOT2_AREA_M2 = 32.00;
    private static final int DEMO_LOT2_QUANTITY = 50;
    private static final double DEMO_LOT2_TOTAL_COST = 29440.00;
    private static final double DEMO_LOT2_UNIT_COST = 920.00;
    private static final double DEMO_SHIPMENT1_FREIGHT = 4500.00;
    private static final double DEMO_SHIPMENT2_FREIGHT = 6200.00;

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CostCenterRepository costCenterRepository;
    private final QuarryRepository quarryRepository;
    private final BlockRepository blockRepository;
    private final MachineRepository machineRepository;
    private final FactoryWorkOrderRepository factoryWorkOrderRepository;
    private final FactoryOperationRepository factoryOperationRepository;
    private final PasswordEncoder passwordEncoder;
    private final StockLocationRepository stockLocationRepository;
    private final CustomerRepository customerRepository;
    private final ProjectRepository projectRepository;
    private final MaterialLotRepository materialLotRepository;
    private final PalletRepository palletRepository;
    private final PalletItemRepository palletItemRepository;
    private final ShipmentRepository shipmentRepository;
    private final OperationDefinitionRepository operationDefinitionRepository;
    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(String... args) {
        log.info("Checking local database seed state...");
        dropCheckConstraintsOnH2();

        if (roleRepository.count() == 0) {
            initRoles();
        }

        if (userRepository.count() == 0) {
            initUsers();
        } else if (userRepository.findByEmail("admin@eimece.test").isEmpty()) {
            seedEimeceAdmin();
        }

        if (costCenterRepository.count() == 0) {
            initCostCenters();
        }

        if (quarryRepository.count() == 0) {
            initQuarriesAndBlocks();
        }

        if (machineRepository.count() == 0) {
            initFactoryOperations();
        }

        if (stockLocationRepository.count() == 0) {
            initStockLocations();
        }

        if (customerRepository.count() == 0) {
            initCustomersAndProjects();
        }

        if (palletRepository.count() == 0) {
            initPalletsAndShipments();
        }

        ensureStockLocations();

        if (operationDefinitionRepository.count() == 0) {
            initOperationDefinitions();
        }

        log.info("Local database initialization completed successfully.");
    }

    private void initRoles() {
        log.info("Seeding security roles...");
        List<Role> roles = List.of(
                Role.builder().name("ROLE_ADMIN").description("Sistem Yöneticisi - Tam Yetki").build(),
                Role.builder().name("ROLE_USER").description("Standart Kullanıcı").build(),
                Role.builder().name("ROLE_QUARRY_CHIEF").description("Ocak Şefi / Formeni").build(),
                Role.builder().name("ROLE_FACTORY_MANAGER").description("Fabrika Müdürü").build(),
                Role.builder().name("ROLE_OPERATOR").description("Makine Operatörü").build(),
                Role.builder().name("ROLE_WORKSHOP_CHIEF").description("Atölye Şefi").build(),
                Role.builder().name("ROLE_SITE_ENGINEER").description("Şantiye Şefi / Metraj Mühendisi").build(),
                Role.builder().name("ROLE_FINANCE").description("Maliyet & Finans Uzmanı").build(),
                Role.builder().name("ROLE_SALES").description("Satış & İhracat Sorumlusu").build(),
                Role.builder().name("ROLE_QC").description("Kalite Kontrol Uzmanı").build(),
                Role.builder().name("ROLE_EXECUTIVE").description("Genel Müdür / Şirket Ortağı").build()
        );
        roleRepository.saveAll(roles);
    }

    private void initUsers() {
        log.info("Seeding initial admin user...");
        Role adminRole = roleRepository.findByName("ROLE_ADMIN").orElseThrow();
        Role userRole = roleRepository.findByName("ROLE_USER").orElseThrow();
        Role execRole = roleRepository.findByName("ROLE_EXECUTIVE").orElseThrow();
        Role factoryRole = roleRepository.findByName("ROLE_FACTORY_MANAGER").orElseThrow();
        Role siteRole = roleRepository.findByName("ROLE_SITE_ENGINEER").orElseThrow();

        String encodedPassword = passwordEncoder.encode("changeit");

        User admin = User.builder()
                .username("admin")
                .email("admin@example.com")
                .password(encodedPassword)
                .firstName("Sistem")
                .lastName("Yöneticisi")
                .enabled(true)
                .deleted(false)
                .roles(new HashSet<>(Set.of(adminRole, userRole, execRole)))
                .build();

        User factoryMgr = User.builder()
                .username("factory_mgr")
                .email("fabrika@ozerler.com")
                .password(encodedPassword)
                .firstName("Ahmet")
                .lastName("Kaya")
                .enabled(true)
                .deleted(false)
                .roles(new HashSet<>(Set.of(factoryRole, userRole)))
                .build();

        User siteChief = User.builder()
                .username("site_chief")
                .email("santiye@ozerler.com")
                .password(encodedPassword)
                .firstName("Mehmet")
                .lastName("Demir")
                .enabled(true)
                .deleted(false)
                .roles(new HashSet<>(Set.of(siteRole, userRole)))
                .build();

        User eimeceAdmin = User.builder()
                .username("admin@eimece.test")
                .email("admin@eimece.test")
                .password(passwordEncoder.encode("B2u5c8JB"))
                .firstName("Eimece")
                .lastName("Admin")
                .enabled(true)
                .deleted(false)
                .roles(new HashSet<>(Set.of(adminRole, userRole, execRole, factoryRole, siteRole)))
                .build();

        userRepository.saveAll(List.of(admin, factoryMgr, siteChief, eimeceAdmin));
    }

    private void seedEimeceAdmin() {
        log.info("Seeding admin@eimece.test user...");
        Role adminRole = roleRepository.findByName("ROLE_ADMIN").orElseThrow();
        Role userRole = roleRepository.findByName("ROLE_USER").orElseThrow();
        Role execRole = roleRepository.findByName("ROLE_EXECUTIVE").orElseThrow();
        Role factoryRole = roleRepository.findByName("ROLE_FACTORY_MANAGER").orElseThrow();
        Role siteRole = roleRepository.findByName("ROLE_SITE_ENGINEER").orElseThrow();

        userRepository.save(User.builder()
                .username("admin@eimece.test")
                .email("admin@eimece.test")
                .password(passwordEncoder.encode("B2u5c8JB"))
                .firstName("Eimece")
                .lastName("Admin")
                .enabled(true)
                .deleted(false)
                .roles(new HashSet<>(Set.of(adminRole, userRole, execRole, factoryRole, siteRole)))
                .build());
    }

    private void initCostCenters() {
        log.info("Seeding cost centers...");
        List<CostCenter> costCenters =
                List.of(
                        CostCenter.builder()
                                .code("CC-001")
                                .name("Ocak & Çıkarma")
                                .monthlyBudget(new BigDecimal("500000.00"))
                                .description("Blok çıkarma masrafları")
                                .businessUnit(BusinessUnit.QUARRY)
                                .build(),
                        CostCenter.builder()
                                .code("CC-002")
                                .name("Fabrika Katrak & Dilimleme")
                                .monthlyBudget(new BigDecimal("450000.00"))
                                .description("Katrak lamaları, elektrik, kesim")
                                .businessUnit(BusinessUnit.FACTORY)
                                .build(),
                        CostCenter.builder()
                                .code("CC-003")
                                .name("Cila & Yüzey İşleme")
                                .monthlyBudget(new BigDecimal("350000.00"))
                                .description("Epoksi reçine, cila")
                                .businessUnit(BusinessUnit.FACTORY)
                                .build(),
                        CostCenter.builder()
                                .code("CC-004")
                                .name("Atölye & Ebatlama İmalatı")
                                .monthlyBudget(new BigDecimal("300000.00"))
                                .description("Köprü kesme diskleri, CNC")
                                .businessUnit(BusinessUnit.WORKSHOP)
                                .build(),
                        CostCenter.builder()
                                .code("CC-005")
                                .name("Şantiye & Montaj")
                                .monthlyBudget(new BigDecimal("600000.00"))
                                .description("Montaj işçilik puantajı")
                                .businessUnit(BusinessUnit.SITE)
                                .build(),
                        CostCenter.builder()
                                .code("CC-006")
                                .name("Lojistik & Nakliye")
                                .monthlyBudget(new BigDecimal("250000.00"))
                                .description("Ocak-fabrika-şantiye nakliye")
                                .businessUnit(null)
                                .build());
        costCenterRepository.saveAll(costCenters);
    }

    private void initQuarriesAndBlocks() {
        log.info("Seeding quarries and sample blocks...");
        Quarry q1 = Quarry.builder()
                .code("Q-MUG-01")
                .name("Yatağan Beyaz Ocağı")
                .location("Muğla - Yatağan")
                .specificGravity(new BigDecimal("2.70"))
                .licenseNo("MUG-2024-884")
                .build();

        Quarry q2 = Quarry.builder()
                .code("Q-AFY-01")
                .name("Afyon Şeker Ocağı")
                .location("Afyonkarahisar - İscehisar")
                .specificGravity(new BigDecimal("2.72"))
                .licenseNo("AFY-2022-102")
                .build();

        Quarry q3 = Quarry.builder()
                .code("Q-BUR-01")
                .name("Burdur Bej Ocağı")
                .location("Burdur - Karamanlı")
                .specificGravity(new BigDecimal("2.68"))
                .licenseNo("BUR-2023-455")
                .build();

        quarryRepository.saveAll(List.of(q1, q2, q3));

        Block b1 = Block.builder()
                .quarry(q1)
                .blockCode("BLK-2026-00125")
                .extractionDate(LocalDate.now().minusDays(DEMO_BLOCK1_AGE_DAYS))
                .widthCm(DEMO_BLOCK1_WIDTH_CM)
                .lengthCm(DEMO_BLOCK1_LENGTH_CM)
                .heightCm(DEMO_BLOCK1_HEIGHT_CM)
                .volumeM3(new BigDecimal("7.830"))
                .theoreticalWeightKg(new BigDecimal("21141.00"))
                .actualWeightKg(new BigDecimal("20850.00"))
                .weightDeviationPct(new BigDecimal("-1.37"))
                .stoneType("Muğla Beyaz")
                .colorTone("Ekstra Beyaz Kristalize")
                .qualityGrade(QualityGrade.A)
                .crackLevel(0)
                .status(BlockStatus.FACTORY_STOCK)
                .extractionCost(new BigDecimal("42000.00"))
                .transportCost(new BigDecimal("7200.00"))
                .totalCost(new BigDecimal("49200.00"))
                .notes("Homojen kristal yapıda, çatlaksız ayna bloğu.")
                .build();

        Block b2 = Block.builder()
                .quarry(q2)
                .blockCode("BLK-2026-00126")
                .extractionDate(LocalDate.now().minusDays(DEMO_BLOCK2_AGE_DAYS))
                .widthCm(DEMO_BLOCK2_WIDTH_CM)
                .lengthCm(DEMO_BLOCK2_LENGTH_CM)
                .heightCm(DEMO_BLOCK2_HEIGHT_CM)
                .volumeM3(new BigDecimal("6.664"))
                .theoreticalWeightKg(new BigDecimal("18126.00"))
                .actualWeightKg(new BigDecimal("18400.00"))
                .weightDeviationPct(new BigDecimal("1.51"))
                .stoneType("Afyon Şeker")
                .colorTone("Açık Krem Damarlı")
                .qualityGrade(QualityGrade.A)
                .crackLevel(1)
                .status(BlockStatus.SAWING)
                .extractionCost(new BigDecimal("38000.00"))
                .transportCost(new BigDecimal("6500.00"))
                .totalCost(new BigDecimal("44500.00"))
                .notes("Kılcal yüzey çatlağı epoksi hattında telafi edilebilir.")
                .build();

        Block b3 = Block.builder()
                .quarry(q3)
                .blockCode("BLK-2026-00127")
                .extractionDate(LocalDate.now().minusDays(5))
                .widthCm(DEMO_BLOCK3_WIDTH_CM)
                .lengthCm(DEMO_BLOCK3_LENGTH_CM)
                .heightCm(DEMO_BLOCK3_HEIGHT_CM)
                .volumeM3(new BigDecimal("9.424"))
                .theoreticalWeightKg(new BigDecimal("25256.00"))
                .actualWeightKg(new BigDecimal("25100.00"))
                .weightDeviationPct(new BigDecimal("-0.62"))
                .stoneType("Burdur Bej")
                .colorTone("Homojen Açık Bej")
                .qualityGrade(QualityGrade.EXTRA)
                .crackLevel(0)
                .status(BlockStatus.QUARRY)
                .extractionCost(new BigDecimal("52000.00"))
                .transportCost(BigDecimal.ZERO)
                .totalCost(new BigDecimal("52000.00"))
                .notes("Ocak sahasında sevk bekliyor.")
                .build();

        blockRepository.saveAll(List.of(b1, b2, b3));
    }

    private void initFactoryOperations() {
        log.info("Seeding factory machines, work orders and operations...");
        Machine m1 = Machine.builder()
                .code("M-KAT-01")
                .name("Katrak-01 (80 Lama)")
                .businessUnit(BusinessUnit.FACTORY)
                .machineType(MachineType.GANGSAW)
                .active(true)
                .notes("Ana katrak kesim tezgahı")
                .build();

        Machine m2 = Machine.builder()
                .code("M-KAT-02")
                .name("Katrak-02 (Simel)")
                .businessUnit(BusinessUnit.FACTORY)
                .machineType(MachineType.GANGSAW)
                .active(true)
                .notes("İkinci katrak kesim tezgahı")
                .build();

        Machine m3 = Machine.builder()
                .code("M-ST-01")
                .name("ST Kesim-01")
                .businessUnit(BusinessUnit.FACTORY)
                .machineType(MachineType.ST)
                .active(true)
                .notes("Blok dilme ve şerit kesme")
                .build();

        Machine m4 = Machine.builder()
                .code("M-POL-01")
                .name("Plaka Silim Hattı (Barsanti)")
                .businessUnit(BusinessUnit.FACTORY)
                .machineType(MachineType.SLAB_POLISHING)
                .active(true)
                .notes("16 kafalı plaka silim ve cila")
                .build();

        machineRepository.saveAll(List.of(m1, m2, m3, m4));

        List<Block> blocks = BoundedReads.all(blockRepository);
        if (blocks.isEmpty()) {
            return;
        }

        Block b1 = blocks.get(0);
        b1.setStatus(BlockStatus.SAWING);
        blockRepository.save(b1);

        FactoryWorkOrder fwo1 = FactoryWorkOrder.builder()
                .orderNo("FWO-2026-001")
                .block(b1)
                .acceptedAt(LocalDate.now().minusDays(2))
                .assignedMachine(m1)
                .status(FactoryWorkOrderStatus.IN_PROGRESS)
                .responsibleName("Ahmet Kaya")
                .notes("2 cm plaka kesim iş emri")
                .build();

        FactoryWorkOrder fwo2 = null;
        if (blocks.size() > 1) {
            Block b2 = blocks.get(1);
            fwo2 = FactoryWorkOrder.builder()
                    .orderNo("FWO-2026-002")
                    .block(b2)
                    .acceptedAt(LocalDate.now().minusDays(1))
                    .assignedMachine(m2)
                    .status(FactoryWorkOrderStatus.ASSIGNED)
                    .responsibleName("Ahmet Kaya")
                    .notes("2 cm plaka kesim iş emri")
                    .build();
        }

        fwo1 = factoryWorkOrderRepository.saveAndFlush(fwo1);
        if (fwo2 != null) {
            fwo2 = factoryWorkOrderRepository.saveAndFlush(fwo2);
        }

        FactoryOperation op1 = FactoryOperation.builder()
                .workOrder(fwo1)
                .processType(FactoryProcessType.GANGSAW_CUTTING)
                .machine(m1)
                .operatorName("Ahmet Usta")
                .inputQuantity(Objects.requireNonNullElse(b1.getActualTonnage(), new BigDecimal("20.85")))
                .inputUnit(QuantityUnit.TON)
                .outputQuantity(BigDecimal.ZERO)
                .outputUnit(QuantityUnit.SQUARE_METER)
                .wasteQuantity(BigDecimal.ZERO)
                .wasteUnit(QuantityUnit.TON)
                .status(OperationStatus.IN_PROGRESS)
                .startedAt(LocalDateTime.now().minusHours(3))
                .build();

        FactoryOperation op2 = null;
        if (fwo2 != null) {
            Block b2 = blocks.get(1);
            op2 = FactoryOperation.builder()
                    .workOrder(fwo2)
                    .processType(FactoryProcessType.GANGSAW_CUTTING)
                    .machine(m2)
                    .operatorName("Mehmet Usta")
                    .inputQuantity(Objects.requireNonNullElse(b2.getActualTonnage(), new BigDecimal("18.40")))
                    .inputUnit(QuantityUnit.TON)
                    .outputQuantity(BigDecimal.ZERO)
                    .outputUnit(QuantityUnit.SQUARE_METER)
                    .wasteQuantity(BigDecimal.ZERO)
                    .wasteUnit(QuantityUnit.TON)
                    .status(OperationStatus.PLANNED)
                    .build();
        }

        factoryOperationRepository.save(op1);
        if (op2 != null) {
            factoryOperationRepository.save(op2);
        }
    }

    private void initStockLocations() {
        log.info("Seeding stock locations...");
        stockLocationRepository.saveAll(List.of(
                StockLocation.builder()
                        .code(Constants.STOCK_LOCATION_PALLET_STOCK_YARD)
                        .name("Paletli Stok Sahası")
                        .businessUnit(BusinessUnit.FACTORY)
                        .locationType(StockLocationType.PALLET_STOCK_YARD)
                        .active(true)
                        .build(),
                StockLocation.builder()
                        .code("FAB-MAMUL")
                        .name("Fabrika Mamul Depo")
                        .businessUnit(BusinessUnit.FACTORY)
                        .locationType(StockLocationType.WORKSHOP_STOCK)
                        .active(true)
                        .build()
        ));
    }

    private void initCustomersAndProjects() {
        log.info("Seeding customers and projects...");
        Customer c1 = customerRepository.save(Customer.builder()
                .customerCode("MST-001")
                .companyName("Özbay Yapı Mimarlık A.Ş.")
                .contactPerson("Mehmet Özbay")
                .phone("0532 111 22 33")
                .email("info@ozbayyapi.com")
                .customerType(CustomerType.CONSTRUCTION)
                .build());

        Customer c2 = customerRepository.save(Customer.builder()
                .customerCode("MST-002")
                .companyName("Akkaya Proje & Mühendislik Ltd.")
                .contactPerson("Selin Akkaya")
                .phone("0533 444 55 66")
                .email("selin@akkayaproje.com")
                .customerType(CustomerType.DEALER)
                .build());

        projectRepository.save(Project.builder()
                .projectCode("PRJ-001")
                .name("Vadi Konakları Projesi")
                .customerName(c1.getCompanyName())
                .customer(c1)
                .status(ProjectStatus.ACTIVE)
                .build());

        projectRepository.save(Project.builder()
                .projectCode("PRJ-002")
                .name("Marina Towers Projesi")
                .customerName(c2.getCompanyName())
                .customer(c2)
                .status(ProjectStatus.ACTIVE)
                .build());
    }

    private void initPalletsAndShipments() {
        log.info("Seeding pallets, lots, and shipments...");
        Customer c1 = customerRepository.findByCustomerCode("MST-001").orElse(null);
        Customer c2 = customerRepository.findByCustomerCode("MST-002").orElse(null);
        StockLocation yard =
                stockLocationRepository
                        .findByLocationTypeAndActiveTrue(StockLocationType.PALLET_STOCK_YARD)
                        .orElse(null);

        materialLotRepository.save(MaterialLot.builder()
                .lotCode("LOT-2026-001")
                .productForm(ProductForm.SLAB)
                .stoneType("Muğla Beyaz")
                .quantity(DEMO_LOT1_QUANTITY)
                .totalAreaM2(BigDecimal.valueOf(DEMO_LOT1_AREA_M2))
                .unitCost(BigDecimal.valueOf(DEMO_LOT1_UNIT_COST))
                .totalCost(BigDecimal.valueOf(DEMO_LOT1_TOTAL_COST))
                .status(MaterialLotStatus.AVAILABLE)
                .build());

        MaterialLot lot2 = materialLotRepository.save(MaterialLot.builder()
                .lotCode("LOT-2026-002")
                .productForm(ProductForm.SIZED_PRODUCT)
                .stoneType("Afyon Bal")
                .quantity(DEMO_LOT2_QUANTITY)
                .totalAreaM2(BigDecimal.valueOf(DEMO_LOT2_AREA_M2))
                .unitCost(BigDecimal.valueOf(DEMO_LOT2_UNIT_COST))
                .totalCost(BigDecimal.valueOf(DEMO_LOT2_TOTAL_COST))
                .status(MaterialLotStatus.PALLETIZED)
                .build());

        Pallet p1 = palletRepository.save(Pallet.builder()
                .palletCode("PAL-2026-001")
                .customer(c1)
                .warehouseLocation("A Blok - 1. Koridor")
                .currentLocation(yard)
                .packagingType(PackagingType.EXPORT_CRATE)
                .status("READY")
                .build());

        palletItemRepository.save(PalletItem.builder()
                .pallet(p1)
                .materialLot(lot2)
                .quantity(DEMO_LOT2_QUANTITY)
                .areaM2(BigDecimal.valueOf(DEMO_LOT2_AREA_M2))
                .build());

        palletRepository.save(Pallet.builder()
                .palletCode("PAL-2026-002")
                .customer(c2)
                .warehouseLocation("B Blok - 3. Koridor")
                .currentLocation(yard)
                .packagingType(PackagingType.A_FRAME)
                .status("SHIPPED")
                .build());

        shipmentRepository.save(Shipment.builder()
                .waybillNo("IRS-2026-0081")
                .customer(c1)
                .vehiclePlate("34 OZR 101")
                .driverName("Mehmet Yılmaz")
                .departureTime(LocalDateTime.now().minusHours(3))
                .freightCost(BigDecimal.valueOf(DEMO_SHIPMENT1_FREIGHT))
                .deliveryStatus("IN_TRANSIT")
                .build());

        shipmentRepository.save(Shipment.builder()
                .waybillNo("IRS-2026-0074")
                .customer(c2)
                .vehiclePlate("06 MRB 450")
                .driverName("Ali Çelik")
                .departureTime(LocalDateTime.now().minusDays(1))
                .freightCost(BigDecimal.valueOf(DEMO_SHIPMENT2_FREIGHT))
                .deliveryStatus("DELIVERED")
                .build());
    }

    private void dropCheckConstraintsOnH2() {
        // Convert all legacy H2 ENUM columns to VARCHAR(50) so newly added Java enum values
        // (e.g. READY_FOR_DISPATCH, INTERNAL_TRANSFER, etc.) never trigger H2 value-not-permitted errors.
        try {
            List<java.util.Map<String, Object>> enumColumns = jdbcTemplate.queryForList(
                    "SELECT TABLE_NAME, COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE LOWER(TABLE_SCHEMA) = 'public' AND LOWER(DATA_TYPE) = 'enum'"
            );
            for (java.util.Map<String, Object> col : enumColumns) {
                Object rawTable = col.get("TABLE_NAME");
                if (rawTable == null) {
                    rawTable = col.get("table_name");
                }
                Object rawCol = col.get("COLUMN_NAME");
                if (rawCol == null) {
                    rawCol = col.get("column_name");
                }
                String tableName = String.valueOf(rawTable);
                String columnName = String.valueOf(rawCol);
                if (tableName == null || columnName == null || "null".equals(tableName) || "null".equals(columnName)) {
                    continue;
                }
                String alterSql = "ALTER TABLE \"" + tableName + "\" ALTER COLUMN \"" + columnName + "\" VARCHAR(50)";
                try {
                    jdbcTemplate.execute(alterSql);
                    log.info("Converted H2 ENUM column to VARCHAR(50): {}.{}", tableName, columnName);
                } catch (Exception e) {
                    log.debug("H2 ENUM conversion skipped for {}.{}: {}", tableName, columnName, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.debug("H2 ENUM scan skipped: {}", e.getMessage());
        }

        List<String> alterStatements = List.of(
                "ALTER TABLE stock_locations ALTER COLUMN location_type VARCHAR(50)",
                "ALTER TABLE stock_items ALTER COLUMN product_type VARCHAR(50)",
                "ALTER TABLE stock_items ALTER COLUMN quarry_category VARCHAR(50)",
                "ALTER TABLE blocks ALTER COLUMN status VARCHAR(50)",
                "ALTER TABLE slabs ALTER COLUMN status VARCHAR(50)",
                "ALTER TABLE slabs ADD COLUMN IF NOT EXISTS piece_count INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE slabs ADD COLUMN IF NOT EXISTS stock_location_id BIGINT",
                "ALTER TABLE slabs ADD COLUMN IF NOT EXISTS stone_type VARCHAR(100)",
                "ALTER TABLE invoices ADD COLUMN IF NOT EXISTS stock_processed BOOLEAN NOT NULL DEFAULT FALSE",
                "ALTER TABLE invoices ADD COLUMN IF NOT EXISTS tax_amount NUMERIC(16,2) NOT NULL DEFAULT 0",
                "ALTER TABLE invoices ADD COLUMN IF NOT EXISTS direct_expense BOOLEAN DEFAULT FALSE",
                "ALTER TABLE invoices ADD COLUMN IF NOT EXISTS quarry_category VARCHAR(50)",
                "ALTER TABLE invoices ALTER COLUMN quarry_category VARCHAR(50)",
                "ALTER TABLE invoice_items ADD COLUMN IF NOT EXISTS waste_quantity NUMERIC(14,4) DEFAULT 0",
                "ALTER TABLE invoice_items ADD COLUMN IF NOT EXISTS width_cm NUMERIC(10,2)",
                "ALTER TABLE invoice_items ADD COLUMN IF NOT EXISTS calculated_m2 NUMERIC(12,4)",
                "ALTER TABLE checks ADD COLUMN IF NOT EXISTS business_unit VARCHAR(30)",
                "ALTER TABLE collections ADD COLUMN IF NOT EXISTS business_unit VARCHAR(30)",
                "ALTER TABLE customers ADD COLUMN IF NOT EXISTS business_unit VARCHAR(30)",
                "ALTER TABLE customers ADD COLUMN IF NOT EXISTS customer_type_code VARCHAR(60)",
                "ALTER TABLE suppliers ADD COLUMN IF NOT EXISTS business_unit VARCHAR(30)",
                "ALTER TABLE invoices ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE cari_transactions ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE collections ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE production_orders ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE factory_work_orders ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE operation_work_orders ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_secret_encrypted VARCHAR(512)",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_enabled BOOLEAN NOT NULL DEFAULT FALSE",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_setup_completed BOOLEAN NOT NULL DEFAULT FALSE",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS totp_last_used_step BIGINT",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS failed_login_attempts INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS locked_until TIMESTAMP"
        );
        for (String sql : alterStatements) {
            try {
                jdbcTemplate.execute(sql);
                log.info("Successfully executed H2 migration: {}", sql);
            } catch (Exception e) {
                log.debug("H2 column migration skipped for '{}': {}", sql, e.getMessage());
            }
        }

        List<String> checkTables = List.of(
                "STOCK_LOCATIONS", "STOCK_ITEMS", "INVOICES", "EXPENSES",
                "BLOCKS", "SLABS", "CHECKS", "COLLECTIONS");
        for (String table : checkTables) {
            try {
                List<String> constraintNames = jdbcTemplate.queryForList(
                        "SELECT CONSTRAINT_NAME FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS "
                        + "WHERE UPPER(TABLE_NAME) = ? AND CONSTRAINT_TYPE = 'CHECK'",
                        String.class, table
                );
                for (String cName : constraintNames) {
                    log.info("Dropping legacy check constraint on {}: {}", table, cName);
                    String lowerTable = table.toLowerCase(java.util.Locale.ROOT);
                    jdbcTemplate.execute("ALTER TABLE " + lowerTable + " DROP CONSTRAINT " + cName);
                }
            } catch (Exception e) {
                log.debug("Check constraint cleanup skipped for {}: {}", table, e.getMessage());
            }
        }

        try {
            jdbcTemplate.execute(
                    "UPDATE slabs SET piece_count = 1 WHERE piece_count IS NULL");
            jdbcTemplate.execute(
                    "UPDATE slabs s SET stone_type = (SELECT b.stone_type FROM blocks b WHERE b.id = s.block_id) "
                            + "WHERE s.stone_type IS NULL AND s.block_id IS NOT NULL");
            jdbcTemplate.execute(
                    "UPDATE slabs SET stock_location_id = ("
                            + "SELECT id FROM stock_locations WHERE location_type = 'SLAB_STOCK_YARD' "
                            + "ORDER BY id ASC LIMIT 1) WHERE stock_location_id IS NULL");
        } catch (Exception e) {
            log.debug("H2 slab backfill skipped: {}", e.getMessage());
        }
    }

    private void ensureStockLocations() {
        if (!stockLocationRepository.existsByCode("OCK-MZ-01")) {
            stockLocationRepository.save(StockLocation.builder()
                    .code("OCK-MZ-01")
                    .name("Ocak Mazot Deposu")
                    .businessUnit(BusinessUnit.QUARRY)
                    .locationType(StockLocationType.QUARRY_FUEL_TANK)
                    .active(true)
                    .build());
        }
        if (!stockLocationRepository.existsByCode("OCK-SRF-01")) {
            stockLocationRepository.save(StockLocation.builder()
                    .code("OCK-SRF-01")
                    .name("Ocak Sarf Malzeme Deposu")
                    .businessUnit(BusinessUnit.QUARRY)
                    .locationType(StockLocationType.QUARRY_CONSUMABLES_WAREHOUSE)
                    .active(true)
                    .build());
        }
        if (!stockLocationRepository.existsByCode("FAB-EBATLI")) {
            stockLocationRepository.save(StockLocation.builder()
                    .code("FAB-EBATLI")
                    .name("Fabrika Ebatlı Stok Sahası")
                    .businessUnit(BusinessUnit.FACTORY)
                    .locationType(StockLocationType.SIZED_STOCK_YARD)
                    .active(true)
                    .build());
        }
    }

    private void initOperationDefinitions() {
        log.info("Seeding surface and edge operation definitions...");
        List<OperationDefinition> defs =
                List.of(
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("HONLU")
                                .name("Honlu")
                                .displayOrder(1)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("CILALI")
                                .name("Cilalı")
                                .displayOrder(2)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("FIRCALI")
                                .name("Fırçalı")
                                .displayOrder(3)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("KUMLAMA")
                                .name("Kumlama")
                                .displayOrder(4)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("LEATHER")
                                .name("Leather / Patinato")
                                .displayOrder(5)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("SURFACE_OPERATION")
                                .code("SURFACE_DIGER")
                                .name("Diğer")
                                .displayOrder(6)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("EDGE_OPERATION")
                                .code("DUZ")
                                .name("Düz")
                                .displayOrder(1)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("EDGE_OPERATION")
                                .code("PAH")
                                .name("Pah")
                                .displayOrder(2)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("EDGE_OPERATION")
                                .code("PROFIL")
                                .name("Profil")
                                .displayOrder(3)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("EDGE_OPERATION")
                                .code("YUVARLATMA")
                                .name("Yuvarlatma")
                                .displayOrder(4)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("EDGE_OPERATION")
                                .code("EDGE_DIGER")
                                .name("Diğer")
                                .displayOrder(5)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("UNIT")
                                .code("MT")
                                .name("m.t.")
                                .displayOrder(1)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("UNIT")
                                .code("M2")
                                .name("m²")
                                .displayOrder(2)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("UNIT")
                                .code("M3")
                                .name("m³")
                                .displayOrder(3)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("UNIT")
                                .code("TON")
                                .name("ton")
                                .displayOrder(4)
                                .active(true)
                                .build(),
                        OperationDefinition.builder()
                                .category("UNIT")
                                .code("ADET")
                                .name("adet")
                                .displayOrder(5)
                                .active(true)
                                .build());
        operationDefinitionRepository.saveAll(defs);
    }
}
