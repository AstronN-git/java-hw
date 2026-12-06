package hw6;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * По мотивам 04_CpuBound.java из https://gitverse.ru/kataus/hse_samples.
 * В обоих вариантах сумма равна 500 000 000 500 000 000.
 * Медианы трёх запусков после прогрева — 247,9 мс с одним потоком и 43,0 мс с десятью.
 * JVM увидела 10 доступных процессоров. Пул из 10 потоков закончил примерно в 5,8 раза быстрее.
 */
public final class ParallelSum {
    private static final long LIMIT = 1_000_000_000L;

    private ParallelSum() {
    }

    public static void main(String[] args) throws InterruptedException, ExecutionException {
        int processors = Runtime.getRuntime().availableProcessors();
        long expected = LIMIT * (LIMIT + 1) / 2;

        sumWithPool(processors); // Прогрев перед замерами.
        compareTime(1, expected);
        compareTime(processors, expected);
    }

    private static void compareTime(int threads, long expected) throws InterruptedException, ExecutionException {
        long start = System.nanoTime();
        long sum = sumWithPool(threads);
        double milliseconds = (System.nanoTime() - start) / 1_000_000.0;

        if (sum != expected) {
            throw new IllegalStateException("Неверная сумма: " + sum);
        }
        System.out.printf(Locale.ROOT, "Потоков: %d, сумма: %,d, время: %.1f мс%n", threads, sum, milliseconds);
    }

    private static long sumWithPool(int threads) throws InterruptedException, ExecutionException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Long>> results = new ArrayList<>(threads);
            for (int part = 0; part < threads; part++) {
                long from = LIMIT * part / threads + 1;
                long to = LIMIT * (part + 1) / threads;
                Callable<Long> task = () -> sumRange(from, to);
                results.add(pool.submit(task));
            }

            long total = 0;
            for (Future<Long> result : results) {
                total += result.get();
            }
            return total;
        } finally {
            pool.shutdown();
        }
    }

    private static long sumRange(long from, long to) {
        long sum = 0;
        for (long number = from; number <= to; number++) {
            sum += number;
        }
        return sum;
    }
}
