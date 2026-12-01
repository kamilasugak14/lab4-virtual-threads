package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 1: класична модель на платформних потоках.
 * Пул має ОБМЕЖЕНУ кількість потоків ОС (за замовчуванням 10), тому коли запитів
 * багато, вони стоять у черзі - саме це ми й хочемо показати в бенчмарку.
 */
public class ThreadPoolScoringEngine implements FinancialScoringEngine, AutoCloseable {

    public static final int DEFAULT_POOL_SIZE = 10;

    private final List<ScoringBureau> bureaus;
    private final ThreadPoolExecutor executor;

    public ThreadPoolScoringEngine() {
        this(DEFAULT_POOL_SIZE, ScoringBureau.defaultBureaus());
    }

    public ThreadPoolScoringEngine(int poolSize, List<ScoringBureau> bureaus) {
        this.bureaus = List.copyOf(bureaus);
        // Фіксований пул: core == max, необмежена черга задач
        this.executor = new ThreadPoolExecutor(
                poolSize, poolSize,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>());
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        long start = System.nanoTime();
        CreditRequestValidator.validate(request);

        // Паралельно опитуємо всі бюро через пул
        List<Future<RiskScore>> futures = new ArrayList<>(bureaus.size());
        for (ScoringBureau bureau : bureaus) {
            Callable<RiskScore> task = () -> bureau.query(request);
            futures.add(executor.submit(task));
        }

        List<RiskScore> scores = ScoringSupport.collect(futures);
        return ScoringSupport.buildVerdict(request, scores, start);
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
