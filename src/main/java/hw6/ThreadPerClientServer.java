package hw6;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Адаптация 05_ThreadPerClientServer.java из https://gitverse.ru/kataus/hse_samples.
 * После ./gradlew classes запустите в разных терминалах:
 * java -cp build/classes/java/main hw6.ThreadPerClientServer
 * java -cp build/classes/java/main hw6.Clients
 *
 * В проверочном запуске C подключился и отправил строку на отметке 0,6 с.
 * Пул поставил его обработчик в очередь: один рабочий поток ждал строку от A, второй обслуживал B.
 * Когда B отключился на 1,7 с, его рабочий поток взял из очереди обработчик C.
 * C получил ответ через 1,1 с после отправки, пока A ещё молчал.
 */
public final class ThreadPerClientServer {
    static final int DEFAULT_PORT = 9002;

    private ThreadPerClientServer() {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length == 0 ? DEFAULT_PORT : Integer.parseInt(args[0]);
        try (ServerSocket server = new ServerSocket(port, 50, InetAddress.getLoopbackAddress())) {
            System.out.println("Echo-сервер с двумя рабочими потоками слушает порт " + server.getLocalPort());
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                while (true) {
                    Socket client = server.accept();
                    pool.submit(() -> serve(client));
                }
            } finally {
                pool.shutdown();
            }
        }
    }

    private static void serve(Socket client) {
        String worker = Thread.currentThread().getName();
        System.out.println("[" + worker + "] клиент " + client.getRemoteSocketAddress());
        try (client;
             BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), UTF_8));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(client.getOutputStream(), UTF_8), true)) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[" + worker + "] прочитал: " + line);
                out.println("echo: " + line);
            }
            System.out.println("[" + worker + "] клиент отключился");
        } catch (IOException e) {
            System.err.println("[" + worker + "] ошибка: " + e.getMessage());
        }
    }
}
