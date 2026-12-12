package com.ozerler.marble.controller.admin;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.ozerler.marble.dto.view.CustomerTypeOption;
import com.ozerler.marble.exception.RejectedInputException;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.service.CustomerTypeService;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CustomerTypeFeatureTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CustomerTypeService customerTypeService;

    @Autowired
    private CustomerRepository customerRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    @DisplayName("custom customer types can be created, deduplicated, and protected when in use or built-in")
    void serviceCreatesAndProtectsCustomerTypes() {
        CustomerTypeOption created = customerTypeService.createType("Mimarlık Ofisi", true);
        Assertions.assertThat(created.getCode()).isEqualTo("MIMARLIK_OFISI");
        Assertions.assertThat(created.getName()).isEqualTo("Mimarlık Ofisi");
        Assertions.assertThat(created.isSiteCustomer()).isTrue();
        Assertions.assertThat(created.isBuiltIn()).isFalse();

        Assertions.assertThatThrownBy(() -> customerTypeService.createType("Mimarlık Ofisi", false))
                .isInstanceOf(RejectedInputException.class);

        CustomerTypeOption builtIn = customerTypeService.listAllTypes().stream()
                .filter(CustomerTypeOption::isBuiltIn)
                .findFirst()
                .orElseThrow();
        Assertions.assertThatThrownBy(() -> customerTypeService.deleteType(builtIn.getId()))
                .isInstanceOf(IllegalStateException.class);

        customerTypeService.quickCreateCustomer("Atölye Mimarlık A.Ş.", created.getCode(), BusinessUnit.SITE);
        Assertions.assertThatThrownBy(() -> customerTypeService.deleteType(created.getId()))
                .isInstanceOf(IllegalStateException.class);

        CustomerTypeOption unused = customerTypeService.createType("İhracat Aracı", false);
        customerTypeService.deleteType(unused.getId());
        Assertions.assertThat(customerTypeService.listAllTypes())
                .noneMatch(opt -> opt.getCode().equals(unused.getCode()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("admin customers screen supports creating custom types, saving customers with them, and filtering")
    void adminDefinitionsCustomersSupportsCustomTypes() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/admin/definitions/customers/types/save")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("name", "Otel Projesi")
                        .param("siteCustomer", "true")
                        .param("returnTo", "list")
                        .param("unit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/admin/definitions/customers?unit=SITE"));

        String listHtml = mockMvc.perform(MockMvcRequestBuilders.get("/admin/definitions/customers")
                        .param("unit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("admin/definitions/customers"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(listHtml)
                .contains("+ Müşteri Tipi Oluştur")
                .contains("/admin/definitions/customers/types")
                .contains("Otel Projesi");

        mockMvc.perform(MockMvcRequestBuilders.post("/admin/definitions/customers/types/api/create")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("name", "Belediye İhalesi")
                        .param("siteCustomer", "true"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.success").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("BELEDIYE_IHALESI"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.name").value("Belediye İhalesi"));

        mockMvc.perform(MockMvcRequestBuilders.post("/admin/definitions/customers/save")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("customerCode", "MUS-CUSTOM-01")
                        .param("companyName", "Ege Otelcilik Ltd.")
                        .param("customerTypeCode", "OTEL_PROJESI")
                        .param("businessUnit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/admin/definitions/customers?unit=SITE"));

        Assertions.assertThat(customerRepository.countByCustomerTypeCodeIgnoreCase("OTEL_PROJESI"))
                .isEqualTo(1L);

        mockMvc.perform(MockMvcRequestBuilders.get("/admin/definitions/customers/api/data")
                        .param("type", "OTEL_PROJESI")
                        .param("unit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].companyName").value("Ege Otelcilik Ltd."))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].customerType").value("OTEL_PROJESI"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].customerTypeLabel").value("Otel Projesi"));

        mockMvc.perform(MockMvcRequestBuilders.get("/admin/definitions/customers/types")
                        .param("unit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("admin/definitions/customer-types"));
    }

    @Test
    @WithMockUser(roles = "FINANCE")
    @DisplayName("sales invoice screen allows creating custom customer types and quick customers")
    void invoiceScreenAllowsCustomCustomerTypeAndQuickCustomer() throws Exception {
        String formHtml = mockMvc.perform(MockMvcRequestBuilders.get("/invoices/create")
                        .param("type", "SALES"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("invoices/form"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(formHtml)
                .contains("invoiceCustomerTypeSelect")
                .contains("createInvoiceCustomerType")
                .contains("quickCreateInvoiceCustomer");

        mockMvc.perform(MockMvcRequestBuilders.post("/invoices/api/customer-types")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("name", "Peyzaj Uygulama")
                        .param("siteCustomer", "true"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.success").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("PEYZAJ_UYGULAMA"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.name").value("Peyzaj Uygulama"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.siteCustomer").value(true));

        mockMvc.perform(MockMvcRequestBuilders.post("/invoices/api/quick-customer")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("companyName", "Yeşil Vadi Peyzaj")
                        .param("customerTypeCode", "PEYZAJ_UYGULAMA")
                        .param("businessUnit", "SITE"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.success").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.companyName").value("Yeşil Vadi Peyzaj"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.customerTypeCode").value("PEYZAJ_UYGULAMA"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.customerTypeLabel").value("Peyzaj Uygulama"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.siteCustomerType").value(true));
    }
}
