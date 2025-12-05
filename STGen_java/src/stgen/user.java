package stgen;

import java.io.*;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * STGen-Style Subscriber Client
 * Subscribes to sensor topics and receives real-time data streams
 * Similar to STGen's ./STGen_Client command
 */
public class user implements Runnable {
    private final String clientId;
    private final String serverHost;
    private final int serverPort;
    private final List<String> subscribedTopics;
    private volatile boolean running = true;

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private final BlockingQueue<String> messageQueue = new LinkedBlockingQueue<>();
    private final String logFileName;

    /**
     * Create a subscriber client
     * @param clientId Unique client identifier (e.g., "client1")
     * @param serverHost Server hostname
     * @param serverPort Server port
     * @param topics List of topics to subscribe to (e.g., ["network_sensor_1", "auth_sensor_1"])
     */
    public user(String clientId, String serverHost, int serverPort, List<String> topics) {
        this.clientId = clientId;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.subscribedTopics = new ArrayList<>(topics);
        this.logFileName = clientId + "_sensor_log.log";
    }

    public void stop() {
        running = false;
        disconnect();
    }

    @Override
    public void run() {
        System.out.println("[SubscriberClient] " + clientId + " starting...");

        // Connect and subscribe
        if (!connect()) {
            System.err.println("[SubscriberClient] " + clientId + " failed to connect");
            return;
        }

        // Subscribe to all topics
        for (String topic : subscribedTopics) {
            subscribe(topic);
        }

        // Start message logger thread
        Thread loggerThread = new Thread(this::processMessages);
        loggerThread.start();

        // Receive messages
        try {
            String message;
            while (running && (message = in.readLine()) != null) {
                messageQueue.offer(message);
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[SubscriberClient] " + clientId + " connection error: " + e.getMessage());
            }
        } finally {
            running = false;
            disconnect();
            try {
                loggerThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        System.out.println("[SubscriberClient] " + clientId + " stopped");
    }

    private boolean connect() {
        try {
            socket = new Socket(serverHost, serverPort);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            System.out.println("[SubscriberClient] " + clientId + " connected to " + serverHost + ":" + serverPort);
            return true;
        } catch (IOException e) {
            System.err.println("[SubscriberClient] " + clientId + " connection failed: " + e.getMessage());
            return false;
        }
    }

    private void disconnect() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            // Ignore
        }
    }

    /**
     * Subscribe to a sensor topic
     */
    private void subscribe(String topic) {
        if (out != null) {
            // Protocol: SUB|topic
            out.println("SUB|" + topic);
            System.out.println("[SubscriberClient] " + clientId + " subscribed to: " + topic);
        }
    }

    /**
     * Process incoming messages and log them
     */
    private void processMessages() {
        File dir = new File("client_logs");
        if (!dir.exists()) dir.mkdirs();

        try (FileWriter fw = new FileWriter(new File(dir, logFileName), true);
             BufferedWriter bw = new BufferedWriter(fw)) {

            while (running || !messageQueue.isEmpty()) {
                try {
                    String message = messageQueue.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS);
                    if (message != null) {
                        long receiveTime = Instant.now().toEpochMilli();

                        // Parse message and log
                        String logEntry = formatLogEntry(receiveTime, message);
                        if (logEntry != null) {
                            bw.write(logEntry);
                            bw.newLine();
                            bw.flush();

                            // Console output (optional)
                            System.out.println("[SubscriberClient] " + clientId + " received: " +
                                    message.substring(0, Math.min(80, message.length())) + "...");
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("[SubscriberClient] " + clientId + " logging error: " + e.getMessage());
        }
    }

    /**
     * Format log entry similar to STGen's client log format
     */
    protected String formatLogEntry(long receiveTime, String message) {
        // Format: receiveTimestamp \t message
        return String.format("%d\t%s", receiveTime, message);
    }

    /**
     * Get statistics about received messages
     */
    public ClientStats getStats() {
        File logFile = new File("client_logs", logFileName);
        ClientStats stats = new ClientStats();
        stats.clientId = clientId;
        stats.messagesReceived = 0;

        if (logFile.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
                while (reader.readLine() != null) {
                    stats.messagesReceived++;
                }
            } catch (IOException e) {
                // Ignore
            }
        }

        return stats;
    }
}

/**
 * Statistics for a subscriber client
 */
class ClientStats {
    String clientId;
    int messagesReceived;

    @Override
    public String toString() {
        return String.format("Client: %s, Messages Received: %d", clientId, messagesReceived);
    }
}