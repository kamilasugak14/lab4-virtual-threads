package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * Перевіряємо всі три реалізації однаковими тестами. Бюро тут без затримок (0 мс),
 * щоб тести виконувались миттєво.
 */
class ScoringEnginesTest {

    private static final CreditRequest REQUEST =
            new CreditRequest("1234567890", new BigDecimal("50000.00"), 24);

    private static List<ScoringBureau> bureaus(double blacklistProbability) {
        return List.of(
                new ScoringBureau(ScoringBureau.CREDIT_HISTORY, 0, 0, 0.0),
                new ScoringBureau(ScoringBureau.BANK_INTERNAL, 0, 0, 0.0),
                new ScoringBureau(ScoringBureau.BLACKLIST_REGISTRY, 0, 0, blacklistProbability)
        );
    }

    /** Запускає одну й ту саму перевірку для всіх трьох реалізацій. */
    private static void runAll(List<ScoringBureau> bureaus, Consumer<FinancialScoringEngine> check) {
        try (var pool = new ThreadPoolScoringEngine(4, bureaus)) {
            check.accept(pool);
        }
        try (var cf = new CompletableFutureScoringEngine(4, bureaus)) {
            check.accept(cf);
        }
        try (var virt = new VirtualThreadScoringEngine(bureaus)) {
            check.accept(virt);
        }
    }

    @Test
    void blacklistedRequestIsRejectedWithZeroScore() {
        runAll(bureaus(1.0), engine -> {
            ScoringVerdict v = engine.evaluateRequest(REQUEST);
            assertFalse(v.approved());
            assertEquals(0, v.finalScore());
        });
    }

    @Test
    void nonBlacklistedRequestFollowsThreshold() {
        runAll(bureaus(0.0), engine -> {
            ScoringVerdict v = engine.evaluateRequest(REQUEST);
            assertTrue(v.finalScore() >= 300 && v.finalScore() <= 850);
            assertEquals(v.finalScore() >= 650, v.approved());
        });
    }

    @Test
    void verdictContainsTraceIdAndOriginalRequest() {
        runAll(bureaus(0.0), engine -> {
            ScoringVerdict v = engine.evaluateRequest(REQUEST);
            assertTrue(v.traceId().startsWith("TRACE-FIN-"));
            assertSame(REQUEST, v.request());
            assertTrue(v.processingTimeMs() >= 0);
        });
    }

    @Test
    void invalidRequestThrowsIllegalArgumentException() {
        CreditRequest bad = new CreditRequest("abc", new BigDecimal("50000.00"), 24);
        runAll(bureaus(0.0),
                engine -> assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(bad)));
    }

    @Test
    void bureauFailureIsWrappedIntoScoringException() {
        // Бюро, яке завжди падає: перевіряємо обробку збоїв I/O
        List<ScoringBureau> failing = List.of(
                new ScoringBureau("A", 0, 0, 0.0),
                new ScoringBureau("B", 0, 0, 0.0) {
                    @Override
                    public RiskScore query(CreditRequest request) {
                        throw new RuntimeException("Bureau down");
                    }
                },
                new ScoringBureau("C", 0, 0, 0.0));

        runAll(failing,
                engine -> assertThrows(ScoringException.class, () -> engine.evaluateRequest(REQUEST)));
    }
}
