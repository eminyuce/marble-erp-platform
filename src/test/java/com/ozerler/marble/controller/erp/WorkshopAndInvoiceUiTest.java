package com.ozerler.marble.controller.erp;

import java.nio.charset.StandardCharsets;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WorkshopAndInvoiceUiTest {

    @Test
    @DisplayName("Workshop production forms open with empty quantity and dimension fields")
    void workshopFormsOpenWithEmptyFields() throws Exception {
        String sizedForm = readResource("/templates/operations/workshop/sized-form.html");
        Assertions.assertThat(sizedForm).contains("thickness: ''");
        Assertions.assertThat(sizedForm).contains("width: ''");
        Assertions.assertThat(sizedForm).contains("length: ''");
        Assertions.assertThat(sizedForm).contains("count: ''");
        Assertions.assertThat(sizedForm).contains("areaM2: ''");
        Assertions.assertThat(sizedForm).doesNotContain("count: 10");
        Assertions.assertThat(sizedForm.indexOf("function workshopSizedFormState"))
                .isLessThan(sizedForm.indexOf("</head>"));
        Assertions.assertThat(sizedForm).contains("workshop-projects-catalog");
        Assertions.assertThat(sizedForm).contains("consumedPieces: ''");
        Assertions.assertThat(sizedForm).contains("name=\"consumedPieces\"");
        Assertions.assertThat(sizedForm).contains("onConsumedPiecesInput");
        Assertions.assertThat(sizedForm).contains("th:data-single-area=");

        String projectForm = readResource("/templates/erp/projects/form.html");
        Assertions.assertThat(projectForm.indexOf("function projectCustomerPicker"))
                .isLessThan(projectForm.indexOf("</head>"));
        Assertions.assertThat(projectForm).doesNotContain("cariMode: '[[");
        Assertions.assertThat(projectForm).contains("selectMode('existing')");

        String cutOrderForm = readResource("/templates/erp/workshop/cut-order-form.html");
        Assertions.assertThat(cutOrderForm).doesNotContain("name=\"piecesCount\" value=\"4\"");
        Assertions.assertThat(cutOrderForm).doesNotContain("name=\"targetWidthCm\" value=\"80\"");
        Assertions.assertThat(cutOrderForm).doesNotContain("name=\"targetLengthCm\" value=\"120\"");
    }

    @Test
    @DisplayName("Invoice line unit selector uses portal dropdown so options are visible without scrolling")
    void invoiceUnitDropdownUsesPortalVisibility() throws Exception {
        String invoiceForm = readResource("/templates/invoices/form.html");
        Assertions.assertThat(invoiceForm).contains(
                "name=\"itemUnit\" x-model=\"line.unit\" @change=\"onLineUnitChange(line)\" "
                        + "required data-ss-portal=\"true\"");
        Assertions.assertThat(invoiceForm).contains("min-h-[200px]");
        Assertions.assertThat(invoiceForm).doesNotContain("Fire Miktarı");
        Assertions.assertThat(invoiceForm).doesNotContain("name=\"itemWasteQuantity\"");
        Assertions.assertThat(invoiceForm).contains("confirmBillingUnitAndSubmit('m2')");
        Assertions.assertThat(invoiceForm).contains("confirmBillingUnitAndSubmit('m.tül')");
        Assertions.assertThat(invoiceForm).contains("pendingStockPieces");
        Assertions.assertThat(invoiceForm).contains("invoice-projects-catalog");
        Assertions.assertThat(invoiceForm).contains("syncProjectsForCustomer");
        Assertions.assertThat(invoiceForm).contains("data-customer-type");
        Assertions.assertThat(invoiceForm).contains("data-business-unit");
        Assertions.assertThat(invoiceForm).contains("x-for=\"p in filteredProjects\"");

        String invoiceDetail = readResource("/templates/invoices/detail.html");
        Assertions.assertThat(invoiceDetail).doesNotContain("Fire Miktarı");

        String searchableSelectJs = readResource("/static/js/searchable-select.js");
        Assertions.assertThat(searchableSelectJs).contains("erp-ss-panel--portal");
        Assertions.assertThat(searchableSelectJs).contains("positionPortalPanel");

        String searchableSelectCss = readResource("/static/css/searchable-select.css");
        Assertions.assertThat(searchableSelectCss).contains(".erp-ss-panel--portal");
    }

    private String readResource(String path) throws Exception {
        try (var in = getClass().getResourceAsStream(path)) {
            Assertions.assertThat(in).as("Resource %s must exist", path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
