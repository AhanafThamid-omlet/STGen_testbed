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

/**
 * Network Traffic Sensor with Realistic Attack Patterns
 * HIGH ATTACK FREQUENCY VERSION FOR TESTING
 */
class NetworkTrafficSensor implements sensors {
    private final Random rand = new Random();

    // Attack state management
    private AttackState attackState = AttackState.QUIET;
    private int stateCounter = 0;
    private int stateDuration = 0;
    private String currentAttackType = "NONE";
    private String attackSourceIp = "";

    enum AttackState {
        QUIET,              // Normal traffic (5-10 events)
        ATTACK_BUILDUP,     // Gradual increase (3-5 events)
        ATTACK_PEAK,        // Full attack (8-15 events)
        ATTACK_COOLDOWN     // Gradual decrease (3-5 events)
    }

    NetworkTrafficSensor() {
        // Start with short quiet period
        this.attackState = AttackState.QUIET;
        this.stateDuration = 3 + rand.nextInt(5);  // 3-8 events only
        this.stateCounter = 0;
        System.out.println("[NetworkTraffic] Initialized - First attack in " + stateDuration + " events");
    }

    @Override
    public synchronized String readData() {
        // Advance state if needed
        if (stateCounter >= stateDuration) {
            transitionState();
        }

        String anomaly = getCurrentAnomaly();
        stateCounter++;

        // Generate realistic data based on current state
        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port;

        if ("NONE".equals(anomaly)) {
            // NORMAL
            packetCount = 20 + rand.nextInt(31);
            uploadKbps = 10 + rand.nextInt(91);
            downloadKbps = 50 + rand.nextInt(451);
            packetLossPct = rand.nextInt(2);
            latencyMs = 5 + rand.nextInt(46);

            remoteIp = rand.nextBoolean() ?
                    "192.168." + rand.nextInt(256) + "." + rand.nextInt(256) :
                    "8.8.8.8";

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
            // ATTACK - Apply intensity modifier
            double intensityModifier = getIntensityModifier();

            switch (anomaly) {
                case "DDOS":
                    int basePackets = 1000 + rand.nextInt(9000);
                    packetCount = (int) Math.min(basePackets * intensityModifier, 20000);
                    uploadKbps = (int) Math.min((5000 + rand.nextInt(15000)) * intensityModifier, 50000);
                    downloadKbps = (int) Math.min((8000 + rand.nextInt(22000)) * intensityModifier, 60000);
                    packetLossPct = (int) Math.min((15 + rand.nextInt(45)) * intensityModifier, 90);
                    latencyMs = (int) Math.min((200 + rand.nextInt(1800)) * intensityModifier, 2500);

                    if (attackSourceIp.isEmpty()) {
                        attackSourceIp = (rand.nextInt(223) + 1) + "." + rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." + rand.nextInt(256);
                    }
                    remoteIp = attackSourceIp;

                    protocol = rand.nextBoolean() ? "UDP" : "TCP-SYN";
                    int[] ddosPorts = {80, 443, 53, 8080, 3389};
                    port = ddosPorts[rand.nextInt(ddosPorts.length)];
                    break;

                case "MITM":
                    packetCount = (int) Math.min((50 + rand.nextInt(450)) * intensityModifier, 2000);
                    uploadKbps = (int) Math.min((100 + rand.nextInt(900)) * intensityModifier, 5000);
                    downloadKbps = (int) Math.min((200 + rand.nextInt(1800)) * intensityModifier, 8000);
                    packetLossPct = (int) Math.min((3 + rand.nextInt(7)) * Math.min(intensityModifier, 1.5), 20);
                    latencyMs = (int) Math.min((100 + rand.nextInt(400)) * intensityModifier, 1500);

                    if (attackSourceIp.isEmpty()) {
                        attackSourceIp = "203.0.113." + rand.nextInt(256);
                    }
                    remoteIp = attackSourceIp;

                    protocol = "TCP";
                    int[] mitmPorts = {443, 8443, 3128, 8080};
                    port = mitmPorts[rand.nextInt(mitmPorts.length)];
                    break;

                case "EXFIL":
                    packetCount = (int) Math.min((100 + rand.nextInt(4900)) * intensityModifier, 10000);
                    uploadKbps = (int) Math.min((2000 + rand.nextInt(18000)) * intensityModifier, 30000);
                    downloadKbps = 50 + rand.nextInt(450);
                    packetLossPct = rand.nextInt(3);
                    latencyMs = 20 + rand.nextInt(130);

                    if (attackSourceIp.isEmpty()) {
                        String[] exfilIps = {"54.239.28.85", "13.107.42.14", "172.217.14.206", "185.220.101.1"};
                        attackSourceIp = exfilIps[rand.nextInt(exfilIps.length)];
                    }
                    remoteIp = attackSourceIp;

                    protocol = rand.nextInt(100) < 80 ? "HTTPS" : "SSH";
                    int[] exfilPorts = {443, 8443, 22, 21, 3389};
                    port = exfilPorts[rand.nextInt(exfilPorts.length)];
                    break;

                default:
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

    private void transitionState() {
        stateCounter = 0;

        switch (attackState) {
            case QUIET:
                // HIGH ATTACK PROBABILITY: 60% chance!
                if (rand.nextInt(100) < 60) {
                    attackState = AttackState.ATTACK_BUILDUP;
                    stateDuration = 3 + rand.nextInt(3); // 3-5 events
                    currentAttackType = pickAttackType();
                    attackSourceIp = "";
                    System.out.println("[NetworkTraffic] 🔴 ATTACK STARTING: " + currentAttackType);
                } else {
                    attackState = AttackState.QUIET;
                    stateDuration = 5 + rand.nextInt(6); // 5-10 normal events
                    currentAttackType = "NONE";
                    attackSourceIp = "";
                }
                break;

            case ATTACK_BUILDUP:
                attackState = AttackState.ATTACK_PEAK;
                stateDuration = 8 + rand.nextInt(8); // 8-15 events
                System.out.println("[NetworkTraffic] 🔴🔴 ATTACK PEAK: " + currentAttackType + " (" + stateDuration + " events)");
                break;

            case ATTACK_PEAK:
                attackState = AttackState.ATTACK_COOLDOWN;
                stateDuration = 3 + rand.nextInt(3); // 3-5 events
                System.out.println("[NetworkTraffic] 🟡 ATTACK COOLDOWN: " + currentAttackType);
                break;

            case ATTACK_COOLDOWN:
                attackState = AttackState.QUIET;
                stateDuration = 5 + rand.nextInt(6); // 5-10 events
                currentAttackType = "NONE";
                attackSourceIp = "";
                System.out.println("[NetworkTraffic] ✅ ATTACK ENDED - Returning to normal");
                break;
        }
    }

    private String getCurrentAnomaly() {
        switch (attackState) {
            case QUIET:
                return "NONE";
            case ATTACK_BUILDUP:
            case ATTACK_PEAK:
            case ATTACK_COOLDOWN:
                return currentAttackType;
            default:
                return "NONE";
        }
    }

    private double getIntensityModifier() {
        if (stateDuration <= 0) return 1.0;
        switch (attackState) {
            case ATTACK_BUILDUP:
                return 0.3 + (stateCounter / (double) stateDuration) * 0.5;
            case ATTACK_PEAK:
                return 0.9 + (rand.nextDouble() * 0.1);
            case ATTACK_COOLDOWN:
                return 0.8 - (stateCounter / (double) stateDuration) * 0.5;
            default:
                return 1.0;
        }
    }

    private String pickAttackType() {
        int x = rand.nextInt(100);
        if (x < 50) return "DDOS";
        if (x < 80) return "MITM";
        return "EXFIL";
    }
}

/**
 * Authentication Sensor with Realistic Attack Patterns
 * HIGH ATTACK FREQUENCY VERSION FOR TESTING
 */
class AuthenticationSensor implements sensors {
    private final Random rand = new Random();
    private final String[] normalUsers = {"admin", "guest", "analyst", "operator", "developer", "system"};
    private final String[] adminTargets = {"admin", "root", "administrator", "sysadmin"};

    private ScenarioType currentScenario = ScenarioType.QUIET_PERIOD;
    private int scenarioStep = 0;
    private int scenarioDuration = 0;
    private String attackerIp = "";
    private String targetUser = "";
    private int bruteForceAttempts = 0;

    enum ScenarioType {
        QUIET_PERIOD,
        RECONNAISSANCE,
        BRUTE_FORCE,
        REPLAY_ATTACK,
        POST_ATTACK_QUIET
    }

    AuthenticationSensor() {
        this.currentScenario = ScenarioType.QUIET_PERIOD;
        this.scenarioDuration = 3 + rand.nextInt(5); // 3-8 events only
        this.scenarioStep = 0;
        System.out.println("[AuthSensor] Initialized - First attack in " + scenarioDuration + " events");
    }

    @Override
    public synchronized String readData() {
        if (scenarioStep >= scenarioDuration) {
            transitionScenario();
        }

        String anomaly = getCurrentAnomaly();
        scenarioStep++;

        String user, method, sourceIp;
        boolean success;
        int attemptCount;
        long sessionDuration;

        if ("NONE".equals(anomaly)) {
            user = normalUsers[rand.nextInt(normalUsers.length)];

            int methodRoll = rand.nextInt(100);
            if (methodRoll < 40) method = "TOKEN";
            else if (methodRoll < 75) method = "PASSWORD";
            else if (methodRoll < 90) method = "MFA";
            else method = "CERTIFICATE";

            sourceIp = "192.168.1." + (rand.nextInt(240) + 10);
            success = rand.nextInt(100) < 92;
            attemptCount = success ? (1 + rand.nextInt(2)) : (1 + rand.nextInt(3));
            sessionDuration = success ? (300 + rand.nextInt(5700)) : 0;

        } else {
            switch (anomaly) {
                case "SPOOF":
                    String[] spoofedNames = {"admim", "adrnin", "administrat0r", "r00t", "supp0rt", "sysop", "guest123"};
                    user = spoofedNames[rand.nextInt(spoofedNames.length)];
                    method = rand.nextInt(10) < 7 ? "PASSWORD" : "STOLEN_TOKEN";

                    if (attackerIp.isEmpty()) {
                        String[] spoofIps = {
                                "185.220.101." + rand.nextInt(256),
                                "103.253." + rand.nextInt(256) + "." + rand.nextInt(256),
                                "45.142." + rand.nextInt(256) + "." + rand.nextInt(256)
                        };
                        attackerIp = spoofIps[rand.nextInt(spoofIps.length)];
                    }
                    sourceIp = attackerIp;

                    success = rand.nextInt(100) < 20;
                    attemptCount = 1 + rand.nextInt(3);
                    sessionDuration = success ? (10 + rand.nextInt(590)) : 0;
                    break;

                case "BRUTE":
                    if (targetUser.isEmpty()) {
                        targetUser = adminTargets[rand.nextInt(adminTargets.length)];
                    }
                    user = targetUser;
                    method = rand.nextInt(10) < 9 ? "PASSWORD" : "SSH_KEY";

                    if (attackerIp.isEmpty()) {
                        attackerIp = (rand.nextInt(223) + 1) + "." + rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." + rand.nextInt(256);
                    }
                    sourceIp = attackerIp;

                    int increment = 5 + rand.nextInt(20);
                    bruteForceAttempts = Math.min(bruteForceAttempts + increment, 2000);
                    attemptCount = bruteForceAttempts;

                    if (scenarioStep >= scenarioDuration - 1 && rand.nextInt(100) < 5) {
                        success = true;
                        sessionDuration = 10 + rand.nextInt(290);
                    } else {
                        success = false;
                        sessionDuration = 0;
                    }
                    break;

                case "REPLAY":
                    user = normalUsers[rand.nextInt(normalUsers.length)];
                    String[] replayMethods = {"OLD_TOKEN", "STOLEN_SESSION", "COOKIE_REPLAY"};
                    method = replayMethods[rand.nextInt(replayMethods.length)];

                    if (attackerIp.isEmpty()) {
                        attackerIp = (rand.nextInt(223) + 1) + "." + rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." + rand.nextInt(256);
                    }
                    sourceIp = attackerIp;

                    success = rand.nextInt(100) < 60;
                    attemptCount = 1 + rand.nextInt(2);
                    sessionDuration = success ? rand.nextInt(300) : -1;
                    break;

                default:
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

    private void transitionScenario() {
        scenarioStep = 0;

        switch (currentScenario) {
            case QUIET_PERIOD:
                // HIGH ATTACK PROBABILITY: 60% chance!
                if (rand.nextInt(100) < 60) {
                    currentScenario = ScenarioType.RECONNAISSANCE;
                    scenarioDuration = 3 + rand.nextInt(4); // 3-6 recon attempts
                    attackerIp = "";
                    targetUser = "";
                    bruteForceAttempts = 0;
                    System.out.println("[AuthSensor] 🔍 RECONNAISSANCE STARTING (" + scenarioDuration + " probes)");
                } else {
                    currentScenario = ScenarioType.QUIET_PERIOD;
                    scenarioDuration = 5 + rand.nextInt(6); // 5-10 normal
                }
                break;

            case RECONNAISSANCE:
                if (rand.nextInt(100) < 70) {
                    currentScenario = ScenarioType.BRUTE_FORCE;
                    scenarioDuration = 10 + rand.nextInt(11); // 10-20 brute attempts
                    System.out.println("[AuthSensor] 🔴 BRUTE FORCE ATTACK (" + scenarioDuration + " attempts)");
                } else {
                    currentScenario = ScenarioType.REPLAY_ATTACK;
                    scenarioDuration = 5 + rand.nextInt(6); // 5-10 replay attempts
                    System.out.println("[AuthSensor] 🔴 REPLAY ATTACK (" + scenarioDuration + " attempts)");
                }
                break;

            case BRUTE_FORCE:
            case REPLAY_ATTACK:
                currentScenario = ScenarioType.POST_ATTACK_QUIET;
                scenarioDuration = 5 + rand.nextInt(6); // 5-10 quiet
                attackerIp = "";
                targetUser = "";
                bruteForceAttempts = 0;
                System.out.println("[AuthSensor] ✅ ATTACK ENDED - Cooldown period");
                break;

            case POST_ATTACK_QUIET:
                currentScenario = ScenarioType.QUIET_PERIOD;
                scenarioDuration = 5 + rand.nextInt(6); // 5-10 events
                System.out.println("[AuthSensor] ✅ Returning to normal operation");
                break;
        }
    }

    private String getCurrentAnomaly() {
        switch (currentScenario) {
            case QUIET_PERIOD:
            case POST_ATTACK_QUIET:
                return "NONE";
            case RECONNAISSANCE:
                return "SPOOF";
            case BRUTE_FORCE:
                return "BRUTE";
            case REPLAY_ATTACK:
                return "REPLAY";
            default:
                return "NONE";
        }
    }
}

// SensorRunner - NO CHANGES NEEDED
class SensorRunner implements Runnable {
    private final String sensorName;
    private final sensors sensor;
    private final String serverHost;
    private final int serverPort;
    private final int baseIntervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq;
    private final Random rand = new Random();

    private int consecutiveAttacks = 0;
    private boolean inBurstMode = false;

    public SensorRunner(String sensorName, sensors sensor, String serverHost,
                        int serverPort, int intervalMs) {
        this.sensorName = sensorName;
        this.sensor = sensor;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.baseIntervalMs = intervalMs;
        this.seq = new AtomicInteger(getLastSequenceNumber());
    }

    public void stop() {
        running = false;
    }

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

    private boolean isAttack(String payload) {
        return payload != null && !payload.contains("anomaly=NONE");
    }

    @Override
    public void run() {
        System.out.println("[SensorRunner] started: " + sensorName);

        while (running) {
            try {
                int s = seq.incrementAndGet();
                String payload = sensor.readData();
                String msg = makeMessage(s, payload);

                if (isAttack(payload)) {
                    consecutiveAttacks++;
                    if (consecutiveAttacks >= 3 && !inBurstMode) {
                        inBurstMode = true;
                        System.out.println("[" + sensorName + "] ⚠️  BURST MODE ACTIVATED");
                    }
                } else {
                    if (consecutiveAttacks > 0) {
                        consecutiveAttacks--;
                    }
                    if (consecutiveAttacks == 0 && inBurstMode) {
                        inBurstMode = false;
                        System.out.println("[" + sensorName + "] ✓ BURST MODE DEACTIVATED");
                    }
                }

                logLocal(String.format("%d\t%d\t%s", Instant.now().toEpochMilli(), s, payload));

                try (Socket socket = new Socket(serverHost, serverPort);
                     PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    out.println(msg);
                } catch (Exception sendEx) {
                    System.err.println("[SensorRunner] Failed to send: " + sendEx.getMessage());
                }

                int sleepTime;
                if (inBurstMode) {
                    sleepTime = 50 + rand.nextInt(100);
                } else if (isAttack(payload)) {
                    sleepTime = 200 + rand.nextInt(200);
                } else {
                    sleepTime = Math.max(50, baseIntervalMs + rand.nextInt(201) - 100);
                }

                Thread.sleep(sleepTime);

            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[SensorRunner] Error: " + e.getMessage());
            }
        }

        System.out.println("[SensorRunner] stopped: " + sensorName);
    }
}