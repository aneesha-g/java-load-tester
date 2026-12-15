package loadtester;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Main {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            usage();
            return;
        }
        switch (args[0]) {
            case "echo-server" -> echoServer(args);
            case "run" -> run(args);
            default -> usage();
        }
    }

    private static void echoServer(String[] args) throws Exception {
        int tcpPort = args.length > 1 ? Integer.parseInt(args[1]) : 9000;
        int udpPort = args.length > 2 ? Integer.parseInt(args[2]) : 9001;
        EchoServer.startTcp(tcpPort);
        EchoServer.startUdp(udpPort);
        System.out.println("Echo server ready: TCP port " + tcpPort + ", UDP port " + udpPort);
        System.out.println("Press Ctrl+C to stop.");
        Thread.currentThread().join();
    }

    private static void run(String[] args) throws Exception {
        if (args.length < 2) {
            usage();
            return;
        }
        Scenario scenario = Scenario.load(args[1]);
        boolean withDashboard = true;
        int dashboardPort = 8080;
        for (int i = 2; i < args.length; i++) {
            if (args[i].equals("--no-dashboard")) withDashboard = false;
            else if (args[i].equals("--port")) dashboardPort = Integer.parseInt(args[++i]);
        }

        Metrics metrics = new Metrics();
        DashboardServer dashboard = null;
        if (withDashboard) {
            dashboard = new DashboardServer(dashboardPort, metrics);
            dashboard.start();
            System.out.println("Dashboard: http://localhost:" + dashboardPort);
        }

        System.out.println("Running scenario '" + scenario.name() + "' against "
                + scenario.protocol() + " " + scenario.host() + ":" + scenario.port());
        Thread printer = Thread.ofPlatform().daemon().start(() -> printProgress(metrics));

        Metrics.Report report = new LoadRunner(scenario, metrics).run();
        printer.interrupt();

        printReport(report);
        Path file = writeReport(report);
        System.out.println("Results saved to " + file);

        if (dashboard != null) {
            System.out.println("Dashboard is still running at http://localhost:" + dashboardPort
                    + " (press Ctrl+C to quit)");
            Thread.currentThread().join();
        } else {
            System.exit(report.passed() ? 0 : 1);
        }
    }

    private static void printProgress(Metrics metrics) {
        int lastPrinted = 0;
        try {
            while (true) {
                Thread.sleep(500);
                Metrics.Point p = metrics.latest();
                if (p != null && p.t() > lastPrinted) {
                    lastPrinted = p.t();
                    System.out.printf("t=%3ds  %-12s conns=%4d  %6d msg/s  "
                                    + "p50=%.1f  p95=%.1f  p99=%.1f ms  errors=%d%n",
                            p.t(), p.phase(), p.connections(), p.throughput(),
                            p.p50(), p.p95(), p.p99(), p.errors());
                }
            }
        } catch (InterruptedException ignored) {
            // the run is over
        }
    }

    private static void printReport(Metrics.Report r) {
        Metrics.Summary s = r.summary();
        System.out.println();
        System.out.println("=== Result: " + (r.passed() ? "PASS" : "FAIL") + " ===");
        System.out.printf("Requests: %d  OK: %d  Errors: %d  Injected faults: %d%n",
                s.sent(), s.ok(), s.errors(), s.faults());
        System.out.printf("Average throughput: %.0f msg/s%n", s.avgThroughput());
        System.out.printf("Latency p50 / p95 / p99: %.1f / %.1f / %.1f ms%n",
                s.p50(), s.p95(), s.p99());
        System.out.printf("Error rate: %.2f%%%n", s.errorRatePct());
        for (String failure : r.failures()) {
            System.out.println("  FAILED: " + failure);
        }
    }

    private static Path writeReport(Metrics.Report report) throws Exception {
        Path dir = Path.of("results");
        Files.createDirectories(dir);
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
        String stamp = LocalDateTime.now().format(format);
        File file = dir.resolve(report.scenario() + "-" + stamp + ".json").toFile();
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(file, report);
        return file.toPath();
    }

    private static void usage() {
        System.out.println("""
                Usage:
                  echo-server [tcpPort] [udpPort]   start the test target (defaults 9000, 9001)
                  run <scenario.json> [--no-dashboard] [--port N]
                                                             run a scenario""");
    }
}
