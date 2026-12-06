package hw6;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Locale;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Адаптация 05_Clients.java из https://gitverse.ru/kataus/hse_samples. */
public final class Clients {
    private static final long START = System.nanoTime();

    private Clients() {
    }

    public static void main(String[] args) throws InterruptedException {
        int port = args.length == 0 ? ThreadPerClientServer.DEFAULT_PORT : Integer.parseInt(args[0]);
        Thread a = new Thread(() -> talk("A", port, 0, 4_000, "наконец-то говорю"));
        Thread b = new Thread(() -> talk("B", port, 300, 0, "привет", "ещё раз"));
        Thread c = new Thread(() -> talk("C", port, 600, 0, "и я здесь"));

        a.start();
        b.start();
        c.start();

        a.join();
        b.join();
        c.join();
        log("Все клиенты отключились");
    }

    private static void talk(String name, int port, int connectDelayMs, int silenceMs, String... messages) {
        try {
            Thread.sleep(connectDelayMs);
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port);
                 PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), UTF_8), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), UTF_8))) {
                socket.setSoTimeout(20_000);
                log(name + " подключился");
                Thread.sleep(silenceMs);
                for (String message : messages) {
                    String line = name + ": " + message;
                    out.println(line);
                    log(name + " отправил «" + line + "»");
                    long sent = System.nanoTime();
                    String reply = in.readLine();
                    if (reply == null) {
                        throw new IOException("Сервер закрыл соединение до ответа");
                    }
                    double waited = (System.nanoTime() - sent) / 1_000_000_000.0;
                    log(String.format(Locale.ROOT, "%s получил «%s» через %.1f с", name, reply, waited));
                    Thread.sleep(700);
                }
            }
            log(name + " отключился");
        } catch (IOException e) {
            log(name + " ошибка: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static synchronized void log(String message) {
        double seconds = (System.nanoTime() - START) / 1_000_000_000.0;
        System.out.printf(Locale.ROOT, "[%4.1f с] %s%n", seconds, message);
    }
}
