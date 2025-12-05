package stgen;

import java.io.*;
import java.net.Socket;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

public class user implements Runnable {
    private final String username;
    private final String serverHost;
    private final int serverPort;
    private final int intervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq;
    private final Random rnd = new Random();

    public user(String username, String serverHost, int serverPort, int intervalMs) {
        this.username = username;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.intervalMs = intervalMs;

        // Initialize sequence from last logged value
        this.seq = new AtomicInteger(getLastSequenceNumber());
    }

    public void stop() {
        running = false;
    }

    /**
     * Reads the last sequence number from the log file
     * Returns 0 if file doesn't exist or is empty
     */
    private int getLastSequenceNumber() {
        File logFile = new File("user_log", username + ".log");

        if (!logFile.exists() || logFile.length() == 0) {
            return 0;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
            String lastLine = null;
            String currentLine;

            // Read to the last line
            while ((currentLine = reader.readLine()) != null) {
                if (!currentLine.trim().isEmpty()) {
                    lastLine = currentLine;
                }
            }

            if (lastLine != null) {
                // Parse: timestamp\tUSER,username,seq,timestamp,payload
                String[] parts = lastLine.split("\t", 2);
                if (parts.length >= 2) {
                    // Parse the message part: USER,username,seq,timestamp,payload
                    String[] msgParts = parts[1].split(",", 5);
                    if (msgParts.length >= 3) {
                        int lastSeq = Integer.parseInt(msgParts[2].trim());
                        System.out.println("[user] " + username + " resuming from seq=" + lastSeq);
                        return lastSeq;
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[user] Could not read last seq for " + username + ": " + e.getMessage());
        }

        return 0;
    }

    private void logLocal(String line) {
        File d = new File("user_log");
        if (!d.exists()) d.mkdirs();

        // Use try-with-resources to ensure proper closure
        try (FileWriter fw = new FileWriter(new File(d, username + ".log"), true)) {
            fw.write(line + System.lineSeparator());
        } catch (Exception e) {
            System.err.println("[user] Log error: " + e.getMessage());
        }
    }

    private String makeUserEvent() {
        int s = seq.incrementAndGet();
        long ts = Instant.now().toEpochMilli();

        String[] events = {"LOGIN", "LOGOUT", "REQUEST_DASHBOARD", "REQUEST_PROFILE", "DOWNLOAD", "UPLOAD"};
        String event = events[rnd.nextInt(events.length)];
        boolean success = rnd.nextInt(10) > 1; // 80% success

        String payload = String.format("%s;success=%b;src=%s", event, success,
                "192.168.1." + (rnd.nextInt(50) + 10));

        // Format: USER,username,seq,timestamp,payload (no spaces after commas)
        return String.format("USER,%s,%d,%d,%s", username, s, ts, payload);
    }

    @Override
    public void run() {
        System.out.println("[user] started: " + username);

        while (running) {
            try {
                String msg = makeUserEvent();

                // Local log
                logLocal(String.format("%d\t%s", Instant.now().toEpochMilli(), msg));

                // Send to server with proper resource management
                try (Socket socket = new Socket(serverHost, serverPort);
                     PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    out.println(msg);
                } catch (Exception e) {
                    System.err.println("[user] Send failed: " + e.getMessage());
                }

                Thread.sleep(intervalMs);
            } catch (InterruptedException ie) {
                break;
            } catch (Exception e) {
                System.err.println("[user] Error: " + e.getMessage());
            }
        }

        System.out.println("[user] stopped: " + username);
    }
}