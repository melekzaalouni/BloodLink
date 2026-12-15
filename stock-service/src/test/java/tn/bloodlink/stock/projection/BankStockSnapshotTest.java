package tn.bloodlink.stock.projection;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BankStockSnapshotTest {
    @Test void duplicate_and_delayed_stock_messages_do_not_revert_the_latest_quantity() {
        var row = new BankStockSnapshot("TEST-B", "O+");
        assertEquals(11, row.apply(11, 37, 10));
        assertEquals(11, row.apply(11, 37, 10));
        assertEquals(11, row.apply(10, 40, 10));
        assertEquals(37, row.getUnits());
        assertEquals(12, row.apply(12, 38, 10));
        assertEquals(38, row.getUnits());
    }
}
