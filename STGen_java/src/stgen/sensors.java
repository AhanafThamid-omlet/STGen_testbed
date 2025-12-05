package stgen;

import java.io.*;
import java.net.Socket;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

// Interface for sensors
public interface sensors {
    String readData();
}

// Network Traffic Sensor with network-specific anomalies
class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    @Override
    public String readData() {
        String anomaly = pickAnomaly();
        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port = 8080;

        if (anomaly.equals("NONE")) {
            packetCount = rand.nextInt(150) + 50;
            uploadKbps = rand.nextInt(51) + 50;
            downloadKbps = rand.nextInt(151) + 100;
            packetLossPct = rand.nextInt(3);
            latencyMs = rand.nextInt(60) + 40;
            remoteIp = "192.168.0.10";
            protocol = rand.nextBoolean() ? "MQTT" : "HTTP";
        } else {
            switch (anomaly) {
                case "DDOS":
                    packetCount = 2000 + rand.nextInt(3000);
                    uploadKbps = 2000 + rand.nextInt(4000);
                    downloadKbps = 3000 + rand.nextInt(4000);
                    packetLossPct = 20 + rand.nextInt(30);
                    latencyMs = 300 + rand.nextInt(500);
                    remoteIp = "10.0." + rand.nextInt(255) + "." + rand.nextInt(255);
                    protocol = "RAW";
                    break;

                case "MITM":
                    packetCount = rand.nextInt(150) + 50;
                    uploadKbps = rand.nextInt(100) + 50;
                    downloadKbps = rand.nextInt(200) + 100;
                    packetLossPct = 5 + rand.nextInt(5);
                    latencyMs = 200 + rand.nextInt(100);
                    protocol = "UNKNOWN";
                    remoteIp = "203.0.113." + rand.nextInt(255);
                    break;

                case "EXFIL":
                    packetCount = rand.nextInt(150) + 100;
                    uploadKbps = 2000 + rand.nextInt(3000);
                    downloadKbps = rand.nextInt(50) + 20;
                    packetLossPct = rand.nextInt(2);
                    latencyMs = rand.nextInt(40) + 40;
                    protocol = "HTTPS";
                    remoteIp = "172.33." + rand.nextInt(255) + "." + rand.nextInt(255);
                    break;

                default:
                    packetCount = rand.nextInt(150) + 50;
                    uploadKbps = rand.nextInt(51) + 50;
                    downloadKbps = rand.nextInt(151) + 100;
                    packetLossPct = rand.nextInt(2);
                    latencyMs = rand.nextInt(60) + 40;
                    protocol = "HTTP";
                    remoteIp = "192.168.0.10";
            }
        }

        return String.format(
                "anomaly=%s;\tpkt=%d;\tup=%d;\tdown=%d;\tloss=%d;\tlat=%d;\tip=%s;\tproto=%s;\tport=%d",
                anomaly, packetCount, uploadKbps, downloadKbps, packetLossPct,
                latencyMs, remoteIp, protocol, port
        );
    }

    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;
        if (x <= 50) return "NONE";
        if (x <= 67) return "DDOS";
        if (x <= 84) return "MITM";
        return "EXFIL";
    }
}

// Authentication Sensor with auth-specific anomalies
class AuthenticationSensor implements sensors {
    private Random rand = new Random();
    private String[] users = {"admin", "guest", "analyst", "operator"};

    @Override
    public String readData() {
        String user = users[rand.nextInt(users.length)];
        String method = rand.nextBoolean() ? "TOKEN" : "PASSWORD";
        String sourceIp = "192.168.1." + (rand.nextInt(40) + 10);
        String anomaly = pickAnomaly();

        boolean success;
        int attemptCount;
        long sessionDuration;

        switch (anomaly) {
            case "BRUTE":
                success = false;
                attemptCount = rand.nextInt(20) + 10;
                sessionDuration = 0;
                break;

            case "SPOOF":
                success = rand.nextBoolean();
                attemptCount = rand.nextInt(3) + 1;
                sessionDuration = rand.nextInt(200) + 10;
                sourceIp = "FAKE-" + (100 + rand.nextInt(900));
                user = "spoofedUser";
                break;

            case "REPLAY":
                success = true;
                attemptCount = 1;
                sessionDuration = -1;
                method = "OLD_TOKEN";
                break;

            default:
                success = rand.nextInt(10) > 2;
                attemptCount = rand.nextInt(3) + 1;
                sessionDuration = rand.nextInt(600) + 20;
        }

        return String.format(
                "anomaly=%s;\tuser=%s;\tsuccess=%b;\tmethod=%s;\tsrc=%s;\tattempts=%d;\tsession=%ds",
                anomaly, user, success, method, sourceIp, attemptCount, sessionDuration
        );
    }

    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;
        if (x <= 50) return "NONE";
        if (x <= 67) return "BRUTE";
        if (x <= 84) return "SPOOF";
        return "REPLAY";
    }
}





// SensorRunner with persistent sequence numbers
class SensorRunner implements Runnable {
    private final String sensorName;
    private final sensors sensor;
    private final String serverHost;
    private final int serverPort;
    private final int intervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq;

    public SensorRunner(String sensorName, sensors sensor, String serverHost, int serverPort, int intervalMs) {
        this.sensorName = sensorName;
        this.sensor = sensor;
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
        File logFile = new File("sensor_log", sensorName + ".log");

        if (!logFile.exists() || logFile.length() == 0) {
            return 0;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
            String lastLine = null;
            String currentLine;

            while ((currentLine = reader.readLine()) != null) {
                if (!currentLine.trim().isEmpty()) {
                    lastLine = currentLine;
                }
            }

            if (lastLine != null) {
                // Parse: timestamp\tseq\tpayload
                String[] parts = lastLine.split("\t", 3);
                if (parts.length >= 2) {
                    int lastSeq = Integer.parseInt(parts[1].trim());
                    System.out.println("[SensorRunner] " + sensorName + " resuming from seq=" + lastSeq);
                    return lastSeq;
                }
            }
        } catch (Exception e) {
            System.err.println("[SensorRunner] Could not read last seq for " + sensorName + ": " + e.getMessage());
        }

        return 0;
    }

    private void logLocal(String line) {
        File dir = new File("sensor_log");
        if (!dir.exists()) dir.mkdirs();

        try (FileWriter fw = new FileWriter(new File(dir, sensorName + ".log"), true)) {
            fw.write(line + System.lineSeparator());
        } catch (Exception e) {
            System.err.println("[SensorRunner] Log error: " + e.getMessage());
        }
    }

    private String makeMessage(int seqNo, String payload) {
        long ts = Instant.now().toEpochMilli();
        return String.format("SENSOR,%s,%d,%d,%s", sensorName, seqNo, ts, payload);
    }

    @Override
    public void run() {
        System.out.println("[SensorRunner] started: " + sensorName);

        while (running) {
            try {
                int s = seq.incrementAndGet();
                String payload = sensor.readData();
                String msg = makeMessage(s, payload);

                logLocal(String.format("%d\t%d\t%s", Instant.now().toEpochMilli(), s, payload));

                try (Socket socket = new Socket(serverHost, serverPort);
                     PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    out.println(msg);
                } catch (Exception sendEx) {
                    System.err.println("[SensorRunner] Failed to send: " + sendEx.getMessage());
                }

                Thread.sleep(intervalMs);
            } catch (InterruptedException ie) {
                break;
            } catch (Exception e) {
                System.err.println("[SensorRunner] Error: " + e.getMessage());
            }
        }

        System.out.println("[SensorRunner] stopped: " + sensorName);
    }
}