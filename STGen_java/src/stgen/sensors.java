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






/*
// Network Traffic Sensor with network-specific anomalies
class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    @Override
    public String readData(){
        String anomaly = pickAnomaly();
        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port = 8080;

        if (anomaly.equals("NONE")){
            packetCount = rand.nextInt(150) + 50;
            uploadKbps = rand.nextInt(51) + 50;
            downloadKbps = rand.nextInt(151) + 100;
            packetLossPct = rand.nextInt(3);
            latencyMs = rand.nextInt(60) + 40;
            remoteIp = "192.168.0.10";
            protocol = rand.nextBoolean() ? "MQTT" : "HTTP";
        }
        else{
            switch (anomaly){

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

        return String.format("anomaly=%s;\tpkt=%d;\tup=%d;\tdown=%d;\tloss=%d;\tlat=%d;\tip=%s;\tproto=%s;\tport=%d",
                anomaly,packetCount,uploadKbps,downloadKbps,packetLossPct,latencyMs,remoteIp,protocol,port
        );

    }

    private String pickAnomaly(){
        int x = rand.nextInt(100) + 1;
        if (x <= 50) return "NONE";
        if (x <= 67) return "DDOS";
        if (x <= 84) return "MITM";
        return "EXFIL";
    }
}
*/


class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    @Override
    public String readData() {
        String anomaly = pickAnomaly();
        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port;

        if (anomaly.equals("NONE")) {
            // NORMAL - Based on CIC-IDS2017, CICIOT2023
            packetCount = 2 + rand.nextInt(298);           // 2-300
            uploadKbps = 10 + rand.nextInt(490);           // 10-500
            downloadKbps = 50 + rand.nextInt(1950);        // 50-2000 (higher than upload)
            packetLossPct = rand.nextInt(3);               // 0-2%
            latencyMs = 5 + rand.nextInt(95);              // 5-100ms

            // Realistic local/public IPs
            remoteIp = rand.nextBoolean() ?
                    "192.168." + rand.nextInt(256) + "." + rand.nextInt(256) :
                    "8.8.8.8"; // Google DNS as example public IP

            // Protocol distribution: TCP 60%, UDP 35%, ICMP 5%
            int protoRoll = rand.nextInt(100);
            if (protoRoll < 60) {
                protocol = "TCP";
                int[] commonPorts = {80, 443, 8080, 22, 21, 25, 110};
                port = commonPorts[rand.nextInt(commonPorts.length)];
            } else if (protoRoll < 95) {
                protocol = "UDP";
                int[] udpPorts = {53, 123, 1883, 5683, 161};
                port = udpPorts[rand.nextInt(udpPorts.length)];
            } else {
                protocol = "ICMP";
                port = 0;
            }
        } else {
            switch (anomaly) {
                case "DDOS":
                    // Based on CAIDA DDoS 2007, CIC-IDS2017 DDoS
                    packetCount = 1000 + rand.nextInt(99000);      // 1k-100k
                    uploadKbps = 5000 + rand.nextInt(45000);       // 5-50 Mbps
                    downloadKbps = 8000 + rand.nextInt(72000);     // 8-80 Mbps
                    packetLossPct = 15 + rand.nextInt(45);         // 15-60%
                    latencyMs = 200 + rand.nextInt(4800);          // 200-5000ms

                    // Botnet IPs - random public ranges
                    remoteIp = (rand.nextInt(223) + 1) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256);

                    // DDoS typically UDP or SYN flood
                    protocol = rand.nextBoolean() ? "UDP" : "TCP-SYN";
                    int[] ddosPorts = {80, 443, 53, 8080, 3389};
                    port = ddosPorts[rand.nextInt(ddosPorts.length)];
                    break;

                case "MITM":
                    // Based on UNSW-NB15 Analysis, CIC-IDS2017 Infiltration
                    packetCount = 50 + rand.nextInt(450);          // 50-500
                    uploadKbps = 100 + rand.nextInt(900);          // 100-1000
                    downloadKbps = 200 + rand.nextInt(1800);       // 200-2000
                    packetLossPct = 3 + rand.nextInt(7);           // 3-10%
                    latencyMs = 100 + rand.nextInt(400);           // 100-500ms

                    // Suspicious IPs (foreign, proxy, test ranges)
                    remoteIp = "203.0.113." + rand.nextInt(256);   // TEST-NET-3 range

                    protocol = "TCP";
                    int[] mitmPorts = {443, 8443, 3128, 8080};
                    port = mitmPorts[rand.nextInt(mitmPorts.length)];
                    break;

                case "EXFIL":
                    // Based on UNSW-NB15 Backdoor, Bot-IoT Theft
                    packetCount = 100 + rand.nextInt(4900);        // 100-5000
                    uploadKbps = 2000 + rand.nextInt(18000);       // 2-20 Mbps UNUSUAL!
                    downloadKbps = 50 + rand.nextInt(450);         // 50-500 (LOW!)
                    packetLossPct = rand.nextInt(3);               // 0-3% (reliable)
                    latencyMs = 20 + rand.nextInt(130);            // 20-150ms

                    // Cloud/VPN IPs
                    String[] exfilIps = {
                            "54.239.28.85",      // AWS
                            "13.107.42.14",      // Azure
                            "172.217.14.206",    // GCP
                            "185.220.101.1"      // Tor exit
                    };
                    remoteIp = exfilIps[rand.nextInt(exfilIps.length)];

                    protocol = rand.nextInt(100) < 80 ? "HTTPS" : "SSH";
                    int[] exfilPorts = {443, 8443, 22, 21, 3389};
                    port = exfilPorts[rand.nextInt(exfilPorts.length)];
                    break;

                default:
                    // Fallback to normal
                    packetCount = 50 + rand.nextInt(150);
                    uploadKbps = 50 + rand.nextInt(150);
                    downloadKbps = 100 + rand.nextInt(400);
                    packetLossPct = rand.nextInt(2);
                    latencyMs = 20 + rand.nextInt(80);
                    remoteIp = "192.168.0.1";
                    protocol = "TCP";
                    port = 80;
            }
        }

        return String.format(
                "anomaly=%s;pkt=%d;up=%d;down=%d;loss=%d;lat=%d;ip=%s;proto=%s;port=%d",
                anomaly, packetCount, uploadKbps, downloadKbps, packetLossPct,
                latencyMs, remoteIp, protocol, port
        );
    }

    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;
        if (x <= 50) return "NONE";      // 50% normal
        if (x <= 67) return "DDOS";      // 17% DDoS
        if (x <= 84) return "MITM";      // 17% MITM
        return "EXFIL";                  // 16% Exfiltration
    }
}







/*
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

        return String.format("anomaly=%s;\tuser=%s;\tsuccess=%b;\tmethod=%s;\tsrc=%s;\tattempts=%d;\tsession=%ds",
                anomaly,user,success,method,sourceIp,attemptCount,sessionDuration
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
*/


class AuthenticationSensor implements sensors {
    private Random rand = new Random();
    private String[] normalUsers = {"admin", "guest", "analyst", "operator", "developer", "system"};
    private String[] adminTargets = {"admin", "root", "administrator", "sysadmin"};

    @Override
    public String readData() {
        String anomaly = pickAnomaly();
        String user, method, sourceIp;
        boolean success;
        int attemptCount;
        long sessionDuration;

        if (anomaly.equals("NONE")) {
            // NORMAL - Based on LANL, enterprise patterns
            user = normalUsers[rand.nextInt(normalUsers.length)];

            // Method distribution: TOKEN 40%, PASSWORD 35%, MFA 15%, CERT 10%
            int methodRoll = rand.nextInt(100);
            if (methodRoll < 40) method = "TOKEN";
            else if (methodRoll < 75) method = "PASSWORD";
            else if (methodRoll < 90) method = "MFA";
            else method = "CERTIFICATE";

            sourceIp = "192.168.1." + (rand.nextInt(240) + 10);    // Corporate range

            // 85-95% success rate
            success = rand.nextInt(100) < 90;

            attemptCount = success ? (1 + rand.nextInt(2)) : (1 + rand.nextInt(3));  // 1-2 if success, 1-3 if fail

            // Session: 5 minutes - 2 hours
            sessionDuration = success ? (300 + rand.nextInt(6900)) : 0;

        } else {
            switch (anomaly) {
                case "BRUTE":
                    // Based on SSH Attack Dataset, Hydra patterns
                    user = adminTargets[rand.nextInt(adminTargets.length)];
                    method = rand.nextInt(10) < 9 ? "PASSWORD" : "SSH_KEY";

                    // Random public IPs (attackers)
                    sourceIp = (rand.nextInt(223) + 1) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256);

                    // 95% fail, 5% eventual success
                    success = rand.nextInt(100) < 5;

                    // 50-10,000 attempts (realistic brute force)
                    attemptCount = 50 + rand.nextInt(9950);

                    sessionDuration = success ? (10 + rand.nextInt(290)) : 0;
                    break;

                case "SPOOF":
                    // Typosquatting and fake accounts
                    String[] spoofedNames = {"admim", "adrnin", "administrat0r", "r00t",
                            "supp0rt", "sysop", "guest123"};
                    user = spoofedNames[rand.nextInt(spoofedNames.length)];

                    method = rand.nextInt(10) < 7 ? "PASSWORD" : "STOLEN_TOKEN";

                    // Foreign IPs, VPN, Tor
                    String[] spoofIps = {
                            "185.220.101." + rand.nextInt(256),    // Tor
                            "103.253." + rand.nextInt(256) + "." + rand.nextInt(256),  // VPN
                            "45.142." + rand.nextInt(256) + "." + rand.nextInt(256)    // Suspicious
                    };
                    sourceIp = spoofIps[rand.nextInt(spoofIps.length)];

                    // 70% fail, 30% success if weak security
                    success = rand.nextInt(100) < 30;

                    // Low attempt count (stealthy)
                    attemptCount = 1 + rand.nextInt(9);  // 1-10

                    sessionDuration = success ? (10 + rand.nextInt(590)) : 0;
                    break;

                case "REPLAY":
                    // Stolen session/token reuse
                    user = normalUsers[rand.nextInt(normalUsers.length)];

                    String[] replayMethods = {"OLD_TOKEN", "STOLEN_SESSION", "COOKIE_REPLAY"};
                    method = replayMethods[rand.nextInt(replayMethods.length)];

                    // Different IP from original login
                    sourceIp = (rand.nextInt(223) + 1) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256) + "." +
                            rand.nextInt(256);

                    // 60% success (if token not expired), 40% fail
                    success = rand.nextInt(100) < 60;

                    attemptCount = 1 + rand.nextInt(2);  // 1-3 attempts

                    // -1 indicates invalid session, or short duration
                    sessionDuration = success ? (rand.nextInt(300)) : -1;
                    break;

                default:
                    // Fallback normal
                    user = "guest";
                    method = "PASSWORD";
                    sourceIp = "192.168.1.100";
                    success = true;
                    attemptCount = 1;
                    sessionDuration = 600;
            }
        }

        return String.format(
                "anomaly=%s;user=%s;success=%b;method=%s;src=%s;attempts=%d;session=%ds",
                anomaly, user, success, method, sourceIp, attemptCount, sessionDuration
        );
    }

    private String pickAnomaly() {
        int x = rand.nextInt(100) + 1;
        if (x <= 50) return "NONE";      // 50% normal
        if (x <= 67) return "BRUTE";     // 17% brute force
        if (x <= 84) return "SPOOF";     // 17% spoofing
        return "REPLAY";                 // 16% replay
    }
}









// SensorRunner
class SensorRunner implements Runnable{
    private final String sensorName;
    private final sensors sensor;
    private final String serverHost;
    private final int serverPort;
    private final int intervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq;

    public SensorRunner(String sensorName, sensors sensor, String serverHost, int serverPort, int intervalMs){
        this.sensorName = sensorName;
        this.sensor = sensor;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.intervalMs = intervalMs;

        // Initialize sequence from last logged value
        this.seq = new AtomicInteger(getLastSequenceNumber());
    }

    public void stop(){
        running = false;
    }

    /**
     * Reads the last sequence number from the log file
     * Returns 0 if file doesn't exist or is empty
     */
    private int getLastSequenceNumber(){
        File logFile = new File("sensor_log", sensorName + ".log");

        if (!logFile.exists() || logFile.length() == 0){
            return 0;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))){
            String lastLine = null;
            String currentLine;

            while((currentLine = reader.readLine())!= null) {
                if (!currentLine.trim().isEmpty()) {
                    lastLine = currentLine;
                }
            }

            if (lastLine != null){
                // Parse: timestamp\tseq\tpayload
                String[] parts = lastLine.split("\t", 3);
                if (parts.length >= 2) {
                    int lastSeq = Integer.parseInt(parts[1].trim());
                    System.out.println("[SensorRunner] " + sensorName + " resuming from seq=" + lastSeq);
                    return lastSeq;
                }
            }
        }
        catch (Exception e){
            System.err.println("[SensorRunner] Could not read last seq for " + sensorName + ": " + e.getMessage());
        }

        return 0;
    }

    private void logLocal(String line){
        File dir = new File("sensor_log");
        if (!dir.exists()){
            dir.mkdirs();
        }

        try(FileWriter fw = new FileWriter(new File(dir, sensorName + ".log"), true)){
            fw.write(line + System.lineSeparator());
        }
        catch (Exception e){
            System.err.println("[SensorRunner] Log error: " + e.getMessage());
        }
    }

    private String makeMessage(int seqNo, String payload){
        long ts = Instant.now().toEpochMilli();
        return String.format("SENSOR,%s,%d,%d,%s", sensorName, seqNo, ts, payload);
    }

    @Override
    public void run(){
        System.out.println("[SensorRunner] started: " + sensorName);

        while (running){
            try{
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
            }
            catch (InterruptedException ie){
                break;
            }
            catch (Exception e){
                System.err.println("[SensorRunner] Error: " + e.getMessage());
            }
        }
        System.out.println("[SensorRunner] stopped: " + sensorName);
    }
}