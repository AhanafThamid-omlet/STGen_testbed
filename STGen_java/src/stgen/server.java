
package stgen;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


public class server {
    private final int sensorPort;
    private final int clientPort;
    private volatile boolean running = true;
    private final ExecutorService pool = Executors.newCachedThreadPool();




    public server(int sensorPort, int clientPort) {
        this.sensorPort = sensorPort;
        this.clientPort = clientPort;
    }





    public void start() {
        // create log dir
        File dir = new File("server_sensor_log");
        if (!dir.exists()) dir.mkdirs();

        // start listener threads
        Thread sensorListener = new Thread(() -> listen(sensorPort));
        Thread clientListener = new Thread(() -> listen(clientPort));

        sensorListener.start();
        clientListener.start();

        System.out.println("[server] started (sensorPort=" + sensorPort + ", clientPort=" + clientPort + ")");
    }




    public void stop() {
        running = false;
        pool.shutdownNow();
        System.out.println("[server] stopping");
    }





    private void listen(int port) {

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("[server] listening on port " + port);

            while (running) {
                Socket client = serverSocket.accept();
                pool.submit(() -> handleClientSocket(client));
            }

        }
        catch (IOException e) {
            System.err.println("[server] listen error on port " + port + ": " + e.getMessage());
        }

    }





    private void handleClientSocket(Socket socket) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            String line;
            while ((line = in.readLine()) != null) {
                processLine(line);
            }
        } catch (IOException e) {
            // socket closed or broken
        } finally {
            try { socket.close(); } catch (Exception ignored) {}
        }
    }





    private void processLine(String line) {
        try {
            // store a server timestamp
            long serverTs = Instant.now().toEpochMilli();
            // line starts with type,SOURCE,...
            String[] parts = line.split(",", 5);
            if (parts.length < 5) {
                System.err.println("[server] invalid message: " + line);
                return;
            }
            String type = parts[0];
            String id = parts[1]; // deviceId or username
            String seq = parts[2];
            String clientTs = parts[3];
            String payload = parts[4];

            // choose filename server_sensor_log
            String fname = id + ".log";
            FileWriter fw = new FileWriter(new File("server_sensor_log", fname), true);
            // write: serverTs \t seq \t clientTs \t payload
            fw.write(String.format("%d\t%s\t%s\t%s%n", serverTs, seq, clientTs, payload));
            fw.close();

            System.out.println("[server] recv " + type + " from " + id + " seq=" + seq);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }




}
//server.java