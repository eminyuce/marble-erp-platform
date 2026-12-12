package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Assertions;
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

import com.ozerler.marble.model.CheckRecord;
import com.ozerler.marble.model.CollectionRecord;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CheckStatus;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.repository.CheckRecordRepository;
import com.ozerler.marble.repository.CollectionRecordRepository;
import com.ozerler.marble.repository.CustomerRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@WithMockUser(roles = "ADMIN")
class CheckEditAndVaultTest {

    private static final LocalDate ISSUE_DAY = LocalDate.of(2026, 12, 1);
    private static final LocalDate DUE_DAY = LocalDate.of(2026, 12, 25);

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CollectionRecordRepository collectionRepository;

    @Autowired
    private CheckRecordRepository checkRepository;

    private MockMvc mockMvc;
    private Customer customer;
    private CollectionRecord collection;
    private CheckRecord check;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        customer = customerRepository.save(Customer.builder()
                .customerCode("C-CHKVLT")
                .companyName("Toros Mermer Ltd.")
                .businessUnit(BusinessUnit.FACTORY)
                .build());

        collection = collectionRepository.save(CollectionRecord.builder()
                .collectionNo("THS-VLT-001")
                .collectionDate(ISSUE_DAY)
                .customer(customer)
                .businessUnit(BusinessUnit.FACTORY)
                .collectionMethod(CollectionMethod.CHECK)
                .amount(new BigDecimal("45000.00"))
                .bankName("Garanti BBVA")
                .notes("İlk çek notu")
                .build());

        check = checkRepository.save(CheckRecord.builder()
                .collection(collection)
                .checkNo("CHK-VLT-100")
                .checkDate(ISSUE_DAY)
                .dueDate(DUE_DAY)
                .bankName("Garanti BBVA")
                .customer(customer)
                .businessUnit(BusinessUnit.FACTORY)
                .amount(new BigDecimal("45000.00"))
                .status(CheckStatus.PORTFOLIO)
                .notes("İlk çek notu")
                .build());
        collection.setCheckRecord(check);
    }

    @Test
    @DisplayName("GET /collections exposes check edit link, collect action and collected vault link")
    void collectionsListShowsCheckEditAndCollectActions() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/collections").param("page", "1"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("CHK-VLT-100")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("/collections/checks/" + check.getId() + "/edit")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("markCheckCollected")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("/collections/checks/collected")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("Tahsil Olunan Çekler Deposu")));
    }

    @Test
    @DisplayName("GET and POST /collections/checks/{id}/edit updates check and synced collection record")
    void editCheckUpdatesCheckAndLinkedCollection() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/collections/checks/" + check.getId() + "/edit")
                        .param("returnTo", "/collections"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("CHK-VLT-100")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Garanti BBVA")));

        mockMvc.perform(MockMvcRequestBuilders.post("/collections/checks/" + check.getId() + "/edit")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("customerId", customer.getId().toString())
                        .param("checkNo", "CHK-VLT-200")
                        .param("bankName", "İş Bankası")
                        .param("amount", "52500.00")
                        .param("checkDate", "2026-12-02")
                        .param("dueDate", "2026-12-30")
                        .param("businessUnit", "WORKSHOP")
                        .param("status", "PORTFOLIO")
                        .param("notes", "Revize çek bilgisi")
                        .param("returnTo", "/collections"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/collections"));

        CheckRecord updatedCheck = checkRepository.findById(check.getId()).orElseThrow();
        Assertions.assertEquals("CHK-VLT-200", updatedCheck.getCheckNo());
        Assertions.assertEquals("İş Bankası", updatedCheck.getBankName());
        Assertions.assertEquals(0, new BigDecimal("52500.00").compareTo(updatedCheck.getAmount()));
        Assertions.assertEquals(LocalDate.of(2026, 12, 30), updatedCheck.getDueDate());
        Assertions.assertEquals(BusinessUnit.WORKSHOP, updatedCheck.getBusinessUnit());
        Assertions.assertEquals("Revize çek bilgisi", updatedCheck.getNotes());

        CollectionRecord updatedCol = collectionRepository.findById(collection.getId()).orElseThrow();
        Assertions.assertEquals(0, new BigDecimal("52500.00").compareTo(updatedCol.getAmount()));
        Assertions.assertEquals("İş Bankası", updatedCol.getBankName());
    }

    @Test
    @DisplayName("POST /collections/checks/{id}/collect moves check from active portfolio to collected vault")
    void markCheckCollectedMovesCheckToVault() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/collections/checks/" + check.getId() + "/collect")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("returnTo", "/collections"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/collections"));

        CheckRecord collected = checkRepository.findById(check.getId()).orElseThrow();
        Assertions.assertEquals(CheckStatus.COLLECTED, collected.getStatus());

        // Active portfolio hides collected check
        mockMvc.perform(MockMvcRequestBuilders.get("/collections/checks"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.not(Matchers.containsString("CHK-VLT-100"))));

        // Collected vault displays collected check
        mockMvc.perform(MockMvcRequestBuilders.get("/collections/checks/collected"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("Tahsil Olunan Çekler Deposu")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("CHK-VLT-100")));

        // Reverting moves it back to active portfolio
        mockMvc.perform(MockMvcRequestBuilders.post("/collections/checks/" + check.getId() + "/portfolio")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("returnTo", "/collections/checks/collected"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/collections/checks/collected"));

        CheckRecord reverted = checkRepository.findById(check.getId()).orElseThrow();
        Assertions.assertEquals(CheckStatus.PORTFOLIO, reverted.getStatus());
    }
}
