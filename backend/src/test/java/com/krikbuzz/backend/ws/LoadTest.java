package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Load test: many fans connect to a RUNNING server and listen for live balls.
 * Skipped unless -Dloadtest.url is given.
 */
@EnabledIfSystemProperty(named = "loadtest.url", matches = ".+")
class LoadTest {

    /** One fake fan. Collects the seq and the latency of every ball message. */
    static final class Fan implements WebSocket.Listener {
        private static final Pattern SEQ = Pattern.compile("\"seq\":(\\d+)");
        private static final Pattern TS = Pattern.compile("\"ts\":(\\d+)");

        private final StringBuilder partial = new StringBuilder();
        private final List<Long> seqs = new ArrayList<>();
        private final List<Long> latencies = new ArrayList<>();

        @Override
        public void onOpen(WebSocket ws) {
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                handle(partial.toString());
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        private synchronized void handle(String json) {
            if (!json.contains("\"type\":\"ball\"")) {
                return;     // hello etc.
            }
            long received = System.currentTimeMillis();
            Matcher s = SEQ.matcher(json);
            Matcher t = TS.matcher(json);
            if (s.find() && t.find()) {
                seqs.add(Long.parseLong(s.group(1)));
                latencies.add(received - Long.parseLong(t.group(1)));
            }
        }

        synchronized List<Long> seqs() {
            return new ArrayList<>(seqs);
        }

        synchronized List<Long> latencies() {
            return new ArrayList<>(latencies);
        }
    }

    @Test
    void everyFanGetsEveryLiveBallInOrderWithinOneSecond() throws Exception {
        String url = System.getProperty("loadtest.url");
        int clients = Integer.getInteger("loadtest.clients", 50);
        int seconds = Integer.getInteger("loadtest.seconds", 60);

        HttpClient http = HttpClient.newHttpClient();
        List<Fan> fans = new ArrayList<>();
        List<WebSocket> sockets = new ArrayList<>();
        for (int i = 0; i < clients; i++) {
            Fan fan = new Fan();
            sockets.add(http.newWebSocketBuilder().buildAsync(URI.create(url), fan).join());
            fans.add(fan);
        }
        System.out.println("LOADTEST " + clients + " fans connected, listening for " + seconds + " s ...");

        Thread.sleep(seconds * 1000L);
        sockets.forEach(WebSocket::abort);

        List<Long> all = new ArrayList<>();
        List<long[]> samples = new ArrayList<>();     // {latency, fan, seq}
        int problems = 0;
        int fewest = Integer.MAX_VALUE;
        int most = 0;
        for (int i = 0; i < fans.size(); i++) {
            List<Long> seqs = fans.get(i).seqs();
            List<Long> lats = fans.get(i).latencies();
            all.addAll(lats);
            for (int k = 0; k < seqs.size(); k++) {
                samples.add(new long[] {lats.get(k), i, seqs.get(k)});
            }
            fewest = Math.min(fewest, seqs.size());
            most = Math.max(most, seqs.size());
            for (int k = 1; k < seqs.size(); k++) {
                long diff = seqs.get(k) - seqs.get(k - 1);
                if (diff != 1) {
                    problems++;
                    System.out.println("LOADTEST fan " + i + ": "
                            + (diff <= 0 ? "DUPLICATE or OUT OF ORDER " : "GAP ")
                            + seqs.get(k - 1) + " -> " + seqs.get(k));
                }
            }
        }

        assertTrue(!all.isEmpty(),
                "no balls received. Is the backend running with SIMULATOR_ENABLED=true?");
        Collections.sort(all);
        long p50 = percentile(all, 50);
        long p95 = percentile(all, 95);
        long max = all.get(all.size() - 1);

        System.out.println("LOADTEST balls per fan: min=" + fewest + " max=" + most);
        System.out.println("LOADTEST gaps/duplicates: " + problems);
        System.out.println("LOADTEST latency ms: p50=" + p50 + " p95=" + p95 + " max=" + max);

        // Diagnostics: which balls were slowest, and did every fan see them late?
        samples.sort((a, b) -> Long.compare(b[0], a[0]));
        System.out.println("LOADTEST spread (max - p50): " + (max - p50) + " ms (clock skew does not change this)");
        System.out.println("LOADTEST 5 slowest deliveries (fan, seq, ms):");
        for (int k = 0; k < Math.min(5, samples.size()); k++) {
            long[] s = samples.get(k);
            System.out.println("LOADTEST   fan=" + s[1] + " seq=" + s[2] + " ms=" + s[0]);
        }
        long worstSeq = samples.get(0)[2];
        long late = samples.stream().filter(s -> s[2] == worstSeq && s[0] > p50 + 1000).count();
        System.out.println("LOADTEST seq " + worstSeq + ": " + late + " of " + clients
                + " fans got it more than 1 s later than normal");

        assertTrue(fewest > 0, "some fan received no ball at all");
        assertTrue(problems == 0, problems + " gap/duplicate problems (see LOADTEST lines above)");
        assertTrue(max <= 1000, "max latency " + max + " ms is over the 1000 ms limit");
    }

    private static long percentile(List<Long> sorted, int p) {
        int index = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(index, 0));
    }
}