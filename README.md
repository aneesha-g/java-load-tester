# java-load-tester

A small load tester for TCP and UDP servers, written in Java 21. It opens a lot of connections, sends messages at a steady rate, times every reply, and tells you whether the server held up. While it runs you can watch it on a live dashboard in your browser.

I built it to understand how load testing actually works instead of only reading about it. It comes with its own echo server to test against, so everything runs on one machine.

![Dashboard after a ramp run](images/dashboard.png)

## Running it

You need Java 21 and Maven.

Start the echo server (TCP on port 9000, UDP on 9001):

```
./run.sh echo-server
```

Then, in another terminal, run a scenario:

```
./run.sh run scenarios/smoke.json
```

The dashboard is at http://localhost:8080 while the run is going. It pulls Chart.js from a CDN, so the browser needs internet. Two options:

- `--no-dashboard` skips the web page and exits when the run ends. The exit code is 0 for pass and 1 for fail, so a script can use it.
- `--port N` moves the dashboard to another port.

Every run saves a JSON report in `results/`.

## Scenarios

A scenario is a JSON file: what to hit, how big each message is, a list of phases, and the limits that decide pass or fail.

```json
{
  "name": "smoke",
  "protocol": "TCP",
  "host": "127.0.0.1",
  "port": 9000,
  "payloadBytes": 64,
  "phases": [
    { "name": "warmup", "durationSec": 5, "connections": 10, "messagesPerSecPerConn": 10 }
  ],
  "thresholds": { "maxP99Ms": 50, "maxErrorRatePct": 1.0, "minThroughputPerSec": 50 }
}
```

A phase can also set `dropEveryN`. Each connection then closes itself after that many messages and reconnects, which is a cheap way to mimic a flaky network.

The ones in `scenarios/`:

| File | What it does |
|---|---|
| `smoke.json` | 10 connections for 5 seconds, a quick check that everything works |
| `ramp.json` | 50, 150, 300, then 500 connections, 10 seconds each |
| `fault.json` | 50 connections that drop and reconnect every 25 messages |
| `spike.json` | 50 connections, a sudden jump to 800, then back to 50 |
| `stress.json` | 6,000 connections for 20 seconds |
| `soak.json` | 100 connections for 2 minutes |
| `udp.json` | 50 UDP clients |

## What I measured

Everything ran on my laptop: Intel Core i5-1135G7 (8 threads), 7.5 GB RAM, Linux, Java 21. The load generator and the echo server were on the same machine talking over 127.0.0.1, so treat these as a best case. They say nothing about a real network.

| Scenario | Load | Avg throughput | p99 latency | Errors |
|---|---|---|---|---|
| smoke | 10 connections | 98 msg/s | 0.7 ms | 0% |
| ramp | 50 to 500 connections (10,000 msg/s at the peak) | 4,975 msg/s | 0.3 ms | 0% |
| fault | 50 connections, 599 forced drops | 997 msg/s | 0.5 ms | 0% |
| spike | 50 to 800 to 50 connections | 6,014 msg/s | 0.7 ms | 0% |
| stress | 2,000 connections | 9,785 msg/s | 0.6 ms | 0% |
| stress | 6,000 connections | 11,689 msg/s | 1.2 ms | 0% |
| soak | 100 connections, 2 minutes | 999 msg/s | 0.7 ms | 0% |
| udp | 50 clients | 994 msg/s | 0.6 ms | 0% |

The numbers move a little between runs. The ramp scenario gave a p99 of 0.7 ms once and 0.3 ms another time. The first second of every run is slower while the JVM warms up, sometimes around 10 ms at p99. The worst single second I saw was 12.3 ms, in the spike test when 800 connections showed up at once. p99 also grew with the number of connections: 0.6 ms at 2,000 and 1.2 ms at 6,000.

Latency is counted in 100 microsecond buckets, so percentiles are rounded up to the next 0.1 ms.

## How it's put together

- `Scenario` reads and checks the JSON file.
- `EchoServer` is the thing being tested. The TCP side gives each client its own virtual thread.
- `LoadRunner` starts one virtual thread per connection, paces it to the message rate, reconnects after errors, and compares the result to the thresholds.
- `LatencyHistogram` counts latencies into buckets, so percentiles don't need every sample stored.
- `Metrics` keeps the counters and makes one data point per second.
- `DashboardServer` serves the live numbers as JSON and the HTML page, using the HTTP server that comes with the JDK.

`mvn test` runs the unit tests.

## What I haven't tested

- Nothing went over a real network. Loopback doesn't drop UDP packets, so the UDP run doesn't show packet loss.
- The biggest run was 6,000 connections with no errors, so I haven't found where it breaks. On Linux, one client talking to one server port tops out around 28,000 connections because of the local port range.
- I didn't track memory during the soak run, so I can't say anything about leaks.
- It only does plain TCP and UDP with fixed-size messages. It isn't a tester for any specific protocol.

One bug I hit along the way: the dashboard kept showing the previous run's result table if you left a tab open. It now redraws the table for each run.
