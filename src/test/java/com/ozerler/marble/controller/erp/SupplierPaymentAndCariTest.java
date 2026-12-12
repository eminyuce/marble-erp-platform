package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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

import com.ozerler.marble.dto.CariSummaryDto;
import com.ozerler.marble.dto.view.OutgoingCheckView;
import com.ozerler.marble.dto.view.SupplierPaymentView;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.model.enums.InvoiceStatus;
import com.ozerler.marble.model.enums.InvoiceType;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;
import com.ozerler.marble.model.enums.SupplierType;
import com.ozerler.marble.repository.SupplierRepository;
import com.ozerler.marble.service.InvoiceService;
import com.ozerler.marble.service.SupplierCariService;
import com.ozerler.marble.service.SupplierPaymentService;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SupplierPaymentAndCariTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private SupplierCariService supplierCariService;

    @Autowired
    private SupplierPaymentService supplierPaymentService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("purchase invoices and supplier payments update supplier balance, ledger, and outgoing checks vault")
    void endToEndSupplierBalancePaymentsAndOutgoingChecks() throws Exception {
        Supplier supplier = supplierRepository.save(Supplier.builder()
                .supplierCode("TED-PAY-01")
                .companyName("Anadolu Elmas Tel A.Ş.")
                .supplierType(SupplierType.CONSUMABLE)
                .businessUnit(BusinessUnit.FACTORY)
                .build());

        invoiceService.createInvoice(
                "ALIS-TST-001",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                InvoiceType.PURCHASE,
                BusinessUnit.FACTORY,
                null,
                supplier.getId(),
                null,
                null,
                BigDecimal.ZERO,
                true,
                InvoiceStatus.ISSUED,
                supplier.getCompanyName(),
                "Elmas tel alımı",
                List.of(new InvoiceService.InvoiceItemForm(
                        "Elmas Tel", "100m", new BigDecimal("100"), "metre",
                        new BigDecimal("1000"), null, null, null, null, null, BigDecimal.ZERO)));

        CariSummaryDto afterInvoice = supplierCariService.getSupplierSummary(supplier.getId());
        Assertions.assertThat(afterInvoice.getTotalCredit()).isEqualByComparingTo("100000.00");
        Assertions.assertThat(afterInvoice.getNetBalance()).isEqualByComparingTo("100000.00");

        // 1. Havale/EFT ödemesi
        mockMvc.perform(MockMvcRequestBuilders.post("/payments/create")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("supplierId", supplier.getId().toString())
                        .param("paymentMethod", CollectionMethod.BANK_TRANSFER.name())
                        .param("amount", "25000.00")
                        .param("bankName", "Garanti BBVA")
                        .param("cardOrAccountInfo", "DEKONT-901")
                        .param("businessUnit", "FACTORY"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection());

        // 2. Kredi kartı ödemesi
        mockMvc.perform(MockMvcRequestBuilders.post("/payments/create")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("supplierId", supplier.getId().toString())
                        .param("paymentMethod", CollectionMethod.CREDIT_CARD.name())
                        .param("amount", "15000.00")
                        .param("bankName", "İş Bankası")
                        .param("cardOrAccountInfo", "Maximum **** 1234")
                        .param("businessUnit", "FACTORY"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection());

        // 3. Kendi çekimiz ile ödeme
        SupplierPaymentView checkPayment = supplierPaymentService.recordPayment(
                new SupplierPaymentService.PaymentCommand(
                        supplier.getId(),
                        supplier.getCompanyName(),
                        null,
                        LocalDate.now(),
                        CollectionMethod.CHECK,
                        new BigDecimal("30000.00"),
                        "Ziraat Bankası",
                        null,
                        BusinessUnit.FACTORY,
                        "90 gün vadeli kendi çekimiz",
                        "OZR-CK-9001",
                        LocalDate.now(),
                        LocalDate.now().plusDays(10)));

        Assertions.assertThat(checkPayment.getOutgoingCheck()).isNotNull();
        Long checkId = checkPayment.getOutgoingCheck().getId();

        CariSummaryDto afterPayments = supplierCariService.getSupplierSummary(supplier.getId());
        Assertions.assertThat(afterPayments.getTotalDebit()).isEqualByComparingTo("70000.00");
        Assertions.assertThat(afterPayments.getNetBalance()).isEqualByComparingTo("30000.00");

        // Tedarikçi listesi API bakiye alanlarını doğrulama
        mockMvc.perform(MockMvcRequestBuilders.get("/admin/definitions/suppliers/api/data")
                        .param("search", "TED-PAY-01"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].totalPurchases").value(100000.0))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].totalPayments").value(70000.0))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].balance").value(30000.0));

        // Tedarikçi cari ekstre sayfası açılıyor
        String ledgerHtml = mockMvc.perform(MockMvcRequestBuilders.get(
                        "/admin/definitions/suppliers/" + supplier.getId() + "/transactions"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("admin/definitions/supplier-transactions"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(ledgerHtml)
                .contains("Anadolu Elmas Tel A.Ş.")
                .contains("ALIS-TST-001")
                .contains("OZR-CK-9001");

        // Ödemeler ekranı ve kredi kartı filtresi
        String paymentsHtml = mockMvc.perform(MockMvcRequestBuilders.get("/payments")
                        .param("method", "CREDIT_CARD"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("payments/list"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(paymentsHtml).contains("Maximum **** 1234");

        // Kendi ödeme çeklerimiz aktif listede görünür
        String activeChecksHtml = mockMvc.perform(MockMvcRequestBuilders.get("/payments/checks"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.view().name("payments/checks"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(activeChecksHtml).contains("OZR-CK-9001");

        // Çek düzenleme (tutarı 35.000 TL'ye çek -> tedarikçi kalan borç 25.000 TL olur)
        mockMvc.perform(MockMvcRequestBuilders.post("/payments/checks/" + checkId + "/edit")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("checkNo", "OZR-CK-9001-REV")
                        .param("bankName", "Ziraat Bankası")
                        .param("checkDate", LocalDate.now().toString())
                        .param("dueDate", LocalDate.now().plusDays(12).toString())
                        .param("amount", "35000.00")
                        .param("businessUnit", "FACTORY")
                        .param("status", OutgoingCheckStatus.ISSUED.name())
                        .param("returnTo", "/payments/checks"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/payments/checks"));

        CariSummaryDto afterCheckEdit = supplierCariService.getSupplierSummary(supplier.getId());
        Assertions.assertThat(afterCheckEdit.getNetBalance()).isEqualByComparingTo("25000.00");

        // Çeki ödendi işaretle -> Ödenen Çekler Deposuna taşınır
        mockMvc.perform(MockMvcRequestBuilders.post("/payments/checks/" + checkId + "/pay")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("returnTo", "/payments/checks"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection());

        OutgoingCheckView paidView = supplierPaymentService.getCheckView(checkId);
        Assertions.assertThat(paidView.getStatus()).isEqualTo(OutgoingCheckStatus.PAID);

        String paidVaultHtml = mockMvc.perform(MockMvcRequestBuilders.get("/payments/checks/paid"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Assertions.assertThat(paidVaultHtml).contains("OZR-CK-9001-REV");
    }
}
