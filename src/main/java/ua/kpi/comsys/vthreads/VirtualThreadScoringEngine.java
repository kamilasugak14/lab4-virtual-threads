package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Підхід 3: віртуальні потоки Java 25.
 * Кожен виклик до бюро виконується у власному легковагому віртуальному потоці
 * (Executors.newVirtualThreadPerTaskExecutor()). Код залишається простим
 * і блокуючим (Thread.sleep), але потоки ОС не вичерпуються: поки віртуальний потік
 * "спить", його carrier-потік вільний для інших задач.
 * Виконавець створюється один раз і закривається в close() - так немає витоків.
 */
public class VirtualThreadScoringEngine implements FinancialScoringEngine, AutoCloseable {

    private final List<ScoringBureau> bureaus;
    private final ExecutorService executor;

    public VirtualThreadScoringEngine() {
        this(ScoringBureau.defaultBureaus());
    }

    public VirtualThreadScoringEngine(List<ScoringBureau> bureaus) {
        this.bureaus = List.copyOf(bureaus);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        long start = System.nanoTime();
        CreditRequestValidator.validate(request);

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
        // ExecutorService.close() (Java 19+) чекає завершення всіх задач
        executor.close();
    }
}
