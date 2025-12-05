package stgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Controller for STGen-style Publisher/Subscriber Architecture
 * Manages sensors (publishers), server (broker), and clients (subscribers)
 */
public class controller {
    private final String host = "localhost";
    private final int sensorPort = 5000;
    private final int clientPort = 6000;
    private final int simTimeSeconds;

    private server srv;
    private final List<Thread> sensorThreads = new ArrayList<>();
    private final List<SensorRunner> sensorRunners = new ArrayList<>();
    private final List<Thread> clientThreads = new ArrayList<>();
    private final List<user> clients = new ArrayList<>();

    public controller(int simTimeSeconds) {
        this.simTimeSeconds = simTimeSeconds;
    }

    public void startAll() {
        System.out.println("=== Starting STGen Pub/Sub System ===");

        // 1. Start the broker server
        srv = new server(sensorPort, clientPort);
        srv.start();

        // Wait for server to initialize
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        // 2. Start sensor publishers
        startSensors();

        // 3. Start subscriber clients
        startClients();

        System.out.println("[controller] All components started");
        System.out.println("[controller] Simulation will run for " + simTimeSeconds + " seconds");
    }

    /**
     * Start sensor publishers
     */
    private void startSensors() {
        System.out.println("\n--- Starting Sensors (Publishers) ---");

        // Network Traffic Sensor
        NetworkTrafficSensor netSensor = new NetworkTrafficSensor();
        SensorRunner netRunner = new SensorRunner("network_sensor_1", netSensor, host, sensorPort, 500);
        Thread t1 = new Thread(netRunner);
        sensorRunners.add(netRunner);
        sensorThreads.add(t1);
        t1.start();

        // Authentication Sensor
        AuthenticationSensor authSensor = new AuthenticationSensor();
        SensorRunner authRunner = new SensorRunner("auth_sensor_1", authSensor, host, sensorPort, 700);
        Thread t2 = new Thread(authRunner);
        sensorRunners.add(authRunner);
        sensorThreads.add(t2);
        t2.start();

        System.out.println("[controller] Started " + sensorRunners.size() + " sensors");
    }

    /**
     * Start subscriber clients (like STGen's ./STGen_Client)
     */
    private void startClients() {
        System.out.println("\n--- Starting Clients (Subscribers) ---");

        // Wait a bit for sensors to start publishing
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        // Client 1: Subscribes to all sensors
        List<String> client1Topics = Arrays.asList(
                "network_sensor_1",
                "auth_sensor_1"
        );
        user client1 = new user("client1", host, clientPort, client1Topics);
        Thread c1 = new Thread(client1);
        clients.add(client1);
        clientThreads.add(c1);
        c1.start();

        // Client 2: Subscribes only to network sensor
        List<String> client2Topics = Arrays.asList(
                "network_sensor_1"
        );
        user client2 = new user("client2_network", host, clientPort, client2Topics);
        Thread c2 = new Thread(client2);
        clients.add(client2);
        clientThreads.add(c2);
        c2.start();

        // Client 3: Subscribes only to auth sensor
        List<String> client3Topics = Arrays.asList(
                "auth_sensor_1"
        );
        user client3 = new user("client3_auth", host, clientPort, client3Topics);
        Thread c3 = new Thread(client3);
        clients.add(client3);
        clientThreads.add(c3);
        c3.start();

        System.out.println("[controller] Started " + clients.size() + " subscriber clients");
    }

    /**
     * Stop all components
     */
    public void stopAll() {
        System.out.println("\n=== Stopping STGen Pub/Sub System ===");

        // Stop sensors
        System.out.println("Stopping sensors...");
        for (SensorRunner runner : sensorRunners) {
            runner.stop();
        }
        for (Thread t : sensorThreads) {
            t.interrupt();
        }

        // Stop clients
        System.out.println("Stopping clients...");
        for (user client : clients) {
            client.stop();
        }
        for (Thread t : clientThreads) {
            t.interrupt();
        }

        // Stop server
        System.out.println("Stopping server...");
        if (srv != null) {
            srv.stop();
        }

        // Print client statistics
        System.out.println("\n=== Client Statistics ===");
        for (user client : clients) {
            System.out.println(client.getStats());
        }

        System.out.println("\n[controller] All components stopped");
    }

    /**
     * Main entry point
     */
    public static void main(String[] args) {
        int runtime = 20; // default seconds
        if (args.length > 0) {
            try {
                runtime = Integer.parseInt(args[0]);
            } catch (Exception ignored) {
            }
        }

        controller ctrl = new controller(runtime);
        ctrl.startAll();

        try {
            Thread.sleep(runtime * 1000L);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        ctrl.stopAll();

        System.out.println("\n[controller] Simulation finished");
    }
}