package com.hafizadra.substrack.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Kerangka B.1.1: aplikasi bisa start dengan database substrack_test, health
 * check dan Swagger terbuka tanpa login, alamat lain ditolak.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SubstrackApiApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoads() {
    }

    @Test
    void healthCheckTerbukaTanpaLogin() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void dokumenOpenApiTerbukaTanpaLogin() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    void halamanSwaggerTerbukaTanpaLogin() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());
    }

    @Test
    void alamatLainDitolakTanpaLogin() throws Exception {
        // B.1.1 belum punya login, jadi penolakannya 403. Setelah JWT dipasang
        // di B.1.4, permintaan tanpa token menjadi 401.
        mockMvc.perform(get("/api/v1/subscriptions"))
            .andExpect(status().isForbidden());
    }
}
