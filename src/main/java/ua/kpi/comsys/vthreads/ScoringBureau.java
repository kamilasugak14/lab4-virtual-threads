package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Імітація зовнішнього оціночного агентства.
 * Метод {@link #query(CreditRequest)} навмисно БЛОКУЄ потік через Thread.sleep(),
 * імітуючи мережеве I/O (300-700 мс за замовчуванням).
 */
public class ScoringBureau {

    public static final String CREDIT_HISTORY = "BureauCreditHistory";
    public static final String BANK_INTERNAL = "BankInternalScoring";
    public static final String BLACKLIST_REGISTRY = "BlacklistRegistry";

    private static final int MIN_SCORE = 300;
    private static final int MAX_SCORE = 850;

    private final String name;
    private final long minDelayMs;
    private final long maxDelayMs;
    private final double blacklistProbability;

    public ScoringBureau(String name, long minDelayMs, long maxDelayMs, double blacklistProbability) {
        if (minDelayMs < 0 || maxDelayMs < minDelayMs) {
            throw new IllegalArgumentException("Некоректний діапазон затримки");
        }
        if (blacklistProbability < 0.0 || blacklistProbability > 1.0) {
            throw new IllegalArgumentException("Ймовірність має бути в [0; 1]");
        }
        this.name = name;
        this.minDelayMs = minDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.blacklistProbability = blacklistProbability;
    }

    /**
     * Стандартний набір із трьох бюро зі завдання. Чорний список "спрацьовує"
     * лише в BlacklistRegistry (приблизно у 5% випадків) - це моє припущення,
     * бо в завданні ймовірність не вказана.
     */
    public static List<ScoringBureau> defaultBureaus() {
        return List.of(
                new ScoringBureau(CREDIT_HISTORY, 300, 700, 0.0),
                new ScoringBureau(BANK_INTERNAL, 300, 700, 0.0),
                new ScoringBureau(BLACKLIST_REGISTRY, 300, 700, 0.05)
        );
    }

    public String name() {
        return name;
    }

    /**
     * Блокуючий виклик до бюро.
     */
    public RiskScore query(CreditRequest request) {
        try {
            long delay = (minDelayMs == maxDelayMs)
                    ? minDelayMs
                    : ThreadLocalRandom.current().nextLong(minDelayMs, maxDelayMs + 1);
            if (delay > 0) {
                Thread.sleep(delay);
            }
        } catch (InterruptedException e) {
            // Повертаємо прапорець переривання, щоб не "проковтнути" його
            Thread.currentThread().interrupt();
            throw new ScoringException("Запит до бюро " + name + " перервано", e);
        }

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int score = rnd.nextInt(MIN_SCORE, MAX_SCORE + 1);
        boolean blacklisted = rnd.nextDouble() < blacklistProbability;
        return new RiskScore(name, score, blacklisted);
    }
}
