
package stgen;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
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
    private final AtomicInteger seq = new AtomicInteger(0);
    private final Random rnd = new Random();

    public user(String username, String serverHost, int serverPort, int intervalMs) {
        this.username = username;
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.intervalMs = intervalMs;
    }

    public void stop() {
        running = false;
    }

    private void logLocal(String line) {
        try {
            File d = new File("user_log");
            if (!d.exists()) d.mkdirs();
            FileWriter fw = new FileWriter(new File(d, username + ".log"), true);
            fw.write(line + System.lineSeparator());
            fw.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String makeUserEvent() {
        int s = seq.incrementAndGet();
        long ts = Instant.now().toEpochMilli();
        // choose event
        String[] events = {"LOGIN", "LOGOUT", "REQUEST_DASHBOARD", "REQUEST_PROFILE", "DOWNLOAD", "UPLOAD"};
        String event = events[rnd.nextInt(events.length)];
        boolean success = rnd.nextInt(10) > 1; // 80% success

        String payload = String.format("%s;success=%b;src=%s", event, success,
                "192.168.1." + (rnd.nextInt(50) + 10));
        // message format: USER,username,seq,timestamp,payload
        return String.format("USER, %s, %d, %d, %s", username, s, ts, payload);
    }

    @Override
    public void run() {
        while (running) {
            String msg = makeUserEvent();

            // local log
            logLocal(String.format("%d\t%s", Instant.now().toEpochMilli(), msg));

            // send to server
            Socket socket = null;
            PrintWriter out = null;
            try {
                socket = new Socket(serverHost, serverPort);
                out = new PrintWriter(socket.getOutputStream(), true);
                out.println(msg);
                out.flush();
            } catch (Exception e) {
                System.err.println("[user] send failed: " + e.getMessage());
            } finally {
                try { if (out != null) out.close(); } catch (Exception ignored) {}
                try { if (socket != null) socket.close(); } catch (Exception ignored) {}
            }

            try {
                Thread.sleep(intervalMs);
            } catch (InterruptedException ie) {
                break;
            }
        }
        System.out.println("[user] stopped: " + username);
    }
}
//user.java