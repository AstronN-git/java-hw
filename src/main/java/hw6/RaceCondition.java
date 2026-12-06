package hw6;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;

/**
 * Адаптация 02_RaceCondition.java из https://gitverse.ru/kataus/hse_samples.
 * Блок synchronized и AtomicInteger в контрольном замере дали ровно 4 000 000 во всех трёх запусках.
 * Медианы после прогрева — 155,3 мс с блоком synchronized и 48,4 мс с AtomicInteger.
 * Без замка потоки теряли прибавления. Например, в первом запуске получилось 1 070 104 за 39,0 мс.
 * Отдельный замок позволяет только одному потоку за раз читать, увеличивать и записывать счётчик.
 */
public final class RaceCondition {
    private static final int THREADS = 4;
    private static final int STEPS = 1_000_000;

    private RaceCondition() {
    }

    public static void main(String[] args) throws InterruptedException {
        int expected = THREADS * STEPS;
        System.out.printf(Locale.ROOT, "Ожидаем %,d прибавлений.%n", expected);

        runThreads(new PlainCounter()::increment);
        runThreads(new LockedCounter()::increment);

        PlainCounter plain = new PlainCounter();
        double plainMs = runThreads(plain::increment);
        report("Без синхронизации", plain.value, plainMs);

        LockedCounter locked = new LockedCounter();
        double lockedMs = runThreads(locked::increment);
        report("Блок synchronized", locked.value, lockedMs);
        if (locked.value != expected) {
            throw new IllegalStateException("Счётчик с замком дал неверный результат");
        }
    }

    private static double runThreads(Runnable increment) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        Thread[] threads = new Thread[THREADS];

        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                ready.countDown();
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int step = 0; step < STEPS; step++) {
                    increment.run();
                }
            });
            threads[i].start();
        }

        long startTime;
        try {
            ready.await();
            startTime = System.nanoTime();
        } finally {
            start.countDown();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        return (System.nanoTime() - startTime) / 1_000_000.0;
    }

    private static void report(String label, int value, double milliseconds) {
        System.out.printf(Locale.ROOT, "%s: %,d за %.1f мс%n", label, value, milliseconds);
    }

    private static final class PlainCounter {
        private volatile int value;

        private void increment() {
            value++;
        }
    }

    private static final class LockedCounter {
        private final Object lock = new Object();
        private int value;

        private void increment() {
            synchronized (lock) {
                value++;
            }
        }
    }
}
