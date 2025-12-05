package stgen;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

/**
 * Publisher/Subscriber Server (Broker)
 * Similar to STGen's broker architecture
 * Receives sensor data and distributes to subscribed clients
 */
public class server {
    private final int sensorPort;    // Port for sensors to publish data
    private final int clientPort;    // Port for clients to subscribe
    private volatile boolean running = true;
    private final ExecutorService pool = Executors.newCachedThreadPool();

    // Topic subscriptions: topic -> list of subscriber connections
    private final Map<String, Set<SubscriberConnection>> subscriptions = new ConcurrentHashMap<>();

    // Recent message buffer for late subscribers
    private final Map<String, Queue<String>> messageBuffer = new ConcurrentHashMap<>();
    private static final int BUFFER_SIZE = 50;

    private ServerSocket sensorServerSocket;
    private ServerSocket clientServerSocket;

    public server(int sensorPort, int clientPort) {
        this.sensorPort = sensorPort;
        this.clientPort = clientPort;
    }

    public void start() {
        File dir = new File("server_sensor_log");
        if (!dir.exists()) dir.mkdirs();

        // Start sensor listener (publishers)
        Thread sensorListener = new Thread(() -> listenForSensors());
        sensorListener.start();

        // Start client listener (subscribers)
        Thread clientListener = new Thread(() -> listenForClients());
        clientListener.start();

        System.out.println("[PubSubServer] Started");
        System.out.println("[PubSubServer] Sensor port (publishers): " + sensorPort);
        System.out.println("[PubSubServer] Client port (subscribers): " + clientPort);
    }

    public void stop() {
        running = false;

        try {
            if (sensorServerSocket != null) sensorServerSocket.close();
            if (clientServerSocket != null) clientServerSocket.close();
        } catch (IOException e) {
            // Ignore
        }

        pool.shutdownNow();
        System.out.println("[PubSubServer] Stopped");
    }

    /**
     * Listen for sensor connections (publishers)
     */
    private void listenForSensors() {
        try {
            sensorServerSocket = new ServerSocket(sensorPort);
            sensorServerSocket.setSoTimeout(1000);
            System.out.println("[PubSubServer] Listening for sensors on port " + sensorPort);

            while (running) {
                try {
                    Socket socket = sensorServerSocket.accept();
                    pool.submit(() -> handleSensorConnection(socket));
                } catch (SocketTimeoutException e) {
                    // Timeout for checking running flag
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[PubSubServer] Sensor listener error: " + e.getMessage());
            }
        }
    }

    /**
     * Listen for client connections (subscribers)
     */
    private void listenForClients() {
        try {
            clientServerSocket = new ServerSocket(clientPort);
            clientServerSocket.setSoTimeout(1000);
            System.out.println("[PubSubServer] Listening for clients on port " + clientPort);

            while (running) {
                try {
                    Socket socket = clientServerSocket.accept();
                    SubscriberConnection subscriber = new SubscriberConnection(socket, this);
                    pool.submit(subscriber);
                } catch (SocketTimeoutException e) {
                    // Timeout for checking running flag
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[PubSubServer] Client listener error: " + e.getMessage());
            }
        }
    }

    /**
     * Handle sensor data publication
     */
    private void handleSensorConnection(Socket socket) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            String message;
            while ((message = in.readLine()) != null) {
                processSensorMessage(message);
            }
        } catch (IOException e) {
            // Connection closed
        } finally {
            try {
                socket.close();
            } catch (IOException e) {
                // Ignore
            }
        }
    }

    /**
     * Process and publish sensor message to subscribers
     */
    private void processSensorMessage(String message) {
        try {
            // Parse: SENSOR,sensorName,seq,timestamp,payload
            String[] parts = message.split(",", 5);
            if (parts.length < 5) return;

            String type = parts[0].trim();
            String sensorName = parts[1].trim();
            String seq = parts[2].trim();
            String timestamp = parts[3].trim();
            String payload = parts[4].trim();

            // Log to server
            logToServer(sensorName, seq, timestamp, payload);

            // Publish to subscribers of this sensor topic
            publishToTopic(sensorName, message);

            System.out.println("[PubSubServer] Published: " + sensorName + " seq=" + seq);

        } catch (Exception e) {
            System.err.println("[PubSubServer] Error processing message: " + e.getMessage());
        }
    }

    /**
     * Publish message to all subscribers of a topic
     */
    private void publishToTopic(String topic, String message) {
        // Buffer the message
        Queue<String> buffer = messageBuffer.computeIfAbsent(topic, k -> new ConcurrentLinkedQueue<>());
        buffer.offer(message);
        if (buffer.size() > BUFFER_SIZE) {
            buffer.poll(); // Remove oldest
        }

        // Send to all subscribers
        Set<SubscriberConnection> subscribers = subscriptions.get(topic);
        if (subscribers != null) {
            // Create a copy to avoid ConcurrentModificationException
            List<SubscriberConnection> subscriberList = new ArrayList<>(subscribers);
            for (SubscriberConnection subscriber : subscriberList) {
                subscriber.sendMessage(message);
            }
        }
    }

    /**
     * Subscribe a client to a topic
     */
    public void subscribe(String topic, SubscriberConnection subscriber) {
        subscriptions.computeIfAbsent(topic, k -> ConcurrentHashMap.newKeySet()).add(subscriber);
        System.out.println("[PubSubServer] Client subscribed to: " + topic);

        // Send buffered messages to new subscriber
        Queue<String> buffer = messageBuffer.get(topic);
        if (buffer != null) {
            for (String msg : buffer) {
                subscriber.sendMessage(msg);
            }
        }
    }

    /**
     * Unsubscribe a client from a topic
     */
    public void unsubscribe(String topic, SubscriberConnection subscriber) {
        Set<SubscriberConnection> subscribers = subscriptions.get(topic);
        if (subscribers != null) {
            subscribers.remove(subscriber);
        }
    }

    /**
     * Log sensor data to server file
     */
    private void logToServer(String sensorName, String seq, String clientTimestamp, String payload) {
        long serverTimestamp = Instant.now().toEpochMilli();
        String logEntry = String.format("%d\t%s\t%s\t%s%n",
                serverTimestamp, seq, clientTimestamp, payload);

        try (FileWriter fw = new FileWriter(new File("server_sensor_log", sensorName + ".log"), true)) {
            fw.write(logEntry);
        } catch (IOException e) {
            System.err.println("[PubSubServer] Log error: " + e.getMessage());
        }
    }
}

/**
 * Represents a subscriber connection
 */
class SubscriberConnection implements Runnable {
    private final Socket socket;
    private final server srv;
    private PrintWriter out;
    private BufferedReader in;
    private final Set<String> subscribedTopics = new HashSet<>();
    private volatile boolean running = true;

    public SubscriberConnection(Socket socket, server srv) {
        this.socket = socket;
        this.srv = srv;
    }

    @Override
    public void run() {
        try {
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            System.out.println("[SubscriberConnection] Client connected from " + socket.getInetAddress());

            String line;
            while (running && (line = in.readLine()) != null) {
                processCommand(line);
            }

        } catch (IOException e) {
            // Connection closed
        } finally {
            cleanup();
        }
    }

    /**
     * Process client commands (SUB, UNSUB)
     */
    private void processCommand(String command) {
        // Protocol: SUB|topic or UNSUB|topic
        String[] parts = command.split("\\|", 2);
        if (parts.length < 2) return;

        String cmd = parts[0].trim();
        String topic = parts[1].trim();

        switch (cmd) {
            case "SUB":
                subscribedTopics.add(topic);
                srv.subscribe(topic, this);
                sendMessage("ACK|SUBSCRIBED|" + topic);
                break;

            case "UNSUB":
                subscribedTopics.remove(topic);
                srv.unsubscribe(topic, this);
                sendMessage("ACK|UNSUBSCRIBED|" + topic);
                break;

            default:
                sendMessage("ERROR|UNKNOWN_COMMAND");
        }
    }

    /**
     * Send message to subscriber
     */
    public void sendMessage(String message) {
        if (out != null && !socket.isClosed()) {
            try {
                out.println(message);
            } catch (Exception e) {
                running = false;
            }
        }
    }

    /**
     * Cleanup on disconnect
     */
    private void cleanup() {
        running = false;

        // Unsubscribe from all topics
        for (String topic : subscribedTopics) {
            srv.unsubscribe(topic, this);
        }

        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            // Ignore
        }

        System.out.println("[SubscriberConnection] Client disconnected");
    }
}