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
 * Implements burst attacks, quiet periods, and temporal clustering
 */
class NetworkTrafficSensor implements sensors {
    private Random rand = new Random();

    // Attack state management
    private AttackState attackState = AttackState.QUIET;
    private int stateCounter = 0;
    private int stateDuration = 0;
    private String currentAttackType = "NONE";
    private String attackSourceIp = "";

    enum AttackState {
        QUIET,              // Normal traffic (20-50 events)
        ATTACK_BUILDUP,     // Gradual increase (5-10 events)
        ATTACK_PEAK,        // Full attack (10-40 events)
        ATTACK_COOLDOWN     // Gradual decrease (5-10 events)
    }

    @Override
    public String readData() {
        // State machine for realistic attack patterns
        if (stateCounter >= stateDuration) {
            transitionState();
        }

        String anomaly = getCurrentAnomaly();
        stateCounter++;

        // Generate realistic data based on current state
        int packetCount, uploadKbps, downloadKbps, packetLossPct, latencyMs;
        String remoteIp, protocol;
        int port;

        if (anomaly.equals("NONE")) {
            // NORMAL - Based on CIC-IDS2017, CICIOT2023
            packetCount = 2 + rand.nextInt(298);
            uploadKbps = 10 + rand.nextInt(490);
            downloadKbps = 50 + rand.nextInt(1950);
            packetLossPct = rand.nextInt(3);
            latencyMs = 5 + rand.nextInt(95);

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
            // Apply intensity modifier based on state
            double intensityModifier = getIntensityModifier();

            switch (anomaly) {
                case "DDOS":
                    // Scale attack intensity based on phase
                    int basePackets = 1000 + rand.nextInt(99000);
                    packetCount = (int)(basePackets * intensityModifier);
                    uploadKbps = (int)((5000 + rand.nextInt(45000)) * intensityModifier);
                    downloadKbps = (int)((8000 + rand.nextInt(72000)) * intensityModifier);
                    packetLossPct = (int)((15 + rand.nextInt(45)) * intensityModifier);
                    latencyMs = (int)((200 + rand.nextInt(4800)) * intensityModifier);

                    // Keep same attacker IP during burst
                    if (attackSourceIp.isEmpty()) {
                        attackSourceIp = (rand.nextInt(223) + 1) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256);
                    }
                    remoteIp = attackSourceIp;

                    protocol = rand.nextBoolean() ? "UDP" : "TCP-SYN";
                    int[] ddosPorts = {80, 443, 53, 8080, 3389};
                    port = ddosPorts[rand.nextInt(ddosPorts.length)];
                    break;

                case "MITM":
                    packetCount = (int)((50 + rand.nextInt(450)) * intensityModifier);
                    uploadKbps = (int)((100 + rand.nextInt(900)) * intensityModifier);
                    downloadKbps = (int)((200 + rand.nextInt(1800)) * intensityModifier);
                    packetLossPct = (int)((3 + rand.nextInt(7)) * Math.min(intensityModifier, 1.5));
                    latencyMs = (int)((100 + rand.nextInt(400)) * intensityModifier);

                    if (attackSourceIp.isEmpty()) {
                        attackSourceIp = "203.0.113." + rand.nextInt(256);
                    }
                    remoteIp = attackSourceIp;

                    protocol = "TCP";
                    int[] mitmPorts = {443, 8443, 3128, 8080};
                    port = mitmPorts[rand.nextInt(mitmPorts.length)];
                    break;

                case "EXFIL":
                    packetCount = (int)((100 + rand.nextInt(4900)) * intensityModifier);
                    uploadKbps = (int)((2000 + rand.nextInt(18000)) * intensityModifier);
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
                // Transition: QUIET → ATTACK_BUILDUP (10% chance) or stay QUIET
                if (rand.nextInt(100) < 10) {
                    attackState = AttackState.ATTACK_BUILDUP;
                    stateDuration = 5 + rand.nextInt(5); // 5-10 events
                    currentAttackType = pickAttackType();
                    attackSourceIp = ""; // Reset for new attack
                    System.out.println("[NetworkTraffic] ATTACK STARTING: " + currentAttackType);
                } else {
                    attackState = AttackState.QUIET;
                    stateDuration = 20 + rand.nextInt(30); // 20-50 normal events
                    currentAttackType = "NONE";
                }
                break;

            case ATTACK_BUILDUP:
                // Transition: BUILDUP → PEAK
                attackState = AttackState.ATTACK_PEAK;
                stateDuration = 10 + rand.nextInt(30); // 10-40 events
                System.out.println("[NetworkTraffic] ATTACK PEAK: " + currentAttackType + " (" + stateDuration + " events)");
                break;

            case ATTACK_PEAK:
                // Transition: PEAK → COOLDOWN
                attackState = AttackState.ATTACK_COOLDOWN;
                stateDuration = 5 + rand.nextInt(5); // 5-10 events
                System.out.println("[NetworkTraffic] ATTACK COOLDOWN: " + currentAttackType);
                break;

            case ATTACK_COOLDOWN:
                // Transition: COOLDOWN → QUIET
                attackState = AttackState.QUIET;
                stateDuration = 20 + rand.nextInt(30);
                currentAttackType = "NONE";
                attackSourceIp = "";
                System.out.println("[NetworkTraffic] ATTACK ENDED - Returning to normal");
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
        switch (attackState) {
            case ATTACK_BUILDUP:
                // Gradual increase: 0.3 → 0.8
                return 0.3 + (stateCounter / (double)stateDuration) * 0.5;
            case ATTACK_PEAK:
                // Full intensity: 0.8 → 1.0
                return 0.8 + (rand.nextDouble() * 0.2);
            case ATTACK_COOLDOWN:
                // Gradual decrease: 0.8 → 0.3
                return 0.8 - (stateCounter / (double)stateDuration) * 0.5;
            default:
                return 1.0;
        }
    }

    private String pickAttackType() {
        int x = rand.nextInt(100);
        if (x < 50) return "DDOS";
        if (x < 75) return "MITM";
        return "EXFIL";
    }
}







/**
 * Authentication Sensor with Realistic Attack Patterns
 * Implements reconnaissance, brute force bursts, and temporal clustering
 */
class AuthenticationSensor implements sensors {
    private Random rand = new Random();
    private String[] normalUsers = {"admin", "guest", "analyst", "operator", "developer", "system"};
    private String[] adminTargets = {"admin", "root", "administrator", "sysadmin"};

    // Attack scenario management
    private ScenarioType currentScenario = ScenarioType.QUIET_PERIOD;
    private int scenarioStep = 0;
    private int scenarioDuration = 0;
    private String attackerIp = "";
    private String targetUser = "";
    private int bruteForceAttempts = 0;

    enum ScenarioType {
        QUIET_PERIOD,       // Normal traffic (20-50 events)
        RECONNAISSANCE,     // Probe/Spoof (3-8 events)
        BRUTE_FORCE,        // Sustained attack (15-50 events)
        REPLAY_ATTACK,      // Token replay (5-15 events)
        POST_ATTACK_QUIET   // After attack cooldown (10-20 events)
    }

    @Override
    public String readData() {
        // Check if scenario complete
        if (scenarioStep >= scenarioDuration) {
            transitionScenario();
        }

        String anomaly = getCurrentAnomaly();
        scenarioStep++;

        // Generate data based on scenario
        String user, method, sourceIp;
        boolean success;
        int attemptCount;
        long sessionDuration;

        if (anomaly.equals("NONE")) {
            // NORMAL - Based on LANL, enterprise patterns
            user = normalUsers[rand.nextInt(normalUsers.length)];

            int methodRoll = rand.nextInt(100);
            if (methodRoll < 40) method = "TOKEN";
            else if (methodRoll < 75) method = "PASSWORD";
            else if (methodRoll < 90) method = "MFA";
            else method = "CERTIFICATE";

            sourceIp = "192.168.1." + (rand.nextInt(240) + 10);
            success = rand.nextInt(100) < 90;
            attemptCount = success ? (1 + rand.nextInt(2)) : (1 + rand.nextInt(3));
            sessionDuration = success ? (300 + rand.nextInt(6900)) : 0;

        } else {
            switch (anomaly) {
                case "SPOOF":
                    // Reconnaissance phase
                    String[] spoofedNames = {"admim", "adrnin", "administrat0r", "r00t",
                            "supp0rt", "sysop", "guest123"};
                    user = spoofedNames[rand.nextInt(spoofedNames.length)];
                    method = rand.nextInt(10) < 7 ? "PASSWORD" : "STOLEN_TOKEN";

                    // Keep same attacker IP during scenario
                    if (attackerIp.isEmpty()) {
                        String[] spoofIps = {
                                "185.220.101." + rand.nextInt(256),
                                "103.253." + rand.nextInt(256) + "." + rand.nextInt(256),
                                "45.142." + rand.nextInt(256) + "." + rand.nextInt(256)
                        };
                        attackerIp = spoofIps[rand.nextInt(spoofIps.length)];
                    }
                    sourceIp = attackerIp;

                    success = rand.nextInt(100) < 20; // 20% success during recon
                    attemptCount = 1 + rand.nextInt(3);
                    sessionDuration = success ? (10 + rand.nextInt(590)) : 0;
                    break;

                case "BRUTE":
                    // Sustained brute force attack
                    if (targetUser.isEmpty()) {
                        targetUser = adminTargets[rand.nextInt(adminTargets.length)];
                    }
                    user = targetUser;
                    method = rand.nextInt(10) < 9 ? "PASSWORD" : "SSH_KEY";

                    // Same attacker IP throughout burst
                    if (attackerIp.isEmpty()) {
                        attackerIp = (rand.nextInt(223) + 1) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256);
                    }
                    sourceIp = attackerIp;

                    // Incremental attempts counter (realistic brute force)
                    bruteForceAttempts += (10 + rand.nextInt(50));
                    attemptCount = bruteForceAttempts;

                    // 95% fail, but 5% chance of eventual success
                    if (scenarioStep >= scenarioDuration - 2 && rand.nextInt(100) < 5) {
                        success = true;
                        sessionDuration = 10 + rand.nextInt(290);
                    } else {
                        success = false;
                        sessionDuration = 0;
                    }
                    break;

                case "REPLAY":
                    // Token replay attack
                    user = normalUsers[rand.nextInt(normalUsers.length)];
                    String[] replayMethods = {"OLD_TOKEN", "STOLEN_SESSION", "COOKIE_REPLAY"};
                    method = replayMethods[rand.nextInt(replayMethods.length)];

                    // Different IP from original login
                    if (attackerIp.isEmpty()) {
                        attackerIp = (rand.nextInt(223) + 1) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256) + "." +
                                rand.nextInt(256);
                    }
                    sourceIp = attackerIp;

                    success = rand.nextInt(100) < 60; // 60% success if token valid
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
                // Transition: QUIET → RECONNAISSANCE (15%) or stay QUIET
                if (rand.nextInt(100) < 15) {
                    currentScenario = ScenarioType.RECONNAISSANCE;
                    scenarioDuration = 3 + rand.nextInt(5); // 3-8 recon attempts
                    attackerIp = "";
                    targetUser = "";
                    bruteForceAttempts = 0;
                    System.out.println("[AuthSensor] RECONNAISSANCE STARTING (" + scenarioDuration + " probes)");
                } else {
                    currentScenario = ScenarioType.QUIET_PERIOD;
                    scenarioDuration = 20 + rand.nextInt(30); // 20-50 normal
                }
                break;

            case RECONNAISSANCE:
                // Transition: RECON → BRUTE_FORCE (70%) or REPLAY (30%)
                if (rand.nextInt(100) < 70) {
                    currentScenario = ScenarioType.BRUTE_FORCE;
                    scenarioDuration = 15 + rand.nextInt(35); // 15-50 brute attempts
                    System.out.println("[AuthSensor] BRUTE FORCE ATTACK (" + scenarioDuration + " attempts)");
                } else {
                    currentScenario = ScenarioType.REPLAY_ATTACK;
                    scenarioDuration = 5 + rand.nextInt(10); // 5-15 replay attempts
                    System.out.println("[AuthSensor] REPLAY ATTACK (" + scenarioDuration + " attempts)");
                }
                break;

            case BRUTE_FORCE:
            case REPLAY_ATTACK:
                // Transition: ATTACK → POST_ATTACK_QUIET
                currentScenario = ScenarioType.POST_ATTACK_QUIET;
                scenarioDuration = 10 + rand.nextInt(10); // 10-20 quiet
                attackerIp = "";
                targetUser = "";
                bruteForceAttempts = 0;
                System.out.println("[AuthSensor] ATTACK ENDED - Cooldown period");
                break;

            case POST_ATTACK_QUIET:
                // Transition: POST_ATTACK → QUIET
                currentScenario = ScenarioType.QUIET_PERIOD;
                scenarioDuration = 20 + rand.nextInt(30);
                System.out.println("[AuthSensor] Returning to normal operation");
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






/**
 * Burst-Aware SensorRunner
 * Adjusts polling rate based on attack detection
 */
class SensorRunner implements Runnable {
    private final String sensorName;
    private final sensors sensor;
    private final String serverHost;
    private final int serverPort;
    private final int baseIntervalMs;
    private volatile boolean running = true;
    private final AtomicInteger seq;
    private final Random rand = new Random();

    // Burst detection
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
        return !payload.contains("anomaly=NONE");
    }

    @Override
    public void run() {
        System.out.println("[SensorRunner] started: " + sensorName);

        while (running) {
            try {
                int s = seq.incrementAndGet();
                String payload = sensor.readData();
                String msg = makeMessage(s, payload);

                // Detect burst patterns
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

                // Log locally
                logLocal(String.format("%d\t%d\t%s", Instant.now().toEpochMilli(), s, payload));

                // Send to server
                try (Socket socket = new Socket(serverHost, serverPort);
                     PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    out.println(msg);
                } catch (Exception sendEx) {
                    System.err.println("[SensorRunner] Failed to send: " + sendEx.getMessage());
                }

                // Adaptive sleep timing
                int sleepTime;
                if (inBurstMode) {
                    // Burst mode: very fast (50-150ms) - 7-20 events/sec
                    sleepTime = 50 + rand.nextInt(100);
                } else if (isAttack(payload)) {
                    // Single attack: medium speed (200-400ms)
                    sleepTime = 200 + rand.nextInt(200);
                } else {
                    // Normal: base speed with variation
                    sleepTime = baseIntervalMs + rand.nextInt(200) - 100;
                }

                Thread.sleep(sleepTime);

            } catch (InterruptedException ie) {
                break;
            } catch (Exception e) {
                System.err.println("[SensorRunner] Error: " + e.getMessage());
            }
        }

        System.out.println("[SensorRunner] stopped: " + sensorName);
    }
}