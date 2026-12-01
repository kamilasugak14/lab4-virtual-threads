package ua.kpi.comsys.vthreads;

/**
 * Підсумковий вердикт по кредитній заявці.
 */
public record ScoringVerdict(
        String traceId,
        CreditRequest request,
        int finalScore,
        boolean approved,
        long processingTimeMs
) {}
