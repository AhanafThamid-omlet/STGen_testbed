
package stgen;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;


// interface sensors
public interface sensors {
    String readData();
}








/*Network Traffic Sensor(basic sensor)
class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    @Override
    public String readData() {
        int packetCount = rand.nextInt(150) + 50;
        int uploadKbps = rand.nextInt(51) + 50;
        int downloadKbps = rand.nextInt(151) + 100;
        int packetLossPct = rand.nextInt(3);
        int latencyMs = rand.nextInt(101) + 50;
        String remoteIp = "192.168.0.10";
        String protocol = rand.nextBoolean() ? "MQTT" : "HTTP";
        int port = 8080;

        return String.format("pkt=%d;up=%dkbps;down=%dkbps;loss=%d%%;lat=%dms;ip=%s;proto=%s;port=%d",
                packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs, remoteIp, protocol, port);
    }
}*/

//Network Traffic Sensor (with anomalies)
class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    @Override
    public String readData() {

        // --- 1. CHOOSE NORMAL OR ANOMALY ---
        String anomaly = pickAnomaly();

        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port = 8080;

        if (anomaly.equals("NONE")) {
            // --- NORMAL ---
            packetCount = rand.nextInt(150) + 50;
            uploadKbps = rand.nextInt(51) + 50;
            downloadKbps = rand.nextInt(151) + 100;
            packetLossPct = rand.nextInt(3);
            latencyMs = rand.nextInt(60) + 40;
            remoteIp = "192.168.0.10";
            protocol = rand.nextBoolean() ? "MQTT" : "HTTP";
        }
        else {
            // --- ANOMALIES ---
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
                    uploadKbps = 2000 + rand.nextInt(3000);   // UNUSUAL UPLOAD
                    downloadKbps = rand.nextInt(50) + 20;
                    packetLossPct = rand.nextInt(2);
                    latencyMs = rand.nextInt(40) + 40;
                    protocol = "HTTPS";
                    remoteIp = "172.33." + rand.nextInt(255) + "." + rand.nextInt(255);
                    break;

                default:
                    // FALLBACK NORMAL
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

    // Select anomaly based on your probability distribution
    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;

        if (x <= 50) return "NONE";
        if (x <= 62) return "DDOS";
        if (x <= 74) return "BRUTE";  // will be ignored here (handled in auth sensor)
        if (x <= 84) return "MITM";
        if (x <= 92) return "EXFIL";
        if (x <= 97) return "SPOOF";
        return "REPLAY";
    }
}







/*Authentication / ID Sensor(basic sensor)
class AuthenticationSensor implements sensors {
    private Random rand = new Random();
    private String[] users = {"admin", "guest", "analyst", "operator"};

    @Override
    public String readData() {
        String user = users[rand.nextInt(users.length)];
        boolean success = rand.nextInt(10) > 2; // 70% success
        String method = rand.nextBoolean() ? "TOKEN" : "PASSWORD";
        String sourceIp = "192.168.1." + (rand.nextInt(50) + 10);

        int attemptCount = rand.nextInt(4) + 1; // 1..4 attempts
        long sessionDuration = (rand.nextInt(600) + 30); // seconds

        return String.format("user=%s;success=%b;method=%s;src=%s;attempts=%d;session=%ds",
                user, success, method, sourceIp, attemptCount, sessionDuration);
    }
}*/



//Authentication / ID Sensor (with anomalies)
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

            default: // NORMAL
                success = rand.nextInt(10) > 2;
                attemptCount = rand.nextInt(3) + 1;
                sessionDuration = rand.nextInt(600) + 20;
        }

        return String.format(
                "anomaly=%s;  user=%s;  success=%b;  method=%s;  src=%s;  attempts=%d;  session=%ds",
                anomaly, user, success, method, sourceIp, attemptCount, sessionDuration
        );
    }

    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;

        if (x <= 50) return "NONE";
        if (x <= 62) return "DDOS";
        if (x <= 74) return "BRUTE";
        if (x <= 84) return "MITM";
        if (x <= 92) return "EXFIL";
        if (x <= 97) return "SPOOF";
        return "REPLAY";
    }
}








//SensorRunner
class SensorRunner implements Runnable {
    private final String sensorName;
    private final sensors sensor;
    private final String serverHost;
    private final int serverPort;
    private final int intervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq = new AtomicInteger(0);

    public SensorRunner(String sensorName, sensors sensor, String serverHost, int serverPort, int intervalMs) {
        this.sensorName = sensorName;
        this.sensor = sensor;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.intervalMs = intervalMs;
    }

    public void stop() {
        running = false;
    }

    private void logLocal(String line) {
        try {
            File dir = new File("sensor_log");
            if (!dir.exists()) dir.mkdirs();
            FileWriter fw = new FileWriter(new File(dir, sensorName + ".log"), true);
            fw.write(line + System.lineSeparator());
            fw.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String makeMessage(int seqNo, String payload) {
        long ts = Instant.now().toEpochMilli();
        // Format: SENSOR,<deviceId>,<seqNo>,<timestamp>,<payload>
        return String.format("SENSOR,%s,%d,%d,%s", sensorName, seqNo, ts, payload);
    }

    @Override
    public void run() {
        Socket socket = null;
        PrintWriter out = null;
        try {
            while (running) {
                int s = seq.incrementAndGet();
                String payload = sensor.readData();
                String msg = makeMessage(s, payload);

                // local log
                logLocal(String.format("%d\t%d\t%s", Instant.now().toEpochMilli(), s, payload));

                // send to server
                try {
                    socket = new Socket(serverHost, serverPort);
                    out = new PrintWriter(socket.getOutputStream(), true);
                    out.println(msg);
                    out.flush();
                }
                catch (Exception sendEx) {
                    System.err.println("[SensorRunner] failed to send: " + sendEx.getMessage());
                }
                finally {
                    try {
                        if (out != null)
                            out.close();
                    }
                    catch(Exception ignored){

                    }
                    try{
                        if (socket != null)
                            socket.close();
                    }
                    catch(Exception ignored) {

                    }
                }

                try {
                    Thread.sleep(intervalMs);
                }
                catch (InterruptedException ie) {
                    break;
                }
            }
        }
        catch (Exception e) {
            e.printStackTrace();
        }
        finally {
            System.out.println("[SensorRunner] stopped: " + sensorName);
        }
    }
}
