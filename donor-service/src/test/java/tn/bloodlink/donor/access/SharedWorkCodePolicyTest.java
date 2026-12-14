package tn.bloodlink.donor.access;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedWorkCodePolicyTest {
    @Test void only_the_institutions_own_code_is_accepted() {
        var policy = new SharedWorkCodePolicy();
        var bank = new Place(Place.Kind.BANK, "TEST-BANK", "Test institution", "Tunis", 0, 0, "bank@example.test");
        assertFalse(policy.accepts(bank, "Test", "staff@example.test", "ABCDEFGH"));
        bank.assignWorkCode("ABCD2345");
        assertFalse(policy.accepts(bank, "Test", "staff@example.test", null));
        assertFalse(policy.accepts(bank, "Test", "staff@example.test", "WXYZ6789"));
        assertTrue(policy.accepts(bank, "Test", "staff@example.test", " ABCD2345 "));
        assertEquals(8, policy.newInstitutionCode().length());
    }
}
