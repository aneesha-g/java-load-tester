package loadtester;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/** A tiny web server: serves the dashboard page and the live numbers as JSON. */
public class DashboardServer {
    private final HttpServer server;
    private final ObjectMapper mapper = new ObjectMapper();

    public DashboardServer(int port, Metrics metrics) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/api/metrics", exchange -> {
            byte[] json = mapper.writeValueAsBytes(metrics.state());
            send(exchange, 200, "application/json", json);
        });

        server.createContext("/", exchange -> {
            if (!"/".equals(exchange.getRequestURI().getPath())) {
                send(exchange, 404, "text/plain", "Not found".getBytes());
                return;
            }
            String file = "/dashboard/index.html";
            try (InputStream page = DashboardServer.class.getResourceAsStream(file)) {
                send(exchange, 200, "text/html; charset=utf-8", page.readAllBytes());
            }
        });
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }
}
