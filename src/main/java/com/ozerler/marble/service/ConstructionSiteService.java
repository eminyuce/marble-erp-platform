package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.domain.SiteProfitAndLoss;
import com.ozerler.marble.dto.view.SiteViews;
import com.ozerler.marble.mapper.SiteMapper;
import com.ozerler.marble.model.ConstructionSiteStonePlan;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.MaterialLot;
import com.ozerler.marble.model.Pallet;
import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.ProjectLocation;
import com.ozerler.marble.model.SiteInstallation;
import com.ozerler.marble.model.SiteSupplyAllocation;
import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.StockReservation;
import com.ozerler.marble.model.enums.ExpenseCategory;
import com.ozerler.marble.model.enums.MaterialLotStatus;
import com.ozerler.marble.model.enums.ProjectStatus;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.model.enums.SupplyRoute;
import com.ozerler.marble.model.enums.SurfaceFinish;
import com.ozerler.marble.repository.ConstructionSiteStonePlanRepository;
import com.ozerler.marble.repository.CostTransactionRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.InvoiceRepository;
import com.ozerler.marble.repository.MaterialLotRepository;
import com.ozerler.marble.repository.PalletRepository;
import com.ozerler.marble.repository.ProjectLocationRepository;
import com.ozerler.marble.repository.ProjectRepository;
import com.ozerler.marble.repository.SiteConsumptionRepository;
import com.ozerler.marble.repository.SiteInstallationRepository;
import com.ozerler.marble.repository.SiteSupplyAllocationRepository;
import com.ozerler.marble.repository.SlabRepository;
import com.ozerler.marble.repository.StockReservationRepository;
import com.ozerler.marble.util.MessageUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class ConstructionSiteService extends AbstractService {

    private final ProjectRepository projectRepository;
    private final SiteMapper siteMapper;
    private final ProjectLocationRepository projectLocationRepository;
    private final ConstructionSiteStonePlanRepository stonePlanRepository;
    private final SiteSupplyAllocationRepository allocationRepository;
    private final SiteInstallationRepository installationRepository;
    private final SiteConsumptionRepository consumptionRepository;
    private final CostTransactionRepository costTransactionRepository;
    private final CustomerRepository customerRepository;
    private final StockReservationRepository stockReservationRepository;
    private final SlabRepository slabRepository;
    private final MaterialLotRepository materialLotRepository;
    private final PalletRepository palletRepository;
    private final ProjectSiteService projectSiteService;
    private final InvoiceRepository invoiceRepository;
    private final MediaAssociationService mediaAssociationService;

    @Transactional
    public void deleteProject(Long id) {
        Project project = projectSiteService.getProjectById(id);
        if (invoiceRepository != null && invoiceRepository.existsByProjectId(id)) {
            throw new IllegalStateException(
                    "Bu şantiyeye bağlı fatura kayıtları bulunmaktadır. İlişkili verilerin korunması için şantiye "
                            + "silinemez.");
        }

        installationRepository.deleteAll(installationRepository.findByProjectIdOrderByInstalledOnDesc(id));

        List<ConstructionSiteStonePlan> plans = stonePlanRepository.findByProjectIdOrderByIdAsc(id);
        for (ConstructionSiteStonePlan plan : plans) {
            allocationRepository.deleteAll(allocationRepository.findByStonePlanId(plan.getId()));
        }
        stonePlanRepository.deleteAll(plans);

        stockReservationRepository.deleteAll(stockReservationRepository.findByProjectId(id));
        consumptionRepository.deleteAll(consumptionRepository.findByProjectId(id));
        costTransactionRepository.deleteAll(costTransactionRepository.findByProjectId(id));

        List<ProjectLocation> locations = projectLocationRepository.findByProjectId(id);
        for (ProjectLocation loc : locations) {
            loc.setParent(null);
        }
        projectLocationRepository.saveAll(locations);
        projectLocationRepository.deleteAll(locations);

        projectRepository.delete(project);
        log.info("Project deleted successfully: ID={}, Code={}", id, project.getProjectCode());
    }

    @Transactional
    public Project updateProject(Long id, String projectCode, String name, String customerName, Long customerId,
                                 BigDecimal contractValue, BigDecimal estimatedCost,
                                 LocalDate startDate, LocalDate deliveryDate, String notes, ProjectStatus status) {
        Project project = projectSiteService.getProjectById(id);
        project.setProjectCode(projectCode.trim());
        project.setName(name.trim());
        if (customerId != null) {
            Customer customer =
                    customerRepository
                            .findById(customerId)
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    MessageUtils.getMessage(
                                                            "error.customer.not_found",
                                                            customerId)));
            project.setCustomer(customer);
            project.setCustomerName(customer.getCompanyName());
        } else if (customerName != null) {
            project.setCustomerName(customerName.trim());
        }
        project.setContractValue(Objects.requireNonNullElse(contractValue, BigDecimal.ZERO));
        project.setEstimatedCost(Objects.requireNonNullElse(estimatedCost, BigDecimal.ZERO));
        project.setStartDate(startDate);
        project.setDeliveryDate(deliveryDate);
        project.setNotes(notes);
        if (status != null) {
            project.setStatus(status);
        }
        Project saved = projectRepository.save(project);
        if (mediaAssociationService != null) {
            mediaAssociationService.sync("PROJECT", saved.getId(), "NOTES", notes);
        }
        recalculateActualCost(saved.getId());
        return saved;
    }

    @Transactional
    public ConstructionSiteStonePlan addStonePlan(
            Long projectId,
            Long locationId,
            String stoneType,
            SurfaceFinish surfaceFinish,
            BigDecimal widthCm,
            BigDecimal lengthCm,
            BigDecimal plannedAreaM2,
            BigDecimal scrapPercent,
            SupplyRoute supplyRoute,
            String notes) {
        Project project = projectSiteService.getProjectById(projectId);
        ProjectLocation location =
                projectLocationRepository
                        .findById(locationId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.location.not_found", locationId)));
        BigDecimal planned;
        if (plannedAreaM2 != null) {
            planned = plannedAreaM2;
        } else {
            planned = BigDecimal.ZERO;
        }
        BigDecimal scrap;
        if (scrapPercent != null) {
            scrap = scrapPercent;
        } else {
            scrap = BigDecimal.ZERO;
        }
        BigDecimal required =
                projectSiteService.calculateProductionRequirement(
                        planned, scrap, BigDecimal.ZERO, BigDecimal.ZERO);
        return stonePlanRepository.save(ConstructionSiteStonePlan.builder()
                .project(project)
                .location(location)
                .stoneType(stoneType)
                .surfaceFinish(surfaceFinish)
                .widthCm(widthCm)
                .lengthCm(lengthCm)
                .plannedAreaM2(planned)
                .scrapPercent(scrap)
                .requiredAreaM2(required)
                .supplyRoute(Objects.requireNonNullElse(supplyRoute, SupplyRoute.INTERNAL_PRODUCTION))
                .notes(notes)
                .build());
    }

    @Transactional
    public SiteSupplyAllocation allocateReservation(Long planId, Long slabId, BigDecimal areaM2) {
        ConstructionSiteStonePlan plan =
                stonePlanRepository
                        .findById(planId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.site.plan.not_found", planId)));
        Slab slab =
                slabRepository
                        .findById(slabId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.slab.not_found", slabId)));
        List<StockReservation> active = stockReservationRepository.findByStatus("ACTIVE").stream()
                .filter(reservation -> reservation.getSlab() != null && slabId.equals(reservation.getSlab().getId()))
                .toList();
        if (!active.isEmpty()) {
            throw new IllegalArgumentException(MessageUtils.getMessage("error.reservation.active_exists"));
        }
        BigDecimal reservedAreaM2;
        if (areaM2 != null) {
            reservedAreaM2 = areaM2;
        } else {
            reservedAreaM2 = slab.getSurfaceAreaM2();
        }
        StockReservation reservation = stockReservationRepository.save(StockReservation.builder()
                .slab(slab)
                .project(plan.getProject())
                .reservedAreaM2(reservedAreaM2)
                .status("ACTIVE")
                .build());
        slab.setStatus(SlabStatus.RESERVED);
        materialLotRepository.findBySlabId(slabId).ifPresent(lot -> lot.setStatus(MaterialLotStatus.RESERVED));
        return allocationRepository.save(SiteSupplyAllocation.builder()
                .stonePlan(plan)
                .stockReservation(reservation)
                .allocatedAreaM2(reservation.getReservedAreaM2())
                .build());
    }

    @Transactional
    public SiteInstallation recordInstallation(Long projectId, Long locationId, Long materialLotId, Long palletId,
                                               BigDecimal installedAreaM2, BigDecimal wasteAreaM2,
                                               LocalDate installedOn, String crewName, String notes) {
        Project project = projectSiteService.getProjectById(projectId);
        ProjectLocation location =
                projectLocationRepository
                        .findById(locationId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                MessageUtils.getMessage(
                                                        "error.location.not_found", locationId)));
        Objects.requireNonNull(installedAreaM2, MessageUtils.getMessage("error.site.install.area.required"));
        MaterialLot lot;
        if (materialLotId != null) {
            lot = materialLotRepository.findById(materialLotId).orElse(null);
        } else {
            lot = null;
        }
        Pallet pallet;
        if (palletId != null) {
            pallet = palletRepository.findById(palletId).orElse(null);
        } else {
            pallet = null;
        }
        LocalDate installedOnValue;
        if (installedOn != null) {
            installedOnValue = installedOn;
        } else {
            installedOnValue = LocalDate.now();
        }
        SiteInstallation installation = installationRepository.save(SiteInstallation.builder()
                .project(project)
                .location(location)
                .materialLot(lot)
                .pallet(pallet)
                .installedAreaM2(installedAreaM2)
                .wasteAreaM2(Objects.requireNonNullElse(wasteAreaM2, BigDecimal.ZERO))
                .installedOn(installedOnValue)
                .crewName(crewName)
                .notes(notes)
                .build());
        BigDecimal installed;
        if (location.getInstalledAreaM2() != null) {
            installed = location.getInstalledAreaM2();
        } else {
            installed = BigDecimal.ZERO;
        }
        location.setInstalledAreaM2(installed.add(installedAreaM2));
        if (lot != null) {
            lot.setStatus(MaterialLotStatus.INSTALLED);
        }
        recalculateActualCost(projectId);
        return installation;
    }

    @Transactional
    public BigDecimal recalculateActualCost(Long projectId) {
        Project project = projectSiteService.getProjectById(projectId);
        BigDecimal consumptions = consumptionRepository.getTotalConsumptionByProject(projectId);
        BigDecimal expenses = costTransactionRepository.sumByProjectId(projectId);
        BigDecimal total = Objects.requireNonNullElse(consumptions, BigDecimal.ZERO)
                .add(Objects.requireNonNullElse(expenses, BigDecimal.ZERO));
        project.setActualCost(total);
        projectRepository.save(project);
        return total;
    }

    @Transactional(readOnly = true)
    public List<ConstructionSiteStonePlan> plansFor(Long projectId) {
        return stonePlanRepository.findByProjectIdOrderByIdAsc(projectId);
    }

    @Transactional(readOnly = true)
    public List<SiteInstallation> installationsFor(Long projectId) {
        return installationRepository.findByProjectIdOrderByInstalledOnDesc(projectId);
    }

    @Transactional(readOnly = true)
    public SiteProfitAndLoss.Result profitAndLoss(Long projectId) {
        Project project = projectSiteService.getProjectById(projectId);
        Map<ExpenseCategory, BigDecimal> categories = new EnumMap<>(ExpenseCategory.class);
        for (Object[] row : costTransactionRepository.sumCategoriesByProjectId(projectId)) {
            if (row[0] instanceof ExpenseCategory category) {
                categories.put(category, (BigDecimal) row[1]);
            }
        }
        return SiteProfitAndLoss.calculate(
                categories.getOrDefault(ExpenseCategory.MATERIAL, BigDecimal.ZERO),
                categories.getOrDefault(ExpenseCategory.LABOR, BigDecimal.ZERO),
                categories.getOrDefault(ExpenseCategory.TAX, BigDecimal.ZERO),
                categories.getOrDefault(ExpenseCategory.CONSUMABLE, BigDecimal.ZERO),
                categories.getOrDefault(ExpenseCategory.TRANSPORTATION, BigDecimal.ZERO),
                categories.getOrDefault(ExpenseCategory.OTHER, BigDecimal.ZERO)
                        .add(categories.getOrDefault(ExpenseCategory.MAINTENANCE, BigDecimal.ZERO)),
                project.getContractValue());
    }

    public List<Customer> customers() {
        return BoundedReads.all(customerRepository, Sort.by("companyName"));
    }

    /**
     * Same as {@code plansFor}, copied into a view inside the transaction.
     *
     * @param projectId see {@code plansFor}
     * @return the view
     */
    @Transactional(readOnly = true)
    public List<SiteViews.PlanView> planViewsFor(Long projectId) {
        return plansFor(projectId).stream().map(siteMapper::toPlan).toList();
    }

    /**
     * Same as {@code installationsFor}, copied into a view inside the transaction.
     *
     * @param projectId see {@code installationsFor}
     * @return the view
     */
    @Transactional(readOnly = true)
    public List<SiteViews.InstallationView> installationViewsFor(Long projectId) {
        return installationsFor(projectId).stream().map(siteMapper::toInstallation).toList();
    }
}
