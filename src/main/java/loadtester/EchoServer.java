package loadtester;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;

/** The system under test: simple TCP and UDP servers that send back whatever they receive. */
public class EchoServer {

    /** Starts a TCP echo server. Use port 0 to let the operating system pick a free port. */
    public static ServerSocket startTcp(int port) throws IOException {
        // The second argument is the backlog: how many connections may wait to be accepted.
        ServerSocket server = new ServerSocket(port, 1024);
        Thread.ofVirtual().name("tcp-acceptor").start(() -> {
            while (!server.isClosed()) {
                try {
                    Socket client = server.accept();
                    Thread.ofVirtual().start(() -> handle(client));
                } catch (IOException e) {
                    break; // the server socket was closed
                }
            }
        });
        return server;
    }

    private static void handle(Socket client) {
        try (client;
             InputStream in = client.getInputStream();
             OutputStream out = client.getOutputStream()) {
            client.setTcpNoDelay(true);
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
        } catch (IOException ignored) {
            // the client went away; nothing to do
        }
    }

    /** Starts a UDP echo server. Use port 0 to let the operating system pick a free port. */
    public static DatagramSocket startUdp(int port) throws SocketException {
        DatagramSocket socket = new DatagramSocket(port);
        Thread.ofVirtual().name("udp-echo").start(() -> {
            byte[] buffer = new byte[65_535];
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            while (!socket.isClosed()) {
                try {
                    packet.setLength(buffer.length);
                    socket.receive(packet);
                    socket.send(new DatagramPacket(packet.getData(), packet.getLength(),
                            packet.getSocketAddress()));
                } catch (IOException e) {
                    if (socket.isClosed()) break;
                }
            }
        });
        return socket;
    }
}
