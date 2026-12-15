package loadtester;

import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EchoServerTest {

    @Test
    void tcpServerEchoesBytesBack() throws Exception {
        try (ServerSocket server = EchoServer.startTcp(0);
             Socket socket = new Socket("127.0.0.1", server.getLocalPort())) {
            socket.setSoTimeout(2000);
            byte[] message = "hello".getBytes();
            socket.getOutputStream().write(message);
            byte[] reply = socket.getInputStream().readNBytes(message.length);
            assertArrayEquals(message, reply);
        }
    }

    @Test
    void udpServerEchoesDatagramsBack() throws Exception {
        try (DatagramSocket server = EchoServer.startUdp(0);
             DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(2000);
            byte[] message = "hello".getBytes();
            client.send(new DatagramPacket(message, message.length,
                    InetAddress.getLoopbackAddress(), server.getLocalPort()));
            DatagramPacket reply = new DatagramPacket(new byte[100], 100);
            client.receive(reply);
            assertEquals("hello", new String(reply.getData(), 0, reply.getLength()));
        }
    }
}
