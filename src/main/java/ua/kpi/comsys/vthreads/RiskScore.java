package ua.kpi.comsys.vthreads;

/**
 * Відповідь одного оціночного агентства (бюро).
 */
public record RiskScore(
        String agencyName,
        int score,
        boolean isBlacklisted
) {}
