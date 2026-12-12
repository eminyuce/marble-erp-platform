package com.ozerler.marble.service;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.dto.view.CustomerTypeOption;
import com.ozerler.marble.dto.view.PartyView;
import com.ozerler.marble.exception.RejectedInputException;
import com.ozerler.marble.mapper.CustomerMapper;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.CustomerTypeDefinition;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CustomerType;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.CustomerTypeDefinitionRepository;
import com.ozerler.marble.util.UniqueCodes;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomerTypeService extends AbstractService {

    private static final int MAX_CODE_LENGTH = 50;
    private static final int MAX_NAME_LENGTH = 100;
    private static final int DEFAULT_CUSTOM_ORDER = 100;
    private static final int ORDER_CONSTRUCTION = 1;
    private static final int ORDER_MARBLE = 2;
    private static final int ORDER_DEALER = 3;

    private final CustomerTypeDefinitionRepository typeRepository;
    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;

    @Transactional
    public void ensureDefaultTypes() {
        ensureBuiltIn(CustomerType.CONSTRUCTION.name(), "İnşaat / Müteahhit", true, ORDER_CONSTRUCTION);
        ensureBuiltIn(CustomerType.MARBLE_APPLICATION.name(), "Mermer Uygulama", false, ORDER_MARBLE);
        ensureBuiltIn(CustomerType.DEALER.name(), "Bayi / Galeri", false, ORDER_DEALER);
    }

    @Transactional
    public List<CustomerTypeOption> listActiveTypes() {
        ensureDefaultTypes();
        return typeRepository.findByActiveTrueOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(CustomerTypeService::toOption)
                .toList();
    }

    @Transactional
    public List<CustomerTypeOption> listAllTypes() {
        ensureDefaultTypes();
        return typeRepository.findAllByOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(CustomerTypeService::toOption)
                .toList();
    }

    @Transactional
    public CustomerTypeOption createType(String rawName, boolean siteCustomer) {
        ensureDefaultTypes();
        if (rawName == null || rawName.isBlank()) {
            throw new RejectedInputException("Müşteri tipi adı boş olamaz.", "name");
        }
        String name = rawName.trim();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new RejectedInputException("Müşteri tipi adı en fazla 100 karakter olabilir.", "name");
        }
        if (typeRepository.existsByNameIgnoreCase(name)) {
            throw new RejectedInputException("Bu müşteri tipi zaten mevcut: " + name, "name");
        }

        String baseCode = toCode(name);
        String candidate = baseCode;
        int suffix = 2;
        while (typeRepository.existsByCodeIgnoreCase(candidate)) {
            candidate = baseCode + "_" + suffix;
            suffix++;
        }

        CustomerTypeDefinition entity = CustomerTypeDefinition.builder()
                .code(candidate)
                .name(name)
                .siteCustomer(siteCustomer)
                .builtIn(false)
                .active(true)
                .displayOrder(DEFAULT_CUSTOM_ORDER)
                .build();
        return toOption(typeRepository.save(entity));
    }

    @Transactional
    public void deleteType(Long id) {
        CustomerTypeDefinition def = typeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Müşteri tipi bulunamadı: " + id));
        if (def.isBuiltIn()) {
            throw new IllegalStateException("Varsayılan sistem müşteri tipleri silinemez.");
        }
        long usedCount = customerRepository.countByCustomerTypeCodeIgnoreCase(def.getCode());
        if (usedCount > 0) {
            throw new IllegalStateException(
                    "Bu müşteri tipine bağlı "
                            + usedCount
                            + " adet cari kayıt bulunuyor. Önce carilerin tipini değiştirin.");
        }
        typeRepository.delete(def);
    }

    @Transactional
    public CustomerType resolveBaseEnum(String typeCode, CustomerType fallback) {
        if (typeCode == null || typeCode.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            return CustomerType.CONSTRUCTION;
        }
        String normalized = typeCode.trim().toUpperCase(Locale.ROOT);
        for (CustomerType value : CustomerType.values()) {
            if (value.name().equalsIgnoreCase(normalized)) {
                return value;
            }
        }
        ensureDefaultTypes();
        return typeRepository.findByCodeIgnoreCase(normalized)
                .map(def -> {
                    if (def.isSiteCustomer()) {
                        return CustomerType.CONSTRUCTION;
                    }
                    return CustomerType.MARBLE_APPLICATION;
                })
                .orElseGet(() -> {
                    if (fallback != null) {
                        return fallback;
                    }
                    return CustomerType.MARBLE_APPLICATION;
                });
    }

    @Transactional
    public Map<String, String> labelsByCode() {
        ensureDefaultTypes();
        Map<String, String> map = new HashMap<>();
        for (CustomerType type : CustomerType.values()) {
            map.put(type.name(), type.getLabel());
        }
        for (CustomerTypeDefinition def : typeRepository.findAllByOrderByDisplayOrderAscNameAsc()) {
            map.put(def.getCode().toUpperCase(Locale.ROOT), def.getName());
        }
        return map;
    }

    @Transactional
    public Set<String> siteTypeCodes() {
        ensureDefaultTypes();
        Set<String> codes = new HashSet<>();
        codes.add(CustomerType.CONSTRUCTION.name());
        for (CustomerTypeDefinition def : typeRepository.findByActiveTrueOrderByDisplayOrderAscNameAsc()) {
            if (def.isSiteCustomer()) {
                codes.add(def.getCode().toUpperCase(Locale.ROOT));
            }
        }
        return codes;
    }

    @Transactional
    public PartyView quickCreateCustomer(String companyName, String customerTypeCode, BusinessUnit businessUnit) {
        ensureDefaultTypes();
        if (companyName == null || companyName.isBlank()) {
            throw new RejectedInputException("Müşteri / firma adı boş olamaz.", "companyName");
        }
        String trimmedName = companyName.trim();
        Customer existing = customerRepository.findByCompanyNameIgnoreCase(trimmedName).orElse(null);
        if (existing != null) {
            throw new RejectedInputException("Bu isimde bir müşteri zaten kayıtlı: " + trimmedName, "companyName");
        }

        String resolvedCode;
        if (customerTypeCode != null && !customerTypeCode.isBlank()) {
            resolvedCode = customerTypeCode.trim().toUpperCase(Locale.ROOT);
        } else {
            resolvedCode = CustomerType.CONSTRUCTION.name();
        }
        CustomerType baseEnum = resolveBaseEnum(resolvedCode, CustomerType.MARBLE_APPLICATION);
        boolean isSite = siteTypeCodes().contains(resolvedCode) || businessUnit == BusinessUnit.SITE;
        BusinessUnit effectiveUnit = businessUnit;
        if (effectiveUnit == null && isSite) {
            effectiveUnit = BusinessUnit.SITE;
        }

        String code = UniqueCodes.yearly("MUS", c -> customerRepository.findByCustomerCode(c).isPresent());
        Customer saved = customerRepository.save(Customer.builder()
                .customerCode(code)
                .companyName(trimmedName)
                .customerType(baseEnum)
                .customerTypeCode(resolvedCode)
                .businessUnit(effectiveUnit)
                .build());

        PartyView view = customerMapper.toDto(saved);
        view.setCustomerTypeCode(resolvedCode);
        view.setCustomerTypeLabel(labelsByCode().getOrDefault(resolvedCode, baseEnum.getLabel()));
        view.setSiteCustomerType(isSite);
        return view;
    }

    private void ensureBuiltIn(String code, String name, boolean siteCustomer, int order) {
        if (typeRepository.existsByCodeIgnoreCase(code)) {
            return;
        }
        typeRepository.save(CustomerTypeDefinition.builder()
                .code(code)
                .name(name)
                .siteCustomer(siteCustomer)
                .builtIn(true)
                .active(true)
                .displayOrder(order)
                .build());
    }

    private static CustomerTypeOption toOption(CustomerTypeDefinition def) {
        return new CustomerTypeOption(
                def.getId(),
                def.getCode(),
                def.getName(),
                def.isSiteCustomer(),
                def.isBuiltIn(),
                def.isActive());
    }

    static String toCode(String name) {
        String replaced = name
                .replace('İ', 'I')
                .replace('ı', 'I')
                .replace('Ş', 'S')
                .replace('ş', 'S')
                .replace('Ğ', 'G')
                .replace('ğ', 'G')
                .replace('Ü', 'U')
                .replace('ü', 'U')
                .replace('Ö', 'O')
                .replace('ö', 'O')
                .replace('Ç', 'C')
                .replace('ç', 'C');
        String ascii = Normalizer.normalize(replaced, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (ascii.isBlank()) {
            ascii = "OZEL_TIP";
        }
        if (ascii.length() > MAX_CODE_LENGTH) {
            ascii = ascii.substring(0, MAX_CODE_LENGTH);
        }
        return ascii;
    }
}
