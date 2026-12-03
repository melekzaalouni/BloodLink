package tn.bloodlink.donor.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.bloodlink.donor.client.StockClient;
import tn.bloodlink.donor.client.StockInfo;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;

// Besoin F4 du cahier des charges : groupes sanguins urgents, lus via gRPC dans stock-service
@RestController
@RequestMapping("/api/v1/needs")
public class NeedsController {

    private final StockClient stockClient;

    public NeedsController(StockClient stockClient) {
        this.stockClient = stockClient;
    }

    @GetMapping("/urgent")
    public List<StockInfo> urgent() {
        return stockClient.urgentLevels();
    }
    @GetMapping("/stock/{bloodType}")
    public StockInfo getStock(@PathVariable String bloodType) {
        return stockClient.getStock(bloodType);
    }

    @PostMapping("/stock/{bloodType}/adjust")
    public StockInfo updateStock(
            @PathVariable String bloodType,
            @RequestParam int delta) {
        return stockClient.updateStock(bloodType, delta);
    }
}
