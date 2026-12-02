package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Modular AI Assistant engine for KronoGram.
 * Phase 1 provides an OpenAI-compatible HTTP/SSE streaming provider supporting free cloud tiers
 * (Groq, Google Gemini, OpenRouter :free, Mistral) and local LAN servers (Ollama, LM Studio, llama-server).
 * The KronoAiProvider interface is intentionally decoupled so Phase 2 (on-device GGUF via llama.cpp)
 * can plug in directly without changing any chat or settings UI.
 */
public class KronoAiManager {

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final int MAX_INPUT_CHARS = 24000;

    public interface RequestHandle {
        void cancel();
        boolean isCancelled();
    }

    public interface StreamCallback {
        void onDelta(String chunk, String fullText);
        void onComplete(String fullText);
        void onError(String message);
    }

    public interface ModelsCallback {
        void onResult(ArrayList<String> models, String error);
    }

    public interface TestCallback {
        void onResult(boolean ok, String message, long latencyMs);
    }

    public static class AiRequest {
        public final String systemPrompt;
        public final String userPrompt;
        public final double temperature;

        public AiRequest(String systemPrompt, String userPrompt, double temperature) {
            this.systemPrompt = systemPrompt != null ? systemPrompt : "";
            this.userPrompt = userPrompt != null ? userPrompt : "";
            this.temperature = temperature;
        }
    }

    public interface KronoAiProvider {
        RequestHandle streamCompletion(AiRequest request, StreamCallback callback);
        void fetchModels(ModelsCallback callback);
        void testConnection(TestCallback callback);
    }

    private static final OpenAiCompatibleProvider openAiProvider = new OpenAiCompatibleProvider();

    public static KronoAiProvider getActiveProvider() {
        return openAiProvider;
    }

    // ==================== URL & Privacy Validation ====================

    public static boolean isLocalHost(String host) {
        if (TextUtils.isEmpty(host)) {
            return false;
        }
        String h = host.toLowerCase(Locale.US).trim();
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if ("localhost".equals(h) || "::1".equals(h) || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home")) {
            return true;
        }
        if (!h.contains(".") && !h.contains(":")) {
            return true;
        }
        if (h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.")) {
            return true;
        }
        if (h.startsWith("172.")) {
            String[] parts = h.split("\\.");
            if (parts.length == 4) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    if (second >= 16 && second <= 31) {
                        return true;
                    }
                } catch (NumberFormatException ignore) {
                }
            }
        }
        // Tailscale / CGNAT range 100.64.0.0/10
        if (h.startsWith("100.")) {
            String[] parts = h.split("\\.");
            if (parts.length == 4) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    if (second >= 64 && second <= 127) {
                        return true;
                    }
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return false;
    }

    public static boolean isEndpointLocal(String rawUrl) {
        if (TextUtils.isEmpty(rawUrl)) {
            return false;
        }
        try {
            Uri uri = Uri.parse(rawUrl.trim());
            return isLocalHost(uri.getHost());
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static String validateEndpointUrl(String rawUrl) {
        if (TextUtils.isEmpty(rawUrl) || TextUtils.isEmpty(rawUrl.trim())) {
            return LocaleController.getString(R.string.KronoAiErrNoUrl);
        }
        Uri uri;
        try {
            uri = Uri.parse(rawUrl.trim());
        } catch (Throwable t) {
            return LocaleController.getString(R.string.KronoAiErrInvalidUrl);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (TextUtils.isEmpty(scheme) || TextUtils.isEmpty(host)) {
            return LocaleController.getString(R.string.KronoAiErrInvalidUrl);
        }
        String lowerScheme = scheme.toLowerCase(Locale.US);
        if ("https".equals(lowerScheme)) {
            return null;
        }
        if ("http".equals(lowerScheme)) {
            if (isLocalHost(host)) {
                return null;
            }
            return LocaleController.getString(R.string.KronoAiErrHttpsRequired);
        }
        return LocaleController.getString(R.string.KronoAiErrInvalidUrl);
    }

    public static boolean isBlockedByPrivacy(int account, long dialogId, boolean isSecretChat) {
        KronoConfig.loadConfig();
        if (!KronoConfig.aiBlockInPrivateChats) {
            return false;
        }
        boolean isPrivate = isSecretChat || (dialogId != 0 && KronoConfig.isDialogOrFolderHidden(account, dialogId));
        if (!isPrivate) {
            return false;
        }
        String baseUrl = KronoConfig.getEffectiveAiBaseUrl();
        return !isEndpointLocal(baseUrl);
    }

    // ==================== Message & Transcript Helpers ====================

    public static boolean hasVoiceTranscription(MessageObject msg) {
        return msg != null
                && msg.messageOwner != null
                && !TextUtils.isEmpty(msg.messageOwner.voiceTranscription);
    }

    public static String extractMessageText(MessageObject msg) {
        if (msg == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        CharSequence text = msg.messageText;
        if (!TextUtils.isEmpty(text) && (msg.messageOwner == null || !TextUtils.isEmpty(msg.messageOwner.message))) {
            String raw = msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.message)
                    ? msg.messageOwner.message
                    : text.toString();
            if (!TextUtils.isEmpty(raw)) {
                sb.append(raw.trim());
            }
        }
        if (sb.length() == 0 && msg.caption != null && !TextUtils.isEmpty(msg.caption.toString().trim())) {
            sb.append(msg.caption.toString().trim());
        }
        if (msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.voiceTranscription)) {
            String tr = msg.messageOwner.voiceTranscription.trim();
            if (!TextUtils.isEmpty(tr)) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append("[").append(LocaleController.getString(R.string.KronoAiVoiceTag)).append("] ").append(tr);
            }
        }
        return sb.toString().trim();
    }

    public static boolean hasReadableContent(MessageObject msg) {
        if (msg == null || msg.messageOwner == null || msg.isDateObject || msg.isSponsored()) {
            return false;
        }
        return !TextUtils.isEmpty(extractMessageText(msg));
    }

    public static String buildConversationTranscript(int account, List<MessageObject> sourceMessages, boolean anonymize, int maxMessages) {
        if (sourceMessages == null || sourceMessages.isEmpty()) {
            return "";
        }
        ArrayList<MessageObject> filtered = new ArrayList<>();
        for (int i = 0; i < sourceMessages.size(); i++) {
            MessageObject m = sourceMessages.get(i);
            if (hasReadableContent(m)) {
                filtered.add(m);
            }
        }
        if (filtered.isEmpty()) {
            return "";
        }
        Collections.sort(filtered, new Comparator<MessageObject>() {
            @Override
            public int compare(MessageObject a, MessageObject b) {
                int da = a.messageOwner != null ? a.messageOwner.date : 0;
                int db = b.messageOwner != null ? b.messageOwner.date : 0;
                if (da != db) {
                    return Integer.compare(da, db);
                }
                return Integer.compare(a.getId(), b.getId());
            }
        });
        int start = maxMessages > 0 && filtered.size() > maxMessages ? filtered.size() - maxMessages : 0;
        Map<Long, String> anonNames = new HashMap<>();
        int nextUserIdx = 0;
        long selfId = UserConfig.getInstance(account).getClientUserId();
        MessagesController mc = MessagesController.getInstance(account);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < filtered.size(); i++) {
            MessageObject m = filtered.get(i);
            String content = extractMessageText(m);
            if (TextUtils.isEmpty(content)) {
                continue;
            }
            String sender = resolveSenderLabel(mc, m, selfId, anonymize, anonNames, nextUserIdx);
            if (anonymize && m.getFromChatId() != selfId && !anonNames.containsKey(m.getFromChatId())) {
                anonNames.put(m.getFromChatId(), sender);
                nextUserIdx++;
            }
            String line = sender + ": " + content + "\n";
            if (sb.length() + line.length() > MAX_INPUT_CHARS) {
                int remaining = MAX_INPUT_CHARS - sb.length();
                if (remaining > 60) {
                    sb.append(line, 0, remaining - 3).append("...");
                }
                break;
            }
            sb.append(line);
        }
        return sb.toString().trim();
    }

    private static String resolveSenderLabel(MessagesController mc, MessageObject msg, long selfId, boolean anonymize, Map<Long, String> anonMap, int nextIndex) {
        long fromId = msg.getFromChatId();
        if (msg.isOutOwner() || fromId == selfId) {
            return LocaleController.getString(R.string.KronoAiSenderYou);
        }
        if (anonymize) {
            String existing = anonMap.get(fromId);
            if (existing != null) {
                return existing;
            }
            char letter = (char) ('A' + (nextIndex % 26));
            int suffix = nextIndex / 26;
            String label = suffix == 0
                    ? LocaleController.formatString(R.string.KronoAiSenderAnon, String.valueOf(letter))
                    : LocaleController.formatString(R.string.KronoAiSenderAnon, letter + String.valueOf(suffix + 1));
            return label;
        }
        if (fromId > 0) {
            TLRPC.User user = mc.getUser(fromId);
            if (user != null) {
                String name = UserObject.getUserName(user);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } else if (fromId < 0) {
            TLRPC.Chat chat = mc.getChat(-fromId);
            if (chat != null && !TextUtils.isEmpty(chat.title)) {
                return chat.title;
            }
        }
        return LocaleController.formatString(R.string.KronoAiSenderAnon, "?");
    }

    // ==================== Prompt Builders ====================

    public static String getResponseLanguageDirective() {
        KronoConfig.loadConfig();
        String lang = KronoConfig.aiResponseLanguage;
        if (TextUtils.isEmpty(lang) || "auto".equalsIgnoreCase(lang)) {
            String appLang = LocaleController.getInstance().getCurrentLocale().getDisplayLanguage(Locale.ENGLISH);
            if (TextUtils.isEmpty(appLang)) {
                appLang = "the same language as the user's message";
            }
            return "Respond in " + appLang + " unless the prompt asks for a specific language.";
        }
        try {
            String name = Locale.forLanguageTag(lang).getDisplayLanguage(Locale.ENGLISH);
            if (!TextUtils.isEmpty(name)) {
                return "Always respond in " + name + ".";
            }
        } catch (Throwable ignore) {
        }
        return "Always respond in language code: " + lang + ".";
    }

    public static AiRequest buildMessageActionRequest(String actionKey, String content, String customInstruction) {
        String langRule = getResponseLanguageDirective();
        String system;
        String user;
        switch (actionKey) {
            case "summarize":
                system = "You are a concise messaging assistant. Summarize the message clearly in short bullet points or 2-3 sentences. Do not invent details. " + langRule;
                user = content;
                break;
            case "explain":
                system = "You are a helpful assistant. Explain the message clearly, highlight key points, dates, tasks, or technical terms simply. " + langRule;
                user = content;
                break;
            case "reply":
                system = "You are a messaging assistant. Write ONE natural, ready-to-send reply to the following message. Output ONLY the reply text without quotes or explanations. " + langRule;
                user = content;
                break;
            case "translate":
                system = "You are a precise translator. Translate the following message naturally while preserving tone and meaning. Output ONLY the translation without extra commentary. " + langRule;
                user = content;
                break;
            case "summarize_chat":
                system = "You are a concise chat summarizer. Summarize the conversation below highlighting: main topics, decisions/agreements, pending questions or action items. Keep it scannable with bullet points. " + langRule;
                user = content;
                break;
            case "proofread":
                system = "You are a copyeditor. Fix grammar, spelling, punctuation, and clarity in the user's draft while preserving the original language and intent. Output ONLY the corrected text without quotes or explanations.";
                user = content;
                break;
            case "tone_formal":
                system = "Rewrite the following draft in a polite, formal, respectful tone in the same language. Output ONLY the rewritten text without quotes or explanations.";
                user = content;
                break;
            case "tone_casual":
                system = "Rewrite the following draft in a warm, friendly, casual tone in the same language. Output ONLY the rewritten text without quotes or explanations.";
                user = content;
                break;
            case "tone_concise":
                system = "Rewrite the following draft to be much shorter, clearer, and direct while keeping the key message in the same language. Output ONLY the rewritten text without quotes or explanations.";
                user = content;
                break;
            case "tone_professional":
                system = "Rewrite the following draft in a clear, confident, professional workplace tone in the same language. Output ONLY the rewritten text without quotes or explanations.";
                user = content;
                break;
            case "compose":
                system = "You are a messaging assistant. Write a ready-to-send chat message following the user's instruction. Output ONLY the message text without quotes or preamble. " + langRule;
                user = !TextUtils.isEmpty(customInstruction) ? customInstruction : content;
                break;
            case "custom":
            default:
                system = "You are a helpful messaging assistant. Follow the user's instruction accurately and concisely. " + langRule;
                if (!TextUtils.isEmpty(content)) {
                    user = (customInstruction != null ? customInstruction.trim() : "") + "\n\n---\n" + content;
                } else {
                    user = customInstruction != null ? customInstruction.trim() : "";
                }
                break;
        }
        return new AiRequest(system, user, KronoConfig.getAiTemperatureValue());
    }

    // ==================== OpenAI-Compatible Provider ====================

    private static class OpenAiCompatibleProvider implements KronoAiProvider {

        @Override
        public RequestHandle streamCompletion(AiRequest request, StreamCallback callback) {
            final AtomicBoolean cancelled = new AtomicBoolean(false);
            final HttpURLConnection[] connHolder = new HttpURLConnection[1];
            final RequestHandle handle = new RequestHandle() {
                @Override
                public void cancel() {
                    cancelled.set(true);
                    HttpURLConnection c = connHolder[0];
                    if (c != null) {
                        Utilities.globalQueue.postRunnable(() -> {
                            try {
                                c.disconnect();
                            } catch (Throwable ignore) {
                            }
                        });
                    }
                }

                @Override
                public boolean isCancelled() {
                    return cancelled.get();
                }
            };

            Utilities.globalQueue.postRunnable(() -> {
                String baseUrl = KronoConfig.getEffectiveAiBaseUrl();
                String urlError = validateEndpointUrl(baseUrl);
                if (urlError != null) {
                    postError(callback, cancelled, urlError);
                    return;
                }
                String model = KronoConfig.getEffectiveAiModel();
                if (TextUtils.isEmpty(model)) {
                    postError(callback, cancelled, LocaleController.getString(R.string.KronoAiErrNoModel));
                    return;
                }
                String apiKey = KronoConfig.getAiApiKey();
                if (KronoConfig.isAiProviderApiKeyRequired(KronoConfig.aiProviderPreset) && TextUtils.isEmpty(apiKey)) {
                    postError(callback, cancelled, LocaleController.getString(R.string.KronoAiErrNoApiKey));
                    return;
                }

                String endpoint = buildEndpoint(baseUrl, "/chat/completions");
                HttpURLConnection conn = null;
                try {
                    JSONObject body = new JSONObject();
                    body.put("model", model);
                    body.put("stream", true);
                    body.put("temperature", request.temperature);
                    JSONArray messages = new JSONArray();
                    if (!TextUtils.isEmpty(request.systemPrompt)) {
                        JSONObject sys = new JSONObject();
                        sys.put("role", "system");
                        sys.put("content", request.systemPrompt);
                        messages.put(sys);
                    }
                    JSONObject usr = new JSONObject();
                    usr.put("role", "user");
                    usr.put("content", request.userPrompt);
                    messages.put(usr);
                    body.put("messages", messages);

                    byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

                    conn = (HttpURLConnection) new URL(endpoint).openConnection();
                    connHolder[0] = conn;
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    conn.setReadTimeout(READ_TIMEOUT_MS);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setRequestProperty("Accept", "text/event-stream, application/json");
                    if (!TextUtils.isEmpty(apiKey)) {
                        conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    }
                    if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_OPENROUTER) {
                        conn.setRequestProperty("HTTP-Referer", "https://kronogram.app");
                        conn.setRequestProperty("X-Title", "KronoGram");
                    }

                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(payload);
                        os.flush();
                    }

                    if (cancelled.get()) {
                        return;
                    }

                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        String errBody = readStreamSafe(conn.getErrorStream());
                        postError(callback, cancelled, formatHttpError(code, errBody));
                        return;
                    }

                    String contentType = conn.getContentType();
                    boolean isSse = contentType != null && contentType.toLowerCase(Locale.US).contains("text/event-stream");
                    StringBuilder fullText = new StringBuilder();

                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        if (isSse) {
                            String line;
                            long lastEmit = 0;
                            while (!cancelled.get() && (line = reader.readLine()) != null) {
                                String trimmed = line.trim();
                                if (trimmed.isEmpty() || trimmed.startsWith(":")) {
                                    continue;
                                }
                                if (trimmed.startsWith("data:")) {
                                    String data = trimmed.substring(5).trim();
                                    if ("[DONE]".equals(data)) {
                                        break;
                                    }
                                    String delta = extractDeltaContent(data);
                                    if (!TextUtils.isEmpty(delta)) {
                                        fullText.append(delta);
                                        long now = System.currentTimeMillis();
                                        if (now - lastEmit >= 35) {
                                            lastEmit = now;
                                            final String snapshot = fullText.toString();
                                            final String d = delta;
                                            AndroidUtilities.runOnUIThread(() -> {
                                                if (!cancelled.get() && callback != null) {
                                                    callback.onDelta(d, snapshot);
                                                }
                                            });
                                        }
                                    }
                                }
                            }
                        } else {
                            // Some local proxies/endpoints ignore stream=true or omit event-stream header
                            StringBuilder raw = new StringBuilder();
                            String line;
                            boolean sawSseLine = false;
                            while (!cancelled.get() && (line = reader.readLine()) != null) {
                                String trimmed = line.trim();
                                if (trimmed.startsWith("data:")) {
                                    sawSseLine = true;
                                    String data = trimmed.substring(5).trim();
                                    if ("[DONE]".equals(data)) {
                                        break;
                                    }
                                    String delta = extractDeltaContent(data);
                                    if (!TextUtils.isEmpty(delta)) {
                                        fullText.append(delta);
                                        final String snapshot = fullText.toString();
                                        final String d = delta;
                                        AndroidUtilities.runOnUIThread(() -> {
                                            if (!cancelled.get() && callback != null) {
                                                callback.onDelta(d, snapshot);
                                            }
                                        });
                                    }
                                } else {
                                    raw.append(line).append('\n');
                                }
                            }
                            if (!sawSseLine && raw.length() > 0) {
                                String parsed = extractFullJsonContent(raw.toString().trim());
                                if (!TextUtils.isEmpty(parsed)) {
                                    fullText.append(parsed);
                                }
                            }
                        }
                    }

                    if (cancelled.get()) {
                        return;
                    }
                    final String finalResult = fullText.toString().trim();
                    if (TextUtils.isEmpty(finalResult)) {
                        postError(callback, cancelled, LocaleController.getString(R.string.KronoAiErrEmptyResponse));
                    } else {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (!cancelled.get() && callback != null) {
                                callback.onComplete(finalResult);
                            }
                        });
                    }
                } catch (Throwable t) {
                    if (!cancelled.get()) {
                        String msg = t.getMessage();
                        if (TextUtils.isEmpty(msg)) {
                            msg = t.getClass().getSimpleName();
                        }
                        postError(callback, cancelled, LocaleController.formatString(R.string.KronoAiErrNetwork, msg));
                    }
                } finally {
                    connHolder[0] = null;
                    if (conn != null) {
                        try {
                            conn.disconnect();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            });
            return handle;
        }

        @Override
        public void fetchModels(ModelsCallback callback) {
            Utilities.globalQueue.postRunnable(() -> {
                String baseUrl = KronoConfig.getEffectiveAiBaseUrl();
                String urlError = validateEndpointUrl(baseUrl);
                if (urlError != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(new ArrayList<>(), urlError);
                    });
                    return;
                }
                String apiKey = KronoConfig.getAiApiKey();
                if (KronoConfig.isAiProviderApiKeyRequired(KronoConfig.aiProviderPreset) && TextUtils.isEmpty(apiKey)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(new ArrayList<>(), LocaleController.getString(R.string.KronoAiErrNoApiKey));
                    });
                    return;
                }
                HttpURLConnection conn = null;
                try {
                    String endpoint = buildEndpoint(baseUrl, "/models");
                    conn = (HttpURLConnection) new URL(endpoint).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Accept", "application/json");
                    if (!TextUtils.isEmpty(apiKey)) {
                        conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    }
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        String err = formatHttpError(code, readStreamSafe(conn.getErrorStream()));
                        AndroidUtilities.runOnUIThread(() -> {
                            if (callback != null) callback.onResult(new ArrayList<>(), err);
                        });
                        return;
                    }
                    String body = readStreamSafe(conn.getInputStream());
                    JSONObject json = new JSONObject(body);
                    JSONArray data = json.optJSONArray("data");
                    final int preset = KronoConfig.aiProviderPreset;
                    ArrayList<String> filteredModels = new ArrayList<>();
                    ArrayList<String> allModels = new ArrayList<>();
                    java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
                    if (data != null) {
                        for (int i = 0; i < data.length(); i++) {
                            JSONObject item = data.optJSONObject(i);
                            if (item != null) {
                                String id = KronoConfig.stripAiModelPrefix(preset, item.optString("id", ""));
                                if (TextUtils.isEmpty(id) || !seen.add(id)) {
                                    continue;
                                }
                                allModels.add(id);
                                if (!isLikelyChatModel(preset, id)) {
                                    continue;
                                }
                                // For OpenRouter, prioritize :free models if many returned
                                if (preset == KronoConfig.AI_PROVIDER_OPENROUTER) {
                                    if (id.endsWith(":free") || "openrouter/free".equals(id)) {
                                        filteredModels.add(id);
                                    }
                                } else {
                                    filteredModels.add(id);
                                }
                            }
                        }
                    }
                    ArrayList<String> models = !filteredModels.isEmpty() ? filteredModels : allModels;
                    Collections.sort(models, String::compareToIgnoreCase);
                    prioritizeRecommendedModels(preset, models);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(models, null);
                    });
                } catch (Throwable t) {
                    String msg = t.getMessage();
                    if (TextUtils.isEmpty(msg)) msg = t.getClass().getSimpleName();
                    final String err = LocaleController.formatString(R.string.KronoAiErrNetwork, msg);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(new ArrayList<>(), err);
                    });
                } finally {
                    if (conn != null) {
                        try {
                            conn.disconnect();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            });
        }

        @Override
        public void testConnection(TestCallback callback) {
            final long start = System.currentTimeMillis();
            AiRequest ping = new AiRequest("Reply with a single word: OK", "Ping", 0.0);
            streamCompletion(ping, new StreamCallback() {
                @Override
                public void onDelta(String chunk, String fullText) {
                }

                @Override
                public void onComplete(String fullText) {
                    long elapsed = Math.max(1, System.currentTimeMillis() - start);
                    if (callback != null) {
                        callback.onResult(true, LocaleController.formatString(R.string.KronoAiTestOk, elapsed), elapsed);
                    }
                }

                @Override
                public void onError(String message) {
                    long elapsed = Math.max(1, System.currentTimeMillis() - start);
                    if (callback != null) {
                        callback.onResult(false, message, elapsed);
                    }
                }
            });
        }

        private static String buildEndpoint(String baseUrl, String suffix) {
            String clean = baseUrl.trim();
            while (clean.endsWith("/")) {
                clean = clean.substring(0, clean.length() - 1);
            }
            if (clean.endsWith(suffix)) {
                return clean;
            }
            return clean + suffix;
        }

        private static String extractDeltaContent(String jsonStr) {
            try {
                JSONObject root = new JSONObject(jsonStr);
                JSONArray choices = root.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject delta = first.optJSONObject("delta");
                        if (delta != null && !delta.isNull("content")) {
                            return delta.optString("content", "");
                        }
                        JSONObject message = first.optJSONObject("message");
                        if (message != null && !message.isNull("content")) {
                            return message.optString("content", "");
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
            return "";
        }

        private static String extractFullJsonContent(String jsonStr) {
            try {
                JSONObject root = new JSONObject(jsonStr);
                JSONArray choices = root.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject message = first.optJSONObject("message");
                        if (message != null && !message.isNull("content")) {
                            return message.optString("content", "");
                        }
                        if (!first.isNull("text")) {
                            return first.optString("text", "");
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
            return "";
        }

        private static String readStreamSafe(InputStream is) {
            if (is == null) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                    if (sb.length() > 32768) {
                        break;
                    }
                }
            } catch (Throwable ignore) {
            }
            return sb.toString().trim();
        }

        private static boolean isLikelyChatModel(int preset, String id) {
            if (TextUtils.isEmpty(id)) {
                return false;
            }
            String lower = id.toLowerCase(Locale.US);
            String[] excludedTokens = new String[]{
                    "whisper", "tts", "playai", "guard", "safeguard", "moderation",
                    "embedding", "embed", "imagen", "veo", "lyria", "aqa",
                    "gecko", "bison", "rerank", "transcribe", "native-audio",
                    "robotics", "computer-use", "deep-research", "speech",
                    "realtime", "audio-preview", "flux", "sdxl", "dall-e",
                    "orpheus", "canopylabs", "compound-beta", "voxtral",
                    "ocr", "vision-only"
            };
            for (String token : excludedTokens) {
                if (lower.contains(token)) {
                    return false;
                }
            }
            if (preset == KronoConfig.AI_PROVIDER_GEMINI) {
                if (lower.startsWith("gemini-1.0")
                        || lower.startsWith("gemini-1.5")
                        || lower.startsWith("gemini-2.0")
                        || lower.startsWith("gemini-2.5")) {
                    return false;
                }
            }
            if (preset == KronoConfig.AI_PROVIDER_MISTRAL && "open-mistral-nemo".equals(lower)) {
                return false;
            }
            return true;
        }

        private static void prioritizeRecommendedModels(int preset, ArrayList<String> models) {
            if (models == null || models.size() <= 1) {
                return;
            }
            String[] preferred = KronoConfig.getPresetAiSuggestedModels(preset);
            if (preferred == null || preferred.length == 0) {
                return;
            }
            int insertPos = 0;
            for (String pref : preferred) {
                int idx = -1;
                for (int i = insertPos; i < models.size(); i++) {
                    if (pref.equalsIgnoreCase(models.get(i))) {
                        idx = i;
                        break;
                    }
                }
                if (idx >= 0) {
                    String found = models.remove(idx);
                    models.add(insertPos++, found);
                }
            }
        }

        private static String extractErrorMessageFromObject(JSONObject obj) {
            if (obj == null) {
                return "";
            }
            JSONObject err = obj.optJSONObject("error");
            if (err != null) {
                String msg = err.optString("message", "").trim();
                if (!TextUtils.isEmpty(msg)) {
                    return msg;
                }
            }
            String msg = obj.optString("message", "").trim();
            if (!TextUtils.isEmpty(msg)) {
                return msg;
            }
            String errStr = obj.optString("error", "").trim();
            if (!TextUtils.isEmpty(errStr) && !errStr.startsWith("{")) {
                return errStr;
            }
            return "";
        }

        private static String formatHttpError(int code, String errBody) {
            String detail = "";
            if (!TextUtils.isEmpty(errBody)) {
                String trimmed = errBody.trim();
                try {
                    if (trimmed.startsWith("[")) {
                        JSONArray arr = new JSONArray(trimmed);
                        for (int i = 0; i < arr.length(); i++) {
                            detail = extractErrorMessageFromObject(arr.optJSONObject(i));
                            if (!TextUtils.isEmpty(detail)) {
                                break;
                            }
                        }
                    } else {
                        detail = extractErrorMessageFromObject(new JSONObject(trimmed));
                    }
                } catch (Throwable ignore) {
                }
                if (TextUtils.isEmpty(detail)) {
                    detail = trimmed.length() > 400 ? trimmed.substring(0, 400) + "…" : trimmed;
                }
            }
            if (code == 401 || code == 403) {
                return LocaleController.getString(R.string.KronoAiErrUnauthorized) + (!TextUtils.isEmpty(detail) ? "\n" + detail : "");
            }
            if (code == 402) {
                return "HTTP 402" + (!TextUtils.isEmpty(detail) ? ": " + detail : "");
            }
            if (code == 429) {
                return LocaleController.getString(R.string.KronoAiErrRateLimit) + (!TextUtils.isEmpty(detail) ? "\n" + detail : "");
            }
            return "HTTP " + code + (!TextUtils.isEmpty(detail) ? ": " + detail : "");
        }

        private static void postError(StreamCallback callback, AtomicBoolean cancelled, String message) {
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled.get() && callback != null) {
                    callback.onError(message);
                }
            });
        }
    }
}
