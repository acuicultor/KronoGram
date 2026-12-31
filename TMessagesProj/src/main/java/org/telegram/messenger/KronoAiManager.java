package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;

import androidx.exifinterface.media.ExifInterface;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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
    private static final int MAX_ERROR_RESPONSE_CHARS = 32768;
    private static final int MAX_MODELS_RESPONSE_CHARS = 2 * 1024 * 1024;
    private static final int MAX_STREAM_OUTPUT_CHARS = 256 * 1024;
    private static final AtomicInteger AI_THREAD_COUNTER = new AtomicInteger(1);
    private static final ExecutorService AI_EXECUTOR = createBoundedAiExecutor();
    private static final ExecutorService AI_CANCEL_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "KronoAiCancel-" + AI_THREAD_COUNTER.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    private static ExecutorService createBoundedAiExecutor() {
        ThreadPoolExecutor exec = new ThreadPoolExecutor(
                4,
                8,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(32),
                r -> {
                    Thread t = new Thread(r, "KronoAiHttp-" + AI_THREAD_COUNTER.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                },
                (r, executor) -> {
                    // Never run blocking network I/O on the Android Main Thread
                    if (!executor.isShutdown()) {
                        Utilities.globalQueue.postRunnable(r);
                    }
                }
        );
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    public interface RequestHandle {
        void cancel();
        boolean isCancelled();
    }

    public interface StreamCallback {
        void onDelta(String chunk, String fullText);
        void onComplete(String fullText);
        void onError(String message);
    }

    public interface ChunkedStreamCallback extends StreamCallback {
        void onStatus(String statusMessage);
    }

    public static class ConversationChunks {
        public final ArrayList<String> chunks;
        public final int messageCount;

        public ConversationChunks(ArrayList<String> chunks, int messageCount) {
            this.chunks = chunks != null ? chunks : new ArrayList<>();
            this.messageCount = messageCount;
        }

        public boolean isEmpty() {
            return chunks.isEmpty();
        }
    }

    public interface ModelsCallback {
        void onResult(ArrayList<String> models, String error);
    }

    public interface TestCallback {
        void onResult(boolean ok, String message, long latencyMs);
    }

    public static class ChatTurn {
        public final String role;
        public final String content;

        public ChatTurn(String role, String content) {
            this.role = role != null ? role : "user";
            this.content = content != null ? content : "";
        }
    }

    public static class AiRequest {
        public final String systemPrompt;
        public final String userPrompt;
        public final double temperature;
        public final String imageDataUrl;
        public final List<ChatTurn> history;

        public AiRequest(String systemPrompt, String userPrompt, double temperature) {
            this(systemPrompt, userPrompt, temperature, null, null);
        }

        public AiRequest(String systemPrompt, String userPrompt, double temperature, String imageDataUrl) {
            this(systemPrompt, userPrompt, temperature, imageDataUrl, null);
        }

        public AiRequest(String systemPrompt, String userPrompt, double temperature, String imageDataUrl, List<ChatTurn> history) {
            this.systemPrompt = systemPrompt != null ? systemPrompt : "";
            this.userPrompt = userPrompt != null ? userPrompt : "";
            this.temperature = temperature;
            this.imageDataUrl = !TextUtils.isEmpty(imageDataUrl) ? imageDataUrl : null;
            this.history = history != null && !history.isEmpty() ? new ArrayList<>(history) : null;
        }
    }

    public interface KronoAiProvider {
        RequestHandle streamCompletion(AiRequest request, StreamCallback callback);
        void fetchModels(ModelsCallback callback);
        void testConnection(TestCallback callback);
    }

    private static final OpenAiCompatibleProvider openAiProvider = new OpenAiCompatibleProvider();
    private static final OnDeviceProvider onDeviceProvider = new OnDeviceProvider();

    public static KronoAiProvider getActiveProvider() {
        KronoConfig.loadConfig();
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
            return onDeviceProvider;
        }
        return openAiProvider;
    }

    // ==================== URL & Privacy Validation ====================

    private static int[] parseStrictIpv4(String h) {
        String[] parts = h.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            String p = parts[i];
            if (p.isEmpty() || p.length() > 3) {
                return null;
            }
            // Reject leading zeros (e.g. 0177.0.0.1) to avoid octal interpretation discrepancies
            if (p.length() > 1 && p.charAt(0) == '0') {
                return null;
            }
            int val = 0;
            for (int j = 0; j < p.length(); j++) {
                char c = p.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                val = val * 10 + (c - '0');
            }
            if (val < 0 || val > 255) {
                return null;
            }
            octets[i] = val;
        }
        return octets;
    }

    private static boolean isValidSingleLabelHostname(String h) {
        if (h.isEmpty() || h.length() > 63 || h.startsWith("-") || h.endsWith("-")) {
            return false;
        }
        // Reject hex-encoded IPv4 literals (e.g. 0x7f000001)
        if (h.startsWith("0x") && h.length() > 2) {
            boolean allHex = true;
            for (int i = 2; i < h.length(); i++) {
                char c = h.charAt(i);
                if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                    allHex = false;
                    break;
                }
            }
            if (allHex) {
                return false;
            }
        }
        boolean hasLetter = false;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            if (c >= 'a' && c <= 'z') {
                hasLetter = true;
            } else if (!((c >= '0' && c <= '9') || c == '-')) {
                return false;
            }
        }
        // Require at least one ASCII letter to reject decimal/octal integer IPv4 addresses (e.g. 134744072)
        return hasLetter;
    }

    public static boolean isLocalHost(String host) {
        if (TextUtils.isEmpty(host)) {
            return false;
        }
        String h = host.toLowerCase(Locale.US).trim();
        if (h.isEmpty()) {
            return false;
        }
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.isEmpty() || h.contains("@") || h.contains("/") || h.contains(" ")) {
            return false;
        }
        if ("localhost".equals(h)) {
            return true;
        }
        if ((h.endsWith(".local") && h.length() > 6)
                || (h.endsWith(".lan") && h.length() > 4)
                || (h.endsWith(".home") && h.length() > 5)) {
            return !h.startsWith(".") && !h.contains("..");
        }
        // IPv6 literals: loopback (::1) and Unique Local Addresses (fc00::/7) only
        if (h.contains(":")) {
            if ("::1".equals(h) || "0:0:0:0:0:0:0:1".equals(h)) {
                return true;
            }
            if (h.matches("^f[cd][0-9a-f]{2}:[0-9a-f:]+$")) {
                return true;
            }
            return false;
        }
        // Strict IPv4 check: loopback (127.0.0.0/8) and RFC1918 private networks only.
        // Excludes ISP-shared CGNAT (100.64.0.0/10), link-local/metadata (169.254.0.0/16),
        // and arbitrary single-label hostnames to prevent cleartext & privacy-bypass leaks.
        if (h.contains(".")) {
            int[] ip = parseStrictIpv4(h);
            if (ip == null) {
                return false;
            }
            int a = ip[0], b = ip[1];
            if (a == 127 || a == 10) {
                return true;
            }
            if (a == 192 && b == 168) {
                return true;
            }
            if (a == 172 && b >= 16 && b <= 31) {
                return true;
            }
            return false;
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
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
            return false;
        }
        boolean isPrivate = isSecretChat
                || (dialogId != 0 && (KronoConfig.isDialogOrFolderHidden(account, dialogId) || KronoConfig.isDialogLocked(account, dialogId)));
        if (!isPrivate) {
            return false;
        }
        String baseUrl = KronoConfig.getEffectiveAiBaseUrl();
        return !isEndpointLocal(baseUrl);
    }

    // ==================== Message & Transcript Helpers ====================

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

    public static ConversationChunks buildConversationChunks(int account, List<MessageObject> sourceMessages, boolean anonymize, int maxMessages) {
        ArrayList<String> chunks = new ArrayList<>();
        if (sourceMessages == null || sourceMessages.isEmpty()) {
            return new ConversationChunks(chunks, 0);
        }
        ArrayList<MessageObject> filtered = new ArrayList<>();
        HashSet<Integer> seenIds = new HashSet<>();
        for (int i = 0; i < sourceMessages.size(); i++) {
            MessageObject m = sourceMessages.get(i);
            if (!hasReadableContent(m)) {
                continue;
            }
            int id = m.getId();
            if (id > 0 && !seenIds.add(id)) {
                continue;
            }
            filtered.add(m);
        }
        if (filtered.isEmpty()) {
            return new ConversationChunks(chunks, 0);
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
        StringBuilder currentChunk = new StringBuilder();
        int includedCount = 0;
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
            if (line.length() > MAX_INPUT_CHARS) {
                line = line.substring(0, MAX_INPUT_CHARS - 4) + "...\n";
            }
            if (currentChunk.length() > 0 && currentChunk.length() + line.length() > MAX_INPUT_CHARS) {
                String finished = currentChunk.toString().trim();
                if (!TextUtils.isEmpty(finished)) {
                    chunks.add(finished);
                }
                currentChunk.setLength(0);
            }
            currentChunk.append(line);
            includedCount++;
        }
        String tail = currentChunk.toString().trim();
        if (!TextUtils.isEmpty(tail)) {
            chunks.add(tail);
        }
        return new ConversationChunks(chunks, includedCount);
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
            TLGen_User user = mc.getUser(fromId);
            if (user != null) {
                String name = UserObject.getUserName(user);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } else if (fromId < 0) {
            TLGen_Chat chat = mc.getChat(-fromId);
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
        return buildMessageActionRequest(actionKey, content, customInstruction, null);
    }

    public static AiRequest buildMessageActionRequest(String actionKey, String content, String customInstruction, String imageDataUrl) {
        String langRule = getResponseLanguageDirective();
        String system;
        String user;
        switch (actionKey != null ? actionKey : "summarize") {
            case "summarize":
                system = "You are a concise messaging assistant. Summarize the message clearly in short bullet points or 2-3 sentences. Do not invent details. " + langRule;
                user = content;
                break;
            case "summarize_voice":
                system = "You are a concise messaging assistant. Summarize this voice message transcript clearly in short bullet points or 2-3 sentences, capturing key takeaways, dates, and action items. Do not invent details. " + langRule;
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
            case "unread_digest":
                system = "You are a personal executive briefing assistant. Summarize these unread messages across multiple chats into a crisp, scannable digest organized by: 1) Urgent or direct requests/questions, 2) Key updates grouped by chat name, 3) Action items. Be concise and accurate. Do not invent details. " + langRule;
                user = content;
                break;
            case "image_describe":
                system = "You are a helpful visual assistant. Describe the image clearly and accurately, highlighting important objects, scenes, visible text, and key details. Do not invent details. " + langRule;
                user = !TextUtils.isEmpty(content)
                        ? "Describe this image clearly.\n\nMessage caption:\n" + content
                        : "Describe this image clearly.";
                break;
            case "image_ocr_translate":
                system = "You are a precise OCR and translation assistant. Extract all visible text from the image cleanly, and if it is in another language, provide a natural translation right below it. Preserve layout where helpful. " + langRule;
                user = !TextUtils.isEmpty(content)
                        ? "Extract all visible text from this image and translate it if needed.\n\nMessage caption:\n" + content
                        : "Extract all visible text from this image and translate it if needed.";
                break;
            case "image_ask":
                system = "You are a helpful visual assistant. Answer the user's question about the image accurately and concisely based on what is visible. Do not invent details. " + langRule;
                String question = !TextUtils.isEmpty(customInstruction) ? customInstruction.trim() : "Describe what is important in this image.";
                user = !TextUtils.isEmpty(content)
                        ? question + "\n\nMessage caption:\n" + content
                        : question;
                break;
            case "doc_summarize":
                system = "You are a concise document analyst. Summarize this document clearly in structured bullet points, covering its purpose, main topics, and key takeaways. Do not invent details. " + langRule;
                user = content;
                break;
            case "doc_key_points":
                system = "You are a helpful document analyst. Explain the key points, important facts, dates, figures, or technical details from this document clearly and concisely. Do not invent details. " + langRule;
                user = content;
                break;
            case "doc_translate":
                system = "You are a precise translator. Translate the following document naturally while preserving its formatting and meaning. Output ONLY the translation without extra commentary. " + langRule;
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
        return new AiRequest(system, user, KronoConfig.getAiTemperatureValue(), imageDataUrl);
    }

    // ==================== Multimodal Photo & Plain-Text Document Helpers ====================

    private static final int MAX_VISION_IMAGE_SIDE = 1024;
    private static final int MAX_VISION_IMAGE_BYTES = 512 * 1024;
    private static final int MAX_DOC_BINARY_SNIFF_BYTES = 8192;
    private static final HashSet<String> SUPPORTED_TEXT_DOC_EXTENSIONS = new HashSet<>(Arrays.asList(
            "pdf", "txt", "md", "markdown", "json", "csv", "tsv", "xml", "log",
            "html", "htm", "css", "yml", "yaml", "toml", "ini", "cfg", "conf",
            "properties", "java", "kt", "kts", "py", "js", "jsx", "ts", "tsx",
            "c", "cc", "cpp", "h", "hpp", "cs", "go", "rs", "rb", "php", "swift",
            "sh", "bash", "zsh", "sql", "gradle", "tex", "srt", "vtt", "diff", "patch"
    ));
    private static final HashSet<String> SUPPORTED_TEXT_DOC_MIMES = new HashSet<>(Arrays.asList(
            "application/pdf", "application/json", "application/xml", "application/javascript",
            "application/x-javascript", "application/yaml", "application/x-yaml",
            "application/toml", "application/x-sh", "application/sql"
    ));

    public static File resolveLocalPhotoFile(int account, MessageObject msg) {
        if (msg == null || msg.messageOwner == null || msg.isSponsored() || msg.isDateObject) {
            return null;
        }
        boolean isRasterImage = msg.isPhoto();
        TLRPC.Document doc = msg.getDocument();
        if (!isRasterImage && doc != null && !msg.isSticker() && !msg.isAnimatedSticker() && !msg.isGif() && !msg.isVideo()) {
            String mime = doc.mime_type != null ? doc.mime_type.toLowerCase(Locale.US) : "";
            if ("image/jpeg".equals(mime) || "image/jpg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime)) {
                isRasterImage = true;
            }
        }
        if (!isRasterImage) {
            return null;
        }
        try {
            FileLoader loader = FileLoader.getInstance(account);
            File file = loader.getPathToMessage(msg.messageOwner);
            if (file != null && file.exists() && file.length() > 0) {
                return file;
            }
            if (doc != null) {
                File attach = loader.getPathToAttach(doc, true);
                if (attach != null && attach.exists() && attach.length() > 0) {
                    return attach;
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    public static boolean canAnalyzePhoto(int account, MessageObject msg) {
        return resolveLocalPhotoFile(account, msg) != null;
    }

    public static void preparePhotoDataUrlAsync(File file, Utilities.Callback2<String, String> callback) {
        AI_EXECUTOR.execute(() -> {
            String dataUrl = null;
            String error = null;
            try {
                dataUrl = encodePhotoToDataUrl(file);
                if (TextUtils.isEmpty(dataUrl)) {
                    error = LocaleController.getString(R.string.KronoAiImageErrRead);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = LocaleController.getString(R.string.KronoAiImageErrRead);
            }
            final String finalUrl = dataUrl;
            final String finalErr = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) {
                    callback.run(finalUrl, finalErr);
                }
            });
        });
    }

    public static String encodePhotoToDataUrl(File file) throws IOException {
        if (file == null || !file.exists() || file.length() <= 0) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        int sampleSize = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / (sampleSize * 2) >= MAX_VISION_IMAGE_SIDE) {
            sampleSize *= 2;
        }

        BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
        decodeOpts.inSampleSize = sampleSize;
        decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), decodeOpts);
        if (decoded == null) {
            return null;
        }

        Bitmap current = decoded;
        try {
            // Apply EXIF orientation if present
            int rotation = 0;
            try {
                ExifInterface exif = new ExifInterface(file.getAbsolutePath());
                int orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (orient == ExifInterface.ORIENTATION_ROTATE_90) {
                    rotation = 90;
                } else if (orient == ExifInterface.ORIENTATION_ROTATE_180) {
                    rotation = 180;
                } else if (orient == ExifInterface.ORIENTATION_ROTATE_270) {
                    rotation = 270;
                }
            } catch (Throwable ignore) {
            }
            if (rotation != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(current, 0, 0, current.getWidth(), current.getHeight(), m, true);
                if (rotated != current) {
                    current.recycle();
                    current = rotated;
                }
            }

            // Downscale to <= MAX_VISION_IMAGE_SIDE on longest edge
            int w = current.getWidth();
            int h = current.getHeight();
            int maxDim = Math.max(w, h);
            if (maxDim > MAX_VISION_IMAGE_SIDE) {
                float scale = (float) MAX_VISION_IMAGE_SIDE / (float) maxDim;
                int targetW = Math.max(1, Math.round(w * scale));
                int targetH = Math.max(1, Math.round(h * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(current, targetW, targetH, true);
                if (scaled != current) {
                    current.recycle();
                    current = scaled;
                }
            }

            byte[] jpegBytes = compressBoundedJpeg(current, MAX_VISION_IMAGE_BYTES);
            if (jpegBytes == null || jpegBytes.length == 0) {
                return null;
            }
            if (jpegBytes.length > MAX_VISION_IMAGE_BYTES) {
                int targetW = Math.max(1, (int) (current.getWidth() * 0.72f));
                int targetH = Math.max(1, (int) (current.getHeight() * 0.72f));
                Bitmap smaller = Bitmap.createScaledBitmap(current, targetW, targetH, true);
                if (smaller != current) {
                    current.recycle();
                    current = smaller;
                }
                jpegBytes = compressBoundedJpeg(current, MAX_VISION_IMAGE_BYTES);
                if (jpegBytes == null || jpegBytes.length == 0) {
                    return null;
                }
            }

            String b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP);
            return "data:image/jpeg;base64," + b64;
        } finally {
            if (current != null && !current.isRecycled()) {
                current.recycle();
            }
        }
    }

    private static byte[] compressBoundedJpeg(Bitmap bitmap, int maxBytes) {
        int[] qualities = new int[]{82, 74, 66, 60};
        byte[] last = null;
        for (int q : qualities) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(64 * 1024);
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)) {
                return null;
            }
            last = baos.toByteArray();
            if (last.length <= maxBytes) {
                return last;
            }
        }
        return last;
    }

    public static String getDocumentDisplayName(TLRPC.Document doc, File file) {
        if (doc != null) {
            String name = FileLoader.getDocumentFileName(doc);
            if (!TextUtils.isEmpty(name)) {
                return name;
            }
        }
        return file != null ? file.getName() : "";
    }

    public static boolean isSupportedTextDocument(TLRPC.Document doc, File file) {
        if (doc == null && file == null) {
            return false;
        }
        String mime = doc != null && doc.mime_type != null ? doc.mime_type.toLowerCase(Locale.US).trim() : "";
        String name = getDocumentDisplayName(doc, file);
        String ext = "";
        if (!TextUtils.isEmpty(name)) {
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < name.length()) {
                ext = name.substring(dot + 1).toLowerCase(Locale.US).trim();
            }
        }
        if (!TextUtils.isEmpty(ext) && SUPPORTED_TEXT_DOC_EXTENSIONS.contains(ext)) {
            return true;
        }
        if (mime.startsWith("text/") || SUPPORTED_TEXT_DOC_MIMES.contains(mime)) {
            return true;
        }
        return false;
    }

    public static File resolveLocalTextDocumentFile(int account, MessageObject msg) {
        if (msg == null || msg.messageOwner == null || msg.isSponsored() || msg.isDateObject) {
            return null;
        }
        if (msg.isPhoto() || msg.isVoice() || msg.isRoundVideo() || msg.isSticker()
                || msg.isAnimatedSticker() || msg.isGif() || msg.isVideo() || msg.isMusic()) {
            return null;
        }
        TLRPC.Document doc = msg.getDocument();
        if (doc == null || !isSupportedTextDocument(doc, null)) {
            return null;
        }
        try {
            FileLoader loader = FileLoader.getInstance(account);
            File file = loader.getPathToMessage(msg.messageOwner);
            if (file != null && file.exists() && file.length() > 0) {
                return file;
            }
            File attach = loader.getPathToAttach(doc, true);
            if (attach != null && attach.exists() && attach.length() > 0) {
                return attach;
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    public static boolean canAnalyzeTextDocument(int account, MessageObject msg) {
        return resolveLocalTextDocumentFile(account, msg) != null;
    }

    public static void readTextDocumentAsync(File file, String fileName, Utilities.Callback2<String, String> callback) {
        AI_EXECUTOR.execute(() -> {
            String resultText = null;
            String error = null;
            try {
                if (file == null || !file.exists() || file.length() <= 0) {
                    error = LocaleController.getString(R.string.KronoAiDocErrRead);
                } else if (isPdfFile(file, fileName)) {
                    String pdfText = extractPdfText(file, MAX_INPUT_CHARS);
                    if (TextUtils.isEmpty(pdfText)) {
                        error = LocaleController.getString(R.string.KronoAiPdfNoSelectableText);
                    } else {
                        StringBuilder header = new StringBuilder();
                        if (!TextUtils.isEmpty(fileName)) {
                            header.append("PDF File: ").append(fileName.trim()).append("\n\n");
                        }
                        header.append(pdfText);
                        resultText = header.toString();
                    }
                } else if (isLikelyBinaryFile(file)) {
                    error = LocaleController.getString(R.string.KronoAiDocBinaryUnsupported);
                } else {
                    String content = readBoundedUtf8Text(file, MAX_INPUT_CHARS);
                    if (TextUtils.isEmpty(content)) {
                        error = LocaleController.getString(R.string.KronoAiDocEmpty);
                    } else {
                        StringBuilder header = new StringBuilder();
                        if (!TextUtils.isEmpty(fileName)) {
                            header.append("File: ").append(fileName.trim()).append("\n\n");
                        }
                        header.append(content);
                        resultText = header.toString();
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = LocaleController.getString(R.string.KronoAiDocErrRead);
            }
            final String finalText = resultText;
            final String finalErr = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) {
                    callback.run(finalText, finalErr);
                }
            });
        });
    }

    private static boolean isPdfFile(File file, String fileName) {
        if (!TextUtils.isEmpty(fileName) && fileName.toLowerCase(Locale.US).trim().endsWith(".pdf")) {
            return true;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] magic = new byte[5];
            int n = fis.read(magic);
            if (n >= 5 && magic[0] == '%' && magic[1] == 'P' && magic[2] == 'D' && magic[3] == 'F' && magic[4] == '-') {
                return true;
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    /**
     * Lightweight, zero-dependency PDF text extractor supporting uncompressed and FlateDecode streams,
     * literal PDF strings, hex strings (including UTF-16BE BOM), and TJ/Tj text operators.
     */
    private static String extractPdfText(File file, int maxChars) throws IOException {
        final int MAX_PDF_READ_BYTES = 6 * 1024 * 1024;
        final int MAX_INFLATE_STREAM_BYTES = 512 * 1024;
        long fileLen = file.length();
        int toRead = (int) Math.min(fileLen, MAX_PDF_READ_BYTES);
        byte[] raw = new byte[toRead];
        try (FileInputStream fis = new FileInputStream(file)) {
            int off = 0;
            while (off < toRead) {
                int r = fis.read(raw, off, toRead - off);
                if (r <= 0) break;
                off += r;
            }
        }
        String latin = new String(raw, StandardCharsets.ISO_8859_1);
        StringBuilder extracted = new StringBuilder(Math.min(maxChars, 16384));

        // Extract stream blocks
        int pos = 0;
        int streamsProcessed = 0;
        while (pos < latin.length() && extracted.length() < maxChars && streamsProcessed < 400) {
            int streamIdx = latin.indexOf("stream", pos);
            if (streamIdx < 0) {
                break;
            }
            // Verify word boundary before "stream"
            if (streamIdx > 0 && Character.isLetterOrDigit(latin.charAt(streamIdx - 1))) {
                pos = streamIdx + 6;
                continue;
            }
            int dataStart = streamIdx + 6;
            if (dataStart < latin.length() && latin.charAt(dataStart) == '\r') {
                dataStart++;
            }
            if (dataStart < latin.length() && latin.charAt(dataStart) == '\n') {
                dataStart++;
            } else {
                pos = streamIdx + 6;
                continue;
            }
            int endStreamIdx = latin.indexOf("endstream", dataStart);
            if (endStreamIdx < 0) {
                break;
            }
            int dataEnd = endStreamIdx;
            while (dataEnd > dataStart && (raw[dataEnd - 1] == '\n' || raw[dataEnd - 1] == '\r')) {
                dataEnd--;
            }
            int dictSearchStart = Math.max(0, streamIdx - 320);
            String dictSnippet = latin.substring(dictSearchStart, streamIdx);
            boolean isFlate = dictSnippet.contains("/FlateDecode") || dictSnippet.contains("/Fl");
            boolean isImage = dictSnippet.contains("/Subtype /Image") || dictSnippet.contains("/Subtype/Image");
            pos = endStreamIdx + 9;
            if (isImage || dataEnd <= dataStart) {
                continue;
            }
            streamsProcessed++;
            String contentStream = null;
            if (isFlate) {
                byte[] inflated = inflatePdfStreamSafe(raw, dataStart, dataEnd - dataStart, MAX_INFLATE_STREAM_BYTES);
                if (inflated != null && inflated.length > 0) {
                    contentStream = new String(inflated, StandardCharsets.ISO_8859_1);
                }
            } else if (dataEnd - dataStart <= MAX_INFLATE_STREAM_BYTES) {
                contentStream = latin.substring(dataStart, dataEnd);
            }
            if (!TextUtils.isEmpty(contentStream) && (contentStream.contains("BT") || contentStream.contains("Tj") || contentStream.contains("TJ"))) {
                parsePdfTextOperators(contentStream, extracted, maxChars);
            }
        }

        // Clean excessive whitespace
        String cleaned = extracted.toString()
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll(" ?\\n ?", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        if (cleaned.length() > maxChars) {
            cleaned = cleaned.substring(0, maxChars) + "\n\n[Truncated at " + maxChars + " characters]";
        }
        return cleaned;
    }

    private static byte[] inflatePdfStreamSafe(byte[] src, int offset, int length, int maxOutBytes) {
        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
        try {
            inflater.setInput(src, offset, length);
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(length * 2, 32768));
            byte[] buf = new byte[4096];
            while (!inflater.finished() && baos.size() < maxOutBytes) {
                int count = inflater.inflate(buf);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                    break;
                }
                baos.write(buf, 0, Math.min(count, maxOutBytes - baos.size()));
            }
            return baos.size() > 0 ? baos.toByteArray() : null;
        } catch (Throwable ignore) {
            return null;
        } finally {
            inflater.end();
        }
    }

    private static void parsePdfTextOperators(String stream, StringBuilder out, int maxChars) {
        int len = stream.length();
        int i = 0;
        boolean inTextObj = false;
        while (i < len && out.length() < maxChars) {
            char c = stream.charAt(i);
            if (!inTextObj) {
                if (c == 'B' && i + 1 < len && stream.charAt(i + 1) == 'T'
                        && (i == 0 || Character.isWhitespace(stream.charAt(i - 1)))
                        && (i + 2 >= len || Character.isWhitespace(stream.charAt(i + 2)))) {
                    inTextObj = true;
                    i += 2;
                    continue;
                }
                i++;
                continue;
            }
            if (c == 'E' && i + 1 < len && stream.charAt(i + 1) == 'T'
                    && (i == 0 || Character.isWhitespace(stream.charAt(i - 1)))
                    && (i + 2 >= len || Character.isWhitespace(stream.charAt(i + 2)))) {
                inTextObj = false;
                if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                    out.append('\n');
                }
                i += 2;
                continue;
            }
            if (c == '(') {
                StringBuilder lit = new StringBuilder();
                i = readPdfLiteralString(stream, i, lit);
                appendPrintablePdfText(out, lit.toString(), maxChars);
                continue;
            }
            if (c == '<' && i + 1 < len && stream.charAt(i + 1) != '<') {
                int close = stream.indexOf('>', i + 1);
                if (close > i + 1 && close - i < 4096) {
                    String decoded = decodePdfHexString(stream.substring(i + 1, close));
                    appendPrintablePdfText(out, decoded, maxChars);
                    i = close + 1;
                    continue;
                }
            }
            if (c == '[') {
                // TJ array: [(hello) -200 (world)] TJ
                i++;
                while (i < len && stream.charAt(i) != ']' && out.length() < maxChars) {
                    char ac = stream.charAt(i);
                    if (ac == '(') {
                        StringBuilder lit = new StringBuilder();
                        i = readPdfLiteralString(stream, i, lit);
                        appendPrintablePdfText(out, lit.toString(), maxChars);
                    } else if (ac == '<' && i + 1 < len && stream.charAt(i + 1) != '<') {
                        int close = stream.indexOf('>', i + 1);
                        if (close > i + 1 && close - i < 4096) {
                            appendPrintablePdfText(out, decodePdfHexString(stream.substring(i + 1, close)), maxChars);
                            i = close + 1;
                        } else {
                            i++;
                        }
                    } else if (ac == '-' || (ac >= '0' && ac <= '9')) {
                        int numStart = i;
                        i++;
                        while (i < len && (Character.isDigit(stream.charAt(i)) || stream.charAt(i) == '.')) {
                            i++;
                        }
                        try {
                            double kern = Double.parseDouble(stream.substring(numStart, i));
                            if (kern < -140.0 && out.length() > 0 && out.charAt(out.length() - 1) != ' ' && out.charAt(out.length() - 1) != '\n') {
                                out.append(' ');
                            }
                        } catch (Throwable ignore) {
                        }
                    } else {
                        i++;
                    }
                }
                if (i < len && stream.charAt(i) == ']') {
                    i++;
                }
                continue;
            }
            if ((c == 'T' && i + 1 < len && (stream.charAt(i + 1) == '*' || stream.charAt(i + 1) == 'd' || stream.charAt(i + 1) == 'D'))
                    || c == '\'') {
                if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                    out.append('\n');
                }
                i += (c == '\'' ? 1 : 2);
                continue;
            }
            i++;
        }
    }

    private static int readPdfLiteralString(String s, int start, StringBuilder out) {
        int i = start + 1;
        int depth = 1;
        int len = s.length();
        while (i < len && depth > 0) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < len) {
                char next = s.charAt(i + 1);
                if (next == 'n') { out.append('\n'); i += 2; }
                else if (next == 'r') { out.append('\n'); i += 2; }
                else if (next == 't') { out.append(' '); i += 2; }
                else if (next == 'b' || next == 'f') { i += 2; }
                else if (next == '\r' || next == '\n') { i += 2; }
                else if (next >= '0' && next <= '7') {
                    int oct = next - '0';
                    int consumed = 1;
                    if (i + 2 < len && s.charAt(i + 2) >= '0' && s.charAt(i + 2) <= '7') {
                        oct = oct * 8 + (s.charAt(i + 2) - '0');
                        consumed++;
                        if (i + 3 < len && s.charAt(i + 3) >= '0' && s.charAt(i + 3) <= '7') {
                            oct = oct * 8 + (s.charAt(i + 3) - '0');
                            consumed++;
                        }
                    }
                    out.append((char) (oct & 0xFF));
                    i += 1 + consumed;
                } else {
                    out.append(next);
                    i += 2;
                }
            } else if (c == '(') {
                depth++;
                out.append(c);
                i++;
            } else if (c == ')') {
                depth--;
                if (depth > 0) {
                    out.append(c);
                }
                i++;
            } else {
                out.append(c);
                i++;
            }
        }
        return i;
    }

    private static String decodePdfHexString(String hexRaw) {
        StringBuilder hex = new StringBuilder(hexRaw.length());
        for (int i = 0; i < hexRaw.length(); i++) {
            char c = hexRaw.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')) {
                hex.append(c);
            }
        }
        if (hex.length() < 2) {
            return "";
        }
        if ((hex.length() & 1) == 1) {
            hex.append('0');
        }
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            bytes[i] = (byte) ((hi << 4) | lo);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private static void appendPrintablePdfText(StringBuilder out, String text, int maxChars) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        int printable = 0;
        StringBuilder filtered = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\t' || (c >= 0x20 && c != 0x7F && !Character.isISOControl(c))) {
                filtered.append(c);
                if (!Character.isWhitespace(c)) {
                    printable++;
                }
            }
        }
        if (printable == 0 && filtered.length() == 0) {
            return;
        }
        if (out.length() + filtered.length() > maxChars) {
            int remain = maxChars - out.length();
            if (remain > 0) {
                out.append(filtered, 0, remain);
            }
        } else {
            out.append(filtered);
        }
    }

    private static boolean isLikelyBinaryFile(File file) throws IOException {
        byte[] buf = new byte[MAX_DOC_BINARY_SNIFF_BYTES];
        int read;
        try (FileInputStream fis = new FileInputStream(file)) {
            read = fis.read(buf);
        }
        if (read <= 0) {
            return false;
        }
        int suspiciousControl = 0;
        for (int i = 0; i < read; i++) {
            int b = buf[i] & 0xFF;
            if (b == 0x00) {
                return true;
            }
            if (b < 0x09 || (b > 0x0D && b < 0x20 && b != 0x1B)) {
                suspiciousControl++;
            }
        }
        return suspiciousControl > (read / 10);
    }

    private static String readBoundedUtf8Text(File file, int maxChars) throws IOException {
        StringBuilder sb = new StringBuilder(Math.min(maxChars, 16384));
        char[] cbuf = new char[4096];
        boolean truncated = false;
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            int n;
            while ((n = reader.read(cbuf)) != -1) {
                if (sb.length() + n > maxChars) {
                    int remain = maxChars - sb.length();
                    if (remain > 0) {
                        sb.append(cbuf, 0, remain);
                    }
                    truncated = true;
                    break;
                }
                sb.append(cbuf, 0, n);
            }
        }
        String text = sb.toString();
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        text = text.trim();
        if (TextUtils.isEmpty(text)) {
            return "";
        }
        if (truncated) {
            text = text + "\n\n[Truncated at " + maxChars + " characters]";
        }
        return text;
    }

    private static AiRequest buildChunkDigestRequest(String chunkContent, int chunkIndex, int totalChunks, boolean isRawConversation, String actionKey, String customInstruction) {
        String langRule = getResponseLanguageDirective();
        String focus = "";
        if ("explain".equals(actionKey)) {
            focus = " Focus especially on key points, dates, tasks, and important details.";
        } else if ("reply".equals(actionKey)) {
            focus = " Focus especially on questions, requests, or topics that require a reply.";
        } else if ("custom".equals(actionKey) && !TextUtils.isEmpty(customInstruction)) {
            focus = " Keep details relevant to this user goal: " + customInstruction.trim();
        }
        String kind = isRawConversation ? "chronological segment" : "merged digest";
        String system = "You are analyzing " + kind + " " + (chunkIndex + 1) + " of " + totalChunks
                + " from a long chat conversation. Extract a concise, faithful bullet-point digest preserving main topics, key facts, decisions/agreements, pending questions, action items, dates, and who said what. Do not invent details."
                + focus + " " + langRule;
        return new AiRequest(system, chunkContent, KronoConfig.getAiTemperatureValue());
    }

    private static AiRequest buildFinalSynthesisRequest(String combinedDigests, int totalOriginalChunks, String actionKey, String customInstruction) {
        String langRule = getResponseLanguageDirective();
        String system;
        String user = combinedDigests;
        switch (actionKey != null ? actionKey : "summarize_chat") {
            case "explain":
                system = "Below are chronological digests covering " + totalOriginalChunks
                        + " segments of a chat conversation. Synthesize one clear, cohesive list of the key points, dates, tasks, and important details without repeating yourself. Do not invent details. " + langRule;
                break;
            case "reply":
                system = "Below are chronological digests covering " + totalOriginalChunks
                        + " segments of a chat conversation. Write ONE natural, ready-to-send reply addressing the key open points or latest messages. Output ONLY the reply text without quotes or explanations. " + langRule;
                break;
            case "custom":
                system = "Below are chronological digests covering " + totalOriginalChunks
                        + " segments of a chat conversation. Follow the user's instruction accurately and concisely based on the full conversation. " + langRule;
                user = (customInstruction != null ? customInstruction.trim() : "") + "\n\n---\n" + combinedDigests;
                break;
            case "unread_digest":
                system = "Below are partial digests of unread messages across multiple chats. Combine them into ONE crisp executive briefing organized by: 1) Urgent or direct requests/questions, 2) Key updates grouped by chat name, 3) Action items. Avoid repetition. " + langRule;
                break;
            case "summarize_chat":
            default:
                system = "Below are chronological digests covering " + totalOriginalChunks
                        + " segments of a chat conversation. Combine them into ONE cohesive, well-structured summary highlighting: main topics, decisions/agreements, and pending questions or action items. Avoid repetition and keep it scannable with bullet points. " + langRule;
                break;
        }
        return new AiRequest(system, user, KronoConfig.getAiTemperatureValue());
    }

    public static RequestHandle streamConversationAction(List<String> chunks, String actionKey, String customInstruction, ChunkedStreamCallback callback) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicReference<RequestHandle> currentInner = new AtomicReference<>(null);
        final RequestHandle composite = new RequestHandle() {
            @Override
            public void cancel() {
                cancelled.set(true);
                RequestHandle inner = currentInner.getAndSet(null);
                if (inner != null) {
                    inner.cancel();
                }
            }

            @Override
            public boolean isCancelled() {
                return cancelled.get();
            }
        };

        if (chunks == null || chunks.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled.get() && callback != null) {
                    callback.onError(LocaleController.getString(R.string.KronoAiNoReadableMessages));
                }
            });
            return composite;
        }

        if (chunks.size() == 1) {
            AiRequest req = buildMessageActionRequest(actionKey, chunks.get(0), customInstruction);
            setInnerHandle(cancelled, currentInner, getActiveProvider().streamCompletion(req, callback));
            return composite;
        }

        final int originalTotal = chunks.size();
        runChunkedReducePass(new ArrayList<>(chunks), true, 0, originalTotal, actionKey, customInstruction, cancelled, currentInner, callback);
        return composite;
    }

    private static void setInnerHandle(AtomicBoolean cancelled, AtomicReference<RequestHandle> currentInner, RequestHandle handle) {
        currentInner.set(handle);
        if (cancelled.get() && handle != null) {
            handle.cancel();
        }
    }

    private static void runChunkedReducePass(
            ArrayList<String> blocks,
            boolean isRawConversation,
            int passNumber,
            int originalTotalChunks,
            String actionKey,
            String customInstruction,
            AtomicBoolean cancelled,
            AtomicReference<RequestHandle> currentInner,
            ChunkedStreamCallback callback
    ) {
        final ArrayList<String> partials = new ArrayList<>(blocks.size());
        processNextChunk(blocks, 0, partials, isRawConversation, passNumber, originalTotalChunks, actionKey, customInstruction, cancelled, currentInner, callback);
    }

    private static void processNextChunk(
            ArrayList<String> blocks,
            int idx,
            ArrayList<String> partials,
            boolean isRawConversation,
            int passNumber,
            int originalTotalChunks,
            String actionKey,
            String customInstruction,
            AtomicBoolean cancelled,
            AtomicReference<RequestHandle> currentInner,
            ChunkedStreamCallback callback
    ) {
        if (cancelled.get()) {
            return;
        }
        final int total = blocks.size();
        AndroidUtilities.runOnUIThread(() -> {
            if (!cancelled.get() && callback != null) {
                callback.onStatus(LocaleController.formatString(R.string.KronoAiAnalyzingChunk, idx + 1, total));
            }
        });
        AiRequest chunkReq = buildChunkDigestRequest(blocks.get(idx), idx, total, isRawConversation, actionKey, customInstruction);
        RequestHandle h = getActiveProvider().streamCompletion(chunkReq, new StreamCallback() {
            @Override
            public void onDelta(String chunk, String fullText) {
                // Intermediate chunk digest is buffered silently while status reports block progress.
            }

            @Override
            public void onComplete(String fullText) {
                if (cancelled.get()) {
                    return;
                }
                partials.add("[Part " + (idx + 1) + "/" + total + "]\n" + fullText.trim());
                if (idx + 1 < total) {
                    processNextChunk(blocks, idx + 1, partials, isRawConversation, passNumber, originalTotalChunks, actionKey, customInstruction, cancelled, currentInner, callback);
                    return;
                }
                StringBuilder combined = new StringBuilder();
                for (int i = 0; i < partials.size(); i++) {
                    if (i > 0) {
                        combined.append("\n\n");
                    }
                    combined.append(partials.get(i));
                }
                if (combined.length() > MAX_INPUT_CHARS && partials.size() > 1 && passNumber < 3) {
                    ArrayList<String> superBlocks = new ArrayList<>();
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < partials.size(); i++) {
                        String p = partials.get(i);
                        if (p.length() > MAX_INPUT_CHARS) {
                            p = p.substring(0, MAX_INPUT_CHARS - 3) + "...";
                        }
                        if (sb.length() > 0 && sb.length() + p.length() + 2 > MAX_INPUT_CHARS) {
                            superBlocks.add(sb.toString().trim());
                            sb.setLength(0);
                        }
                        if (sb.length() > 0) {
                            sb.append("\n\n");
                        }
                        sb.append(p);
                    }
                    if (sb.length() > 0) {
                        superBlocks.add(sb.toString().trim());
                    }
                    if (superBlocks.size() > 1) {
                        runChunkedReducePass(superBlocks, false, passNumber + 1, originalTotalChunks, actionKey, customInstruction, cancelled, currentInner, callback);
                        return;
                    }
                }
                String finalInput = combined.toString().trim();
                if (finalInput.length() > MAX_INPUT_CHARS) {
                    finalInput = finalInput.substring(0, MAX_INPUT_CHARS - 3) + "...";
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get() && callback != null) {
                        callback.onStatus(LocaleController.getString(R.string.KronoAiCombiningSummary));
                    }
                });
                AiRequest synthReq = buildFinalSynthesisRequest(finalInput, originalTotalChunks, actionKey, customInstruction);
                RequestHandle synthHandle = getActiveProvider().streamCompletion(synthReq, new StreamCallback() {
                    @Override
                    public void onDelta(String chunk, String fullText) {
                        if (!cancelled.get() && callback != null) {
                            callback.onDelta(chunk, fullText);
                        }
                    }

                    @Override
                    public void onComplete(String fullText) {
                        if (!cancelled.get() && callback != null) {
                            callback.onComplete(fullText);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!cancelled.get() && callback != null) {
                            callback.onError(message);
                        }
                    }
                });
                setInnerHandle(cancelled, currentInner, synthHandle);
            }

            @Override
            public void onError(String message) {
                if (!cancelled.get() && callback != null) {
                    callback.onError(message);
                }
            }
        });
        setInnerHandle(cancelled, currentInner, h);
    }

    // ==================== OpenAI-Compatible Provider ====================

    private static class OpenAiCompatibleProvider implements KronoAiProvider {

        @Override
        public RequestHandle streamCompletion(AiRequest request, StreamCallback callback) {
            final AtomicBoolean cancelled = new AtomicBoolean(false);
            final AtomicReference<HttpURLConnection> connRef = new AtomicReference<>(null);
            final RequestHandle handle = new RequestHandle() {
                @Override
                public void cancel() {
                    cancelled.set(true);
                    HttpURLConnection c = connRef.getAndSet(null);
                    if (c != null) {
                        AI_CANCEL_EXECUTOR.execute(() -> {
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

            AI_EXECUTOR.execute(() -> {
                final int preset = KronoConfig.aiProviderPreset;
                String baseUrl = normalizeLocalBaseUrl(preset, KronoConfig.getEffectiveAiBaseUrl());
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
                if (KronoConfig.isAiProviderApiKeyRequired(preset) && TextUtils.isEmpty(apiKey)) {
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
                    if (request.history != null && !request.history.isEmpty()) {
                        for (int hIdx = 0; hIdx < request.history.size(); hIdx++) {
                            ChatTurn turn = request.history.get(hIdx);
                            if (turn == null || TextUtils.isEmpty(turn.content)) {
                                continue;
                            }
                            JSONObject histMsg = new JSONObject();
                            histMsg.put("role", turn.role);
                            histMsg.put("content", turn.content);
                            messages.put(histMsg);
                        }
                    }
                    JSONObject usr = new JSONObject();
                    usr.put("role", "user");
                    if (!TextUtils.isEmpty(request.imageDataUrl)) {
                        JSONArray contentParts = new JSONArray();
                        JSONObject textPart = new JSONObject();
                        textPart.put("type", "text");
                        textPart.put("text", request.userPrompt);
                        contentParts.put(textPart);

                        JSONObject imgUrlObj = new JSONObject();
                        imgUrlObj.put("url", request.imageDataUrl);
                        JSONObject imgPart = new JSONObject();
                        imgPart.put("type", "image_url");
                        imgPart.put("image_url", imgUrlObj);
                        contentParts.put(imgPart);

                        usr.put("content", contentParts);
                    } else {
                        usr.put("content", request.userPrompt);
                    }
                    messages.put(usr);
                    body.put("messages", messages);

                    byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

                    conn = !isEndpointLocal(endpoint)
                            ? KronoTranslateManager.openProxiedConnection(endpoint)
                            : (HttpURLConnection) new URL(endpoint).openConnection();
                    connRef.set(conn);
                    if (cancelled.get()) {
                        return;
                    }
                    conn.setRequestMethod("POST");
                    conn.setInstanceFollowRedirects(false);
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
                                        if (fullText.length() + delta.length() > MAX_STREAM_OUTPUT_CHARS) {
                                            int remaining = MAX_STREAM_OUTPUT_CHARS - fullText.length();
                                            if (remaining > 0) {
                                                fullText.append(delta, 0, remaining);
                                            }
                                            break;
                                        }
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
                            long lastEmit = 0;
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
                                        if (fullText.length() + delta.length() > MAX_STREAM_OUTPUT_CHARS) {
                                            int remaining = MAX_STREAM_OUTPUT_CHARS - fullText.length();
                                            if (remaining > 0) {
                                                fullText.append(delta, 0, remaining);
                                            }
                                            break;
                                        }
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
                                } else {
                                    if (raw.length() < MAX_STREAM_OUTPUT_CHARS) {
                                        raw.append(line).append('\n');
                                    } else {
                                        break;
                                    }
                                }
                            }
                            if (!sawSseLine && raw.length() > 0) {
                                String parsed = extractFullJsonContent(raw.toString().trim());
                                if (!TextUtils.isEmpty(parsed)) {
                                    if (parsed.length() > MAX_STREAM_OUTPUT_CHARS) {
                                        parsed = parsed.substring(0, MAX_STREAM_OUTPUT_CHARS);
                                    }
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
                        if (preset == KronoConfig.AI_PROVIDER_LOCAL) {
                            postError(callback, cancelled, LocaleController.formatString(R.string.KronoAiLocalErrUnreachableHelp, baseUrl, msg));
                        } else {
                            postError(callback, cancelled, LocaleController.formatString(R.string.KronoAiErrNetwork, msg));
                        }
                    }
                } finally {
                    connRef.set(null);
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
            AI_EXECUTOR.execute(() -> {
                final int preset = KronoConfig.aiProviderPreset;
                String baseUrl = normalizeLocalBaseUrl(preset, KronoConfig.getEffectiveAiBaseUrl());
                String urlError = validateEndpointUrl(baseUrl);
                if (urlError != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(new ArrayList<>(), urlError);
                    });
                    return;
                }
                String apiKey = KronoConfig.getAiApiKey();
                if (KronoConfig.isAiProviderApiKeyRequired(preset) && TextUtils.isEmpty(apiKey)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(new ArrayList<>(), LocaleController.getString(R.string.KronoAiErrNoApiKey));
                    });
                    return;
                }
                HttpURLConnection conn = null;
                try {
                    String endpoint = buildEndpoint(baseUrl, "/models");
                    conn = !isEndpointLocal(endpoint)
                            ? KronoTranslateManager.openProxiedConnection(endpoint)
                            : (HttpURLConnection) new URL(endpoint).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Accept", "application/json");
                    if (!TextUtils.isEmpty(apiKey)) {
                        conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                    }
                    int code = conn.getResponseCode();
                    ArrayList<String> models = null;
                    String primaryErr = null;
                    if (code >= 200 && code < 300) {
                        String body = readStreamSafe(conn.getInputStream(), MAX_MODELS_RESPONSE_CHARS);
                        models = parseOpenAiModelsList(body, preset);
                    } else {
                        primaryErr = formatHttpError(code, readStreamSafe(conn.getErrorStream()));
                    }

                    if ((models == null || models.isEmpty()) && preset == KronoConfig.AI_PROVIDER_LOCAL) {
                        ArrayList<String> ollamaModels = tryFetchOllamaTags(baseUrl);
                        if (ollamaModels != null) {
                            models = ollamaModels;
                            primaryErr = null;
                        }
                    }

                    if (primaryErr != null && models == null) {
                        final String finalErr = primaryErr;
                        AndroidUtilities.runOnUIThread(() -> {
                            if (callback != null) callback.onResult(new ArrayList<>(), finalErr);
                        });
                        return;
                    }
                    final ArrayList<String> finalModels = models != null ? models : new ArrayList<>();
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) callback.onResult(finalModels, null);
                    });
                } catch (Throwable t) {
                    if (preset == KronoConfig.AI_PROVIDER_LOCAL) {
                        ArrayList<String> ollamaModels = tryFetchOllamaTags(baseUrl);
                        if (ollamaModels != null) {
                            AndroidUtilities.runOnUIThread(() -> {
                                if (callback != null) callback.onResult(ollamaModels, null);
                            });
                            return;
                        }
                    }
                    String msg = t.getMessage();
                    if (TextUtils.isEmpty(msg)) msg = t.getClass().getSimpleName();
                    final String err = preset == KronoConfig.AI_PROVIDER_LOCAL
                            ? LocaleController.formatString(R.string.KronoAiLocalErrUnreachableHelp, baseUrl, msg)
                            : LocaleController.formatString(R.string.KronoAiErrNetwork, msg);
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

        private static ArrayList<String> parseOpenAiModelsList(String body, int preset) {
            ArrayList<String> filteredModels = new ArrayList<>();
            ArrayList<String> allModels = new ArrayList<>();
            try {
                JSONObject json = new JSONObject(body);
                JSONArray data = json.optJSONArray("data");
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
            } catch (Throwable ignore) {
                return null;
            }
            ArrayList<String> models = !filteredModels.isEmpty() ? filteredModels : allModels;
            Collections.sort(models, String::compareToIgnoreCase);
            prioritizeRecommendedModels(preset, models);
            return models;
        }

        private static ArrayList<String> tryFetchOllamaTags(String baseUrl) {
            HttpURLConnection conn = null;
            try {
                String root = baseUrl;
                if (root.endsWith("/v1")) {
                    root = root.substring(0, root.length() - 3);
                }
                while (root.endsWith("/")) {
                    root = root.substring(0, root.length() - 1);
                }
                String tagsUrl = root + "/api/tags";
                conn = !isEndpointLocal(tagsUrl)
                        ? KronoTranslateManager.openProxiedConnection(tagsUrl)
                        : (HttpURLConnection) new URL(tagsUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("Accept", "application/json");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    return null;
                }
                String body = readStreamSafe(conn.getInputStream(), MAX_MODELS_RESPONSE_CHARS);
                JSONObject json = new JSONObject(body);
                JSONArray modelsArr = json.optJSONArray("models");
                if (modelsArr == null) {
                    return null;
                }
                ArrayList<String> out = new ArrayList<>();
                for (int i = 0; i < modelsArr.length(); i++) {
                    JSONObject item = modelsArr.optJSONObject(i);
                    if (item != null) {
                        String name = item.optString("name", "").trim();
                        if (!TextUtils.isEmpty(name) && !out.contains(name)) {
                            out.add(name);
                        }
                    }
                }
                Collections.sort(out, String::compareToIgnoreCase);
                return out;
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

        @Override
        public void testConnection(TestCallback callback) {
            final long start = System.currentTimeMillis();
            final int preset = KronoConfig.aiProviderPreset;
            if (preset == KronoConfig.AI_PROVIDER_LOCAL) {
                fetchModels((models, error) -> {
                    if (error != null && (models == null || models.isEmpty())) {
                        long elapsed = Math.max(1, System.currentTimeMillis() - start);
                        if (callback != null) {
                            callback.onResult(false, error, elapsed);
                        }
                        return;
                    }
                    String targetModel = KronoConfig.getEffectiveAiModel();
                    if (models != null && !models.isEmpty() && !TextUtils.isEmpty(targetModel)) {
                        boolean found = false;
                        for (String m : models) {
                            if (targetModel.equalsIgnoreCase(m)) {
                                found = true;
                                break;
                            }
                        }
                        if (!found) {
                            StringBuilder avail = new StringBuilder();
                            int lim = Math.min(4, models.size());
                            for (int i = 0; i < lim; i++) {
                                if (i > 0) avail.append(", ");
                                avail.append(models.get(i));
                            }
                            if (models.size() > lim) {
                                avail.append("…");
                            }
                            long elapsed = Math.max(1, System.currentTimeMillis() - start);
                            if (callback != null) {
                                callback.onResult(false, LocaleController.formatString(
                                        R.string.KronoAiLocalErrModelNotPulled,
                                        normalizeLocalBaseUrl(preset, KronoConfig.getEffectiveAiBaseUrl()),
                                        targetModel,
                                        avail.toString()
                                ), elapsed);
                            }
                            return;
                        }
                    }
                    runPingCompletion(start, callback);
                });
                return;
            }
            runPingCompletion(start, callback);
        }

        private void runPingCompletion(long start, TestCallback callback) {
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

        private static String normalizeLocalBaseUrl(int preset, String rawBaseUrl) {
            if (TextUtils.isEmpty(rawBaseUrl)) {
                return "";
            }
            String clean = rawBaseUrl.trim();
            while (clean.endsWith("/")) {
                clean = clean.substring(0, clean.length() - 1);
            }
            if (preset == KronoConfig.AI_PROVIDER_LOCAL) {
                try {
                    Uri u = Uri.parse(clean);
                    String path = u.getPath();
                    if (TextUtils.isEmpty(path) || "/".equals(path)) {
                        return clean + "/v1";
                    }
                } catch (Throwable ignore) {
                }
            }
            return clean;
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
            return readStreamSafe(is, MAX_ERROR_RESPONSE_CHARS);
        }

        private static String readStreamSafe(InputStream is, int maxChars) {
            if (is == null || maxChars <= 0) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                int read;
                while (sb.length() < maxChars && (read = reader.read(buf, 0, Math.min(buf.length, maxChars - sb.length()))) != -1) {
                    if (read > 0) {
                        sb.append(buf, 0, read);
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

    // ==================== On-Device Offline GGUF Provider ====================

    private static class OnDeviceProvider implements KronoAiProvider {

        @Override
        public RequestHandle streamCompletion(AiRequest request, StreamCallback callback) {
            final AtomicBoolean cancelled = new AtomicBoolean(false);
            final RequestHandle handle = new RequestHandle() {
                @Override
                public void cancel() {
                    cancelled.set(true);
                }

                @Override
                public boolean isCancelled() {
                    return cancelled.get();
                }
            };
            AI_EXECUTOR.execute(() -> {
                if (request != null && !TextUtils.isEmpty(request.imageDataUrl)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled.get() && callback != null) {
                            callback.onError(LocaleController.getString(R.string.KronoAiLocalErrNoVision));
                        }
                    });
                    return;
                }
                File modelFile = KronoLocalModelManager.resolveActiveModelFile();
                if (modelFile == null || !KronoLocalModelManager.isValidGgufFile(modelFile)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled.get() && callback != null) {
                            callback.onError(LocaleController.getString(R.string.KronoAiLocalErrNoModel));
                        }
                    });
                    return;
                }
                KronoLocalLlmEngine.generateStreaming(modelFile, request, cancelled, callback);
            });
            return handle;
        }

        @Override
        public void fetchModels(ModelsCallback callback) {
            AI_EXECUTOR.execute(() -> {
                ArrayList<String> out = new ArrayList<>(KronoLocalModelManager.getDownloadedModelIds());
                for (KronoLocalModelManager.LocalModelSpec spec : KronoLocalModelManager.getCatalog()) {
                    if (!out.contains(spec.id)) {
                        out.add(spec.id);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (callback != null) {
                        callback.onResult(out, null);
                    }
                });
            });
        }

        @Override
        public void testConnection(TestCallback callback) {
            final long start = System.currentTimeMillis();
            AI_EXECUTOR.execute(() -> {
                File modelFile = KronoLocalModelManager.resolveActiveModelFile();
                if (modelFile == null || !KronoLocalModelManager.isValidGgufFile(modelFile)) {
                    long elapsed = Math.max(1, System.currentTimeMillis() - start);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) {
                            callback.onResult(false, LocaleController.getString(R.string.KronoAiLocalErrNoModel), elapsed);
                        }
                    });
                    return;
                }
                try {
                    String summary = KronoLocalLlmEngine.verifyModelLoads(modelFile);
                    long elapsed = Math.max(1, System.currentTimeMillis() - start);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) {
                            callback.onResult(true, LocaleController.formatString(R.string.KronoAiTestOk, elapsed) + "\n" + summary, elapsed);
                        }
                    });
                } catch (Throwable t) {
                    long elapsed = Math.max(1, System.currentTimeMillis() - start);
                    String msg = !TextUtils.isEmpty(t.getMessage()) ? t.getMessage() : t.getClass().getSimpleName();
                    AndroidUtilities.runOnUIThread(() -> {
                        if (callback != null) {
                            callback.onResult(false, LocaleController.formatString(R.string.KronoAiLocalErrInference, msg), elapsed);
                        }
                    });
                }
            });
        }
    }
}
