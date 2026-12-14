package metalfx;

import java.util.concurrent.TimeUnit;

final class FrameGenerationBudget {
    enum State {
        MEASURING, DISPLAY_LIMIT, PROBING, GENERATING, NO_GAIN, FORCED, UNSYNCED
    }

    private static final long BASELINE_NS = TimeUnit.MILLISECONDS.toNanos(720);
    private static final long TRIAL_NS = TimeUnit.MILLISECONDS.toNanos(1650);
    private static final int SYNCED_MAX_CADENCE = 8;
    private static final int UNSYNCED_MAX_CADENCE = 32;

    private int refreshRate;
    private int frameLimit;
    private int cadence;
    private int samples;
    private int changedSamples;
    private long started;
    private long realAtStart;
    private long generatedAtStart;
    private long surfaceKey;
    private double baselineFps;
    private double baselinePresented;
    private double generatedFps;
    private Options.GenerationMode mode;
    private State state = State.MEASURING;

    void reset() {
        started = 0;
        mode = null;
        changedSamples = 0;
        baselineFps = 0;
        baselinePresented = 0;
        generatedFps = 0;
        cadence = 0;
        state = State.MEASURING;
    }

    void suspendSampling() {
        started = 0;
    }

    int update(long now, int refresh, int limit, long size, long real, long generated, Options.GenerationMode requestedMode) {
        if (refresh != refreshRate || limit != frameLimit || size != surfaceKey || requestedMode != mode) {
            reset();
            refreshRate = refresh;
            frameLimit = limit;
            surfaceKey = size;
            mode = requestedMode;
            if (mode == Options.GenerationMode.FORCED) {
                state = refresh == 0 ? State.UNSYNCED : State.FORCED;
                cadence = 1;
            }
        }
        if (started == 0) {
            startSample(now, real, generated);
            return cadence;
        }
        samples++;
        long duration = now - started;
        if (duration < (cadence > 0 ? TRIAL_NS : BASELINE_NS)) return cadence;
        double seconds = duration / 1e9;
        double fps = samples / seconds;
        double realFps = (real - realAtStart) / seconds;
        double genFps = (generated - generatedAtStart) / seconds;
        switch (state) {
            case FORCED, UNSYNCED -> generatedFps = genFps;
            case MEASURING -> beginTrial(fps, realFps);
            case PROBING, GENERATING -> evaluate(fps, realFps, genFps);
            case DISPLAY_LIMIT, NO_GAIN -> {
                // Stay at native speed while this scene offers no measurable headroom.
                if (Math.abs(fps - baselineFps) >= Math.max(8, 0.18 * baselineFps)) {
                    if (++changedSamples >= 2) beginTrial(fps, realFps);
                } else {
                    changedSamples = 0;
                }
            }
        }
        startSample(now, real, generated);
        return cadence;
    }

    private void beginTrial(double fps, double realFps) {
        changedSamples = 0;
        baselineFps = fps;
        baselinePresented = realFps;
        generatedFps = 0;
        if (realFps < Math.max(1, fps * 0.25)) {
            state = State.MEASURING;
            cadence = 0;
            return;
        }
        if (refreshRate == 0) {
            // Start with a sparse sample. With VSync disabled only the measured
            // render and presentation rates determine whether it is kept.
            double trialRate = mode == Options.GenerationMode.PRIORITY ? 18 : 12;
            cadence = Math.max(1, Math.min((int) Math.ceil(fps / trialRate), UNSYNCED_MAX_CADENCE));
            state = State.PROBING;
            return;
        }
        double headroom = refreshRate - Math.max(fps, realFps);
        if (headroom <= Math.max(4, 0.09 * refreshRate)) {
            state = State.DISPLAY_LIMIT;
            cadence = 0;
        } else {
            state = State.PROBING;
            double desired = headroom * (mode == Options.GenerationMode.PRIORITY ? 0.70 : 0.42);
            cadence = Math.max(1, Math.min((int) Math.ceil(fps / desired), SYNCED_MAX_CADENCE));
        }
    }

    private void evaluate(double fps, double realFps, double genFps) {
        double minimumGain = Math.max(1.5, 0.03 * baselinePresented);
        double nativeFloor = refreshRate == 0 && mode == Options.GenerationMode.AUTO ? 0.95 : 0.88;
        boolean protectsNative = fps >= nativeFloor * baselineFps && realFps >= nativeFloor * baselinePresented;
        if (protectsNative && genFps >= 2 && realFps + genFps >= baselinePresented + minimumGain) {
            generatedFps = genFps;
            changedSamples = 0;
            state = State.GENERATING;
            return;
        }
        generatedFps = 0;
        changedSamples = 0;
        int maxCadence = refreshRate == 0 ? UNSYNCED_MAX_CADENCE : SYNCED_MAX_CADENCE;
        if (cadence < maxCadence && (!protectsNative || genFps >= 1)) {
            cadence = Math.min(maxCadence, cadence + Math.max(1, cadence / 2));
            state = State.PROBING;
        } else {
            cadence = 0;
            state = State.NO_GAIN;
        }
    }

    State state() { return state; }
    double baselineFps() { return baselineFps; }
    double generatedFps() { return generatedFps; }

    private void startSample(long now, long real, long generated) {
        started = now;
        realAtStart = real;
        generatedAtStart = generated;
        samples = 0;
    }
}
