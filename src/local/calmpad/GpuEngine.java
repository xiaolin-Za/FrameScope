package local.calmpad;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.opengl.GLES31;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Off-screen OpenGL ES 3.1 compute benchmark used by the Ignite page.
 *
 * All methods must be called on the same thread. The class owns a private EGL
 * context and never touches the UI or the screen.
 */
public final class GpuEngine implements AutoCloseable {
    public static final int GROUPS = 4096;
    public static final int LOCAL_SIZE = 128;
    public static final int THREADS = GROUPS * LOCAL_SIZE;
    public static final int ITERATIONS = 4096;
    public static final int FLOPS_PER_ITERATION = 4 * 4 * 2;
    public static final long OPS_PER_ROUND =
            (long) THREADS * ITERATIONS * FLOPS_PER_ITERATION;

    private static final int EGL_OPENGL_ES3_BIT_KHR = 0x40;
    private static final int TARGET_MS = 800;
    private static final long SAMPLE_INTERVAL_NS = 500_000_000L;

    private static final String FP32_SHADER =
            "#version 310 es\n" +
            "precision highp float;\n" +
            "precision highp int;\n" +
            "layout(local_size_x = " + LOCAL_SIZE + ") in;\n" +
            "layout(std430, binding = 0) writeonly buffer Out { vec4 data[]; };\n" +
            "uniform uint iterations;\n" +
            "void main() {\n" +
            "  uint id = gl_GlobalInvocationID.x;\n" +
            "  float s = float(id & 1023u) * 0.001f + 0.125f;\n" +
            "  vec4 a0 = vec4(s, s + 0.11, s + 0.23, s + 0.35);\n" +
            "  vec4 a1 = vec4(s + 0.07, s + 0.17, s + 0.29, s + 0.41);\n" +
            "  vec4 a2 = vec4(s + 0.05, s + 0.19, s + 0.31, s + 0.47);\n" +
            "  vec4 a3 = vec4(s + 0.09, s + 0.21, s + 0.33, s + 0.43);\n" +
            "  const vec4 m = vec4(1.001953125, 0.998046875, 1.0009765625, 0.9990234375);\n" +
            "  const vec4 c = vec4(0.0009765625, -0.0009765625, 0.00048828125, -0.00048828125);\n" +
            "  for (uint i = 0u; i < iterations; ++i) {\n" +
            "    a0 = a0 * m + c;\n" +
            "    a1 = a1 * m + c;\n" +
            "    a2 = a2 * m + c;\n" +
            "    a3 = a3 * m + c;\n" +
            "  }\n" +
            "  data[id] = (a0 + a1) + (a2 + a3);\n" +
            "}\n";

    private static final String COPY_SHADER =
            "#version 310 es\n" +
            "precision highp float;\n" +
            "precision highp int;\n" +
            "layout(local_size_x = " + LOCAL_SIZE + ") in;\n" +
            "layout(std430, binding = 0) readonly buffer In { vec4 src[]; };\n" +
            "layout(std430, binding = 1) writeonly buffer Out { vec4 dst[]; };\n" +
            "void main() {\n" +
            "  uint base = gl_GlobalInvocationID.x * 8u;\n" +
            "  for (uint j = 0u; j < 8u; ++j) {\n" +
            "    uint k = base + j;\n" +
            "    dst[k] = src[k] * 1.0009765625 + vec4(0.00048828125);\n" +
            "  }\n" +
            "}\n";

    private static final String MATVEC_SHADER =
            "#version 310 es\n" +
            "precision highp float;\n" +
            "precision highp int;\n" +
            "layout(local_size_x = " + LOCAL_SIZE + ") in;\n" +
            "layout(std430, binding = 0) writeonly buffer Out { vec4 data[]; };\n" +
            "uniform uint iterations;\n" +
            "void main() {\n" +
            "  uint id = gl_GlobalInvocationID.x;\n" +
            "  float s = float(id & 1023u) * 0.001f + 0.125f;\n" +
            "  vec4 v = vec4(s, s + 0.11, s + 0.23, s + 0.35);\n" +
            "  const mat4 m = mat4(\n" +
            "    1.0009765625, 0.001953125, -0.001953125, 0.0009765625,\n" +
            "    -0.001953125, 1.0009765625, 0.001953125, -0.0009765625,\n" +
            "    0.001953125, -0.001953125, 1.0009765625, 0.0009765625,\n" +
            "    -0.0009765625, 0.0009765625, 0.001953125, 1.0009765625);\n" +
            "  for (uint i = 0u; i < iterations; ++i) {\n" +
            "    v = m * v;\n" +
            "  }\n" +
            "  data[id] = v;\n" +
            "}\n";

    private static final String INT_SHADER =
            "#version 310 es\n" +
            "precision highp float;\n" +
            "precision highp int;\n" +
            "layout(local_size_x = " + LOCAL_SIZE + ") in;\n" +
            "layout(std430, binding = 0) writeonly buffer Out { vec4 data[]; };\n" +
            "uniform uint iterations;\n" +
            "void main() {\n" +
            "  uint id = gl_GlobalInvocationID.x;\n" +
            "  uvec4 a0 = uvec4(id * 1664525u + 1013904223u, id * 1013904223u + 1664525u,\n" +
            "                   id * 22695477u + 1u, id * 1103515245u + 12345u);\n" +
            "  uvec4 a1 = a0 + uvec4(17u, 31u, 47u, 61u);\n" +
            "  uvec4 a2 = a0 + uvec4(89u, 107u, 131u, 151u);\n" +
            "  uvec4 a3 = a0 + uvec4(173u, 197u, 223u, 251u);\n" +
            "  const uvec4 m = uvec4(1664525u, 22695477u, 1103515245u, 214013u);\n" +
            "  const uvec4 c = uvec4(1013904223u, 1u, 12345u, 69069u);\n" +
            "  for (uint i = 0u; i < iterations; ++i) {\n" +
            "    a0 = a0 * m + c;\n" +
            "    a1 = a1 * m + c;\n" +
            "    a2 = a2 * m + c;\n" +
            "    a3 = a3 * m + c;\n" +
            "  }\n" +
            "  uvec4 r = (a0 ^ a1) + (a2 ^ a3);\n" +
            "  data[id] = vec4(float(r.x & 0xffffu) + 1.0, float(r.y & 0xffffu) + 1.0,\n" +
            "                  float(r.z & 0xffffu) + 1.0, float(r.w & 0xffffu) + 1.0);\n" +
            "}\n";

    public static final class Info {
        public String vendor = "";
        public String renderer = "";
        public String version = "";
        public String shortVersion = "";
        public String shadingLanguage = "";
        public int maxWorkGroupInvocations;
    }

    public static final class ComputeResult {
        public double gflops;
        public double variabilityPct;
        public double minGflops;
        public double maxGflops;
        public long opsPerRound;
        public boolean verified;
    }

    public static final class BandwidthResult {
        public double gbPerSec;
        public double variabilityPct;
        public long bytesPerPass;
        public boolean verified;
    }

    // 3D 渲染跑分是独立预留题，不属于这里的 QuickResult 五项。
    // 后续接入时新增渲染任务的引擎入口与结果字段，再同步 GpuLabActivity 的独立卡片与评分口径。
    public static final class QuickResult {
        public ComputeResult fp32;
        public ComputeResult half;
        public ComputeResult matrix;
        public ComputeResult integer;
        public BandwidthResult bandwidth;
    }

    /** Configurable stress kernel: operation, vector width and precision. */
    public static final class Mode {
        public final String op;
        public final int width;
        public final boolean half;

        public Mode(String op, int width, boolean half) {
            if (!("MADD".equals(op) || "MUL".equals(op) || "ADD".equals(op) || "MIX".equals(op))) {
                throw new IllegalArgumentException("unknown operation: " + op);
            }
            if (width < 1 || width > 4) throw new IllegalArgumentException("unknown width");
            this.op = op;
            this.width = width;
            this.half = half;
        }

        public int scalarOps() {
            if ("MADD".equals(op)) return 2;
            if ("MIX".equals(op)) return 3;
            return 1;
        }

        public long opsPerRound() {
            return (long) THREADS * ITERATIONS * width * 4L * scalarOps();
        }

        public String precisionLabel() {
            return half ? "mediump" : "FP32";
        }

        public String widthLabel() {
            return width == 1 ? "标量" : "vec" + width;
        }

        public String opLabel() {
            if ("MADD".equals(op)) return "乘加 MADD";
            if ("MUL".equals(op)) return "乘法 MUL";
            if ("ADD".equals(op)) return "加法 ADD";
            return "乘加+加";
        }

        public String label() {
            return precisionLabel() + " · " + widthLabel() + " · " + opLabel();
        }

        public boolean isDefault() {
            return !half && width == 4 && "MADD".equals(op);
        }
    }

    public static final Mode DEFAULT_MODE = new Mode("MADD", 4, false);

    public static final class StressSample {
        public final long elapsedMs;
        public final double gflops;

        StressSample(long elapsedMs, double gflops) {
            this.elapsedMs = elapsedMs;
            this.gflops = gflops;
        }
    }

    public static final class StressResult {
        public ArrayList<StressSample> samples = new ArrayList<>();
        public double peakGflops;
        public double averageGflops;
        public double tailGflops;
        public double retentionPct;
        public long durationMs;
        public boolean cancelled;
        public boolean verified;
        public String modeLabel = DEFAULT_MODE.label();
    }

    public interface Callback {
        void onStage(int stage);
        void onLiveResult(int stage, double value);
        void onStressSample(long elapsedMs, double gflops);
    }

    public static final class CancelledException extends Exception {
    }

    public static final class GpuException extends Exception {
        public GpuException(String message) {
            super(message);
        }

        public GpuException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface = EGL14.EGL_NO_SURFACE;
    private int programFp32;
    private int programHalf;
    private int programCopy;
    private int programMatvec;
    private int programInt;
    private int uniformFp32 = -1;
    private int uniformHalf = -1;
    private int uniformMatvec = -1;
    private int uniformInt = -1;
    private final Info info = new Info();
    private boolean opened;

    public Info info() {
        return info;
    }

    public void open() throws GpuException {
        if (opened) return;
        try {
            clearGlErrors();
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == EGL14.EGL_NO_DISPLAY) throw new GpuException("无法取得 EGL 显示");
            int[] version = new int[2];
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                throw new GpuException("EGL 初始化失败");
            }
            int[] configAttribs = {
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, count, 0)
                    || count[0] < 1) {
                throw new GpuException("设备没有可用的 OpenGL ES 3 离屏配置");
            }
            int[] contextAttribs = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE};
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    contextAttribs, 0);
            if (context == EGL14.EGL_NO_CONTEXT) throw new GpuException("无法创建 OpenGL ES 3.1 上下文");
            int[] surfaceAttribs = {
                    EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE
            };
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0);
            if (surface == EGL14.EGL_NO_SURFACE) throw new GpuException("无法创建离屏表面");
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                throw new GpuException("无法启用 OpenGL ES 上下文");
            }
            info.vendor = safe(GL_STRING(GLES20.GL_VENDOR));
            info.renderer = safe(GL_STRING(GLES20.GL_RENDERER));
            info.version = safe(GL_STRING(GLES20.GL_VERSION));
            info.shadingLanguage = safe(GL_STRING(GLES20.GL_SHADING_LANGUAGE_VERSION));
            info.shortVersion = shortVersion(info.version);
            int[] maxInvocations = new int[1];
            GLES20.glGetIntegerv(GLES31.GL_MAX_COMPUTE_WORK_GROUP_INVOCATIONS,
                    maxInvocations, 0);
            info.maxWorkGroupInvocations = maxInvocations[0];
            if (info.maxWorkGroupInvocations > 0
                    && info.maxWorkGroupInvocations < LOCAL_SIZE) {
                throw new GpuException("GPU 不支持当前计算工作组大小");
            }
            programFp32 = buildProgram(FP32_SHADER, "FP32 乘加着色器");
            programHalf = buildProgram(
                    FP32_SHADER.replace("precision highp float;", "precision mediump float;"),
                    "半精度乘加着色器");
            programCopy = buildProgram(COPY_SHADER, "带宽拷贝着色器");
            programMatvec = buildProgram(MATVEC_SHADER, "FP32 矩阵向量着色器");
            programInt = buildProgram(INT_SHADER, "INT32 整数吞吐着色器");
            uniformFp32 = GLES31.glGetUniformLocation(programFp32, "iterations");
            uniformHalf = GLES31.glGetUniformLocation(programHalf, "iterations");
            uniformMatvec = GLES31.glGetUniformLocation(programMatvec, "iterations");
            uniformInt = GLES31.glGetUniformLocation(programInt, "iterations");
            if (uniformFp32 < 0 || uniformHalf < 0 || uniformMatvec < 0 || uniformInt < 0) {
                throw new GpuException("着色器接口不完整（iterations）");
            }
            checkGl("初始化算力内核");
            opened = true;
        } catch (GpuException e) {
            close();
            throw e;
        } catch (Throwable t) {
            close();
            throw new GpuException("GPU 算力上下文初始化失败", t);
        }
    }

    public QuickResult runQuick(Callback callback, AtomicBoolean cancel) throws Exception {
        ensureOpen();
        callbackStage(callback, 0);
        ComputeResult fp32 = runCompute(programFp32, uniformFp32, 0, callback, cancel);
        callbackStage(callback, 1);
        ComputeResult half = runCompute(programHalf, uniformHalf, 1, callback, cancel);
        callbackStage(callback, 2);
        ComputeResult matrix = runCompute(programMatvec, uniformMatvec, 2, callback, cancel);
        callbackStage(callback, 3);
        ComputeResult integer = runCompute(programInt, uniformInt, 3, callback, cancel);
        callbackStage(callback, 4);
        BandwidthResult bw = runBandwidth(callback, cancel);
        QuickResult result = new QuickResult();
        result.fp32 = fp32;
        result.half = half;
        result.matrix = matrix;
        result.integer = integer;
        result.bandwidth = bw;
        return result;
    }

    private ComputeResult runCompute(int program, int uniform, int stage, Callback callback,
                                     AtomicBoolean cancel) throws Exception {
        checkCancelled(cancel);
        int buffer = 0;
        try {
            int[] ids = new int[1];
            GLES31.glGenBuffers(1, ids, 0);
            buffer = ids[0];
            long bytes = (long) THREADS * 4L * 4L;
            GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, buffer);
            GLES31.glBufferData(GLES31.GL_SHADER_STORAGE_BUFFER, (int) bytes, null,
                    GLES31.GL_DYNAMIC_DRAW);
            GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, buffer);
            GLES31.glUseProgram(program);
            GLES31.glUniform1ui(uniform, ITERATIONS);
            clearGlErrors();
            GLES31.glDispatchCompute(GROUPS, 1, 1);
            GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
            GLES31.glFinish();
            checkGl("计算预热");
            boolean verified = verifyBuffer(buffer, THREADS);
            if (!verified) throw new GpuException("GPU 计算结果未通过有限值校验");
            long pilotStart = System.nanoTime();
            dispatchComputeRound();
            long pilotNs = Math.max(1L, System.nanoTime() - pilotStart);
            int reps = (int) Math.max(1L, Math.min(256L,
                    (TARGET_MS * 1_000_000L + pilotNs - 1) / pilotNs));
            double[] passes = new double[3];
            for (int p = 0; p < 3; p++) {
                checkCancelled(cancel);
                long start = System.nanoTime();
                for (int r = 0; r < reps; r++) {
                    GLES31.glDispatchCompute(GROUPS, 1, 1);
                }
                GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
                GLES31.glFinish();
                long elapsed = Math.max(1L, System.nanoTime() - start);
                checkGl("计算测量");
                passes[p] = (double) reps * OPS_PER_ROUND / elapsed;
                callbackLive(callback, stage, passes[p]);
            }
            ComputeResult result = new ComputeResult();
            double[] sorted = passes.clone();
            Arrays.sort(sorted);
            result.gflops = sorted[1];
            double mean = (passes[0] + passes[1] + passes[2]) / 3.0;
            double var = ((passes[0] - mean) * (passes[0] - mean)
                    + (passes[1] - mean) * (passes[1] - mean)
                    + (passes[2] - mean) * (passes[2] - mean)) / 3.0;
            result.variabilityPct = mean > 0 ? Math.sqrt(var) / mean * 100.0 : 0;
            result.minGflops = sorted[0];
            result.maxGflops = sorted[2];
            result.opsPerRound = OPS_PER_ROUND;
            result.verified = verified;
            return result;
        } finally {
            if (buffer != 0) GLES31.glDeleteBuffers(1, new int[]{buffer}, 0);
        }
    }

    private void dispatchComputeRound() {
        GLES31.glDispatchCompute(GROUPS, 1, 1);
        GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
        GLES31.glFinish();
    }

    private BandwidthResult runBandwidth(Callback callback, AtomicBoolean cancel) throws Exception {
        checkCancelled(cancel);
        final int perBuffer = 64 * 1024 * 1024;
        final long perPass = (long) perBuffer * 2L;
        int[] buffers = new int[2];
        try {
            GLES31.glGenBuffers(2, buffers, 0);
            FloatBuffer init = ByteBuffer.allocateDirect(perBuffer)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer();
            for (int i = 0; i < init.capacity(); i++) {
                init.put(i, ((i & 255) * 0.01f) + 0.125f);
            }
            GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, buffers[0]);
            GLES31.glBufferData(GLES31.GL_SHADER_STORAGE_BUFFER, perBuffer, init,
                    GLES31.GL_STATIC_DRAW);
            GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, buffers[1]);
            GLES31.glBufferData(GLES31.GL_SHADER_STORAGE_BUFFER, perBuffer, null,
                    GLES31.GL_DYNAMIC_DRAW);
            init = null;
            GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, buffers[0]);
            GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 1, buffers[1]);
            GLES31.glUseProgram(programCopy);
            clearGlErrors();
            dispatchCopyRound();
            checkGl("带宽预热");
            boolean verified = verifyBuffer(buffers[1], THREADS * 8);
            if (!verified) throw new GpuException("内存带宽结果未通过有限值校验");
            int pilotRounds = 4;
            long pilotStart = System.nanoTime();
            for (int i = 0; i < pilotRounds; i++) dispatchCopyRound();
            long pilotNs = Math.max(1L, System.nanoTime() - pilotStart);
            int reps = (int) Math.max(1L, Math.min(2048L,
                    (TARGET_MS * 1_000_000L * pilotRounds + pilotNs - 1) / pilotNs));
            double[] passes = new double[3];
            for (int p = 0; p < 3; p++) {
                checkCancelled(cancel);
                long start = System.nanoTime();
                for (int r = 0; r < reps; r++) {
                    GLES31.glDispatchCompute(GROUPS, 1, 1);
                }
                GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
                GLES31.glFinish();
                long elapsed = Math.max(1L, System.nanoTime() - start);
                checkGl("带宽测量");
                passes[p] = (double) reps * perPass / elapsed;
                callbackLive(callback, 4, passes[p]);
            }
            double[] sorted = passes.clone();
            Arrays.sort(sorted);
            double mean = (passes[0] + passes[1] + passes[2]) / 3.0;
            double var = ((passes[0] - mean) * (passes[0] - mean)
                    + (passes[1] - mean) * (passes[1] - mean)
                    + (passes[2] - mean) * (passes[2] - mean)) / 3.0;
            BandwidthResult result = new BandwidthResult();
            result.gbPerSec = sorted[1];
            result.variabilityPct = mean > 0 ? Math.sqrt(var) / mean * 100.0 : 0;
            result.bytesPerPass = perPass;
            result.verified = verified;
            return result;
        } finally {
            if (buffers[0] != 0 || buffers[1] != 0) GLES31.glDeleteBuffers(2, buffers, 0);
        }
    }

    private void dispatchCopyRound() {
        GLES31.glDispatchCompute(GROUPS, 1, 1);
        GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
        GLES31.glFinish();
    }

    public StressResult runStress(long durationMs, Callback callback, AtomicBoolean cancel)
            throws Exception {
        return runStress(DEFAULT_MODE, durationMs, callback, cancel);
    }

    public StressResult runStress(Mode mode, long durationMs, Callback callback,
                                  AtomicBoolean cancel) throws Exception {
        ensureOpen();
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_FOREGROUND);
        if (mode == null) mode = DEFAULT_MODE;
        // durationMs <= 0 means run until the caller flips cancel or stops the engine.
        long durationNs = durationMs <= 0L ? Long.MAX_VALUE
                : Math.max(500L, durationMs) * 1_000_000L;
        int buffer = 0;
        int customProgram = 0;
        try {
            int chosenProgram;
            int chosenUniform;
            long opsPerRound;
            if (mode.isDefault()) {
                chosenProgram = programFp32;
                chosenUniform = uniformFp32;
                opsPerRound = OPS_PER_ROUND;
            } else {
                customProgram = buildProgram(customShader(mode), "自定义算力着色器");
                chosenProgram = customProgram;
                chosenUniform = GLES31.glGetUniformLocation(chosenProgram, "iterations");
                if (chosenUniform < 0) throw new GpuException("自定义着色器接口不完整");
                opsPerRound = mode.opsPerRound();
            }
            int[] ids = new int[1];
            GLES31.glGenBuffers(1, ids, 0);
            buffer = ids[0];
            GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, buffer);
            GLES31.glBufferData(GLES31.GL_SHADER_STORAGE_BUFFER,
                    THREADS * 4 * 4, null, GLES31.GL_DYNAMIC_DRAW);
            GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, buffer);
            GLES31.glUseProgram(chosenProgram);
            GLES31.glUniform1ui(chosenUniform, ITERATIONS);
            clearGlErrors();
            for (int i = 0; i < 2; i++) dispatchComputeRound();
            checkGl("烤机预热");
            boolean verified = verifyBuffer(buffer, THREADS);
            if (!verified) throw new GpuException("GPU 烤机结果未通过有限值校验");
            StressResult result = new StressResult();
            result.verified = verified;
            result.modeLabel = mode.label();
            long start = System.nanoTime();
            long last = start;
            long windowOps = 0;
            long opsSinceCheck = 0;
            while (true) {
                if (cancel != null && cancel.get()) {
                    result.cancelled = true;
                    break;
                }
                long now = System.nanoTime();
                if (now - start >= durationNs) break;
                GLES31.glDispatchCompute(GROUPS, 1, 1);
                GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT);
                GLES31.glFinish();
                checkGl("持续烤机");
                windowOps += opsPerRound;
                opsSinceCheck += opsPerRound;
                if (opsSinceCheck > 8L * opsPerRound) {
                    verified = verified && verifyBuffer(buffer, THREADS);
                    opsSinceCheck = 0;
                }
                now = System.nanoTime();
                if (now - last >= SAMPLE_INTERVAL_NS) {
                    double gflops = (double) windowOps / Math.max(1L, now - last);
                    long elapsed = (now - start) / 1_000_000L;
                    result.samples.add(new StressSample(elapsed, gflops));
                    if (callback != null) callback.onStressSample(elapsed, gflops);
                    last = now;
                    windowOps = 0;
                }
            }
            long end = System.nanoTime();
            if (!result.cancelled && windowOps > 0 && end - last >= 150_000_000L) {
                double gflops = (double) windowOps / Math.max(1L, end - last);
                long elapsed = (end - start) / 1_000_000L;
                result.samples.add(new StressSample(elapsed, gflops));
                if (callback != null) callback.onStressSample(elapsed, gflops);
            }
            result.durationMs = (end - start) / 1_000_000L;
            result.cancelled = result.cancelled || (cancel != null && cancel.get());
            result.verified = verified;
            finishStressStats(result);
            return result;
        } finally {
            if (buffer != 0) GLES31.glDeleteBuffers(1, new int[]{buffer}, 0);
            if (customProgram != 0) GLES20.glDeleteProgram(customProgram);
        }
    }

    private static String customShader(Mode mode) {
        String vt = mode.width == 1 ? "float" : "vec" + mode.width;
        String precision = mode.half ? "mediump" : "highp";
        float[] mv = {1.001953125f, 0.998046875f, 1.0009765625f, 0.9990234375f};
        float[] cv = {0.0009765625f, -0.0009765625f, 0.00048828125f, -0.00048828125f};
        float[] dv = {0.000244140625f, -0.000244140625f, 0.0001220703125f, -0.0001220703125f};
        float[][] seeds = {
                {0.0f, 0.11f, 0.23f, 0.35f},
                {0.07f, 0.17f, 0.29f, 0.41f},
                {0.05f, 0.19f, 0.31f, 0.47f},
                {0.09f, 0.21f, 0.33f, 0.43f}
        };
        StringBuilder s = new StringBuilder();
        s.append("#version 310 es\n");
        s.append("precision ").append(precision).append(" float;\n");
        s.append("precision highp int;\n");
        s.append("layout(local_size_x = ").append(LOCAL_SIZE).append(") in;\n");
        s.append("layout(std430, binding = 0) writeonly buffer Out { vec4 data[]; };\n");
        s.append("uniform uint iterations;\nvoid main() {\n");
        s.append("  uint id = gl_GlobalInvocationID.x;\n");
        s.append("  float s = float(id & 1023u) * 0.001f + 0.125f;\n");
        for (int a = 0; a < 4; a++) {
            s.append("  ").append(vt).append(" a").append(a).append(" = s + ")
                    .append(vectorLiteral(seeds[a], mode.width)).append(";\n");
        }
        s.append("  const ").append(vt).append(" m = ")
                .append(vectorLiteral(mv, mode.width)).append(";\n");
        if (!"MUL".equals(mode.op)) {
            s.append("  const ").append(vt).append(" c = ")
                    .append(vectorLiteral(cv, mode.width)).append(";\n");
        }
        if ("MIX".equals(mode.op)) {
            s.append("  const ").append(vt).append(" d = ")
                    .append(vectorLiteral(dv, mode.width)).append(";\n");
        }
        s.append("  for (uint i = 0u; i < iterations; ++i) {\n");
        for (int a = 0; a < 4; a++) {
            if ("MADD".equals(mode.op)) {
                s.append("    a").append(a).append(" = a").append(a).append(" * m + c;\n");
            } else if ("MUL".equals(mode.op)) {
                s.append("    a").append(a).append(" = a").append(a).append(" * m;\n");
            } else if ("ADD".equals(mode.op)) {
                s.append("    a").append(a).append(" = a").append(a).append(" + c;\n");
            } else {
                s.append("    a").append(a).append(" = a").append(a).append(" * m + c;\n");
                s.append("    a").append(a).append(" = a").append(a).append(" + d;\n");
            }
        }
        s.append("  }\n");
        if (mode.width == 4) {
            s.append("  data[id] = (a0 + a1) + (a2 + a3);\n");
        } else if (mode.width == 3) {
            s.append("  data[id] = vec4((a0 + a1) + (a2 + a3), 1.0);\n");
        } else if (mode.width == 2) {
            s.append("  data[id] = vec4((a0 + a1) + (a2 + a3), 0.0, 1.0);\n");
        } else {
            s.append("  data[id] = vec4((a0 + a1) + (a2 + a3), 0.0, 1.0, 0.0);\n");
        }
        s.append("}\n");
        return s.toString();
    }

    private static String vectorLiteral(float[] all, int width) {
        StringBuilder b = new StringBuilder();
        if (width == 1) {
            b.append(String.format(Locale.US, "%.10ff", all[0]));
        } else {
            b.append("vec").append(width).append("(");
            for (int i = 0; i < width; i++) {
                if (i > 0) b.append(", ");
                b.append(String.format(Locale.US, "%.10ff", all[i]));
            }
            b.append(")");
        }
        return b.toString();
    }

    public static void finishStressStats(StressResult result) {
        int n = result.samples.size();
        if (n == 0) return;
        double max = -Double.MAX_VALUE;
        double min = Double.MAX_VALUE;
        double sum = 0;
        for (StressSample sample : result.samples) {
            max = Math.max(max, sample.gflops);
            min = Math.min(min, sample.gflops);
            sum += sample.gflops;
        }
        int tailCount = Math.min(4, n);
        double tail = 0;
        for (int i = n - tailCount; i < n; i++) tail += result.samples.get(i).gflops;
        result.peakGflops = max;
        result.averageGflops = sum / n;
        result.tailGflops = tail / tailCount;
        result.retentionPct = max > 0 ? result.tailGflops / max * 100.0 : 0;
    }

    private boolean verifyBuffer(int buffer, int vec4Count) {
        int floats = Math.min(vec4Count * 4, 1024);
        GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, buffer);
        ByteBuffer mapped = (ByteBuffer) GLES30.glMapBufferRange(
                GLES31.GL_SHADER_STORAGE_BUFFER, 0, floats * 4, GLES30.GL_MAP_READ_BIT);
        if (mapped == null) return false;
        try {
            mapped.order(ByteOrder.nativeOrder());
            FloatBuffer values = mapped.asFloatBuffer();
            double total = 0;
            for (int i = 0; i < floats; i++) {
                float v = values.get(i);
                if (!Float.isFinite(v) || Math.abs(v) > 1e30f) return false;
                total += v;
            }
            return Double.isFinite(total) && Math.abs(total) > 1e-7;
        } finally {
            GLES30.glUnmapBuffer(GLES31.GL_SHADER_STORAGE_BUFFER);
        }
    }

    private static String GL_STRING(int name) {
        return GLES20.glGetString(name);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String shortVersion(String version) {
        String[] pieces = version.trim().split("\\s+");
        if (pieces.length >= 3) return pieces[0] + " " + pieces[1] + " " + pieces[2];
        if (pieces.length == 2) return pieces[0] + " " + pieces[1];
        return version;
    }

    private int buildProgram(String source, String label) throws GpuException {
        int shader = GLES20.glCreateShader(GLES31.GL_COMPUTE_SHADER);
        if (shader == 0) throw new GpuException(label + "：无法创建着色器");
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = safe(GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            throw new GpuException(label + "编译失败：" + log);
        }
        int program = GLES20.glCreateProgram();
        if (program == 0) {
            GLES20.glDeleteShader(shader);
            throw new GpuException(label + "：无法创建程序");
        }
        GLES20.glAttachShader(program, shader);
        GLES20.glLinkProgram(program);
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(shader);
        if (status[0] == 0) {
            String log = safe(GLES20.glGetProgramInfoLog(program));
            GLES20.glDeleteProgram(program);
            throw new GpuException(label + "链接失败：" + log);
        }
        return program;
    }

    private static void clearGlErrors() {
        for (int i = 0; i < 16 && GLES20.glGetError() != GLES20.GL_NO_ERROR; i++) {
            // Drain stale errors before a new stage.
        }
    }

    private static void checkGl(String stage) throws GpuException {
        int err = GLES20.glGetError();
        if (err != GLES20.GL_NO_ERROR) {
            throw new GpuException(stage + "失败（GL 0x"
                    + Integer.toHexString(err).toUpperCase(Locale.US) + "）");
        }
    }

    private static void checkCancelled(AtomicBoolean cancel) throws CancelledException {
        if (cancel != null && cancel.get()) throw new CancelledException();
    }

    private static void callbackStage(Callback callback, int stage) {
        if (callback != null) callback.onStage(stage);
    }

    private static void callbackLive(Callback callback, int stage, double value) {
        if (callback != null) callback.onLiveResult(stage, value);
    }

    private void ensureOpen() throws GpuException {
        if (!opened) throw new GpuException("GPU 算力上下文尚未初始化");
    }

    @Override
    public void close() {
        opened = false;
        try {
            if (programFp32 != 0) GLES20.glDeleteProgram(programFp32);
            if (programHalf != 0) GLES20.glDeleteProgram(programHalf);
            if (programCopy != 0) GLES20.glDeleteProgram(programCopy);
            if (programMatvec != 0) GLES20.glDeleteProgram(programMatvec);
            if (programInt != 0) GLES20.glDeleteProgram(programInt);
        } catch (Throwable ignored) {
        }
        programFp32 = programHalf = programCopy = programMatvec = programInt = 0;
        try {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT);
                if (surface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, surface);
                }
                if (context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context);
                }
                EGL14.eglTerminate(display);
            }
        } catch (Throwable ignored) {
        }
        surface = EGL14.EGL_NO_SURFACE;
        context = EGL14.EGL_NO_CONTEXT;
        display = EGL14.EGL_NO_DISPLAY;
    }
}
