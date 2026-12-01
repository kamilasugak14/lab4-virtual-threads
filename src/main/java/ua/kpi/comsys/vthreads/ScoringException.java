package ua.kpi.comsys.vthreads;

/**
 * Помилка під час роботи з бюро (збій I/O, переривання потоку тощо).
 * Я зробила окремий клас, щоб відрізняти збої бюро від помилок валідації
 * (IllegalArgumentException).
 */
public class ScoringException extends RuntimeException {

    public ScoringException(String message) {
        super(message);
    }

    public ScoringException(String message, Throwable cause) {
        super(message, cause);
    }
}
