package hw6;

/**
 * Адаптация 01_FirstThreads.java из https://gitverse.ru/kataus/hse_samples.
 * Во всех трёх запусках получилось по 50 строк. Полный порядок строк ни разу не совпал.
 * Первыми напечатали свой шаг потоки 3, 10 и 9 соответственно.
 * Каждый поток печатает шаги от 1 до 5 по порядку, а чередование потоков зависит от планировщика.
 */
public final class FirstThreads {
    private static final int THREADS = 10;
    private static final int STEPS = 5;

    private FirstThreads() {
    }

    public static void main(String[] args) throws InterruptedException {
        Thread[] threads = new Thread[THREADS];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(FirstThreads::printSteps, "Поток " + (i + 1));
            threads[i].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
    }

    private static void printSteps() {
        String name = Thread.currentThread().getName();
        try {
            for (int step = 1; step <= STEPS; step++) {
                System.out.println(name + ": шаг " + step);
                Thread.sleep(2);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
