package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.dto.CostCenterDto;
import com.ozerler.marble.dto.CustomerDto;
import com.ozerler.marble.dto.MachineDto;
import com.ozerler.marble.dto.QuarryDto;
import com.ozerler.marble.dto.StockLocationDto;
import com.ozerler.marble.dto.SupplierDto;
import com.ozerler.marble.dto.TabulatorResponse;
import com.ozerler.marble.dto.form.CostCenterForm;
import com.ozerler.marble.dto.form.CustomerForm;
import com.ozerler.marble.dto.form.MachineForm;
import com.ozerler.marble.dto.form.QuarryForm;
import com.ozerler.marble.dto.form.StockLocationForm;
import com.ozerler.marble.dto.form.SupplierForm;
import com.ozerler.marble.mapper.CostCenterMapper;
import com.ozerler.marble.mapper.CustomerMapper;
import com.ozerler.marble.mapper.MachineMapper;
import com.ozerler.marble.mapper.QuarryMapper;
import com.ozerler.marble.mapper.StockLocationMapper;
import com.ozerler.marble.mapper.SupplierMapper;
import com.ozerler.marble.model.CostCenter;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.Machine;
import com.ozerler.marble.model.Quarry;
import com.ozerler.marble.model.StockLocation;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.model.enums.SupplierType;
import com.ozerler.marble.repository.BlockCustomerMarkRepository;
import com.ozerler.marble.repository.BlockRepository;
import com.ozerler.marble.repository.CollectionRecordRepository;
import com.ozerler.marble.repository.CostCenterRepository;
import com.ozerler.marble.repository.CostTransactionRepository;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.InvoiceRepository;
import com.ozerler.marble.repository.MachineFuelEntryRepository;
import com.ozerler.marble.repository.MachineRepository;
import com.ozerler.marble.repository.PurchaseOrderRepository;
import com.ozerler.marble.repository.QuarryRepository;
import com.ozerler.marble.repository.SalesOrderRepository;
import com.ozerler.marble.repository.StockLocationRepository;
import com.ozerler.marble.repository.SupplierRepository;
import com.ozerler.marble.util.GridPages;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class MasterDataService extends AbstractService {

    private static final Set<String> CORE_STOCK_LOCATION_CODES = Set.of(
            Constants.STOCK_LOCATION_PRODUCTION_YARD,
            Constants.STOCK_LOCATION_DISPATCH_YARD,
            Constants.STOCK_LOCATION_FACTORY_BLOCK_YARD,
            Constants.STOCK_LOCATION_SLAB_STOCK_YARD,
            Constants.STOCK_LOCATION_PALLET_STOCK_YARD,
            Constants.STOCK_LOCATION_WORKSHOP_STOCK
    );

    private final MachineRepository machineRepository;
    private final StockLocationRepository stockLocationRepository;
    private final QuarryRepository quarryRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final CostCenterRepository costCenterRepository;

    private final MachineFuelEntryRepository machineFuelEntryRepository;
    private final BlockRepository blockRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final CostTransactionRepository costTransactionRepository;
    private final BlockCustomerMarkRepository blockCustomerMarkRepository;
    private final InvoiceRepository invoiceRepository;
    private final CollectionRecordRepository collectionRecordRepository;
    private final CustomerMapper customerMapper;
    private final SupplierMapper supplierMapper;
    private final MachineMapper machineMapper;
    private final QuarryMapper quarryMapper;
    private final StockLocationMapper stockLocationMapper;
    private final CostCenterMapper costCenterMapper;

    // =========================================================================
    // MACHINES
    // =========================================================================

    public List<Machine> getAllMachines() {
        return BoundedReads.all(machineRepository, Sort.by("code"));
    }

    public TabulatorResponse<MachineDto> getMachinesPaged(int page, int size, String search, BusinessUnit unit,
                                                          String sortField, String sortDir) {
        Page<Machine> result = GridPages.execute(page, size, sortField, sortDir, GridPages.MACHINE_SORTS,
                pageable -> machineRepository.search(GridPages.normalizeSearch(search), unit, pageable));
        return TabulatorResponse.of(
                result.getContent().stream().map(MachineDto::fromEntity).toList(),
                result.getTotalPages(),
                result.getTotalElements());
    }

    public Machine getMachineById(Long id) {
        return machineRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Makine bulunamadı: ID " + id));
    }

    @Transactional
    public Machine saveMachine(Machine machine) {
        if (machine.getCode() == null || machine.getCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Makine kodu boş olamaz.");
        }
        if (machine.getName() == null || machine.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Makine adı boş olamaz.");
        }

        String cleanCode = normalizeCode(machine.getCode());
        machineRepository.findByCode(cleanCode).ifPresent(existing -> {
            if (machine.getId() == null || !existing.getId().equals(machine.getId())) {
                throw new IllegalArgumentException("Bu makine kodu zaten kullanımda: " + cleanCode);
            }
        });

        machine.setCode(cleanCode);
        return machineRepository.save(machine);
    }

    @Transactional
    public Machine toggleMachineActive(Long id) {
        Machine machine = getMachineById(id);
        machine.setActive(!machine.isActive());
        log.info("Machine active status toggled. Code: {}, Active: {}", machine.getCode(), machine.isActive());
        return machineRepository.save(machine);
    }

    @Transactional
    public void deleteMachine(Long id) {
        Machine machine = getMachineById(id);
        if (machineFuelEntryRepository.existsByMachineId(id)) {
            throw new IllegalStateException("Bu makineye ait yakıt kayıtları mevcuttur. Silmek yerine pasife alınız.");
        }
        machineRepository.delete(machine);
        log.info("Machine deleted successfully. ID: {}, Code: {}", id, machine.getCode());
    }

    // =========================================================================
    // STOCK LOCATIONS
    // =========================================================================

    public List<StockLocation> getAllStockLocations() {
        return BoundedReads.all(stockLocationRepository, Sort.by("code"));
    }

    public TabulatorResponse<StockLocationDto> getStockLocationsPaged(int page, int size, String search,
                                                                      BusinessUnit unit, String sortField,
                                                                      String sortDir) {
        Page<StockLocation> result = GridPages.execute(page, size, sortField, sortDir, GridPages.STOCK_LOCATION_SORTS,
                pageable -> stockLocationRepository.search(GridPages.normalizeSearch(search), unit, pageable));
        return TabulatorResponse.of(
                result.getContent().stream().map(StockLocationDto::fromEntity).toList(),
                result.getTotalPages(),
                result.getTotalElements());
    }

    public StockLocation getStockLocationById(Long id) {
        return stockLocationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Stok sahası bulunamadı: ID " + id));
    }

    @Transactional
    public StockLocation saveStockLocation(StockLocation location) {
        if (location.getCode() == null || location.getCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Saha / Depo kodu boş olamaz.");
        }
        if (location.getName() == null || location.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Saha / Depo adı boş olamaz.");
        }

        String cleanCode = normalizeCode(location.getCode());
        stockLocationRepository.findByCode(cleanCode).ifPresent(existing -> {
            if (location.getId() == null || !existing.getId().equals(location.getId())) {
                throw new IllegalArgumentException("Bu saha / depo kodu zaten kullanımda: " + cleanCode);
            }
        });
        if (location.getId() != null) {
            StockLocation stored = getStockLocationById(location.getId());
            if (CORE_STOCK_LOCATION_CODES.contains(stored.getCode()) && !stored.getCode().equals(cleanCode)) {
                throw new IllegalStateException(
                        "Temel ERP operasyon sahasının kodu değiştirilemez: " + stored.getCode());
            }
        }

        location.setCode(cleanCode);
        return stockLocationRepository.save(location);
    }

    @Transactional
    public StockLocation toggleStockLocationActive(Long id) {
        StockLocation location = getStockLocationById(id);
        if (CORE_STOCK_LOCATION_CODES.contains(location.getCode()) && location.isActive()) {
            throw new IllegalStateException("Temel ERP operasyon sahası pasife alınamaz: " + location.getCode());
        }
        location.setActive(!location.isActive());
        log.info("Stock location active toggled. Code: {}, Active: {}", location.getCode(), location.isActive());
        return stockLocationRepository.save(location);
    }

    @Transactional
    public void deleteStockLocation(Long id) {
        StockLocation location = getStockLocationById(id);
        if (CORE_STOCK_LOCATION_CODES.contains(location.getCode())) {
            throw new IllegalStateException("Temel ERP operasyon sahası silinemez: " + location.getCode());
        }
        if (blockRepository.existsByCurrentLocationId(id)) {
            throw new IllegalStateException("Bu sahada kayıtlı bloklar bulunmaktadır. Silmek yerine pasife alınız.");
        }
        stockLocationRepository.delete(location);
        log.info("Stock location deleted successfully. ID: {}, Code: {}", id, location.getCode());
    }

    // =========================================================================
    // QUARRIES
    // =========================================================================

    public List<Quarry> getAllQuarries() {
        return BoundedReads.all(quarryRepository, Sort.by("code"));
    }

    public TabulatorResponse<QuarryDto> getQuarriesPaged(int page, int size, String search,
                                                         String sortField, String sortDir) {
        Page<Quarry> result = GridPages.execute(page, size, sortField, sortDir, GridPages.QUARRY_SORTS,
                pageable -> quarryRepository.search(GridPages.normalizeSearch(search), pageable));
        return TabulatorResponse.of(
                result.getContent().stream().map(QuarryDto::fromEntity).toList(),
                result.getTotalPages(),
                result.getTotalElements());
    }

    public Quarry getQuarryById(Long id) {
        return quarryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ocak bulunamadı: ID " + id));
    }

    @Transactional
    public Quarry saveQuarry(Quarry quarry) {
        if (quarry.getCode() == null || quarry.getCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Ocak kodu boş olamaz.");
        }
        if (quarry.getName() == null || quarry.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Ocak adı boş olamaz.");
        }

        String cleanCode = normalizeCode(quarry.getCode());
        quarryRepository.findByCode(cleanCode).ifPresent(existing -> {
            if (quarry.getId() == null || !existing.getId().equals(quarry.getId())) {
                throw new IllegalArgumentException("Bu ocak kodu zaten kullanımda: " + cleanCode);
            }
        });

        quarry.setCode(cleanCode);
        return quarryRepository.save(quarry);
    }

    @Transactional
    public void deleteQuarry(Long id) {
        Quarry quarry = getQuarryById(id);
        if (blockRepository.existsByQuarryId(id)) {
            throw new IllegalStateException(
                    "Bu ocağa ait blok kayıtları bulunmaktadır. İlişkili veriler korunmalıdır.");
        }
        quarryRepository.delete(quarry);
        log.info("Quarry deleted successfully. ID: {}, Code: {}", id, quarry.getCode());
    }

    // =========================================================================
    // CUSTOMERS
    // =========================================================================

    public List<Customer> getAllCustomers() {
        return BoundedReads.all(customerRepository, Sort.by("companyName"));
    }

    public TabulatorResponse<CustomerDto> getCustomersPaged(int page, int size, String search, CustomerType type,
                                                            String sortField, String sortDir) {
        return getCustomersPaged(page, size, search, type, null, sortField, sortDir);
    }

    public TabulatorResponse<CustomerDto> getCustomersPaged(int page, int size, String search, CustomerType type,
                                                            BusinessUnit unit, String sortField, String sortDir) {
        String typeCode;
        if (type != null) {
            typeCode = type.name();
        } else {
            typeCode = null;
        }
        return getCustomersPagedByTypeCode(page, size, search, typeCode, unit, sortField, sortDir, Map.of());
    }

    public TabulatorResponse<CustomerDto> getCustomersPagedByTypeCode(
            int page,
            int size,
            String search,
            String typeCode,
            BusinessUnit unit,
            String sortField,
            String sortDir,
            Map<String, String> typeLabels) {
        Page<Customer> result = GridPages.execute(page, size, sortField, sortDir, GridPages.CUSTOMER_SORTS,
                pageable -> {
                    if (typeCode != null && !typeCode.isBlank()) {
                        return customerRepository.searchByTypeCode(
                                GridPages.normalizeSearch(search), typeCode.trim(), unit, pageable);
                    }
                    if (unit != null) {
                        return customerRepository.search(GridPages.normalizeSearch(search), null, unit, pageable);
                    }
                    return customerRepository.search(GridPages.normalizeSearch(search), null, pageable);
                });

        List<Customer> customers = result.getContent();
        List<Long> customerIds = customers.stream().map(customer -> customer.getId()).filter(Objects::nonNull).toList();

        Map<Long, BigDecimal> salesMap = new HashMap<>();
        if (!customerIds.isEmpty() && invoiceRepository != null) {
            try {
                invoiceRepository.sumSalesTotalByCustomerIds(customerIds).forEach(row -> {
                    if (row != null && row.length >= 2 && row[0] != null) {
                        salesMap.put((Long) row[0], (BigDecimal) row[1]);
                    }
                });
            } catch (Exception ignored) {
                // best effort: fall back to the default below
            }
        }

        Map<Long, BigDecimal> collectionsMap = new HashMap<>();
        if (!customerIds.isEmpty() && collectionRecordRepository != null) {
            try {
                collectionRecordRepository.sumAmountByCustomerIds(customerIds).forEach(row -> {
                    if (row != null && row.length >= 2 && row[0] != null) {
                        collectionsMap.put((Long) row[0], (BigDecimal) row[1]);
                    }
                });
            } catch (Exception ignored) {
                // best effort: fall back to the default below
            }
        }

        List<CustomerDto> dtos = customers.stream().map(c -> {
            CustomerDto dto = CustomerDto.fromEntity(c);
            String code = c.getEffectiveCustomerTypeCode();
            if (typeLabels != null && code != null) {
                String label = typeLabels.get(code.toUpperCase(Locale.ROOT));
                if (label != null && !label.isBlank()) {
                    dto.setCustomerTypeLabel(label);
                }
            }
            BigDecimal sales = salesMap.getOrDefault(c.getId(), BigDecimal.ZERO);
            BigDecimal collections = collectionsMap.getOrDefault(c.getId(), BigDecimal.ZERO);
            dto.setBalance(sales.subtract(collections));
            return dto;
        }).toList();

        return TabulatorResponse.of(
                dtos,
                result.getTotalPages(),
                result.getTotalElements());
    }

    public Customer getCustomerById(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Müşteri bulunamadı: ID " + id));
    }

    @Transactional
    public Customer saveCustomer(Customer customer) {
        if (customer.getCustomerCode() == null || customer.getCustomerCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Müşteri kodu boş olamaz.");
        }
        if (customer.getCompanyName() == null || customer.getCompanyName().trim().isEmpty()) {
            throw new IllegalArgumentException("Firma adı boş olamaz.");
        }

        String cleanCode = normalizeCode(customer.getCustomerCode());
        customerRepository.findByCustomerCode(cleanCode).ifPresent(existing -> {
            if (customer.getId() == null || !existing.getId().equals(customer.getId())) {
                throw new IllegalArgumentException("Bu müşteri kodu zaten kullanımda: " + cleanCode);
            }
        });

        customer.setCustomerCode(cleanCode);
        if (customer.getCustomerTypeCode() == null || customer.getCustomerTypeCode().isBlank()) {
            if (customer.getCustomerType() != null) {
                customer.setCustomerTypeCode(customer.getCustomerType().name());
            } else {
                customer.setCustomerTypeCode(CustomerType.CONSTRUCTION.name());
            }
        } else {
            customer.setCustomerTypeCode(customer.getCustomerTypeCode().trim().toUpperCase(Locale.ROOT));
        }
        return customerRepository.save(customer);
    }

    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = getCustomerById(id);
        if (salesOrderRepository.existsByCustomerId(id)
                || blockCustomerMarkRepository.existsByCustomerId(id)
                || blockRepository.existsBySoldCustomerId(id)
                || invoiceRepository.existsByCustomerId(id)) {
            throw new IllegalStateException(
                    "Bu müşteriye ait satış, fatura, işaret veya satılan blok kayıtları mevcuttur. Müşteri silinemez.");
        }
        customerRepository.delete(customer);
        log.info("Customer deleted successfully. ID: {}, Code: {}", id, customer.getCustomerCode());
    }

    // =========================================================================
    // SUPPLIERS
    // =========================================================================

    public List<Supplier> getAllSuppliers() {
        return BoundedReads.all(supplierRepository, Sort.by("companyName"));
    }

    public TabulatorResponse<SupplierDto> getSuppliersPaged(int page, int size, String search, SupplierType type,
                                                            String sortField, String sortDir) {
        return getSuppliersPaged(page, size, search, type, null, sortField, sortDir);
    }

    public TabulatorResponse<SupplierDto> getSuppliersPaged(int page, int size, String search, SupplierType type,
                                                            BusinessUnit unit, String sortField, String sortDir) {
        Page<Supplier> result = GridPages.execute(page, size, sortField, sortDir, GridPages.SUPPLIER_SORTS,
                pageable -> {
                    if (unit != null) {
                        return supplierRepository.search(GridPages.normalizeSearch(search), type, unit, pageable);
                    }
                    return supplierRepository.search(GridPages.normalizeSearch(search), type, pageable);
                });
        return TabulatorResponse.of(
                result.getContent().stream().map(SupplierDto::fromEntity).toList(),
                result.getTotalPages(),
                result.getTotalElements());
    }

    public Supplier getSupplierById(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Tedarikçi bulunamadı: ID " + id));
    }

    @Transactional
    public Supplier saveSupplier(Supplier supplier) {
        if (supplier.getSupplierCode() == null || supplier.getSupplierCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Tedarikçi kodu boş olamaz.");
        }
        if (supplier.getCompanyName() == null || supplier.getCompanyName().trim().isEmpty()) {
            throw new IllegalArgumentException("Firma adı boş olamaz.");
        }

        String cleanCode = normalizeCode(supplier.getSupplierCode());
        supplierRepository.findBySupplierCode(cleanCode).ifPresent(existing -> {
            if (supplier.getId() == null || !existing.getId().equals(supplier.getId())) {
                throw new IllegalArgumentException("Bu tedarikçi kodu zaten kullanımda: " + cleanCode);
            }
        });

        supplier.setSupplierCode(cleanCode);
        return supplierRepository.save(supplier);
    }

    @Transactional
    public void deleteSupplier(Long id) {
        Supplier supplier = getSupplierById(id);
        if (purchaseOrderRepository.existsBySupplierId(id)) {
            throw new IllegalStateException(
                    "Bu tedarikçiye ait satın alma siparişleri mevcuttur. Tedarikçi silinemez.");
        }
        supplierRepository.delete(supplier);
        log.info("Supplier deleted successfully. ID: {}, Code: {}", id, supplier.getSupplierCode());
    }

    // =========================================================================
    // COST CENTERS
    // =========================================================================

    public List<CostCenter> getAllCostCenters() {
        return BoundedReads.all(costCenterRepository, Sort.by("code"));
    }

    public TabulatorResponse<CostCenterDto> getCostCentersPaged(int page, int size, String search, BusinessUnit unit,
                                                                String sortField, String sortDir) {
        Page<CostCenter> result = GridPages.execute(page, size, sortField, sortDir, GridPages.COST_CENTER_SORTS,
                pageable -> costCenterRepository.search(GridPages.normalizeSearch(search), unit, pageable));
        return TabulatorResponse.of(
                result.getContent().stream().map(CostCenterDto::fromEntity).toList(),
                result.getTotalPages(),
                result.getTotalElements());
    }

    public CostCenter getCostCenterById(Long id) {
        return costCenterRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Masraf merkezi bulunamadı: ID " + id));
    }

    @Transactional
    public CostCenter saveCostCenter(CostCenter costCenter) {
        if (costCenter.getCode() == null || costCenter.getCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Masraf merkezi kodu boş olamaz.");
        }
        if (costCenter.getName() == null || costCenter.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Masraf merkezi adı boş olamaz.");
        }

        String cleanCode = normalizeCode(costCenter.getCode());
        costCenterRepository.findByCode(cleanCode).ifPresent(existing -> {
            if (costCenter.getId() == null || !existing.getId().equals(costCenter.getId())) {
                throw new IllegalArgumentException("Bu masraf merkezi kodu zaten kullanımda: " + cleanCode);
            }
        });

        costCenter.setCode(cleanCode);
        return costCenterRepository.save(costCenter);
    }

    @Transactional
    public void deleteCostCenter(Long id) {
        CostCenter costCenter = getCostCenterById(id);
        if (costTransactionRepository.countByCostCenterId(id) > 0) {
            throw new IllegalStateException("Bu masraf merkezine bağlı maliyet fişleri/hareketleri bulunmaktadır.");
        }
        costCenterRepository.delete(costCenter);
        log.info("Cost center deleted successfully. ID: {}, Code: {}", id, costCenter.getCode());
    }

    public CustomerForm customerForm(Long id) {
        return customerMapper.toForm(getCustomerById(id));
    }

    @Transactional
    public Customer saveCustomerForm(CustomerForm form) {
        Customer customer;
        if (form.getId() == null) {
            customer = new Customer();
        } else {
            customer = getCustomerById(form.getId());
        }
        customerMapper.updateEntity(form, customer);
        return saveCustomer(customer);
    }

    public SupplierForm supplierForm(Long id) {
        return supplierMapper.toForm(getSupplierById(id));
    }

    @Transactional
    public Supplier saveSupplierForm(SupplierForm form) {
        Supplier supplier;
        if (form.getId() == null) {
            supplier = new Supplier();
        } else {
            supplier = getSupplierById(form.getId());
        }
        supplierMapper.updateEntity(form, supplier);
        return saveSupplier(supplier);
    }

    public MachineForm machineForm(Long id) {
        return machineMapper.toForm(getMachineById(id));
    }

    @Transactional
    public MachineForm toggleMachineForm(Long id) {
        return machineMapper.toForm(toggleMachineActive(id));
    }

    @Transactional
    public Machine saveMachineForm(MachineForm form) {
        Machine machine;
        if (form.getId() == null) {
            machine = new Machine();
        } else {
            machine = getMachineById(form.getId());
        }
        machineMapper.updateEntity(form, machine);
        return saveMachine(machine);
    }

    public QuarryForm quarryForm(Long id) {
        return quarryMapper.toForm(getQuarryById(id));
    }

    @Transactional
    public Quarry saveQuarryForm(QuarryForm form) {
        Quarry quarry;
        if (form.getId() == null) {
            quarry = new Quarry();
        } else {
            quarry = getQuarryById(form.getId());
        }
        quarryMapper.updateEntity(form, quarry);
        return saveQuarry(quarry);
    }

    public StockLocationForm stockLocationForm(Long id) {
        return stockLocationMapper.toForm(getStockLocationById(id));
    }

    @Transactional
    public StockLocationForm toggleStockLocationForm(Long id) {
        return stockLocationMapper.toForm(toggleStockLocationActive(id));
    }

    @Transactional
    public StockLocation saveStockLocationForm(StockLocationForm form) {
        StockLocation location;
        if (form.getId() == null) {
            location = new StockLocation();
        } else {
            location = getStockLocationById(form.getId());
        }
        stockLocationMapper.updateEntity(form, location);
        return saveStockLocation(location);
    }

    public CostCenterForm costCenterForm(Long id) {
        return costCenterMapper.toForm(getCostCenterById(id));
    }

    @Transactional
    public CostCenter saveCostCenterForm(CostCenterForm form) {
        CostCenter costCenter;
        if (form.getId() == null) {
            costCenter = new CostCenter();
        } else {
            costCenter = getCostCenterById(form.getId());
        }
        costCenterMapper.updateEntity(form, costCenter);
        return saveCostCenter(costCenter);
    }

    static String normalizeCode(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT);
    }
}
