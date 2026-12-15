package loadtester;

import java.io.IOException;
import java.net.Socket;

/** Sends a few messages to the echo server and measures the round-trip time of each. */
public class SimpleClient {

    public static void main(String[] args) throws IOException {
        byte[] message = "hello server".getBytes();
        byte[] reply = new byte[message.length];

        try (Socket socket = new Socket("127.0.0.1", 9000)) {
            socket.setTcpNoDelay(true); // send small messages immediately
            for (int i = 1; i <= 5; i++) {
                long start = System.nanoTime();
                socket.getOutputStream().write(message);
                socket.getInputStream().readNBytes(reply, 0, reply.length);
                long micros = (System.nanoTime() - start) / 1_000;
                System.out.println("Message " + i + ": echoed \"" + new String(reply)
                        + "\" in " + micros / 1000.0 + " ms");
            }
        }
    }
}
