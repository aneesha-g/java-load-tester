package loadtester;

public class Main {

    public static void main(String[] args) throws Exception {
        int tcpPort = 9000;
        int udpPort = 9001;
        EchoServer.startTcp(tcpPort);
        EchoServer.startUdp(udpPort);
        System.out.println("Echo server ready: TCP port " + tcpPort + ", UDP port " + udpPort);
        System.out.println("Press Ctrl+C to stop.");
        Thread.currentThread().join();
    }
}
