package org.telegram.messenger;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Parallel localhost + LAN subnet scanner for local OpenAI-compatible AI servers
 * (Ollama :11434, LM Studio :1234, llama.cpp :8080, LocalAI/oobabooga :5000).
 */
public final class KronoLocalAiDiscovery {

    private static final int[] DEFAULT_PORTS = new int[]{11434, 1234, 8080, 5000};
    private static final int CONNECT_TIMEOUT_MS = 380;
    private static final int HTTP_TIMEOUT_MS = 1800;

    public static final class DiscoveredServer {
        public final String baseUrl;
        public final String kind;
        public final ArrayList<String> models;
        public final long pingMs;

        public DiscoveredServer(String baseUrl, String kind, ArrayList<String> models, long pingMs) {
            this.baseUrl = baseUrl;
            this.kind = kind;
            this.models = models != null ? models : new ArrayList<>();
            this.pingMs = pingMs;
        }
    }

    public interface DiscoveryCallback {
        void onComplete(ArrayList<DiscoveredServer> servers);
    }

    private KronoLocalAiDiscovery() {
    }

    private static final int MAX_SUBNETS_TO_SCAN = 2;
    private static final java.util.concurrent.ConcurrentHashMap<AtomicBoolean, java.util.Set<Socket>> ACTIVE_SOCKETS_BY_SCAN = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ExecutorService PROBE_EXECUTOR = createProbeExecutor();

    private static ExecutorService createProbeExecutor() {
        java.util.concurrent.ThreadPoolExecutor exec = new java.util.concurrent.ThreadPoolExecutor(
                4,
                8,
                30L,
                java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>(),
                r -> {
                    Thread t = new Thread(r, "KronoLanProbe");
                    t.setDaemon(true);
                    return t;
                }
        );
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    public static void cancelScan(@Nullable AtomicBoolean cancelled) {
        if (cancelled != null) {
            cancelled.set(true);
        }
        final ArrayList<Socket> toClose = new ArrayList<>();
        if (cancelled != null) {
            java.util.Set<Socket> scanSockets = ACTIVE_SOCKETS_BY_SCAN.remove(cancelled);
            if (scanSockets != null) {
                toClose.addAll(scanSockets);
            }
        } else {
            for (java.util.Set<Socket> scanSockets : ACTIVE_SOCKETS_BY_SCAN.values()) {
                toClose.addAll(scanSockets);
            }
            ACTIVE_SOCKETS_BY_SCAN.clear();
        }
        if (!toClose.isEmpty()) {
            Utilities.globalQueue.postRunnable(() -> {
                for (Socket s : toClose) {
                    try {
                        s.close();
                    } catch (Throwable ignore) {
                    }
                }
            });
        }
    }

    public static AtomicBoolean discoverAsync(@NonNull DiscoveryCallback callback) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        ACTIVE_SOCKETS_BY_SCAN.put(cancelled, Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>()));
        Thread worker = new Thread(() -> {
            try {
                ArrayList<DiscoveredServer> results = discoverSync(cancelled);
                if (!cancelled.get()) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled.get()) {
                            callback.onComplete(results);
                        }
                    });
                }
            } finally {
                ACTIVE_SOCKETS_BY_SCAN.remove(cancelled);
            }
        }, "KronoLocalAiDiscovery");
        worker.setDaemon(true);
        worker.start();
        return cancelled;
    }

    @NonNull
    private static ArrayList<DiscoveredServer> discoverSync(@NonNull AtomicBoolean cancelled) {
        LinkedHashSet<String> hosts = new LinkedHashSet<>();
        hosts.add("127.0.0.1");

        // Discover active local IPv4 subnets (e.g., Wi-Fi, hotspot, LAN) without requiring extra permissions
        ArrayList<String> localIps = getLocalSiteIpv4Addresses();
        int scannedSubnets = 0;
        for (String ip : localIps) {
            hosts.add(ip);
            if (scannedSubnets >= MAX_SUBNETS_TO_SCAN) {
                continue;
            }
            int lastDot = ip.lastIndexOf('.');
            if (lastDot > 0) {
                scannedSubnets++;
                String prefix = ip.substring(0, lastDot + 1);
                hosts.add(prefix + "1"); // gateway often hosts Ollama on host PC during hotspot/router
                for (int host = 2; host <= 254; host++) {
                    String candidate = prefix + host;
                    if (!hosts.contains(candidate)) {
                        hosts.add(candidate);
                    }
                }
            }
        }
        // Standard Android emulator host alias
        hosts.add("10.0.2.2");

        ArrayList<EndpointCandidate> candidates = new ArrayList<>();
        for (String host : hosts) {
            for (int port : DEFAULT_PORTS) {
                candidates.add(new EndpointCandidate(host, port));
            }
        }

        ArrayList<DiscoveredServer> found = new ArrayList<>();
        List<Future<DiscoveredServer>> futures = new ArrayList<>(candidates.size());
        try {
            for (EndpointCandidate c : candidates) {
                if (cancelled.get()) {
                    break;
                }
                futures.add(PROBE_EXECUTOR.submit((Callable<DiscoveredServer>) () -> {
                    if (cancelled.get()) {
                        return null;
                    }
                    return probeCandidate(c.host, c.port, cancelled);
                }));
            }
            for (Future<DiscoveredServer> f : futures) {
                if (cancelled.get()) {
                    cancelScan(cancelled);
                    break;
                }
                try {
                    DiscoveredServer srv = f.get();
                    if (srv != null) {
                        found.add(srv);
                    }
                } catch (Throwable ignore) {
                }
            }
        } finally {
            if (cancelled.get()) {
                for (Future<DiscoveredServer> f : futures) {
                    f.cancel(true);
                }
            }
        }

        Collections.sort(found, (a, b) -> {
            boolean aLocal = a.baseUrl.contains("127.0.0.1");
            boolean bLocal = b.baseUrl.contains("127.0.0.1");
            if (aLocal != bLocal) {
                return aLocal ? -1 : 1;
            }
            return Long.compare(a.pingMs, b.pingMs);
        });
        return found;
    }

    private static final class EndpointCandidate {
        final String host;
        final int port;

        EndpointCandidate(String host, int port) {
            this.host = host;
            this.port = port;
        }
    }

    @Nullable
    private static DiscoveredServer probeCandidate(String host, int port, AtomicBoolean cancelled) {
        if (cancelled.get()) {
            return null;
        }
        long start = System.currentTimeMillis();
        Socket socket = new Socket();
        java.util.Set<Socket> scanSockets = ACTIVE_SOCKETS_BY_SCAN.get(cancelled);
        if (scanSockets != null) {
            scanSockets.add(socket);
        }
        try {
            if (cancelled.get()) {
                return null;
            }
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        } catch (Throwable t) {
            return null;
        } finally {
            if (scanSockets != null) {
                scanSockets.remove(socket);
            }
            try {
                socket.close();
            } catch (Throwable ignore) {
            }
        }
        if (cancelled.get()) {
            return null;
        }
        long pingMs = Math.max(1, System.currentTimeMillis() - start);
        String baseUrl = "http://" + host + ":" + port + "/v1";
        String rootUrl = "http://" + host + ":" + port;

        // 1. Try OpenAI-compatible /v1/models
        ArrayList<String> models = fetchOpenAiModels(baseUrl + "/models");
        if (models != null) {
            String kind = guessKind(port, false);
            return new DiscoveredServer(baseUrl, kind, models, pingMs);
        }

        // 2. Fallback to Ollama native /api/tags
        ArrayList<String> ollamaModels = fetchOllamaTags(rootUrl + "/api/tags");
        if (ollamaModels != null) {
            return new DiscoveredServer(baseUrl, "Ollama", ollamaModels, pingMs);
        }
        return null;
    }

    @Nullable
    private static ArrayList<String> fetchOpenAiModels(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(HTTP_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            String body = readSmallStream(conn);
            if (TextUtils.isEmpty(body)) {
                return null;
            }
            JSONObject obj = new JSONObject(body);
            JSONArray data = obj.optJSONArray("data");
            if (data == null) {
                return null;
            }
            ArrayList<String> list = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item != null) {
                    String id = item.optString("id", "").trim();
                    if (!TextUtils.isEmpty(id) && !list.contains(id)) {
                        list.add(id);
                    }
                }
            }
            return list;
        } catch (Throwable ignore) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    @Nullable
    private static ArrayList<String> fetchOllamaTags(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(HTTP_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            String body = readSmallStream(conn);
            if (TextUtils.isEmpty(body)) {
                return null;
            }
            JSONObject obj = new JSONObject(body);
            JSONArray models = obj.optJSONArray("models");
            if (models == null) {
                return null;
            }
            ArrayList<String> list = new ArrayList<>();
            for (int i = 0; i < models.length(); i++) {
                JSONObject item = models.optJSONObject(i);
                if (item != null) {
                    String id = item.optString("name", "").trim();
                    if (!TextUtils.isEmpty(id) && !list.contains(id)) {
                        list.add(id);
                    }
                }
            }
            return list;
        } catch (Throwable ignore) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private static String readSmallStream(HttpURLConnection conn) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            char[] buf = new char[2048];
            int n;
            while (sb.length() < 128 * 1024 && (n = reader.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        } catch (Throwable ignore) {
        }
        return sb.toString();
    }

    private static String guessKind(int port, boolean isOllamaFallback) {
        if (isOllamaFallback || port == 11434) return "Ollama";
        if (port == 1234) return "LM Studio";
        if (port == 8080) return "llama.cpp";
        if (port == 5000) return "LocalAI";
        return String.format(Locale.US, "Local :%d", port);
    }

    private static ArrayList<String> getLocalSiteIpv4Addresses() {
        ArrayList<String> prioritized = new ArrayList<>();
        ArrayList<String> fallback = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            if (ifaces == null) {
                return prioritized;
            }
            while (ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback() || nif.isPointToPoint()) {
                    continue;
                }
                String ifName = nif.getName() != null ? nif.getName().toLowerCase(Locale.US) : "";
                // Skip VPN tunnels and cellular data interfaces.
                if (ifName.startsWith("tun") || ifName.startsWith("tap") || ifName.startsWith("wg")
                        || ifName.startsWith("ppp") || ifName.startsWith("rmnet") || ifName.startsWith("ccmni")
                        || ifName.startsWith("dummy")) {
                    continue;
                }
                boolean isWifiOrEth = ifName.startsWith("wlan") || ifName.startsWith("eth") || ifName.startsWith("en");
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && addr.isSiteLocalAddress()) {
                        String hostAddr = addr.getHostAddress();
                        if (!TextUtils.isEmpty(hostAddr)) {
                            if (isWifiOrEth) {
                                if (!prioritized.contains(hostAddr)) {
                                    prioritized.add(hostAddr);
                                }
                            } else if (!fallback.contains(hostAddr)) {
                                fallback.add(hostAddr);
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        ArrayList<String> result = !prioritized.isEmpty() ? prioritized : fallback;
        if (result.size() > 2) {
            return new ArrayList<>(result.subList(0, 2));
        }
        return result;
    }
}
