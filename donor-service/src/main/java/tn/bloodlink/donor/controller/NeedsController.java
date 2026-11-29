
package tn.bloodlink.donor.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tn.bloodlink.donor.client.grpc.StockClient;
import tn.bloodlink.donor.client.grpc.StockInfo;

@RestController
@RequestMapping("/api/v1/needs")
public class NeedsController {

    private final StockClient stockClient;

    public NeedsController(StockClient stockClient) {
        this.stockClient = stockClient;
    }

    @GetMapping("/urgent")
    public List<StockInfo> getUrgentNeeds() {
        return stockClient.streamStockLevels(1, 1)
                .stream()
                .filter(StockInfo::urgent)
                .toList();
    }
}
