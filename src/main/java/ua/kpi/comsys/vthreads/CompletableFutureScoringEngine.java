package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 2: асинхронна модель на CompletableFuture.
 * Кожне бюро запускається через supplyAsync(), а результати комбінуються
 * через allOf().thenApply(). Для чесного порівняння я виконую supplyAsync
 * на власному фіксованому пулі (за замовчуванням 10 потоків), а не на common pool.
 */
public class CompletableFutureScoringEngine implements FinancialScoringEngine, AutoCloseable {

    private final List<ScoringBureau> bureaus;
    private final ExecutorService executor;

    public CompletableFutureScoringEngine() {
        this(ThreadPoolScoringEngine.DEFAULT_POOL_SIZE, ScoringBureau.defaultBureaus());
    }

    public CompletableFutureScoringEngine(int poolSize, List<ScoringBureau> bureaus) {
        this.bureaus = List.copyOf(bureaus);
        this.executor = Executors.newFixedThreadPool(poolSize);
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        long start = System.nanoTime();
        CreditRequestValidator.validate(request);

        List<CompletableFuture<RiskScore>> futures = bureaus.stream()
                .map(b -> CompletableFuture.supplyAsync(() -> b.query(request), executor))
                .toList();

        try {
            return CompletableFuture
                    .allOf(futures.toArray(CompletableFuture[]::new))
                    .thenApply(v -> {
                        List<RiskScore> scores = futures.stream()
                                .map(CompletableFuture::join)
                                .toList();
                        return ScoringSupport.buildVerdict(request, scores, start);
                    })
                    .join();
        } catch (CompletionException e) {
            // Скасовуємо те, що ще не завершилось, і віддаємо зрозумілу помилку
            futures.forEach(f -> f.cancel(true));
            throw new ScoringException("Одне з бюро повернуло помилку", e.getCause());
        }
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
