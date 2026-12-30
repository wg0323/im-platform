import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WebSocket 连接基线：通过 Internal API 为每条连接换取独立设备令牌并建立连接。
 * 用法：java WsLoadClient.java [connections] [holdSeconds]
 */
public class WsLoadClient {

    private static final String WS_URL = System.getProperty("ws.url", "ws://127.0.0.1:8081/ws");
    private static final String INTERNAL_URL = System.getProperty("internal.url", "http://127.0.0.1:18081");
    private static final String INTERNAL_TOKEN = System.getProperty("internal.token", "dev-internal-token");
    private static final String EXTERNAL_USER = System.getProperty("external.user", "seed-user-a");
    private static final String CLIENT_TYPE = "android";
    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");

    public static void main(String[] args) throws Exception {
        int connections = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int holdSeconds = args.length > 1 ? Integer.parseInt(args[1]) : 25;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        List<Long> connectLatencies = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger readyCount = new AtomicInteger();
        AtomicInteger pongCount = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        CountDownLatch readyLatch = new CountDownLatch(connections);
        List<WebSocket> sockets = Collections.synchronizedList(new ArrayList<>());
        ScheduledExecutorService pinger = Executors.newScheduledThreadPool(4);

        for (int i = 0; i < connections; i++) {
            String token = issueToken(http, EXTERNAL_USER, "perf-ws-" + i);
            if (token == null) {
                failures.incrementAndGet();
                readyLatch.countDown();
                continue;
            }
            long start = System.nanoTime();
            WebSocket socket = http.newWebSocketBuilder()
                    .header("Authorization", "Bearer " + token)
                    .connectTimeout(Duration.ofSeconds(10))
                    .buildAsync(URI.create(WS_URL), new Listener(readyCount, pongCount, readyLatch, connectLatencies, start))
                    .join();
            sockets.add(socket);
            pinger.scheduleAtFixedRate(() -> {
                try {
                    socket.sendText("{\"type\":\"ping\"}", true);
                } catch (RuntimeException ignored) {
                    // 连接已关闭
                }
            }, 5, 5, TimeUnit.SECONDS);
        }

        readyLatch.await(30, TimeUnit.SECONDS);
        Thread.sleep(TimeUnit.SECONDS.toMillis(holdSeconds));
        sockets.forEach(s -> {
            try {
                s.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            } catch (RuntimeException ignored) {
                // 忽略关闭异常
            }
        });
        pinger.shutdownNow();

        List<Long> sorted = new ArrayList<>(connectLatencies);
        Collections.sort(sorted);
        System.out.println("connections=" + connections + " ready=" + readyCount.get()
                + " pongs=" + pongCount.get() + " failures=" + failures.get()
                + " p50Ms=" + percentile(sorted, 50) + " p95Ms=" + percentile(sorted, 95));
    }

    private static String issueToken(HttpClient http, String externalUserId, String deviceId) throws Exception {
        String body = "{\"externalUserId\":\"" + externalUserId + "\",\"clientType\":\"" + CLIENT_TYPE
                + "\",\"deviceId\":\"" + deviceId + "\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(INTERNAL_URL + "/internal/auth/token"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("X-Internal-Token", INTERNAL_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Matcher matcher = ACCESS_TOKEN.matcher(response.body());
        return response.statusCode() == 200 && matcher.find() ? matcher.group(1) : null;
    }

    private static long percentile(List<Long> sorted, int percentile) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int index = (int) Math.ceil(percentile / 100.0 * sorted.size()) - 1;
        return TimeUnit.NANOSECONDS.toMillis(sorted.get(Math.max(0, Math.min(index, sorted.size() - 1))));
    }

    private static final class Listener implements WebSocket.Listener {
        private final AtomicInteger readyCount;
        private final AtomicInteger pongCount;
        private final CountDownLatch readyLatch;
        private final List<Long> latencies;
        private final long startNanos;
        private final StringBuilder buffer = new StringBuilder();

        private Listener(AtomicInteger readyCount, AtomicInteger pongCount, CountDownLatch readyLatch,
                         List<Long> latencies, long startNanos) {
            this.readyCount = readyCount;
            this.pongCount = pongCount;
            this.readyLatch = readyLatch;
            this.latencies = latencies;
            this.startNanos = startNanos;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                String frame = buffer.toString();
                buffer.setLength(0);
                if (frame.contains("\"ready\"")) {
                    latencies.add(System.nanoTime() - startNanos);
                    readyCount.incrementAndGet();
                    readyLatch.countDown();
                } else if (frame.contains("\"pong\"")) {
                    pongCount.incrementAndGet();
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            readyLatch.countDown();
        }
    }
}
