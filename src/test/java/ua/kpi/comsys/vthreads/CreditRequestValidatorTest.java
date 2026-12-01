package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CreditRequestValidatorTest {

    private static CreditRequest ok() {
        return new CreditRequest("1234567890", new BigDecimal("5000.00"), 12);
    }

    @Test
    void validRequestPasses() {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(ok()));
    }

    @Test
    void boundaryValuesPass() {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(
                new CreditRequest("0000000000", new BigDecimal("1000.00"), 1)));
        assertDoesNotThrow(() -> CreditRequestValidator.validate(
                new CreditRequest("9999999999", new BigDecimal("1000000.00"), 120)));
    }

    @Test
    void nullRequestRejected() {
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(null));
    }

    @Test
    void badTaxIdRejected() {
        for (String bad : new String[]{null, "", "123456789", "12345678901", "12345abcde"}) {
            assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(
                    new CreditRequest(bad, new BigDecimal("5000.00"), 12)), "taxId=" + bad);
        }
    }

    @Test
    void badAmountRejected() {
        for (String bad : new String[]{"999.99", "1000000.01", "-5000.00", "0"}) {
            assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(
                    new CreditRequest("1234567890", new BigDecimal(bad), 12)), "amount=" + bad);
        }
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(
                new CreditRequest("1234567890", null, 12)));
    }

    @Test
    void badTermRejected() {
        for (int bad : new int[]{0, -1, 121}) {
            assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(
                    new CreditRequest("1234567890", new BigDecimal("5000.00"), bad)), "term=" + bad);
        }
    }
}
