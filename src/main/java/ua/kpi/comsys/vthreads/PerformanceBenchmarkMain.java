package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Навантажувальний бенчмарк для трьох підходів.
 *
 * Алгоритм (як у завданні):
 *   1) Warm-up: 1000 запитів для прогріву JIT.
 *   2) Execution: 10000 одночасних запитів.
 *   3) Метрики: throughput (ops/sec), latency p50/p95/p99, peak thread count, heap usage.
 *
 * Параметри (необов'язкові), напр.: --requests=1000 --warmup=100 --pool=10
 *
 * Увага: у ThreadPool/CompletableFuture пул має лише 10 потоків, тому повний прогін
 * (30000 викликів по ~500 мс / 10 потоків) триває десятки хвилин. Для швидкої перевірки
 * використовуйте менші значення --requests та --warmup.
 */
public final class PerformanceBenchmarkMain {

    private static final int DEFAULT_REQUESTS = 10_000;
    private static final int DEFAULT_WARMUP = 1_000;
    private static final int MB = 1024 * 1024;

    private PerformanceBenchmarkMain() {
    }

    /** Результат одного прогону. */
    private record BenchResult(
            String name,
            int requests,
            int failed,
            double totalSeconds,
            double throughput,
            double p50,
            double p95,
            double p99,
            int peakThreads,
            long heapAfterMb,
            long heapPeakMb
    ) {}

    public static void main(String[] args) throws Exception {
        int requests = DEFAULT_REQUESTS;
        int warmup = DEFAULT_WARMUP;
        int pool = ThreadPoolScoringEngine.DEFAULT_POOL_SIZE;
        for (String arg : args) {
            if (arg.startsWith("--requests=")) {
                requests = Integer.parseInt(arg.substring("--requests=".length()));
            } else if (arg.startsWith("--warmup=")) {
                warmup = Integer.parseInt(arg.substring("--warmup=".length()));
            } else if (arg.startsWith("--pool=")) {
                pool = Integer.parseInt(arg.substring("--pool=".length()));
            }
        }

        System.out.printf("Java %s, ядер CPU: %d%n", System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors());
        System.out.printf("Запитів: %d, warm-up: %d, розмір пулу: %d%n%n", requests, warmup, pool);

        BenchResult[] results = new BenchResult[3];

        try (ThreadPoolScoringEngine engine = new ThreadPoolScoringEngine(pool, ScoringBureau.defaultBureaus())) {
            results[0] = benchmark("ThreadPoolExecutor", engine, warmup, requests);
        }
        try (CompletableFutureScoringEngine engine =
                     new CompletableFutureScoringEngine(pool, ScoringBureau.defaultBureaus())) {
            results[1] = benchmark("CompletableFuture", engine, warmup, requests);
        }
        try (VirtualThreadScoringEngine engine = new VirtualThreadScoringEngine()) {
            results[2] = benchmark("Virtual Threads", engine, warmup, requests);
        }

        printReport(results);
    }

    private static BenchResult benchmark(String name, FinancialScoringEngine engine,
                                         int warmup, int requests) throws InterruptedException {
        System.out.printf("=== %s ===%n", name);

        // --- Фаза розігріву ---
        System.out.printf("Warm-up (%d запитів)...%n", warmup);
        runLoad(engine, warmup, new AtomicInteger());

        // Чистимо пам'ять і скидаємо піковий лічильник потоків перед основним замірами
        System.gc();
        Thread.sleep(200);
        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        threadBean.resetPeakThreadCount();

        // Семплер піку heap працює у віртуальному потоці, тому не збільшує кількість потоків ОС
        AtomicLong heapPeakBytes = new AtomicLong(usedHeapBytes());
        Thread sampler = Thread.ofVirtual().start(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    heapPeakBytes.accumulateAndGet(usedHeapBytes(), Math::max);
                    Thread.sleep(20);
                }
            } catch (InterruptedException ignored) {
                // нормальне завершення семплера
            }
        });

        // --- Фаза виконання ---
        System.out.printf("Execution (%d запитів)...%n", requests);
        AtomicInteger failed = new AtomicInteger();
        long start = System.nanoTime();
        double[] latencies = runLoad(engine, requests, failed);
        double totalSeconds = (System.nanoTime() - start) / 1_000_000_000.0;

        sampler.interrupt();
        sampler.join();

        int peakThreads = threadBean.getPeakThreadCount();
        long heapAfterMb = usedHeapBytes() / MB;
        long heapPeakMb = Math.max(heapPeakBytes.get(), usedHeapBytes()) / MB;

        Arrays.sort(latencies);
        BenchResult result = new BenchResult(
                name, requests, failed.get(), totalSeconds,
                requests / totalSeconds,
                percentile(latencies, 50), percentile(latencies, 95), percentile(latencies, 99),
                peakThreads, heapAfterMb, heapPeakMb);

        System.out.printf("Готово за %.2f с, throughput %.1f ops/sec%n%n", totalSeconds, result.throughput());
        return result;
    }

    /**
     * Запускає count одночасних клієнтських запитів. Самі "клієнти" - віртуальні потоки,
     * щоб вони не обмежували тест (одночасність = count). Повертає latency кожного запиту в мс.
     */
    private static double[] runLoad(FinancialScoringEngine engine, int count, AtomicInteger failed) {
        double[] latencies = new double[count];
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < count; i++) {
                final int idx = i;
                final CreditRequest request = randomRequest();
                clients.submit(() -> {
                    long t0 = System.nanoTime();
                    try {
                        engine.evaluateRequest(request);
                    } catch (RuntimeException e) {
                        failed.incrementAndGet();
                    }
                    latencies[idx] = (System.nanoTime() - t0) / 1_000_000.0;
                });
            }
        } // close() чекає на завершення всіх клієнтів
        return latencies;
    }

    private static CreditRequest randomRequest() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String taxId = String.format("%010d", rnd.nextLong(10_000_000_000L));
        BigDecimal amount = BigDecimal.valueOf(rnd.nextDouble(1_000.0, 1_000_000.0))
                .setScale(2, RoundingMode.HALF_UP);
        int term = rnd.nextInt(1, 121);
        return new CreditRequest(taxId, amount, term);
    }

    /** Формула з завдання: (totalMemory - freeMemory). */
    private static long usedHeapBytes() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    /** Перцентиль за методом nearest-rank (масив уже відсортовано). */
    private static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) {
            return 0;
        }
        int rank = (int) Math.ceil(p / 100.0 * sorted.length);
        return sorted[Math.max(0, Math.min(sorted.length - 1, rank - 1))];
    }

    private static void printReport(BenchResult[] results) {
        System.out.println("==================== ПОРІВНЯЛЬНИЙ ЗВІТ ====================");
        System.out.printf("%-20s %10s %12s %10s %10s %10s %8s %10s %10s %7s%n",
                "Підхід", "Час, с", "ops/sec", "p50, мс", "p95, мс", "p99, мс",
                "Потоки", "Heap, МБ", "HeapPeak", "Збої");
        for (BenchResult r : results) {
            System.out.printf("%-20s %10.2f %12.1f %10.1f %10.1f %10.1f %8d %10d %10d %7d%n",
                    r.name(), r.totalSeconds(), r.throughput(), r.p50(), r.p95(), r.p99(),
                    r.peakThreads(), r.heapAfterMb(), r.heapPeakMb(), r.failed());
        }
        System.out.println("Потоки = пік платформних потоків ОС (ThreadMXBean.getPeakThreadCount()).");
        System.out.println("Heap = використано після прогону; HeapPeak = максимум за час прогону.");
    }
}
