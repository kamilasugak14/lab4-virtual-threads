package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Сувора валідація CreditRequest згідно з матрицею допустимих значень із завдання.
 * Я винесла її в окремий клас, щоб не дублювати код у трьох реалізаціях сервісу.
 */
public final class CreditRequestValidator {

    private static final Pattern TAX_ID_PATTERN = Pattern.compile("\\d{10}");
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    private static final int MIN_TERM = 1;
    private static final int MAX_TERM = 120;

    private CreditRequestValidator() {
    }

    /**
     * @throws IllegalArgumentException якщо будь-яке поле порушує правила
     */
    public static void validate(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("CreditRequest не може бути null");
        }

        // ІПН: рівно 10 цифр
        String taxId = request.taxId();
        if (taxId == null || !TAX_ID_PATTERN.matcher(taxId).matches()) {
            throw new IllegalArgumentException("taxId має складатися рівно з 10 цифр: " + taxId);
        }

        // Сума: [1000.00; 1000000.00] UAH
        BigDecimal amount = request.requestedAmount();
        if (amount == null
                || amount.compareTo(MIN_AMOUNT) < 0
                || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "requestedAmount має бути в діапазоні [1000.00; 1000000.00]: " + amount);
        }

        // Термін: 1..120 місяців
        int term = request.termMonths();
        if (term < MIN_TERM || term > MAX_TERM) {
            throw new IllegalArgumentException("termMonths має бути від 1 до 120: " + term);
        }
    }
}
