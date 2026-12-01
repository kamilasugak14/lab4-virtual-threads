package ua.kpi.comsys.vthreads;

/**
 * Єдиний контракт сервісу. Його реалізують усі три підходи
 * (ThreadPool, CompletableFuture, Virtual Threads), щоб їх можна було чесно порівняти.
 */
public interface FinancialScoringEngine {
    ScoringVerdict evaluateRequest(CreditRequest request);
}
