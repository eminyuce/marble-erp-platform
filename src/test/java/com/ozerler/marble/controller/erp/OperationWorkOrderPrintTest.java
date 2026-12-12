package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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

import com.ozerler.marble.dto.view.WorkOrderView;
import com.ozerler.marble.model.Customer;
import com.ozerler.marble.model.OperationWorkOrder;
import com.ozerler.marble.model.OperationWorkOrderItem;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.OperationWorkOrderStatus;
import com.ozerler.marble.repository.CustomerRepository;
import com.ozerler.marble.repository.OperationWorkOrderRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@WithMockUser(roles = "ADMIN")
class OperationWorkOrderPrintTest {

    private static final int FIRST_PIECES = 10;
    private static final int SECOND_PIECES = 4;
    private static final int EXPECTED_TOTAL_PIECES = 14;
    private static final LocalDate ORDER_DAY = LocalDate.of(2026, 12, 10);
    private static final LocalDate DUE_DAY = LocalDate.of(2026, 12, 20);

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private OperationWorkOrderRepository workOrderRepository;

    private MockMvc mockMvc;
    private OperationWorkOrder multiItemOrder;
    private OperationWorkOrder singleDimOrder;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        Customer customer = customerRepository.save(Customer.builder()
                .customerCode("C-WOPRINT")
                .companyName("Akdeniz İnşaat A.Ş.")
                .build());

        OperationWorkOrder order = OperationWorkOrder.builder()
                .orderNo("WO-PRT-001")
                .customer(customer)
                .orderDate(ORDER_DAY)
                .dueDate(DUE_DAY)
                .department(BusinessUnit.WORKSHOP)
                .responsiblePerson("Mehmet Usta")
                .stoneType("Burdur Bej")
                .colorQuality("1. Sınıf")
                .thicknessCm(new BigDecimal("2.00"))
                .widthCm(new BigDecimal("60.00"))
                .lengthCm(new BigDecimal("120.00"))
                .quantity(new BigDecimal("8.88"))
                .quantityUnit("m2")
                .surfaceOperation("Cilalı")
                .edgeOperation("Pah")
                .status(OperationWorkOrderStatus.APPROVED)
                .notes("Basamak alınları pahlı olacak")
                .build();

        order.addItem(OperationWorkOrderItem.builder()
                .thicknessCm(new BigDecimal("2.00"))
                .widthCm(new BigDecimal("60.00"))
                .lengthCm(new BigDecimal("120.00"))
                .pieceCount(FIRST_PIECES)
                .surfaceOperation("Cilalı")
                .surfaceUnit("m2")
                .edgeOperation("Pah")
                .notes("Giriş Holü")
                .itemOrder(1)
                .build());
        order.addItem(OperationWorkOrderItem.builder()
                .thicknessCm(new BigDecimal("3.00"))
                .widthCm(new BigDecimal("35.00"))
                .lengthCm(new BigDecimal("120.00"))
                .pieceCount(SECOND_PIECES)
                .surfaceOperation("Honlu")
                .surfaceUnit("m.t.")
                .edgeOperation("Çift Pah")
                .notes("Merdiven Basamağı")
                .itemOrder(2)
                .build());
        multiItemOrder = workOrderRepository.save(order);

        singleDimOrder = workOrderRepository.save(OperationWorkOrder.builder()
                .orderNo("WO-PRT-002")
                .customer(customer)
                .orderDate(ORDER_DAY)
                .dueDate(DUE_DAY)
                .department(BusinessUnit.FACTORY)
                .stoneType("Traverten")
                .thicknessCm(new BigDecimal("2.00"))
                .widthCm(new BigDecimal("30.00"))
                .lengthCm(new BigDecimal("60.00"))
                .quantity(new BigDecimal("25.50"))
                .quantityUnit("m2")
                .surfaceOperation("Honlu")
                .edgeOperation("Düz")
                .status(OperationWorkOrderStatus.NEW)
                .build());
    }

    @Test
    @DisplayName("GET /work-orders/{id} renders separate dimension columns, totals and print link")
    void detailRendersManufacturingMeasurementsAndPrintAction() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/work-orders/" + multiItemOrder.getId()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("WO-PRT-001")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Kalınlık (cm)")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("En (cm)")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Boy (cm)")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("7,20 m²")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("1,68 m²")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("8,88 m²")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("16,80 m.t.")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("/work-orders/" + multiItemOrder.getId() + "/edit")))
                .andExpect(MockMvcResultMatchers.content().string(
                        Matchers.containsString("/work-orders/" + multiItemOrder.getId() + "/print")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Giriş Holü")));
    }

    @Test
    @DisplayName("GET /work-orders/{id}/edit renders full-page measurement editor with existing rows")
    void editPageRendersExistingMeasurementRows() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/work-orders/" + multiItemOrder.getId() + "/edit"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("wo-initial-items")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("workOrderEditState")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Giriş Holü")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Merdiven Basamağı")));
    }

    @Test
    @DisplayName("POST /work-orders/{id}/edit replaces measurement rows and recalculates totals")
    void postEditReplacesMeasurementsAndRecalculatesTotals() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/work-orders/" + multiItemOrder.getId() + "/edit")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("stoneType", "Afyon Beyaz")
                        .param("colorQuality", "Extra")
                        .param("dueDate", "2026-12-28")
                        .param("responsiblePerson", "Ali Usta")
                        .param("notes", "Revize ölçüler uygulansın")
                        .param("dimThicknessCm", "3", "2")
                        .param("dimWidthCm", "40", "50")
                        .param("dimLengthCm", "100", "100")
                        .param("dimPieceCount", "5", "6")
                        .param("dimSurfaceOp", "Honlu", "Cilalı")
                        .param("dimSurfaceUnit", "m2", "m2")
                        .param("dimEdgeOp", "Çift Pah", "Pah")
                        .param("dimEdgeUnit", "m.t.", "m.t.")
                        .param("dimNote", "Lobi", "Koridor"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/work-orders/" + multiItemOrder.getId()));

        OperationWorkOrder reloaded = workOrderRepository.findByIdWithDetails(multiItemOrder.getId()).orElseThrow();
        Assertions.assertEquals("Afyon Beyaz", reloaded.getStoneType());
        Assertions.assertEquals("Ali Usta", reloaded.getResponsiblePerson());
        Assertions.assertEquals("Revize ölçüler uygulansın", reloaded.getNotes());
        Assertions.assertEquals(2, reloaded.getItems().size());
        Assertions.assertEquals(0, new BigDecimal("5.00").compareTo(reloaded.getQuantity()));
        Assertions.assertEquals(0, new BigDecimal("2.0000").compareTo(reloaded.getItems().get(0).getCalculatedM2()));
        Assertions.assertEquals(0, new BigDecimal("3.0000").compareTo(reloaded.getItems().get(1).getCalculatedM2()));
        Assertions.assertEquals("Lobi", reloaded.getItems().get(0).getNotes());
        Assertions.assertEquals("Koridor", reloaded.getItems().get(1).getNotes());
    }

    @Test
    @DisplayName("POST /work-orders/{id}/edit stays on edit page with error when no valid measurements provided")
    void postEditRejectsEmptyMeasurementsWithoutRedirect() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/work-orders/" + multiItemOrder.getId() + "/edit")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("stoneType", "Burdur Bej"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.model().attributeExists("errorMessage"))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("en az bir geçerli ölçü")));
    }

    @Test
    @DisplayName("GET /work-orders/{id}/print renders customizable A4 manufacturing print sheet")
    void printViewRendersCustomizableSheet() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/work-orders/" + multiItemOrder.getId() + "/print"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("İMALAT ÖLÇÜ")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("WO-PRT-001")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("opt-orientation")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("opt-font-size")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("opt-show-customer")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("opt-custom-note")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Merdiven Basamağı")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("8,88 m²")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("İmalat Sorumlusu")));
    }

    @Test
    @DisplayName("GET /work-orders/{id}/print handles single-dimension work order without item rows")
    void printViewHandlesSingleDimensionFallback() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/work-orders/" + singleDimOrder.getId() + "/print"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("WO-PRT-002")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Traverten")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("25,50 m²")));
    }

    @Test
    @DisplayName("WorkOrderView computes totals and TDK formatting cleanly")
    void workOrderViewComputesTotalsInTurkishFormat() {
        WorkOrderView view = new WorkOrderView();
        WorkOrderView.ItemView first = new WorkOrderView.ItemView();
        first.setThicknessCm(new BigDecimal("2.00"));
        first.setWidthCm(new BigDecimal("60.00"));
        first.setLengthCm(new BigDecimal("120.00"));
        first.setPieceCount(FIRST_PIECES);
        first.setCalculatedM2(new BigDecimal("7.2000"));
        first.setCalculatedMt(new BigDecimal("12.0000"));

        WorkOrderView.ItemView second = new WorkOrderView.ItemView();
        second.setThicknessCm(new BigDecimal("3.00"));
        second.setWidthCm(new BigDecimal("35.00"));
        second.setLengthCm(new BigDecimal("120.00"));
        second.setPieceCount(SECOND_PIECES);
        second.setCalculatedM2(new BigDecimal("1.6800"));
        second.setCalculatedMt(new BigDecimal("4.8000"));

        view.setItems(List.of(first, second));

        Assertions.assertEquals(EXPECTED_TOTAL_PIECES, view.getTotalPieces());
        Assertions.assertEquals("8,88", view.getFormattedTotalM2());
        Assertions.assertEquals("16,80", view.getFormattedTotalMt());
        Assertions.assertEquals("2", first.getFormattedThicknessCm());
        Assertions.assertEquals("60", first.getFormattedWidthCm());
        Assertions.assertEquals("120", first.getFormattedLengthCm());
    }
}
