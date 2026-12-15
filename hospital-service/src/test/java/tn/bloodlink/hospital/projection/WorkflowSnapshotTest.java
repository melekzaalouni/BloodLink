package tn.bloodlink.hospital.projection;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WorkflowSnapshotTest {
    @Test void duplicate_and_delayed_messages_do_not_move_a_delivered_request_backwards() {
        var row = new WorkflowSnapshot(1);
        assertEquals(9, row.apply(9, "TEST-H", "TEST-B", "O+", 3, "DELIVERED"));
        assertEquals(9, row.apply(9, "TEST-H", "TEST-B", "O+", 3, "DELIVERED"));
        assertEquals(9, row.apply(8, "TEST-H", "TEST-B", "O+", 3, "ACCEPTED"));
        assertEquals("DELIVERED", row.getState());
    }
}
