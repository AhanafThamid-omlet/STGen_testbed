package stgen;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class server {
    private final int sensorPort;
    private final int clientPort;
    private volatile boolean running = true;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private ServerSocket sensorServerSocket;
    private ServerSocket clientServerSocket;

    public server(int sensorPort, int clientPort) {
        this.sensorPort = sensorPort;
        this.clientPort = clientPort;
    }

    public void start() {
        File dir = new File("server_sensor_log");
        if (!dir.exists()) dir.mkdirs();

        Thread sensorListener = new Thread(() -> listen(sensorPort, true));
        Thread clientListener = new Thread(() -> listen(clientPort, false));

        sensorListener.start();
        clientListener.start();

        System.out.println("[server] started (sensorPort=" + sensorPort + ", clientPort=" + clientPort + ")");
    }

    public void stop() {
        running = false;

        // Close server sockets to unblock accept()
        try {
            if (sensorServerSocket != null && !sensorServerSocket.isClosed()) {
                sensorServerSocket.close();
            }
            if (clientServerSocket != null && !clientServerSocket.isClosed()) {
                clientServerSocket.close();
            }
        } catch (IOException e) {
            System.err.println("[server] Error closing sockets: " + e.getMessage());
        }

        pool.shutdownNow();
        try {
            pool.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        System.out.println("[server] stopped");
    }

    private void listen(int port, boolean isSensorPort) {
        try {
            ServerSocket serverSocket = new ServerSocket(port);
            serverSocket.setSoTimeout(1000); // Check running flag every second

            // Store reference for cleanup
            if (isSensorPort) {
                sensorServerSocket = serverSocket;
            } else {
                clientServerSocket = serverSocket;
            }

            System.out.println("[server] listening on port " + port);

            while (running) {
                try {
                    Socket client = serverSocket.accept();
                    pool.submit(() -> handleClientSocket(client));
                } catch (SocketTimeoutException e) {
                    // Timeout allows checking running flag
                    continue;
                }
            }

            serverSocket.close();
        } catch (IOException e) {
            if (running) { // Only log if not intentionally stopped
                System.err.println("[server] listen error on port " + port + ": " + e.getMessage());
            }
        }
    }

    private void handleClientSocket(Socket socket) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            String line;
            while ((line = in.readLine()) != null) {
                processLine(line);
            }
        } catch (IOException e) {
            // Connection closed
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void processLine(String line) {
        try {
            long serverTs = Instant.now().toEpochMilli();
            String[] parts = line.split(",", 5);

            if (parts.length < 5) {
                System.err.println("[server] invalid message format: " + line);
                return;
            }

            String type = parts[0].trim();
            String id = parts[1].trim();
            String seq = parts[2].trim();
            String clientTs = parts[3].trim();
            String payload = parts[4].trim();

            String fname = id + ".log";

            // Use try-with-resources for file writing
            try (FileWriter fw = new FileWriter(new File("server_sensor_log", fname), true)) {
                fw.write(String.format("%d\t%s\t%s\t%s%n", serverTs, seq, clientTs, payload));
            }

            System.out.println("[server] recv " + type + " from " + id + " seq=" + seq);

        } catch (Exception e) {
            System.err.println("[server] processing error: " + e.getMessage());
        }
    }
}