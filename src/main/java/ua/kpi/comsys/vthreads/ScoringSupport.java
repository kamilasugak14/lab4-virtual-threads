package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

/**
 * Спільна бізнес-логіка для всіх трьох реалізацій (щоб порівнювати лише модель потоків,
 * а не різний код розрахунку).
 */
final class ScoringSupport {

    static final int APPROVAL_THRESHOLD = 650;

    private ScoringSupport() {
    }

    /**
     * Крок 3-4: середній бал, перевірка чорного списку, формування вердикту.
     */
    static ScoringVerdict buildVerdict(CreditRequest request, List<RiskScore> scores, long startNanos) {
        int sum = 0;
        boolean blacklisted = false;
        for (RiskScore s : scores) {
            sum += s.score();
            blacklisted |= s.isBlacklisted();
        }
        int average = sum / scores.size();

        int finalScore;
        boolean approved;
        if (blacklisted) {
            // Стоп-фактор: відмова і обнулення бала
            finalScore = 0;
            approved = false;
        } else {
            finalScore = average;
            approved = finalScore >= APPROVAL_THRESHOLD;
        }

        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new ScoringVerdict("TRACE-FIN-" + UUID.randomUUID(), request, finalScore, approved, elapsedMs);
    }

    /**
     * Збирає результати Future. Якщо хоч одне бюро впало - скасовуємо решту
     * (щоб не було витоків) і кидаємо ScoringException.
     */
    static List<RiskScore> collect(List<Future<RiskScore>> futures) {
        List<RiskScore> scores = new ArrayList<>(futures.size());
        try {
            for (Future<RiskScore> f : futures) {
                scores.add(f.get());
            }
        } catch (InterruptedException e) {
            cancelAll(futures);
            Thread.currentThread().interrupt();
            throw new ScoringException("Очікування бюро перервано", e);
        } catch (ExecutionException e) {
            cancelAll(futures);
            throw new ScoringException("Одне з бюро повернуло помилку", e.getCause());
        }
        return scores;
    }

    private static void cancelAll(List<Future<RiskScore>> futures) {
        for (Future<RiskScore> f : futures) {
            f.cancel(true);
        }
    }
}
