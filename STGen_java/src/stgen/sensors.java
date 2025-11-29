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








//Network Traffic Sensor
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
}








//Authentication / ID Sensor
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
