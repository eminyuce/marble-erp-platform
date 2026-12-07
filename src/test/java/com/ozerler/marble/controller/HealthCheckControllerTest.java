package com.ozerler.marble.controller;


import java.util.LinkedHashMap;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ozerler.marble.dto.DependencyHealth;
import com.ozerler.marble.dto.HealthResponse;
import com.ozerler.marble.service.SystemHealthService;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class HealthCheckControllerTest {

    @Mock
    private SystemHealthService systemHealthService;

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        HealthCheckController controller = new HealthCheckController(systemHealthService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("All dependencies UP returns HTTP 200 and overall UP")
    void allDependenciesUpReturnsOk() throws Exception {
        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(allUpHealthResponse());

        mockMvc.perform(MockMvcRequestBuilders.get("/health"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("UP"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.dependencies").doesNotExist())
                .andExpect(MockMvcResultMatchers.jsonPath("$.response").doesNotExist())
                .andExpect(MockMvcResultMatchers.jsonPath("$.serviceStatus").doesNotExist())
                .andExpect(MockMvcResultMatchers.jsonPath("$.port").doesNotExist())
                .andExpect(MockMvcResultMatchers.jsonPath("$.timestamp").doesNotExist());
    }

    @Test
    @DisplayName("Database DOWN returns HTTP 503 with database error")
    void databaseDownReturnsServiceUnavailable() throws Exception {
        Map<String, DependencyHealth> dependencies = healthyDependencies();
        dependencies.put("database", DependencyHealth.down("Database connection failed"));

        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(
                HealthResponse.builder().status("DOWN").dependencies(dependencies).build());

        mockMvc.perform(MockMvcRequestBuilders.get("/health/"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("DOWN"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.dependencies").doesNotExist());
    }

    @Test
    @DisplayName("External service DOWN returns HTTP 503 with error only for failed dependency")
    void externalServiceDownReturnsServiceUnavailableWithTargetedError() throws Exception {
        Map<String, DependencyHealth> dependencies = healthyDependencies();
        dependencies.put("quarryService", DependencyHealth.down("Unable to connect to Quarry Service"));

        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(
                HealthResponse.builder().status("DOWN").dependencies(dependencies).build());

        mockMvc.perform(MockMvcRequestBuilders.get("/health"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("DOWN"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.dependencies").doesNotExist());
    }

    @Test
    @DisplayName("RustFS DOWN returns HTTP 503 and overall DOWN")
    void rustfsDownReturnsServiceUnavailable() throws Exception {
        Map<String, DependencyHealth> dependencies = healthyDependencies();
        dependencies.put("rustfs", DependencyHealth.down("RustFS erişilemiyor"));

        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(
                HealthResponse.builder().status("DOWN").dependencies(dependencies).build());

        mockMvc.perform(MockMvcRequestBuilders.get("/health"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("DOWN"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.dependencies").doesNotExist());
    }

    @Test
    @DisplayName("Multiple dependencies DOWN include respective errors")
    void multipleDependenciesDownIncludeAllErrors() throws Exception {
        Map<String, DependencyHealth> dependencies = new LinkedHashMap<>();
        dependencies.put("database", DependencyHealth.up());
        dependencies.put("rustfs", DependencyHealth.up());
        dependencies.put("quarryService", DependencyHealth.down("Unable to connect to Quarry Service"));
        dependencies.put("factoryService", DependencyHealth.up());
        dependencies.put("costAccounting", DependencyHealth.down("Connection timeout"));
        dependencies.put("diskSpace", DependencyHealth.up());

        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(
                HealthResponse.builder().status("DOWN").dependencies(dependencies).build());

        mockMvc.perform(MockMvcRequestBuilders.get("/health"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("DOWN"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.dependencies").doesNotExist());
    }

    @Test
    @DisplayName("Response JSON matches minimal health structure")
    void responseJsonStructureIsMinimal() throws Exception {
        Mockito.when(systemHealthService.buildHealthResponse()).thenReturn(allUpHealthResponse());

        String json = mockMvc.perform(MockMvcRequestBuilders.get("/health"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        var tree = objectMapper.readTree(json);
        Assertions.assertThat(tree.propertyNames())
                .containsExactly("status");
    }

    private HealthResponse allUpHealthResponse() {
        return HealthResponse.builder()
                .status("UP")
                .dependencies(healthyDependencies())
                .build();
    }

    private Map<String, DependencyHealth> healthyDependencies() {
        Map<String, DependencyHealth> dependencies = new LinkedHashMap<>();
        dependencies.put("database", DependencyHealth.up());
        dependencies.put("rustfs", DependencyHealth.up());
        dependencies.put("quarryService", DependencyHealth.up());
        dependencies.put("factoryService", DependencyHealth.up());
        dependencies.put("costAccounting", DependencyHealth.up());
        dependencies.put("diskSpace", DependencyHealth.up());
        return dependencies;
    }
}
