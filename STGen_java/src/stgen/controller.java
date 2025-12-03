
package stgen;

import java.util.ArrayList;
import java.util.List;


public class controller {


    // configuration
    private final String host = "localhost";
    private final int sensorPort = 5000;
    private final int clientPort = 6000;
    private final int simTimeSeconds;
    private server srv;
    private final List<Thread> sensorThreads = new ArrayList<>();
    private final List<stgen.SensorRunner> sensorRunners = new ArrayList<>();
    private final List<Thread> userThreads = new ArrayList<>();
    private final List<user> users = new ArrayList<>();




    public controller(int simTimeSeconds) {
        this.simTimeSeconds = simTimeSeconds;
    }







    public void startAll() {

        // start server
        srv = new server(sensorPort, clientPort);
        srv.start();






        // create sensor instances
        stgen.NetworkTrafficSensor netSensor = new stgen.NetworkTrafficSensor();
        stgen.AuthenticationSensor authSensor = new stgen.AuthenticationSensor();

        // create runners (sensorName, sensorImpl, serverHost, serverPort, intervalMs)
        stgen.SensorRunner netRunner = new stgen.SensorRunner("network_sensor_1", netSensor, host, sensorPort, 500);
        stgen.SensorRunner authRunner = new stgen.SensorRunner("auth_sensor_1", authSensor, host, sensorPort, 700);

        Thread t1 = new Thread(netRunner);

        Thread t2 = new Thread(authRunner);

        sensorRunners.add(netRunner);
        sensorRunners.add(authRunner);

        sensorThreads.add(t1);

        sensorThreads.add(t2);

        t1.start();
        t2.start();

        // create users that send to clientPort (user events)
        user user1 = new user("userAlice", host, clientPort, 900);
        user user2 = new user("userBob", host, clientPort, 1200);

        Thread u1 = new Thread(user1);
        Thread u2 = new Thread(user2);

        users.add(user1);
        users.add(user2);

        userThreads.add(u1);
        userThreads.add(u2);

        u1.start();
        u2.start();

        System.out.println("[controller] All components started.");
    }








    public void stopAll() {
        // stop sensors
        for (stgen.SensorRunner r : sensorRunners) r.stop();
        for (Thread t : sensorThreads) t.interrupt();

        // stop users
        for (user u : users) u.stop();
        for (Thread t : userThreads) t.interrupt();

        // stop server
        if (srv != null) srv.stop();

        System.out.println("[controller] All components stopped.");
    }




    public static void main(String[] args) {
        int runtime = 20; // default seconds
        if (args.length > 0) {
            try {
                runtime = Integer.parseInt(args[0]);
            } catch (Exception ignored) {}
        }

        controller ctrl = new controller(runtime);
        ctrl.startAll();

        try {
            Thread.sleep(runtime * 1000L);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        ctrl.stopAll();

        System.out.println("[controller] Simulation finished.");
    }
}
//controller.java
