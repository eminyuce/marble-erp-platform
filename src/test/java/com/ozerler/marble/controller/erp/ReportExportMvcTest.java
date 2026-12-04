package com.ozerler.marble.controller.erp;

import java.io.OutputStream;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ozerler.marble.service.ReportService;

/**
 * Proves Spring writes an Excel download as a stream. A wildcard response type
 * makes the converter reject the workbook and the request ends as 500.
 */
@ExtendWith(MockitoExtension.class)
class ReportExportMvcTest {

    private static final byte[] EXCEL_BYTES = new byte[] {0x50, 0x4B, 0x03, 0x04};
    private static final byte[] CSV_BYTES = "blok;adet\nB-1;3".getBytes();

    @Mock
    private ReportService reportService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportController(reportService)).build();
    }

    @Test
    @DisplayName("Excel export is streamed with a spreadsheet content type")
    void excelExportIsStreamed() throws Exception {
        stubExcel();

        expectStream(
                mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/QUARRY_BLOCKS").param("format", "excel")),
                EXCEL_BYTES,
                "spreadsheetml.sheet",
                ".xlsx");

        Mockito.verify(reportService).writeExcelReport(
                Mockito.eq(ReportService.ReportType.QUARRY_BLOCKS), Mockito.any(OutputStream.class));
        Mockito.verify(reportService, Mockito.never()).generateCsvReport(Mockito.any());
    }

    @Test
    @DisplayName("A missing format streams the Excel workbook")
    void missingFormatStreamsExcel() throws Exception {
        stubExcel();

        expectStream(
                mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/FACTORY_INVENTORY")),
                EXCEL_BYTES,
                "spreadsheetml.sheet",
                ".xlsx");
    }

    @Test
    @DisplayName("CSV export stays a byte download")
    void csvExportStaysBytes() throws Exception {
        Mockito.when(reportService.generateCsvReport(ReportService.ReportType.QUARRY_BLOCKS)).thenReturn(CSV_BYTES);

        mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/QUARRY_BLOCKS").param("format", "csv"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.header().string(
                        HttpHeaders.CONTENT_TYPE, Matchers.containsString("text/csv")))
                .andExpect(MockMvcResultMatchers.header().string(
                        HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString(".csv")))
                .andExpect(MockMvcResultMatchers.content().bytes(CSV_BYTES));

        Mockito.verify(reportService, Mockito.never())
                .writeExcelReport(Mockito.any(), Mockito.any());
    }

    @Test
    @DisplayName("Uppercase CSV still downloads the csv bytes")
    void uppercaseCsvStillDownloadsCsv() throws Exception {
        Mockito.when(reportService.generateCsvReport(ReportService.ReportType.QUARRY_BLOCKS)).thenReturn(CSV_BYTES);

        expectStream(
                mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/QUARRY_BLOCKS").param("format", "CSV")),
                CSV_BYTES,
                "text/csv",
                ".csv");
    }

    private void expectStream(ResultActions started, byte[] body, String contentType, String extension)
            throws Exception {
        MvcResult result = started
                .andExpect(MockMvcResultMatchers.request().asyncStarted())
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();
        mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.header().string(
                        HttpHeaders.CONTENT_TYPE, Matchers.containsString(contentType)))
                .andExpect(MockMvcResultMatchers.header().string(
                        HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString(extension)))
                .andExpect(MockMvcResultMatchers.header().string(
                        HttpHeaders.CONTENT_DISPOSITION, Matchers.not(Matchers.containsString(":"))))
                .andExpect(MockMvcResultMatchers.content().bytes(body));
    }

    @Test
    @DisplayName("An unknown report type is rejected for both formats")
    void unknownReportTypeIsRejected() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/NOT_A_REPORT").param("format", "excel"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
        mockMvc.perform(MockMvcRequestBuilders.get("/reports/export/NOT_A_REPORT").param("format", "csv"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());

        Mockito.verifyNoInteractions(reportService);
    }

    private void stubExcel() throws Exception {
        Mockito.doAnswer(invocation -> {
            OutputStream out = invocation.getArgument(1);
            out.write(EXCEL_BYTES);
            return null;
        }).when(reportService).writeExcelReport(Mockito.any(), Mockito.any(OutputStream.class));
    }
}
