package org.telegram.messenger;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java on-device quantized LLM inference engine reading external GGUF v2/v3 model files
 * via memory-mapped I/O ({@link MappedByteBuffer}). Supports Llama (including SmolLM2) and Qwen2
 * architectures across Q4_0, Q4_1, Q5_0, Q5_1, Q8_0, Q4_K, Q5_K, Q6_K, F16, BF16, and F32 tensors.
 */
public final class KronoLocalLlmEngine {

    private static final int GGUF_MAGIC = 0x46554747; // "GGUF" little-endian

    // GGML tensor types
    private static final int GGML_TYPE_F32 = 0;
    private static final int GGML_TYPE_F16 = 1;
    private static final int GGML_TYPE_Q4_0 = 2;
    private static final int GGML_TYPE_Q4_1 = 3;
    private static final int GGML_TYPE_Q5_0 = 6;
    private static final int GGML_TYPE_Q5_1 = 7;
    private static final int GGML_TYPE_Q8_0 = 8;
    private static final int GGML_TYPE_Q4_K = 12;
    private static final int GGML_TYPE_Q5_K = 13;
    private static final int GGML_TYPE_Q6_K = 14;
    private static final int GGML_TYPE_BF16 = 30;

    // GGUF metadata value types
    private static final int GGUF_TYPE_UINT8 = 0;
    private static final int GGUF_TYPE_INT8 = 1;
    private static final int GGUF_TYPE_UINT16 = 2;
    private static final int GGUF_TYPE_INT16 = 3;
    private static final int GGUF_TYPE_UINT32 = 4;
    private static final int GGUF_TYPE_INT32 = 5;
    private static final int GGUF_TYPE_FLOAT32 = 6;
    private static final int GGUF_TYPE_BOOL = 7;
    private static final int GGUF_TYPE_STRING = 8;
    private static final int GGUF_TYPE_ARRAY = 9;
    private static final int GGUF_TYPE_UINT64 = 10;
    private static final int GGUF_TYPE_INT64 = 11;
    private static final int GGUF_TYPE_FLOAT64 = 12;

    private static final int WORKER_COUNT = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));
    private static final AtomicInteger WORKER_ID = new AtomicInteger(1);
    private static final ExecutorService MATMUL_POOL = createMatmulPool();

    private static ExecutorService createMatmulPool() {
        ThreadPoolExecutor exec = new ThreadPoolExecutor(
                WORKER_COUNT,
                WORKER_COUNT,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(),
                r -> {
                    Thread t = new Thread(r, "KronoLlmMath-" + WORKER_ID.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                }
        );
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    private static final float[] F16_TO_F32 = new float[65536];

    static {
        for (int i = 0; i < 65536; i++) {
            F16_TO_F32[i] = halfBitsToFloat(i);
        }
    }

    private static float halfBitsToFloat(int h) {
        int sign = (h & 0x8000) << 16;
        int exp = (h >>> 10) & 0x1F;
        int mant = h & 0x03FF;
        if (exp == 0) {
            if (mant == 0) {
                return Float.intBitsToFloat(sign);
            }
            while ((mant & 0x0400) == 0) {
                mant <<= 1;
                exp--;
            }
            exp++;
            mant &= ~0x0400;
            return Float.intBitsToFloat(sign | ((exp + 112) << 23) | (mant << 13));
        } else if (exp == 31) {
            return Float.intBitsToFloat(sign | 0x7F800000 | (mant << 13));
        }
        return Float.intBitsToFloat(sign | ((exp + 112) << 23) | (mant << 13));
    }

    private static final Object MODEL_LOCK = new Object();
    private static LoadedModel cachedModel;

    private KronoLocalLlmEngine() {
    }

    public static void unload() {
        synchronized (MODEL_LOCK) {
            if (cachedModel != null) {
                cachedModel.close();
                cachedModel = null;
            }
        }
    }

    public static void unloadIfMatches(@Nullable File file) {
        if (file == null) return;
        synchronized (MODEL_LOCK) {
            if (cachedModel != null && file.getAbsolutePath().equals(cachedModel.filePath)) {
                cachedModel.close();
                cachedModel = null;
            }
        }
    }

    public static String verifyModelLoads(@NonNull File file) throws IOException {
        synchronized (MODEL_LOCK) {
            LoadedModel model = obtainModelLocked(file);
            return model.summaryLabel();
        }
    }

    public static void generateStreaming(
            @NonNull File modelFile,
            @NonNull KronoAiManager.AiRequest request,
            @NonNull AtomicBoolean cancelled,
            @NonNull KronoAiManager.StreamCallback callback
    ) {
        synchronized (MODEL_LOCK) {
            try {
                LoadedModel model = obtainModelLocked(modelFile);
                if (cancelled.get()) {
                    return;
                }
                model.generate(request, cancelled, callback);
            } catch (Throwable t) {
                if (!cancelled.get()) {
                    FileLog.e(t);
                    String msg = !TextUtils.isEmpty(t.getMessage()) ? t.getMessage() : t.getClass().getSimpleName();
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled.get()) {
                            callback.onError(LocaleController.formatString(R.string.KronoAiLocalErrInference, msg));
                        }
                    });
                }
            }
        }
    }

    @NonNull
    private static LoadedModel obtainModelLocked(@NonNull File file) throws IOException {
        if (!file.isFile() || !file.exists()) {
            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrNoModel));
        }
        String path = file.getAbsolutePath();
        long len = file.length();
        long mtime = file.lastModified();
        if (cachedModel != null && path.equals(cachedModel.filePath)
                && cachedModel.fileSize == len && cachedModel.fileMtime == mtime) {
            return cachedModel;
        }
        if (cachedModel != null) {
            cachedModel.close();
            cachedModel = null;
        }
        LoadedModel loaded = LoadedModel.load(file);
        cachedModel = loaded;
        return loaded;
    }

    // ==================== GGUF Binary Tensor Descriptor & Storage ====================

    private static final class TensorInfo {
        final String name;
        final int nDims;
        final long[] dims;
        final int type;
        final long relOffset;
        final long byteSize;
        final long nElements;
        final int nCols;
        final int nRows;

        MappedByteBuffer mappedSlice; // used when total tensor data > 1.5GB fallback

        TensorInfo(String name, int nDims, long[] dims, int type, long relOffset) throws IOException {
            if (relOffset < 0) {
                throw new IOException("Invalid negative tensor offset for " + name);
            }
            this.name = name;
            this.nDims = nDims;
            this.dims = dims;
            this.type = type;
            this.relOffset = relOffset;
            for (int i = 0; i < nDims; i++) {
                if (dims[i] <= 0 || dims[i] > Integer.MAX_VALUE) {
                    throw new IOException("Invalid tensor dimension for " + name);
                }
            }
            this.nCols = nDims >= 1 ? (int) dims[0] : 1;
            long rows = 1;
            long elems = 1;
            try {
                for (int i = 1; i < nDims; i++) {
                    rows = Math.multiplyExact(rows, dims[i]);
                }
                if (rows > Integer.MAX_VALUE) {
                    throw new IOException("Tensor rows overflow for " + name);
                }
                for (int i = 0; i < nDims; i++) {
                    elems = Math.multiplyExact(elems, dims[i]);
                }
            } catch (ArithmeticException e) {
                throw new IOException("Tensor dimension overflow for " + name, e);
            }
            this.nRows = (int) rows;
            this.nElements = elems;
            int blockSize = getTypeBlockSize(type);
            int typeSize = getTypeByteSize(type);
            if (blockSize <= 0 || typeSize <= 0) {
                throw new IOException("Unsupported GGML tensor type " + type + " for " + name);
            }
            try {
                this.byteSize = Math.multiplyExact(elems / blockSize, (long) typeSize);
            } catch (ArithmeticException e) {
                throw new IOException("Tensor byte size overflow for " + name, e);
            }
        }
    }

    private static int getTypeBlockSize(int type) {
        switch (type) {
            case GGML_TYPE_F32:
            case GGML_TYPE_F16:
            case GGML_TYPE_BF16:
                return 1;
            case GGML_TYPE_Q4_0:
            case GGML_TYPE_Q4_1:
            case GGML_TYPE_Q5_0:
            case GGML_TYPE_Q5_1:
            case GGML_TYPE_Q8_0:
                return 32;
            case GGML_TYPE_Q4_K:
            case GGML_TYPE_Q5_K:
            case GGML_TYPE_Q6_K:
                return 256;
            default:
                return -1;
        }
    }

    private static int getTypeByteSize(int type) {
        switch (type) {
            case GGML_TYPE_F32:
                return 4;
            case GGML_TYPE_F16:
            case GGML_TYPE_BF16:
                return 2;
            case GGML_TYPE_Q4_0:
                return 18;
            case GGML_TYPE_Q4_1:
                return 20;
            case GGML_TYPE_Q5_0:
                return 22;
            case GGML_TYPE_Q5_1:
                return 24;
            case GGML_TYPE_Q8_0:
                return 34;
            case GGML_TYPE_Q4_K:
                return 144;
            case GGML_TYPE_Q5_K:
                return 176;
            case GGML_TYPE_Q6_K:
                return 210;
            default:
                return -1;
        }
    }

    // ==================== GGUF Buffered Stream Reader ====================

    private static final class GgufHeaderReader {
        private final FileChannel ch;
        private static final long MAX_HEADER_STRING_BYTES = 64L * 1024L * 1024L;
        private final ByteBuffer buf = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN);
        private long posInFile = 0;
        private long totalStringBytesRead = 0;

        GgufHeaderReader(FileChannel ch) {
            this.ch = ch;
            buf.limit(0);
        }

        long position() {
            return posInFile - buf.remaining();
        }

        private void ensure(int n) throws IOException {
            if (buf.remaining() >= n) {
                return;
            }
            buf.compact();
            while (buf.position() < n) {
                int r = ch.read(buf);
                if (r < 0) {
                    throw new EOFException("Unexpected EOF reading GGUF header");
                }
                posInFile += r;
            }
            buf.flip();
        }

        int readU8() throws IOException {
            ensure(1);
            return buf.get() & 0xFF;
        }

        byte readI8() throws IOException {
            ensure(1);
            return buf.get();
        }

        int readU16() throws IOException {
            ensure(2);
            return buf.getShort() & 0xFFFF;
        }

        short readI16() throws IOException {
            ensure(2);
            return buf.getShort();
        }

        int readI32() throws IOException {
            ensure(4);
            return buf.getInt();
        }

        long readU32() throws IOException {
            ensure(4);
            return buf.getInt() & 0xFFFFFFFFL;
        }

        long readI64() throws IOException {
            ensure(8);
            return buf.getLong();
        }

        float readF32() throws IOException {
            ensure(4);
            return buf.getFloat();
        }

        double readF64() throws IOException {
            ensure(8);
            return buf.getDouble();
        }

        String readString() throws IOException {
            long len = readI64();
            if (len < 0 || len > 16 * 1024 * 1024) {
                throw new IOException("Invalid GGUF string length: " + len);
            }
            if (totalStringBytesRead + len > MAX_HEADER_STRING_BYTES) {
                throw new IOException("GGUF header string budget exceeded");
            }
            totalStringBytesRead += len;
            int ilen = (int) len;
            byte[] bytes = new byte[ilen];
            int off = 0;
            while (off < ilen) {
                if (buf.remaining() == 0) {
                    buf.clear();
                    int r = ch.read(buf);
                    if (r < 0) {
                        throw new EOFException("Unexpected EOF in GGUF string");
                    }
                    posInFile += r;
                    buf.flip();
                }
                int take = Math.min(buf.remaining(), ilen - off);
                buf.get(bytes, off, take);
                off += take;
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }

        Object readMetaValue(int type, boolean keepLargeArray) throws IOException {
            switch (type) {
                case GGUF_TYPE_UINT8: return readU8();
                case GGUF_TYPE_INT8: return (int) readI8();
                case GGUF_TYPE_UINT16: return readU16();
                case GGUF_TYPE_INT16: return (int) readI16();
                case GGUF_TYPE_UINT32: return readU32();
                case GGUF_TYPE_INT32: return readI32();
                case GGUF_TYPE_FLOAT32: return readF32();
                case GGUF_TYPE_BOOL: return readU8() != 0;
                case GGUF_TYPE_STRING: return readString();
                case GGUF_TYPE_UINT64:
                case GGUF_TYPE_INT64: return readI64();
                case GGUF_TYPE_FLOAT64: return readF64();
                case GGUF_TYPE_ARRAY: {
                    int elemType = readI32();
                    long count = readI64();
                    if (count < 0 || count > 2_000_000) {
                        throw new IOException("Invalid GGUF array length: " + count);
                    }
                    int n = (int) count;
                    if (!keepLargeArray) {
                        for (int i = 0; i < n; i++) {
                            skipMetaValue(elemType);
                        }
                        return null;
                    }
                    if (elemType == GGUF_TYPE_STRING) {
                        String[] arr = new String[n];
                        for (int i = 0; i < n; i++) {
                            arr[i] = readString();
                        }
                        return arr;
                    } else if (elemType == GGUF_TYPE_FLOAT32) {
                        float[] arr = new float[n];
                        for (int i = 0; i < n; i++) {
                            arr[i] = readF32();
                        }
                        return arr;
                    } else if (elemType == GGUF_TYPE_INT32 || elemType == GGUF_TYPE_UINT32) {
                        int[] arr = new int[n];
                        for (int i = 0; i < n; i++) {
                            arr[i] = readI32();
                        }
                        return arr;
                    } else {
                        for (int i = 0; i < n; i++) {
                            skipMetaValue(elemType);
                        }
                        return null;
                    }
                }
                default:
                    throw new IOException("Unsupported GGUF metadata type: " + type);
            }
        }

        private void skipMetaValue(int type) throws IOException {
            skipMetaValue(type, 0);
        }

        private void skipMetaValue(int type, int depth) throws IOException {
            if (depth > 8) {
                throw new IOException("GGUF metadata nesting too deep");
            }
            switch (type) {
                case GGUF_TYPE_UINT8:
                case GGUF_TYPE_INT8:
                case GGUF_TYPE_BOOL:
                    readU8();
                    break;
                case GGUF_TYPE_UINT16:
                case GGUF_TYPE_INT16:
                    readU16();
                    break;
                case GGUF_TYPE_UINT32:
                case GGUF_TYPE_INT32:
                case GGUF_TYPE_FLOAT32:
                    readI32();
                    break;
                case GGUF_TYPE_UINT64:
                case GGUF_TYPE_INT64:
                case GGUF_TYPE_FLOAT64:
                    readI64();
                    break;
                case GGUF_TYPE_STRING: {
                    long len = readI64();
                    if (len < 0 || len > 16 * 1024 * 1024) {
                        throw new IOException("Invalid GGUF string length");
                    }
                    int rem = (int) len;
                    while (rem > 0) {
                        if (buf.remaining() == 0) {
                            buf.clear();
                            int r = ch.read(buf);
                            if (r < 0) throw new EOFException();
                            posInFile += r;
                            buf.flip();
                        }
                        int take = Math.min(buf.remaining(), rem);
                        buf.position(buf.position() + take);
                        rem -= take;
                    }
                    break;
                }
                case GGUF_TYPE_ARRAY: {
                    int elemType = readI32();
                    long count = readI64();
                    if (count < 0 || count > 1_000_000L) {
                        throw new IOException("Invalid GGUF array length: " + count);
                    }
                    for (long i = 0; i < count; i++) {
                        skipMetaValue(elemType, depth + 1);
                    }
                    break;
                }
                default:
                    throw new IOException("Unsupported GGUF metadata type: " + type);
            }
        }
    }

    // ==================== Tokenizer (GPT-2 Byte-Level BPE & SentencePiece) ====================

    private static final class GgufTokenizer {
        private static final Pattern GPT2_SPLIT = Pattern.compile(
                "'(?:[sdmt]|ll|ve|re)| ?\\p{L}+| ?\\p{N}+| ?[^\\s\\p{L}\\p{N}]+|\\s+(?!\\S)|\\s+",
                Pattern.CASE_INSENSITIVE
        );

        final boolean isGpt2;
        final String[] tokens;
        final float[] scores;
        final int[] tokenTypes;
        final int bosId;
        final int eosId;
        final int imStartId;
        final int imEndId;
        final int eotId;
        final String chatTemplate;

        final Map<String, Integer> tokenToId = new HashMap<>();
        final Map<String, Integer> merges = new HashMap<>();
        final ArrayList<String> specialTokens = new ArrayList<>();

        // GPT-2 byte <-> unicode mapping
        final char[] byteToChar = new char[256];
        final int[] charToByte = new int[512];

        GgufTokenizer(
                String modelType,
                String[] tokens,
                float[] scores,
                int[] tokenTypes,
                String[] mergeList,
                int bosId,
                int eosId,
                String chatTemplate
        ) {
            this.isGpt2 = "gpt2".equalsIgnoreCase(modelType) || (mergeList != null && mergeList.length > 0);
            this.tokens = tokens != null ? tokens : new String[0];
            this.scores = scores;
            this.tokenTypes = tokenTypes;
            this.bosId = bosId;
            this.eosId = eosId;
            this.chatTemplate = chatTemplate != null ? chatTemplate : "";

            Arrays.fill(charToByte, -1);
            boolean[] isDirect = new boolean[256];
            for (int b = 33; b <= 126; b++) isDirect[b] = true;
            for (int b = 161; b <= 172; b++) isDirect[b] = true;
            for (int b = 174; b <= 255; b++) isDirect[b] = true;
            int n = 0;
            for (int b = 0; b < 256; b++) {
                int code = isDirect[b] ? b : (256 + n++);
                byteToChar[b] = (char) code;
                if (code < charToByte.length) {
                    charToByte[code] = b;
                }
            }

            for (int i = 0; i < this.tokens.length; i++) {
                String tok = this.tokens[i];
                if (tok != null) {
                    tokenToId.putIfAbsent(tok, i);
                    boolean isSpecial = tokenTypes != null && i < tokenTypes.length && (tokenTypes[i] == 3 || tokenTypes[i] == 4);
                    if (!isSpecial && (tok.startsWith("<|") && tok.endsWith("|>"))) {
                        isSpecial = true;
                    }
                    if (isSpecial && tok.length() >= 3) {
                        specialTokens.add(tok);
                    }
                }
            }
            specialTokens.sort((a, b) -> Integer.compare(b.length(), a.length()));

            if (mergeList != null) {
                for (int i = 0; i < mergeList.length; i++) {
                    String m = mergeList[i];
                    if (m == null) continue;
                    int sp = m.indexOf(' ');
                    if (sp > 0 && sp < m.length() - 1) {
                        String key = m.substring(0, sp) + "\u0001" + m.substring(sp + 1);
                        merges.putIfAbsent(key, i);
                    }
                }
            }

            this.imStartId = findId("<|im_start|>");
            this.imEndId = findId("<|im_end|>");
            int eot = findId("<|eot_id|>");
            if (eot < 0) eot = findId("<|endoftext|>");
            this.eotId = eot;
        }

        private int findId(String tok) {
            Integer id = tokenToId.get(tok);
            return id != null ? id : -1;
        }

        boolean isStopToken(int id) {
            if (id < 0) return true;
            if (id == eosId || id == imEndId || id == eotId) return true;
            if (id < tokens.length) {
                String s = tokens[id];
                return "<|im_end|>".equals(s) || "<|endoftext|>".equals(s) || "<|eot_id|>".equals(s) || "<end_of_turn>".equals(s);
            }
            return false;
        }

        int[] encode(String text, boolean allowSpecial) {
            ArrayList<Integer> out = new ArrayList<>();
            if (text == null || text.isEmpty()) {
                return new int[0];
            }
            if (!allowSpecial || specialTokens.isEmpty()) {
                encodePlainSegment(text, out);
            } else {
                int idx = 0;
                int len = text.length();
                while (idx < len) {
                    String matched = null;
                    int matchedPos = len;
                    for (int s = 0; s < specialTokens.size(); s++) {
                        String sp = specialTokens.get(s);
                        int p = text.indexOf(sp, idx);
                        if (p >= 0 && p < matchedPos) {
                            matchedPos = p;
                            matched = sp;
                            if (p == idx) break;
                        }
                    }
                    if (matchedPos > idx) {
                        encodePlainSegment(text.substring(idx, matchedPos), out);
                    }
                    if (matched != null) {
                        Integer sid = tokenToId.get(matched);
                        if (sid != null) {
                            out.add(sid);
                        }
                        idx = matchedPos + matched.length();
                    } else {
                        break;
                    }
                }
            }
            int[] arr = new int[out.size()];
            for (int i = 0; i < out.size(); i++) {
                arr[i] = out.get(i);
            }
            return arr;
        }

        private void encodePlainSegment(String segment, ArrayList<Integer> out) {
            if (isGpt2) {
                Matcher m = GPT2_SPLIT.matcher(segment);
                int lastEnd = 0;
                while (m.find()) {
                    if (m.start() > lastEnd) {
                        bpeGpt2Piece(segment.substring(lastEnd, m.start()), out);
                    }
                    bpeGpt2Piece(m.group(), out);
                    lastEnd = m.end();
                }
                if (lastEnd < segment.length()) {
                    bpeGpt2Piece(segment.substring(lastEnd), out);
                }
            } else {
                encodeSentencePiece(segment, out);
            }
        }

        private void bpeGpt2Piece(String piece, ArrayList<Integer> out) {
            byte[] utf8 = piece.getBytes(StandardCharsets.UTF_8);
            if (utf8.length == 0) return;
            ArrayList<String> syms = new ArrayList<>(utf8.length);
            for (byte b : utf8) {
                syms.add(String.valueOf(byteToChar[b & 0xFF]));
            }
            while (syms.size() > 1) {
                int bestRank = Integer.MAX_VALUE;
                int bestIdx = -1;
                for (int i = 0; i < syms.size() - 1; i++) {
                    Integer rank = merges.get(syms.get(i) + "\u0001" + syms.get(i + 1));
                    if (rank != null && rank < bestRank) {
                        bestRank = rank;
                        bestIdx = i;
                    }
                }
                if (bestIdx < 0) {
                    break;
                }
                syms.set(bestIdx, syms.get(bestIdx) + syms.get(bestIdx + 1));
                syms.remove(bestIdx + 1);
            }
            for (int i = 0; i < syms.size(); i++) {
                String s = syms.get(i);
                Integer id = tokenToId.get(s);
                if (id != null) {
                    out.add(id);
                } else {
                    for (int c = 0; c < s.length(); c++) {
                        Integer cid = tokenToId.get(String.valueOf(s.charAt(c)));
                        if (cid != null) out.add(cid);
                    }
                }
            }
        }

        private void encodeSentencePiece(String segment, ArrayList<Integer> out) {
            String normalized = segment.replace(' ', '\u2581');
            ArrayList<String> syms = new ArrayList<>();
            for (int i = 0; i < normalized.length(); ) {
                int cp = normalized.codePointAt(i);
                int cc = Character.charCount(cp);
                String ch = normalized.substring(i, i + cc);
                if (tokenToId.containsKey(ch)) {
                    syms.add(ch);
                } else {
                    byte[] bytes = ch.getBytes(StandardCharsets.UTF_8);
                    for (byte b : bytes) {
                        syms.add(String.format(Locale.US, "<0x%02X>", b & 0xFF));
                    }
                }
                i += cc;
            }
            while (syms.size() > 1) {
                float bestScore = -Float.MAX_VALUE;
                int bestIdx = -1;
                for (int i = 0; i < syms.size() - 1; i++) {
                    String merged = syms.get(i) + syms.get(i + 1);
                    Integer id = tokenToId.get(merged);
                    if (id != null) {
                        float sc = (scores != null && id < scores.length) ? scores[id] : 0f;
                        if (sc > bestScore) {
                            bestScore = sc;
                            bestIdx = i;
                        }
                    }
                }
                if (bestIdx < 0) break;
                syms.set(bestIdx, syms.get(bestIdx) + syms.get(bestIdx + 1));
                syms.remove(bestIdx + 1);
            }
            for (int i = 0; i < syms.size(); i++) {
                Integer id = tokenToId.get(syms.get(i));
                if (id != null) out.add(id);
            }
        }

        void appendDecodedToken(int id, ByteArrayOutputStream byteAccumulator) {
            if (id < 0 || id >= tokens.length) return;
            String tok = tokens[id];
            if (tok == null) return;
            if (isStopToken(id)) return;
            if (isGpt2) {
                for (int i = 0; i < tok.length(); i++) {
                    char c = tok.charAt(i);
                    int b = c < charToByte.length ? charToByte[c] : -1;
                    if (b >= 0) {
                        byteAccumulator.write(b);
                    } else {
                        byte[] raw = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
                        byteAccumulator.write(raw, 0, raw.length);
                    }
                }
            } else {
                if (tok.length() == 6 && tok.startsWith("<0x") && tok.endsWith(">")) {
                    try {
                        int v = Integer.parseInt(tok.substring(3, 5), 16);
                        byteAccumulator.write(v);
                        return;
                    } catch (Throwable ignore) {
                    }
                }
                String s = tok.replace('\u2581', ' ');
                byte[] raw = s.getBytes(StandardCharsets.UTF_8);
                byteAccumulator.write(raw, 0, raw.length);
            }
        }
    }

    // ==================== Transformer Model & Inference ====================

    private static final class LayerWeights {
        TensorInfo attnNorm;
        TensorInfo wq, wk, wv, wo;
        TensorInfo bq, bk, bv;
        TensorInfo ffnNorm;
        TensorInfo wGate, wUp, wDown;
    }

    private static final class LoadedModel {
        final String filePath;
        final long fileSize;
        final long fileMtime;
        final String arch;
        final String modelName;
        final boolean neoxRope;

        final int dim;
        final int hiddenDim;
        final int nLayers;
        final int nHeads;
        final int nKvHeads;
        final int headDim;
        final int kvDim;
        final int vocabSize;
        final int maxSeqLen;
        final float rmsNormEps;
        final float ropeFreqBase;

        final GgufTokenizer tokenizer;
        final RandomAccessFile raf;
        final FileChannel channel;
        final long tensorDataOffset;
        final MappedByteBuffer globalBuffer; // null only if > 1.5GB

        final TensorInfo tokenEmbedding;
        final TensorInfo outputNorm;
        final TensorInfo outputWeight;
        final LayerWeights[] layers;

        // Reusable inference scratchpad buffers
        float[] x, xb, xb2, hb, hb2, q, k, v, att, logits;
        float[] ropeCos, ropeSin;
        float[][] keyCache, valCache;

        private LoadedModel(
                String filePath, long fileSize, long fileMtime, String arch, String modelName,
                int dim, int hiddenDim, int nLayers, int nHeads, int nKvHeads, int headDim,
                int vocabSize, int maxSeqLen, float rmsNormEps, float ropeFreqBase,
                GgufTokenizer tokenizer, RandomAccessFile raf, FileChannel channel,
                long tensorDataOffset, MappedByteBuffer globalBuffer,
                TensorInfo tokenEmbedding, TensorInfo outputNorm, TensorInfo outputWeight,
                LayerWeights[] layers
        ) {
            this.filePath = filePath;
            this.fileSize = fileSize;
            this.fileMtime = fileMtime;
            this.arch = arch;
            this.modelName = modelName;
            this.neoxRope = "qwen2".equalsIgnoreCase(arch) || "gemma".equalsIgnoreCase(arch) || "gemma2".equalsIgnoreCase(arch);
            this.dim = dim;
            this.hiddenDim = hiddenDim;
            this.nLayers = nLayers;
            this.nHeads = nHeads;
            this.nKvHeads = nKvHeads;
            this.headDim = headDim;
            this.kvDim = nKvHeads * headDim;
            this.vocabSize = vocabSize;
            this.maxSeqLen = maxSeqLen;
            this.rmsNormEps = rmsNormEps;
            this.ropeFreqBase = ropeFreqBase;
            this.tokenizer = tokenizer;
            this.raf = raf;
            this.channel = channel;
            this.tensorDataOffset = tensorDataOffset;
            this.globalBuffer = globalBuffer;
            this.tokenEmbedding = tokenEmbedding;
            this.outputNorm = outputNorm;
            this.outputWeight = outputWeight;
            this.layers = layers;

            this.x = new float[dim];
            this.xb = new float[dim];
            this.xb2 = new float[dim];
            this.hb = new float[hiddenDim];
            this.hb2 = new float[hiddenDim];
            this.q = new float[nHeads * headDim];
            this.k = new float[kvDim];
            this.v = new float[kvDim];
            this.att = new float[nHeads * maxSeqLen];
            this.logits = new float[vocabSize];

            int halfHead = headDim / 2;
            this.ropeCos = new float[maxSeqLen * halfHead];
            this.ropeSin = new float[maxSeqLen * halfHead];
            for (int pos = 0; pos < maxSeqLen; pos++) {
                int base = pos * halfHead;
                for (int i = 0; i < halfHead; i++) {
                    double freq = 1.0 / Math.pow(ropeFreqBase, (2.0 * i) / headDim);
                    double angle = pos * freq;
                    ropeCos[base + i] = (float) Math.cos(angle);
                    ropeSin[base + i] = (float) Math.sin(angle);
                }
            }

            this.keyCache = new float[nLayers][maxSeqLen * kvDim];
            this.valCache = new float[nLayers][maxSeqLen * kvDim];
        }

        String summaryLabel() {
            return (!TextUtils.isEmpty(modelName) ? modelName : arch)
                    + " (" + nLayers + "L · " + dim + "d · " + vocabSize + "v)";
        }

        void close() {
            keyCache = null;
            valCache = null;
            logits = null;
            try {
                if (channel != null) channel.close();
            } catch (Throwable ignore) {
            }
            try {
                if (raf != null) raf.close();
            } catch (Throwable ignore) {
            }
        }

        static LoadedModel load(File file) throws IOException {
            RandomAccessFile raf = new RandomAccessFile(file, "r");
            FileChannel channel = raf.getChannel();
            boolean success = false;
            try {
                GgufHeaderReader reader = new GgufHeaderReader(channel);
                int magic = reader.readI32();
                if (magic != GGUF_MAGIC) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }
                int version = reader.readI32();
                if (version < 2 || version > 3) {
                    throw new IOException("Unsupported GGUF version: " + version);
                }
                long tensorCount = reader.readI64();
                long metaCount = reader.readI64();
                if (tensorCount <= 0 || tensorCount > 100_000 || metaCount < 0 || metaCount > 100_000) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }

                Map<String, Object> meta = new HashMap<>();
                for (long i = 0; i < metaCount; i++) {
                    String key = reader.readString();
                    int valType = reader.readI32();
                    boolean keep = key.startsWith("general.")
                            || key.contains(".embedding_length")
                            || key.contains(".feed_forward_length")
                            || key.contains(".block_count")
                            || key.contains(".attention.")
                            || key.contains(".context_length")
                            || key.contains(".rope.")
                            || key.contains(".vocab_size")
                            || key.startsWith("tokenizer.");
                    Object val = reader.readMetaValue(valType, keep);
                    if (val != null) {
                        meta.put(key, val);
                    }
                }

                String arch = getStringMeta(meta, "general.architecture", "llama");
                String name = getStringMeta(meta, "general.name", file.getName());
                if (!"llama".equalsIgnoreCase(arch) && !"qwen2".equalsIgnoreCase(arch)) {
                    throw new IOException("Unsupported GGUF architecture: " + arch);
                }

                int dim = getIntMeta(meta, arch + ".embedding_length", 0);
                int hiddenDim = getIntMeta(meta, arch + ".feed_forward_length", 0);
                int nLayers = getIntMeta(meta, arch + ".block_count", 0);
                int nHeads = getIntMeta(meta, arch + ".attention.head_count", 0);
                int nKvHeads = getIntMeta(meta, arch + ".attention.head_count_kv", nHeads);
                int headDim = getIntMeta(meta, arch + ".attention.key_length", nHeads > 0 ? dim / nHeads : 0);
                float rmsEps = getFloatMeta(meta, arch + ".attention.layer_norm_rms_epsilon", 1e-5f);
                float ropeFreq = getFloatMeta(meta, arch + ".rope.freq_base", 10000.0f);
                int modelCtx = getIntMeta(meta, arch + ".context_length", 1024);

                String[] tokens = (meta.get("tokenizer.ggml.tokens") instanceof String[]) ? (String[]) meta.get("tokenizer.ggml.tokens") : new String[0];
                float[] scores = (meta.get("tokenizer.ggml.scores") instanceof float[]) ? (float[]) meta.get("tokenizer.ggml.scores") : null;
                int[] tokenTypes = (meta.get("tokenizer.ggml.token_type") instanceof int[]) ? (int[]) meta.get("tokenizer.ggml.token_type") : null;
                String[] merges = (meta.get("tokenizer.ggml.merges") instanceof String[]) ? (String[]) meta.get("tokenizer.ggml.merges") : null;
                int vocabSize = tokens.length > 0 ? tokens.length : getIntMeta(meta, arch + ".vocab_size", 0);
                int bosId = getIntMeta(meta, "tokenizer.ggml.bos_token_id", -1);
                int eosId = getIntMeta(meta, "tokenizer.ggml.eos_token_id", -1);
                String tokModel = getStringMeta(meta, "tokenizer.ggml.model", "gpt2");
                String chatTpl = getStringMeta(meta, "tokenizer.chat_template", "");

                if (dim <= 0 || dim > 32768
                        || hiddenDim <= 0 || hiddenDim > 131072
                        || nLayers <= 0 || nLayers > 256
                        || nHeads <= 0 || nHeads > 256
                        || nKvHeads <= 0 || nKvHeads > nHeads || (nHeads % nKvHeads) != 0
                        || headDim <= 0 || headDim > 1024 || (headDim % 2) != 0
                        || vocabSize <= 0 || vocabSize > 1_000_000
                        || (long) nHeads * headDim > 65536L
                        || (long) nKvHeads * headDim > 65536L) {
                    throw new IOException("Invalid or unsupported GGUF model hyperparameters");
                }
                if (modelCtx <= 0) {
                    modelCtx = 1024;
                }

                // Cap sequence length strictly within KV cache memory budget (~64 MB max)
                long kvBytesPerToken = (long) nLayers * (long) nKvHeads * (long) headDim * 2L * 4L;
                int memCapCtx = kvBytesPerToken > 0
                        ? (int) Math.min(Integer.MAX_VALUE, (64L * 1024L * 1024L) / kvBytesPerToken)
                        : 0;
                if (memCapCtx < 64) {
                    throw new IOException("GGUF model exceeds on-device KV cache memory budget");
                }
                int maxSeqLen = Math.min(Math.min(modelCtx, 1536), memCapCtx);
                if (maxSeqLen < 64) {
                    maxSeqLen = Math.min(64, memCapCtx);
                }

                Map<String, TensorInfo> tensors = new HashMap<>((int) tensorCount);
                for (long i = 0; i < tensorCount; i++) {
                    String tName = reader.readString();
                    int nDims = reader.readI32();
                    if (nDims < 1 || nDims > 4) {
                        throw new IOException("Invalid dims for tensor " + tName);
                    }
                    long[] dims = new long[nDims];
                    for (int d = 0; d < nDims; d++) {
                        dims[d] = reader.readI64();
                    }
                    int tType = reader.readI32();
                    long tOffset = reader.readI64();
                    tensors.put(tName, new TensorInfo(tName, nDims, dims, tType, tOffset));
                }

                int alignment = getIntMeta(meta, "general.alignment", 32);
                if (alignment <= 0 || alignment > 65536) {
                    throw new IOException("Invalid GGUF alignment: " + alignment);
                }
                long posAfterHeaders = reader.position();
                long alignLong = alignment;
                long tensorDataOffset = ((posAfterHeaders + alignLong - 1L) / alignLong) * alignLong;
                long fileLen = file.length();
                long tensorSectionLen = fileLen - tensorDataOffset;
                if (tensorDataOffset < posAfterHeaders || tensorSectionLen <= 0) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }
                for (TensorInfo ti : tensors.values()) {
                    if (ti.relOffset < 0 || ti.byteSize < 0
                            || ti.relOffset > tensorSectionLen
                            || ti.byteSize > (tensorSectionLen - ti.relOffset)) {
                        throw new IOException("GGUF tensor out of file bounds: " + ti.name);
                    }
                }

                MappedByteBuffer globalBuf = null;
                if (tensorSectionLen <= 1_500_000_000L) {
                    globalBuf = channel.map(FileChannel.MapMode.READ_ONLY, tensorDataOffset, tensorSectionLen);
                    globalBuf.order(ByteOrder.LITTLE_ENDIAN);
                } else {
                    for (TensorInfo ti : tensors.values()) {
                        MappedByteBuffer slice = channel.map(FileChannel.MapMode.READ_ONLY, tensorDataOffset + ti.relOffset, ti.byteSize);
                        slice.order(ByteOrder.LITTLE_ENDIAN);
                        ti.mappedSlice = slice;
                    }
                }

                TensorInfo tokenEmb = requireTensor(tensors, "token_embd.weight");
                TensorInfo outNorm = requireTensor(tensors, "output_norm.weight");
                TensorInfo outWeight = tensors.get("output.weight");
                if (outWeight == null) {
                    outWeight = tokenEmb; // tied embeddings
                }

                LayerWeights[] layerArr = new LayerWeights[nLayers];
                for (int l = 0; l < nLayers; l++) {
                    LayerWeights lw = new LayerWeights();
                    lw.attnNorm = requireTensor(tensors, "blk." + l + ".attn_norm.weight");
                    lw.wq = requireTensor(tensors, "blk." + l + ".attn_q.weight");
                    lw.wk = requireTensor(tensors, "blk." + l + ".attn_k.weight");
                    lw.wv = requireTensor(tensors, "blk." + l + ".attn_v.weight");
                    lw.wo = requireTensor(tensors, "blk." + l + ".attn_output.weight");
                    lw.bq = tensors.get("blk." + l + ".attn_q.bias");
                    lw.bk = tensors.get("blk." + l + ".attn_k.bias");
                    lw.bv = tensors.get("blk." + l + ".attn_v.bias");
                    lw.ffnNorm = requireTensor(tensors, "blk." + l + ".ffn_norm.weight");
                    lw.wGate = requireTensor(tensors, "blk." + l + ".ffn_gate.weight");
                    lw.wUp = requireTensor(tensors, "blk." + l + ".ffn_up.weight");
                    lw.wDown = requireTensor(tensors, "blk." + l + ".ffn_down.weight");
                    layerArr[l] = lw;
                }

                GgufTokenizer tok = new GgufTokenizer(tokModel, tokens, scores, tokenTypes, merges, bosId, eosId, chatTpl);
                LoadedModel m = new LoadedModel(
                        file.getAbsolutePath(), fileLen, file.lastModified(), arch, name,
                        dim, hiddenDim, nLayers, nHeads, nKvHeads, headDim,
                        vocabSize, maxSeqLen, rmsEps, ropeFreq,
                        tok, raf, channel, tensorDataOffset, globalBuf,
                        tokenEmb, outNorm, outWeight, layerArr
                );
                success = true;
                return m;
            } finally {
                if (!success) {
                    try {
                        channel.close();
                    } catch (Throwable ignore) {
                    }
                    try {
                        raf.close();
                    } catch (Throwable ignore) {
                    }
                }
            }
        }

        private static TensorInfo requireTensor(Map<String, TensorInfo> map, String name) throws IOException {
            TensorInfo t = map.get(name);
            if (t == null) {
                throw new IOException("Missing GGUF tensor: " + name);
            }
            return t;
        }

        private static String getStringMeta(Map<String, Object> m, String key, String def) {
            Object v = m.get(key);
            return v != null ? String.valueOf(v) : def;
        }

        private static int getIntMeta(Map<String, Object> m, String key, int def) {
            Object v = m.get(key);
            if (v instanceof Number) return ((Number) v).intValue();
            return def;
        }

        private static float getFloatMeta(Map<String, Object> m, String key, float def) {
            Object v = m.get(key);
            if (v instanceof Number) return ((Number) v).floatValue();
            return def;
        }

        private String formatPrompt(KronoAiManager.AiRequest req) {
            boolean usesLlama3 = tokenizer.chatTemplate.contains("<|start_header_id|>")
                    && tokenizer.tokenToId.containsKey("<|start_header_id|>");
            boolean usesChatMl = tokenizer.imStartId >= 0 && tokenizer.imEndId >= 0;

            StringBuilder sb = new StringBuilder();
            if (usesLlama3) {
                if (!TextUtils.isEmpty(req.systemPrompt)) {
                    sb.append("<|start_header_id|>system<|end_header_id|>\n\n")
                            .append(req.systemPrompt).append("<|eot_id|>");
                }
                if (req.history != null) {
                    for (KronoAiManager.ChatTurn turn : req.history) {
                        if (turn == null || TextUtils.isEmpty(turn.content)) continue;
                        sb.append("<|start_header_id|>").append(turn.role).append("<|end_header_id|>\n\n")
                                .append(turn.content).append("<|eot_id|>");
                    }
                }
                sb.append("<|start_header_id|>user<|end_header_id|>\n\n")
                        .append(req.userPrompt).append("<|eot_id|>")
                        .append("<|start_header_id|>assistant<|end_header_id|>\n\n");
            } else if (usesChatMl) {
                if (!TextUtils.isEmpty(req.systemPrompt)) {
                    sb.append("<|im_start|>system\n").append(req.systemPrompt).append("<|im_end|>\n");
                }
                if (req.history != null) {
                    for (KronoAiManager.ChatTurn turn : req.history) {
                        if (turn == null || TextUtils.isEmpty(turn.content)) continue;
                        sb.append("<|im_start|>").append(turn.role).append("\n")
                                .append(turn.content).append("<|im_end|>\n");
                    }
                }
                sb.append("<|im_start|>user\n").append(req.userPrompt).append("<|im_end|>\n")
                        .append("<|im_start|>assistant\n");
            } else {
                if (!TextUtils.isEmpty(req.systemPrompt)) {
                    sb.append("System: ").append(req.systemPrompt).append("\n\n");
                }
                if (req.history != null) {
                    for (KronoAiManager.ChatTurn turn : req.history) {
                        if (turn == null || TextUtils.isEmpty(turn.content)) continue;
                        sb.append(turn.role).append(": ").append(turn.content).append("\n");
                    }
                }
                sb.append("User: ").append(req.userPrompt).append("\nAssistant:");
            }
            return sb.toString();
        }

        void generate(KronoAiManager.AiRequest req, AtomicBoolean cancelled, KronoAiManager.StreamCallback callback) {
            String formatted = formatPrompt(req);
            int[] encoded = tokenizer.encode(formatted, true);
            int maxPromptTokens = Math.max(64, maxSeqLen - 192);
            if (encoded.length > maxPromptTokens) {
                int[] trimmed = new int[maxPromptTokens];
                int headKeep = Math.min(48, maxPromptTokens / 4);
                System.arraycopy(encoded, 0, trimmed, 0, headKeep);
                System.arraycopy(encoded, encoded.length - (maxPromptTokens - headKeep), trimmed, headKeep, maxPromptTokens - headKeep);
                encoded = trimmed;
            }
            boolean addBos = tokenizer.bosId >= 0
                    && !tokenizer.chatTemplate.contains("<|im_start|>")
                    && (encoded.length == 0 || encoded[0] != tokenizer.bosId);
            int[] promptTokens;
            if (addBos) {
                promptTokens = new int[encoded.length + 1];
                promptTokens[0] = tokenizer.bosId;
                System.arraycopy(encoded, 0, promptTokens, 1, encoded.length);
            } else {
                promptTokens = encoded;
            }
            if (promptTokens.length == 0) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) callback.onError(LocaleController.getString(R.string.KronoAiErrEmptyResponse));
                });
                return;
            }

            int maxGen = Math.min(384, maxSeqLen - promptTokens.length);
            if (maxGen <= 0) maxGen = 64;

            Random rng = new Random(System.currentTimeMillis());
            ArrayList<Integer> generatedIds = new ArrayList<>();
            ByteArrayOutputStream utf8Out = new ByteArrayOutputStream();
            String lastEmitted = "";
            long lastEmitTime = 0L;

            int pos = 0;
            int token = promptTokens[0];

            while (pos < promptTokens.length + maxGen - 1 && pos < maxSeqLen - 1) {
                if (cancelled.get()) {
                    return;
                }
                boolean computeLogits = (pos >= promptTokens.length - 1);
                forward(token, pos, computeLogits, cancelled);
                if (cancelled.get()) {
                    return;
                }
                pos++;
                if (pos < promptTokens.length) {
                    token = promptTokens[pos];
                    continue;
                }

                // Sample next token
                int next = sampleNextToken(logits, (float) req.temperature, generatedIds, rng);
                if (tokenizer.isStopToken(next)) {
                    break;
                }
                generatedIds.add(next);
                token = next;

                tokenizer.appendDecodedToken(next, utf8Out);
                String decoded = new String(utf8Out.toByteArray(), StandardCharsets.UTF_8);
                // Trim clean trailing U+FFFD replacement if mid-UTF8 sequence
                String safeText = stripIncompleteTrailingReplacement(decoded);
                long now = System.currentTimeMillis();
                if (!safeText.equals(lastEmitted) && (now - lastEmitTime >= 45 || safeText.length() - lastEmitted.length() >= 8)) {
                    String delta = safeText.substring(lastEmitted.length());
                    lastEmitted = safeText;
                    lastEmitTime = now;
                    final String snap = safeText;
                    final String d = delta;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled.get()) callback.onDelta(d, snap);
                    });
                }
            }

            if (cancelled.get()) {
                return;
            }
            String finalOut = new String(utf8Out.toByteArray(), StandardCharsets.UTF_8).trim();
            if (TextUtils.isEmpty(finalOut)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) callback.onError(LocaleController.getString(R.string.KronoAiErrEmptyResponse));
                });
            } else {
                final String outFinal = finalOut;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) callback.onComplete(outFinal);
                });
            }
        }

        private static String stripIncompleteTrailingReplacement(String s) {
            if (!TextUtils.isEmpty(s) && s.charAt(s.length() - 1) == '\uFFFD') {
                return s.substring(0, s.length() - 1);
            }
            return s;
        }

        private int sampleNextToken(float[] logits, float temp, List<Integer> history, Random rng) {
            int n = vocabSize;
            // Apply mild repetition penalty on recently generated tokens
            int startHist = Math.max(0, history.size() - 64);
            for (int i = startHist; i < history.size(); i++) {
                int id = history.get(i);
                if (id >= 0 && id < n) {
                    if (logits[id] > 0) logits[id] /= 1.12f;
                    else logits[id] *= 1.12f;
                }
            }

            if (temp <= 0.05f) {
                int best = 0;
                float bestVal = logits[0];
                for (int i = 1; i < n; i++) {
                    if (logits[i] > bestVal) {
                        bestVal = logits[i];
                        best = i;
                    }
                }
                return best;
            }

            // Top-k (k=32) + top-p sampling
            final int K = Math.min(32, n);
            int[] topIdx = new int[K];
            float[] topVal = new float[K];
            Arrays.fill(topIdx, -1);
            Arrays.fill(topVal, -Float.MAX_VALUE);
            for (int i = 0; i < n; i++) {
                float val = logits[i] / temp;
                if (val > topVal[K - 1]) {
                    int insert = K - 1;
                    while (insert > 0 && val > topVal[insert - 1]) {
                        topVal[insert] = topVal[insert - 1];
                        topIdx[insert] = topIdx[insert - 1];
                        insert--;
                    }
                    topVal[insert] = val;
                    topIdx[insert] = i;
                }
            }

            float maxLogit = topVal[0];
            float sum = 0f;
            for (int i = 0; i < K; i++) {
                if (topIdx[i] < 0) {
                    topVal[i] = 0f;
                } else {
                    topVal[i] = (float) Math.exp(topVal[i] - maxLogit);
                    sum += topVal[i];
                }
            }
            if (sum <= 0f) return Math.max(0, topIdx[0]);

            // Top-p = 0.90 truncation
            float cum = 0f;
            int cut = K;
            float pLimit = 0.90f * sum;
            for (int i = 0; i < K; i++) {
                cum += topVal[i];
                if (cum >= pLimit) {
                    cut = i + 1;
                    break;
                }
            }
            float subSum = 0f;
            for (int i = 0; i < cut; i++) subSum += topVal[i];
            float r = rng.nextFloat() * subSum;
            float acc = 0f;
            for (int i = 0; i < cut; i++) {
                acc += topVal[i];
                if (acc >= r) {
                    return topIdx[i];
                }
            }
            return topIdx[0];
        }

        private void forward(int token, int pos, boolean computeLogits, AtomicBoolean cancelled) {
            readRow(tokenEmbedding, token, x, dim);
            int halfHead = headDim / 2;
            int ropeBase = pos * halfHead;
            int kvGroup = Math.max(1, nHeads / nKvHeads);
            float scale = (float) (1.0 / Math.sqrt(headDim));

            for (int l = 0; l < nLayers; l++) {
                if (cancelled.get()) return;
                LayerWeights lw = layers[l];

                rmsNorm(xb, x, lw.attnNorm, dim);
                matmul(q, xb, lw.wq, nHeads * headDim, dim);
                matmul(k, xb, lw.wk, kvDim, dim);
                matmul(v, xb, lw.wv, kvDim, dim);
                if (lw.bq != null) addTensorBias(q, lw.bq, nHeads * headDim);
                if (lw.bk != null) addTensorBias(k, lw.bk, kvDim);
                if (lw.bv != null) addTensorBias(v, lw.bv, kvDim);

                // Apply RoPE to Q and K
                for (int h = 0; h < nHeads; h++) {
                    applyRope(q, h * headDim, ropeBase, halfHead);
                }
                for (int h = 0; h < nKvHeads; h++) {
                    applyRope(k, h * headDim, ropeBase, halfHead);
                }

                // Store KV cache
                int cacheOffset = pos * kvDim;
                System.arraycopy(k, 0, keyCache[l], cacheOffset, kvDim);
                System.arraycopy(v, 0, valCache[l], cacheOffset, kvDim);

                float[] lKeyCache = keyCache[l];
                float[] lValCache = valCache[l];

                // Multi-head / GQA Attention
                for (int h = 0; h < nHeads; h++) {
                    int qOff = h * headDim;
                    int kvh = h / kvGroup;
                    int kvhOff = kvh * headDim;
                    int attOff = h * maxSeqLen;

                    float maxAtt = -Float.MAX_VALUE;
                    for (int t = 0; t <= pos; t++) {
                        int kOff = t * kvDim + kvhOff;
                        float dot = 0f;
                        for (int i = 0; i < headDim; i++) {
                            dot += q[qOff + i] * lKeyCache[kOff + i];
                        }
                        float score = dot * scale;
                        att[attOff + t] = score;
                        if (score > maxAtt) maxAtt = score;
                    }

                    float sumExp = 0f;
                    for (int t = 0; t <= pos; t++) {
                        float e = (float) Math.exp(att[attOff + t] - maxAtt);
                        att[attOff + t] = e;
                        sumExp += e;
                    }
                    float invSum = sumExp > 0f ? (1f / sumExp) : 0f;
                    for (int i = 0; i < headDim; i++) {
                        xb[qOff + i] = 0f;
                    }
                    for (int t = 0; t <= pos; t++) {
                        float w = att[attOff + t] * invSum;
                        int vOff = t * kvDim + kvhOff;
                        for (int i = 0; i < headDim; i++) {
                            xb[qOff + i] += w * lValCache[vOff + i];
                        }
                    }
                }

                matmul(xb2, xb, lw.wo, dim, nHeads * headDim);
                for (int i = 0; i < dim; i++) {
                    x[i] += xb2[i];
                }

                // FFN SwiGLU
                rmsNorm(xb, x, lw.ffnNorm, dim);
                matmul(hb, xb, lw.wGate, hiddenDim, dim);
                matmul(hb2, xb, lw.wUp, hiddenDim, dim);
                for (int i = 0; i < hiddenDim; i++) {
                    float g = hb[i];
                    float silu = g / (1.0f + (float) Math.exp(-g));
                    hb[i] = silu * hb2[i];
                }
                matmul(xb, hb, lw.wDown, dim, hiddenDim);
                for (int i = 0; i < dim; i++) {
                    x[i] += xb[i];
                }
            }

            if (computeLogits && !cancelled.get()) {
                rmsNorm(x, x, outputNorm, dim);
                matmul(logits, x, outputWeight, vocabSize, dim);
            }
        }

        private void applyRope(float[] vec, int offset, int ropeBase, int halfHead) {
            if (neoxRope) {
                for (int i = 0; i < halfHead; i++) {
                    float c = ropeCos[ropeBase + i];
                    float s = ropeSin[ropeBase + i];
                    float v0 = vec[offset + i];
                    float v1 = vec[offset + i + halfHead];
                    vec[offset + i] = v0 * c - v1 * s;
                    vec[offset + i + halfHead] = v0 * s + v1 * c;
                }
            } else {
                for (int i = 0; i < halfHead; i++) {
                    float c = ropeCos[ropeBase + i];
                    float s = ropeSin[ropeBase + i];
                    float v0 = vec[offset + 2 * i];
                    float v1 = vec[offset + 2 * i + 1];
                    vec[offset + 2 * i] = v0 * c - v1 * s;
                    vec[offset + 2 * i + 1] = v0 * s + v1 * c;
                }
            }
        }

        private MappedByteBuffer bufferForTensor(TensorInfo t, int[] baseOffsetOut) {
            if (globalBuffer != null) {
                baseOffsetOut[0] = (int) t.relOffset;
                return globalBuffer;
            }
            baseOffsetOut[0] = 0;
            return t.mappedSlice;
        }

        private void rmsNorm(float[] out, float[] in, TensorInfo weight, int size) {
            double ss = 0.0;
            for (int i = 0; i < size; i++) {
                double v = in[i];
                ss += v * v;
            }
            float inv = (float) (1.0 / Math.sqrt(ss / size + rmsNormEps));
            int[] baseArr = new int[1];
            MappedByteBuffer buf = bufferForTensor(weight, baseArr);
            int off = baseArr[0];
            if (weight.type == GGML_TYPE_F32) {
                for (int i = 0; i < size; i++) {
                    out[i] = in[i] * inv * buf.getFloat(off + i * 4);
                }
            } else if (weight.type == GGML_TYPE_F16) {
                for (int i = 0; i < size; i++) {
                    out[i] = in[i] * inv * F16_TO_F32[buf.getShort(off + i * 2) & 0xFFFF];
                }
            } else if (weight.type == GGML_TYPE_BF16) {
                for (int i = 0; i < size; i++) {
                    float w = Float.intBitsToFloat((buf.getShort(off + i * 2) & 0xFFFF) << 16);
                    out[i] = in[i] * inv * w;
                }
            } else {
                float[] tmp = new float[size];
                readRow(weight, 0, tmp, size);
                for (int i = 0; i < size; i++) {
                    out[i] = in[i] * inv * tmp[i];
                }
            }
        }

        private void addTensorBias(float[] vec, TensorInfo bias, int size) {
            int[] baseArr = new int[1];
            MappedByteBuffer buf = bufferForTensor(bias, baseArr);
            int off = baseArr[0];
            if (bias.type == GGML_TYPE_F32) {
                for (int i = 0; i < size; i++) {
                    vec[i] += buf.getFloat(off + i * 4);
                }
            } else if (bias.type == GGML_TYPE_F16) {
                for (int i = 0; i < size; i++) {
                    vec[i] += F16_TO_F32[buf.getShort(off + i * 2) & 0xFFFF];
                }
            } else if (bias.type == GGML_TYPE_BF16) {
                for (int i = 0; i < size; i++) {
                    vec[i] += Float.intBitsToFloat((buf.getShort(off + i * 2) & 0xFFFF) << 16);
                }
            }
        }

        private void readRow(TensorInfo t, int rowIdx, float[] dst, int nCols) {
            int[] baseArr = new int[1];
            MappedByteBuffer buf = bufferForTensor(t, baseArr);
            int blockSize = getTypeBlockSize(t.type);
            int typeSize = getTypeByteSize(t.type);
            long rowBytes = ((long) nCols / blockSize) * typeSize;
            int rowOff = (int) (baseArr[0] + rowIdx * rowBytes);
            switch (t.type) {
                case GGML_TYPE_F32:
                    for (int i = 0; i < nCols; i++) dst[i] = buf.getFloat(rowOff + i * 4);
                    break;
                case GGML_TYPE_F16:
                    for (int i = 0; i < nCols; i++) dst[i] = F16_TO_F32[buf.getShort(rowOff + i * 2) & 0xFFFF];
                    break;
                case GGML_TYPE_BF16:
                    for (int i = 0; i < nCols; i++) dst[i] = Float.intBitsToFloat((buf.getShort(rowOff + i * 2) & 0xFFFF) << 16);
                    break;
                case GGML_TYPE_Q8_0: {
                    int blocks = nCols / 32;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 34;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        int outBase = b * 32;
                        for (int j = 0; j < 32; j++) {
                            dst[outBase + j] = d * buf.get(bo + 2 + j);
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q4_0: {
                    int blocks = nCols / 32;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 18;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        int outBase = b * 32;
                        for (int j = 0; j < 16; j++) {
                            int qByte = buf.get(bo + 2 + j) & 0xFF;
                            dst[outBase + j] = d * ((qByte & 0x0F) - 8);
                            dst[outBase + 16 + j] = d * (((qByte >>> 4) & 0x0F) - 8);
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q4_1: {
                    int blocks = nCols / 32;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 20;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        float m = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                        int outBase = b * 32;
                        for (int j = 0; j < 16; j++) {
                            int qByte = buf.get(bo + 4 + j) & 0xFF;
                            dst[outBase + j] = d * (qByte & 0x0F) + m;
                            dst[outBase + 16 + j] = d * ((qByte >>> 4) & 0x0F) + m;
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q5_0: {
                    int blocks = nCols / 32;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 22;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        int qh = buf.getInt(bo + 2);
                        int outBase = b * 32;
                        for (int j = 0; j < 16; j++) {
                            int qByte = buf.get(bo + 6 + j) & 0xFF;
                            int xh0 = ((qh >>> j) & 1) << 4;
                            int xh1 = ((qh >>> (j + 16)) & 1) << 4;
                            dst[outBase + j] = d * (((qByte & 0x0F) | xh0) - 16);
                            dst[outBase + 16 + j] = d * ((((qByte >>> 4) & 0x0F) | xh1) - 16);
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q5_1: {
                    int blocks = nCols / 32;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 24;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        float m = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                        int qh = buf.getInt(bo + 4);
                        int outBase = b * 32;
                        for (int j = 0; j < 16; j++) {
                            int qByte = buf.get(bo + 8 + j) & 0xFF;
                            int q0 = (qByte & 0x0F) | (((qh >>> j) & 1) << 4);
                            int q1 = ((qByte >>> 4) & 0x0F) | (((qh >>> (j + 16)) & 1) << 4);
                            dst[outBase + j] = d * q0 + m;
                            dst[outBase + 16 + j] = d * q1 + m;
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q4_K: {
                    int blocks = nCols / 256;
                    byte[] sc = new byte[12];
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 144;
                        float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                        float dmin = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                        for (int s = 0; s < 12; s++) sc[s] = buf.get(bo + 4 + s);
                        int qBase = bo + 16;
                        int yBase = b * 256;
                        int is = 0;
                        for (int j = 0; j < 256; j += 64) {
                            int sc1 = getScaleK4(is, sc);
                            int m1 = getMinK4(is, sc);
                            int sc2 = getScaleK4(is + 1, sc);
                            int m2 = getMinK4(is + 1, sc);
                            float d1 = d * sc1, dm1 = dmin * m1;
                            float d2 = d * sc2, dm2 = dmin * m2;
                            for (int l = 0; l < 32; l++) {
                                int qb = buf.get(qBase + l) & 0xFF;
                                dst[yBase + j + l] = d1 * (qb & 0x0F) - dm1;
                                dst[yBase + j + 32 + l] = d2 * ((qb >>> 4) & 0x0F) - dm2;
                            }
                            qBase += 32;
                            is += 2;
                        }
                    }
                    break;
                }
                case GGML_TYPE_Q6_K: {
                    int blocks = nCols / 256;
                    for (int b = 0; b < blocks; b++) {
                        int bo = rowOff + b * 210;
                        float d = F16_TO_F32[buf.getShort(bo + 208) & 0xFFFF];
                        int ql = bo;
                        int qh = bo + 128;
                        int scOff = bo + 192;
                        int yBase = b * 256;
                        for (int n = 0; n < 256; n += 128) {
                            for (int l = 0; l < 32; l++) {
                                int is = l / 16;
                                int ql0 = buf.get(ql + l) & 0xFF;
                                int ql32 = buf.get(ql + l + 32) & 0xFF;
                                int qhb = buf.get(qh + l) & 0xFF;
                                int q1 = ((ql0 & 0xF) | ((qhb & 3) << 4)) - 32;
                                int q2 = ((ql32 & 0xF) | (((qhb >>> 2) & 3) << 4)) - 32;
                                int q3 = (((ql0 >>> 4) & 0xF) | (((qhb >>> 4) & 3) << 4)) - 32;
                                int q4 = (((ql32 >>> 4) & 0xF) | (((qhb >>> 6) & 3) << 4)) - 32;
                                dst[yBase + n + l] = d * buf.get(scOff + is) * q1;
                                dst[yBase + n + l + 32] = d * buf.get(scOff + is + 2) * q2;
                                dst[yBase + n + l + 64] = d * buf.get(scOff + is + 4) * q3;
                                dst[yBase + n + l + 96] = d * buf.get(scOff + is + 6) * q4;
                            }
                            ql += 64;
                            qh += 32;
                            scOff += 8;
                        }
                    }
                    break;
                }
                default:
                    Arrays.fill(dst, 0f);
                    break;
            }
        }

        private static int getScaleK4(int j, byte[] q) {
            if (j < 4) {
                return q[j] & 63;
            }
            return (q[j + 4] & 0x0F) | (((q[j - 4] & 0xFF) >>> 6) << 4);
        }

        private static int getMinK4(int j, byte[] q) {
            if (j < 4) {
                return q[j + 4] & 63;
            }
            return ((q[j + 4] & 0xFF) >>> 4) | (((q[j] & 0xFF) >>> 6) << 4);
        }

        private void matmul(float[] out, float[] in, TensorInfo w, int nRows, int nCols) {
            int[] baseArr = new int[1];
            MappedByteBuffer buf = bufferForTensor(w, baseArr);
            int baseOff = baseArr[0];
            int blockSize = getTypeBlockSize(w.type);
            int typeSize = getTypeByteSize(w.type);
            long rowBytes = ((long) nCols / blockSize) * typeSize;

            if (nRows < 128) {
                matmulRange(out, in, buf, baseOff, w.type, rowBytes, 0, nRows, nCols);
                return;
            }
            int workers = Math.min(WORKER_COUNT, Math.max(1, nRows / 64));
            CountDownLatch latch = new CountDownLatch(workers);
            int chunk = (nRows + workers - 1) / workers;
            for (int wIdx = 0; wIdx < workers; wIdx++) {
                final int rStart = wIdx * chunk;
                final int rEnd = Math.min(nRows, rStart + chunk);
                MATMUL_POOL.execute(() -> {
                    try {
                        if (rStart < rEnd) {
                            matmulRange(out, in, buf, baseOff, w.type, rowBytes, rStart, rEnd, nCols);
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }
            try {
                latch.await();
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }

        private static void matmulRange(
                float[] out, float[] x, MappedByteBuffer buf, int baseOff, int type, long rowBytes,
                int rStart, int rEnd, int nCols
        ) {
            switch (type) {
                case GGML_TYPE_Q8_0: {
                    int blocks = nCols / 32;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 34;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            int xBase = b * 32;
                            float bSum = 0f;
                            for (int j = 0; j < 32; j++) {
                                bSum += buf.get(bo + 2 + j) * x[xBase + j];
                            }
                            sum += d * bSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q4_0: {
                    int blocks = nCols / 32;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 18;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            int xBase = b * 32;
                            float bSum = 0f;
                            for (int j = 0; j < 16; j++) {
                                int qb = buf.get(bo + 2 + j) & 0xFF;
                                int q0 = (qb & 0x0F) - 8;
                                int q1 = ((qb >>> 4) & 0x0F) - 8;
                                bSum += q0 * x[xBase + j] + q1 * x[xBase + 16 + j];
                            }
                            sum += d * bSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q4_1: {
                    int blocks = nCols / 32;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 20;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            float m = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                            int xBase = b * 32;
                            float bSum = 0f;
                            float xSum = 0f;
                            for (int j = 0; j < 16; j++) {
                                int qb = buf.get(bo + 4 + j) & 0xFF;
                                float x0 = x[xBase + j];
                                float x1 = x[xBase + 16 + j];
                                bSum += (qb & 0x0F) * x0 + ((qb >>> 4) & 0x0F) * x1;
                                xSum += x0 + x1;
                            }
                            sum += d * bSum + m * xSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q5_0: {
                    int blocks = nCols / 32;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 22;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            int qh = buf.getInt(bo + 2);
                            int xBase = b * 32;
                            float bSum = 0f;
                            for (int j = 0; j < 16; j++) {
                                int qb = buf.get(bo + 6 + j) & 0xFF;
                                int q0 = ((qb & 0x0F) | (((qh >>> j) & 1) << 4)) - 16;
                                int q1 = (((qb >>> 4) & 0x0F) | (((qh >>> (j + 16)) & 1) << 4)) - 16;
                                bSum += q0 * x[xBase + j] + q1 * x[xBase + 16 + j];
                            }
                            sum += d * bSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q5_1: {
                    int blocks = nCols / 32;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 24;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            float m = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                            int qh = buf.getInt(bo + 4);
                            int xBase = b * 32;
                            float bSum = 0f;
                            float xSum = 0f;
                            for (int j = 0; j < 16; j++) {
                                int qb = buf.get(bo + 8 + j) & 0xFF;
                                int q0 = (qb & 0x0F) | (((qh >>> j) & 1) << 4);
                                int q1 = ((qb >>> 4) & 0x0F) | (((qh >>> (j + 16)) & 1) << 4);
                                float x0 = x[xBase + j];
                                float x1 = x[xBase + 16 + j];
                                bSum += q0 * x0 + q1 * x1;
                                xSum += x0 + x1;
                            }
                            sum += d * bSum + m * xSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q4_K: {
                    int blocks = nCols / 256;
                    byte[] sc = new byte[12];
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 144;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            float dmin = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                            for (int s = 0; s < 12; s++) sc[s] = buf.get(bo + 4 + s);
                            int qBase = bo + 16;
                            int xBase = b * 256;
                            int is = 0;
                            float dsum = 0f;
                            float msum = 0f;
                            for (int j = 0; j < 256; j += 64) {
                                int sc1 = getScaleK4(is, sc);
                                int m1 = getMinK4(is, sc);
                                int sc2 = getScaleK4(is + 1, sc);
                                int m2 = getMinK4(is + 1, sc);
                                float q0s = 0f, x0s = 0f;
                                float q1s = 0f, x1s = 0f;
                                int xb1 = xBase + j;
                                int xb2 = xb1 + 32;
                                for (int l = 0; l < 32; l++) {
                                    int qb = buf.get(qBase + l) & 0xFF;
                                    float vx0 = x[xb1 + l];
                                    float vx1 = x[xb2 + l];
                                    q0s += (qb & 0x0F) * vx0;
                                    x0s += vx0;
                                    q1s += ((qb >>> 4) & 0x0F) * vx1;
                                    x1s += vx1;
                                }
                                dsum += sc1 * q0s + sc2 * q1s;
                                msum += m1 * x0s + m2 * x1s;
                                qBase += 32;
                                is += 2;
                            }
                            sum += d * dsum - dmin * msum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q5_K: {
                    int blocks = nCols / 256;
                    byte[] sc = new byte[12];
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 176;
                            float d = F16_TO_F32[buf.getShort(bo) & 0xFFFF];
                            float dmin = F16_TO_F32[buf.getShort(bo + 2) & 0xFFFF];
                            for (int s = 0; s < 12; s++) sc[s] = buf.get(bo + 4 + s);
                            int qhBase = bo + 16;
                            int qlBase = bo + 48;
                            int xBase = b * 256;
                            int is = 0;
                            int u1 = 1, u2 = 2;
                            float dsum = 0f, msum = 0f;
                            for (int j = 0; j < 256; j += 64) {
                                int sc1 = getScaleK4(is, sc);
                                int m1 = getMinK4(is, sc);
                                int sc2 = getScaleK4(is + 1, sc);
                                int m2 = getMinK4(is + 1, sc);
                                float q0s = 0f, x0s = 0f, q1s = 0f, x1s = 0f;
                                int xb1 = xBase + j;
                                int xb2 = xb1 + 32;
                                for (int l = 0; l < 32; l++) {
                                    int qb = buf.get(qlBase + l) & 0xFF;
                                    int qhb = buf.get(qhBase + l) & 0xFF;
                                    int q0 = (qb & 0x0F) + (((qhb & u1) != 0) ? 16 : 0);
                                    int q1 = ((qb >>> 4) & 0x0F) + (((qhb & u2) != 0) ? 16 : 0);
                                    float vx0 = x[xb1 + l];
                                    float vx1 = x[xb2 + l];
                                    q0s += q0 * vx0;
                                    x0s += vx0;
                                    q1s += q1 * vx1;
                                    x1s += vx1;
                                }
                                dsum += sc1 * q0s + sc2 * q1s;
                                msum += m1 * x0s + m2 * x1s;
                                qlBase += 32;
                                is += 2;
                                u1 <<= 2;
                                u2 <<= 2;
                            }
                            sum += d * dsum - dmin * msum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_Q6_K: {
                    int blocks = nCols / 256;
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int b = 0; b < blocks; b++) {
                            int bo = ro + b * 210;
                            float d = F16_TO_F32[buf.getShort(bo + 208) & 0xFFFF];
                            int ql = bo;
                            int qh = bo + 128;
                            int scOff = bo + 192;
                            int xBase = b * 256;
                            float bSum = 0f;
                            for (int n = 0; n < 256; n += 128) {
                                int xb = xBase + n;
                                for (int l = 0; l < 32; l++) {
                                    int is = l / 16;
                                    int ql0 = buf.get(ql + l) & 0xFF;
                                    int ql32 = buf.get(ql + l + 32) & 0xFF;
                                    int qhb = buf.get(qh + l) & 0xFF;
                                    int q1 = ((ql0 & 0xF) | ((qhb & 3) << 4)) - 32;
                                    int q2 = ((ql32 & 0xF) | (((qhb >>> 2) & 3) << 4)) - 32;
                                    int q3 = (((ql0 >>> 4) & 0xF) | (((qhb >>> 4) & 3) << 4)) - 32;
                                    int q4 = (((ql32 >>> 4) & 0xF) | (((qhb >>> 6) & 3) << 4)) - 32;
                                    bSum += buf.get(scOff + is) * q1 * x[xb + l]
                                            + buf.get(scOff + is + 2) * q2 * x[xb + l + 32]
                                            + buf.get(scOff + is + 4) * q3 * x[xb + l + 64]
                                            + buf.get(scOff + is + 6) * q4 * x[xb + l + 96];
                                }
                                ql += 64;
                                qh += 32;
                                scOff += 8;
                            }
                            sum += d * bSum;
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_F16: {
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int c = 0; c < nCols; c++) {
                            sum += F16_TO_F32[buf.getShort(ro + c * 2) & 0xFFFF] * x[c];
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_BF16: {
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int c = 0; c < nCols; c++) {
                            float w = Float.intBitsToFloat((buf.getShort(ro + c * 2) & 0xFFFF) << 16);
                            sum += w * x[c];
                        }
                        out[r] = sum;
                    }
                    break;
                }
                case GGML_TYPE_F32:
                default: {
                    for (int r = rStart; r < rEnd; r++) {
                        int ro = (int) (baseOff + r * rowBytes);
                        float sum = 0f;
                        for (int c = 0; c < nCols; c++) {
                            sum += buf.getFloat(ro + c * 4) * x[c];
                        }
                        out[r] = sum;
                    }
                    break;
                }
            }
        }
    }
}
