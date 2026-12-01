package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/**
 * Запит на кредит (модель даних із завдання, варіант V=2).
 */
public record CreditRequest(
        String taxId,
        BigDecimal requestedAmount,
        int termMonths
) {}
