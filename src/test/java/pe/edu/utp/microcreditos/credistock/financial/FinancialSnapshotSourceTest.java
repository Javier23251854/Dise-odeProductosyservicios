package pe.edu.utp.microcreditos.credistock.financial;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

class FinancialSnapshotSourceTest {

    private static final String VALID_TOKEN = "123456789012345678901234";

    @Test
    void disabledSourceRefusesAllRequests() {
        var source = new FinancialSnapshotSource(null, VALID_TOKEN, false);
        SecurityFault fault1 = assertThrows(SecurityFault.class, () -> source.authorize(VALID_TOKEN));
        assertEquals(403, fault1.status());
        SecurityFault fault2 = assertThrows(SecurityFault.class, () -> source.snapshot(VALID_TOKEN, null));
        assertEquals(403, fault2.status());
    }

    @Test
    void shortTokenRefusesAllRequests() {
        var source = new FinancialSnapshotSource(null, "short-token", true);
        SecurityFault fault = assertThrows(SecurityFault.class, () -> source.authorize("short-token"));
        assertEquals(403, fault.status());
    }

    @Test
    void nullOrInvalidSecretRefusesRequest() {
        var source = new FinancialSnapshotSource(null, VALID_TOKEN, true);
        SecurityFault fault1 = assertThrows(SecurityFault.class, () -> source.authorize(null));
        assertEquals(403, fault1.status());

        SecurityFault fault2 = assertThrows(SecurityFault.class, () -> source.authorize("wrong-token-12345678901234"));
        assertEquals(403, fault2.status());
    }
}
