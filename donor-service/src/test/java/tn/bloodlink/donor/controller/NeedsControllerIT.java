package tn.bloodlink.donor.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tn.bloodlink.donor.client.StockClient;
import tn.bloodlink.donor.client.StockInfo;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Le client gRPC est remplacé par un mock : ce test n'a pas besoin de stock-service
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NeedsControllerIT {

    @Autowired
    MockMvc mvc;

    @MockBean
    StockClient stockClient;

    @Test
    void urgent_needs_are_returned_from_stock() throws Exception {
        when(stockClient.urgentLevels())
                .thenReturn(List.of(new StockInfo("O-", 4, true, true, false)));

        mvc.perform(get("/api/v1/needs/urgent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bloodType").value("O-"))
                .andExpect(jsonPath("$[0].urgent").value(true));
    }

    @Test
    void empty_list_when_stock_is_down() throws Exception {
        when(stockClient.urgentLevels()).thenReturn(List.of());

        mvc.perform(get("/api/v1/needs/urgent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}
