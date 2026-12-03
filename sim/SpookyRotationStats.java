import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Standalone re-implementation of su.catlean SpookyRotation.fetchBoundingBox (+ its helper
 * fetchAimPoint) so the emitted yaw/pitch stream can be analysed statistically without a
 * running Minecraft client. The controller/state machine mirrors the decompiled source.
 *
 * Run:  java sim/SpookyRotationStats.java
 *
 * Documented approximations:
 *  - isAimInShrunkHitbox(target) is replaced by a ray/AABB test of the current look ray
 *    against the box inflated by -0.15 in X/Z, max distance = reach + 2 (no world blocks).
 *  - isPointVisible always true (no terrain), Aura.ignoreWalls = false.
 *  - player rotation fed back into fetchAimPoint equals the previous module output.
 */
public final class SpookyRotationStats {

    // ---------------------------------------------------------------- geometry
    static final double EYE_Y = 1.62;
    static final double PX = 0.0, PZ = 0.0;
    static final double REACH = 3.0;
    static final boolean IGNORE_WALLS = false;
    static final double TGT_HALF_W = 0.3, TGT_H = 1.8, TGT_Y0 = -0.5;
    static final double TGT_Z = 2.8;

    static final class Box {
        final double minX, maxX, minY, maxY, minZ, maxZ;
        Box(double minX, double maxX, double minY, double maxY, double minZ, double maxZ) {
            this.minX = minX; this.maxX = maxX; this.minY = minY;
            this.maxY = maxY; this.minZ = minZ; this.maxZ = maxZ;
        }
        boolean contains(double x, double y, double z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    static final class Vec {
        final double x, y, z;
        Vec(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        double dist(Vec o) { return Math.sqrt((x-o.x)*(x-o.x) + (y-o.y)*(y-o.y) + (z-o.z)*(z-o.z)); }
    }

    // ---------------------------------------------------------------- shared math
    static double wrapDeg(double d) {
        d = d % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }
    static double clamp(double v, double a, double b) { return v < a ? a : (v > b ? b : v); }

    static double[] angleOf(Vec eye, double x, double y, double z) {
        return new double[]{
            Math.toDegrees(Math.atan2(z - eye.z, x - eye.x)) - 90.0,
            -Math.toDegrees(Math.atan2(y - eye.y, Math.hypot(x - eye.x, z - eye.z)))
        };
    }
    static double[] angularWindow(Vec eye, Box bb, Vec ideal) {
        double yawCenter = Math.toDegrees(Math.atan2(ideal.z - eye.z, ideal.x - eye.x)) - 90.0;
        double yawMin = Double.MAX_VALUE, yawMax = -Double.MAX_VALUE;
        double pitchMin = Double.MAX_VALUE, pitchMax = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double[] a = angleOf(eye,
                (i & 1) == 0 ? bb.minX : bb.maxX,
                (i & 2) == 0 ? bb.minY : bb.maxY,
                (i & 4) == 0 ? bb.minZ : bb.maxZ);
            double yaw = yawCenter + wrapDeg(a[0] - yawCenter);
            yawMin = Math.min(yawMin, yaw); yawMax = Math.max(yawMax, yaw);
            pitchMin = Math.min(pitchMin, a[1]); pitchMax = Math.max(pitchMax, a[1]);
        }
        if (yawMax - yawMin > 179.0) return null;
        return new double[]{yawMin, yawMax, pitchMin, pitchMax, yawCenter};
    }
    static double angleDistance(double[] a, double yaw, double pitch) {
        return Math.abs(wrapDeg(a[0] - yaw)) + Math.abs(a[1] - pitch);
    }
    static Vec clipDirection(Vec eye, Box bb, double yaw, double pitch, double limit) {
        double yawRad = Math.toRadians(yaw + 90.0);
        double pitchRad = Math.toRadians(pitch);
        double dx = Math.cos(yawRad) * Math.cos(pitchRad);
        double dy = -Math.sin(pitchRad);
        double dz = Math.sin(yawRad) * Math.cos(pitchRad);
        double ox = eye.x, oy = eye.y, oz = eye.z;
        double ex = ox + dx * (limit + 1.0), ey = oy + dy * (limit + 1.0), ez = oz + dz * (limit + 1.0);
        double tmin = 0.0, tmax = 1.0;
        double[] o = {ox, oy, oz}, e = {ex, ey, ez};
        double[] lo = {bb.minX, bb.minY, bb.minZ}, hi = {bb.maxX, bb.maxY, bb.maxZ};
        for (int i = 0; i < 3; i++) {
            double d = e[i] - o[i];
            if (Math.abs(d) < 1e-9) { if (o[i] < lo[i] || o[i] > hi[i]) return null; }
            else {
                double t1 = (lo[i] - o[i]) / d, t2 = (hi[i] - o[i]) / d;
                if (t1 > t2) { double s = t1; t1 = t2; t2 = s; }
                tmin = Math.max(tmin, t1); tmax = Math.min(tmax, t2);
                if (tmin > tmax) return null;
            }
        }
        return new Vec(ox + dx * (tmin * (limit + 1.0)), oy + dy * (tmin * (limit + 1.0)), oz + dz * (tmin * (limit + 1.0)));
    }
    static boolean isPointVisible(Vec eye, Vec point) { return true; }

    static Vec pickAimOnBox(Vec eye, Box bb, Vec ideal, double limit, double refYaw, double refPitch, boolean ignoreWalls) {
        if (eye.dist(ideal) <= limit && (ignoreWalls || isPointVisible(eye, ideal))) return ideal;
        List<double[]> candidates = new ArrayList<>();
        double[] window = angularWindow(eye, bb, ideal);
        if (window == null) {
            candidates.add(new double[]{refYaw, refPitch});
        } else {
            double clampedYaw = window[4] + wrapDeg(refYaw - window[4]);
            candidates.add(new double[]{clamp(clampedYaw, window[0], window[1]), clamp(refPitch, window[2], window[3])});
            for (int i = 0; i < 8; i++)
                candidates.add(angleOf(eye,
                    (i & 1) == 0 ? bb.minX : bb.maxX,
                    (i & 2) == 0 ? bb.minY : bb.maxY,
                    (i & 4) == 0 ? bb.minZ : bb.maxZ));
            double mx = (bb.minX + bb.maxX) * 0.5, my = (bb.minY + bb.maxY) * 0.5, mz = (bb.minZ + bb.maxZ) * 0.5;
            candidates.add(angleOf(eye, bb.minX, my, mz));
            candidates.add(angleOf(eye, bb.maxX, my, mz));
            candidates.add(angleOf(eye, mx, bb.minY, mz));
            candidates.add(angleOf(eye, mx, bb.maxY, mz));
            candidates.add(angleOf(eye, mx, my, bb.minZ));
            candidates.add(angleOf(eye, mx, my, bb.maxZ));
        }
        candidates.sort((a, b) -> Double.compare(angleDistance(a, refYaw, refPitch), angleDistance(b, refYaw, refPitch)));
        for (double[] c : candidates) {
            Vec p = clipDirection(eye, bb, c[0], c[1], limit);
            if (p == null || eye.dist(p) > limit) continue;
            if (!ignoreWalls && !isPointVisible(eye, p)) continue;
            return p;
        }
        return null;
    }

    static Vec fetchAimPoint(Box bb, double refYaw, double refPitch) {
        Vec eye = new Vec(PX, EYE_Y, PZ);
        Vec ideal = new Vec((bb.minX + bb.maxX) * 0.5, clamp(eye.y, bb.minY, bb.maxY), (bb.minZ + bb.maxZ) * 0.5);
        if (bb.contains(eye.x, eye.y, eye.z)) return ideal;
        for (double pad : new double[]{0.0, 0.2}) {
            double limit = REACH + pad;
            Vec aim = pickAimOnBox(eye, bb, ideal, limit, refYaw, refPitch, false);
            if (aim != null) return aim;
            if (IGNORE_WALLS) {
                Vec any = pickAimOnBox(eye, bb, ideal, limit, refYaw, refPitch, true);
                if (any != null) return any;
            }
        }
        return ideal;
    }

    // ray vs shrunk box, stand-in for InteractionManager.checkDistanceToSqr
    static boolean aimInShrunkHitbox(Box bb, double yaw, double pitch) {
        double yawRad = Math.toRadians(yaw + 90.0), pitchRad = Math.toRadians(pitch);
        double dx = Math.cos(yawRad) * Math.cos(pitchRad), dy = -Math.sin(pitchRad), dz = Math.sin(yawRad) * Math.cos(pitchRad);
        double[] o = {PX, EYE_Y, PZ};
        double[] lo = {bb.minX + 0.15, bb.minY, bb.minZ + 0.15};
        double[] hi = {bb.maxX - 0.15, bb.maxY, bb.maxZ - 0.15};
        double[] d = {dx, dy, dz};
        double tmin = 0.0, tmax = REACH + 2.0;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) { if (o[i] < lo[i] || o[i] > hi[i]) return false; }
            else {
                double t1 = (lo[i] - o[i]) / d[i], t2 = (hi[i] - o[i]) / d[i];
                if (t1 > t2) { double s = t1; t1 = t2; t2 = s; }
                tmin = Math.max(tmin, t1); tmax = Math.min(tmax, t2);
                if (tmin > tmax) return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- spooky controller
    static final class Spooky {
        final Random rng;                 // mirrors MathUtil.random (fixed seed) when seeded with it
        float yawVelocity, yawAcceleration, pitchVelocity, pitchAcceleration;
        double playerYaw = 0.0, playerPitch = 0.0;
        // bookkeeping of the injected innovation (for recovery validation)
        double noiseUniform, noiseGaussian;

        Spooky(Random rng) { this.rng = rng; }

        double u(double a, double b) { return a + (b - a) * rng.nextDouble(); } // defaultImpl(...,4,...)
        double g() { return rng.nextGaussian(); }                              // getRandom2()

        double[] step(Box bb, int tick, double targetSpeed) {
            double[] aimArr = new double[3];
            Vec aim = fetchAimPoint(bb, playerYaw, playerPitch);
            aimArr[0] = aim.x; aimArr[1] = aim.y; aimArr[2] = aim.z;

            double rawYawDelta = wrapDeg(
                Math.toDegrees(Math.atan2(aim.z - PZ, aim.x - PX)) - 90.0 - playerYaw);

            noiseUniform = u(-1.0, 1.0);
            noiseGaussian = g() * 0.09;
            double yawError = rawYawDelta + noiseUniform + noiseGaussian;

            boolean inHitbox = aimInShrunkHitbox(bb, playerYaw, playerPitch);
            boolean grounded = REACH < 4.0; // && !fallFlying

            double yawMax;
            if (!grounded) yawMax = 360.0;
            else if (inHitbox) yawMax = u(0.15, 0.21);
            else {
                double base = Math.abs(yawError) / u(targetSpeed > 0.15 ? 0.9 : 1.4, targetSpeed > 0.15 ? 1.2 : 1.8);
                yawMax = base
                    * (0.90 + 0.10 * (1.0 - Math.exp(-Math.abs(yawError) / 44.0)))
                    * (1.0 - 0.035 * g());
            }

            double eyeY = EYE_Y;
            double pitchTarget = -Math.toDegrees(Math.atan2(
                aim.y - eyeY, Math.hypot(aim.x - PX, aim.z - PZ)));
            double pitchError = pitchTarget - playerPitch;

            double pitchMax;
            if (!grounded) pitchMax = 180.0;
            else if (inHitbox) pitchMax = u(0.15, 0.21);
            else pitchMax = Math.max(Math.abs(pitchError) - 15.0, 0.0) / 2.0
                + (tick % 25 == 0 ? u(0.0, 2.0) : 0.0);

            updateAxis(yawError, yawMax, true);
            updateAxis(pitchError, pitchMax, false);

            double pitchWave = (!inHitbox && Math.abs(rawYawDelta) > 1.0)
                ? Math.sin(Math.toRadians(rawYawDelta)) : 0.0;
            double newYaw = playerYaw + yawVelocity;
            double newPitch = playerPitch + pitchVelocity + pitchWave;
            playerYaw = newYaw; playerPitch = newPitch;
            return new double[]{newYaw, newPitch, aim.x, aim.y, aim.z};
        }

        void updateAxis(double error, double max, boolean yawAxis) {
            float vel = yawAxis ? yawVelocity : pitchVelocity;
            float acc = yawAxis ? yawAcceleration : pitchAcceleration;
            if (Math.abs(error) < 0.01f) { vel = 0; acc = 0; }
            else {
                if (vel != 0 && Math.signum(error) != Math.signum(vel)) { vel = 0; acc = 0; }
                float al = (float) (max * 0.35);
                float dv = (float) Math.copySign(
                    Math.min(max, Math.min(Math.sqrt(2 * al * Math.abs(error)), Math.abs(error) * 0.65)), error);
                acc += clamp(clamp(dv - vel, -al, al) - acc, -al * 0.5, al * 0.5);
                vel = (float) clamp(vel + acc, -max, max);
                if (Math.signum(vel) == Math.signum(error) && Math.abs(vel) > Math.abs(error)) { vel = (float) error; acc = 0; }
            }
            if (yawAxis) { yawVelocity = vel; yawAcceleration = acc; }
            else { pitchVelocity = vel; pitchAcceleration = acc; }
        }
    }

    // ---------------------------------------------------------------- simulation driver
    static final class Series {
        final double[] yaw, pitch, dyaw, dpitch, vx, vy, vz, dvx, dvy, dvz, noise, noiseG;
        Series(int n) {
            yaw = new double[n]; pitch = new double[n]; dyaw = new double[n - 1]; dpitch = new double[n - 1];
            vx = new double[n]; vy = new double[n]; vz = new double[n];
            dvx = new double[n - 1]; dvy = new double[n - 1]; dvz = new double[n - 1];
            noise = new double[n - 1]; noiseG = new double[n - 1];
        }
        int n() { return yaw.length; }
    }

    static Box boxAt(double cx, double cz) {
        return new Box(cx - TGT_HALF_W, cx + TGT_HALF_W, TGT_Y0, TGT_Y0 + TGT_H, cz - TGT_HALF_W, cz + TGT_HALF_W);
    }

    /** scenario: 0 idle, 1 strafe */
    static Series simulate(int scenario, int ticks, long seed, int warmup) {
        Spooky s = new Spooky(new Random(seed));
        int n = ticks - warmup;
        Series out = new Series(n);
        double prevCx = 0.0;
        for (int t = 0; t < ticks; t++) {
            double cx;
            double speed = 0.0;
            if (scenario == 0) { cx = 0.0; }
            else {
                cx = 1.5 * Math.sin(2.0 * Math.PI * t / 200.0);
                speed = Math.abs(1.5 * 2.0 * Math.PI / 200.0 * Math.cos(2.0 * Math.PI * t / 200.0));
            }
            if (t > 0) prevCx = cx; // no-op guard against unused warning semantics
            Box bb = boxAt(cx, TGT_Z);
            double[] r = s.step(bb, t, speed);
            int i = t - warmup;
            if (i >= 0) {
                out.yaw[i] = r[0]; out.pitch[i] = r[1];
                double yawRad = Math.toRadians(r[0] + 90.0), pitchRad = Math.toRadians(r[1]);
                out.vx[i] = Math.cos(yawRad) * Math.cos(pitchRad);
                out.vy[i] = -Math.sin(pitchRad);
                out.vz[i] = Math.sin(yawRad) * Math.cos(pitchRad);
                if (i > 0) {
                    out.dyaw[i - 1] = out.yaw[i] - out.yaw[i - 1];
                    out.dpitch[i - 1] = out.pitch[i] - out.pitch[i - 1];
                    out.dvx[i - 1] = out.vx[i] - out.vx[i - 1];
                    out.dvy[i - 1] = out.vy[i] - out.vy[i - 1];
                    out.dvz[i - 1] = out.vz[i] - out.vz[i - 1];
                    out.noise[i - 1] = s.noiseUniform;
                    out.noiseG[i - 1] = s.noiseGaussian;
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- statistics
    static double mean(double[] x) { double s = 0; for (double v : x) s += v; return s / x.length; }
    static double var(double[] x) {
        double m = mean(x), s = 0; for (double v : x) { double d = v - m; s += d * d; }
        return s / (x.length - 1);
    }
    static double sd(double[] x) { return Math.sqrt(var(x)); }
    static double skew(double[] x) {
        double m = mean(x), s2 = var(x), s = Math.sqrt(s2), acc = 0;
        for (double v : x) { double z = (v - m) / s; acc += z * z * z; }
        return acc / x.length;
    }
    static double kurtosis(double[] x) {
        double m = mean(x), s2 = var(x), s = Math.sqrt(s2), acc = 0;
        for (double v : x) { double z = (v - m) / s; acc += z * z * z * z; }
        return acc / x.length;
    }
    static double acf(double[] x, int lag) {
        double m = mean(x), num = 0, den = 0;
        for (int i = 0; i < x.length; i++) { double d = x[i] - m; den += d * d; if (i + lag < x.length) num += d * (x[i + lag] - m); }
        return num / den;
    }
    static double[] acfs(double[] x, int maxLag) {
        double[] r = new double[maxLag + 1];
        for (int k = 0; k <= maxLag; k++) r[k] = acf(x, k);
        return r;
    }

    static double ljungBox(double[] x, int h) {
        double n = x.length, q = 0;
        for (int k = 1; k <= h; k++) { double r = acf(x, k); q += r * r / (n - k); }
        return n * (n + 2) * q;
    }
    static double ljungBoxP(double[] x, int h) { return chi2Survival(ljungBox(x, h), h); }

    static double durbinWatson(double[] x) {
        double num = 0, den = 0;
        for (int i = 0; i < x.length; i++) { den += x[i] * x[i]; if (i > 0) { double d = x[i] - x[i - 1]; num += d * d; } }
        return num / den;
    }

    static double[] runsTest(double[] x) {
        double[] c = x.clone(); Arrays.sort(c);
        double med = c[c.length / 2];
        int n1 = 0, n2 = 0, runs = 1; int prev = 0;
        for (double v : x) {
            int s = Double.compare(v, med);
            if (s == 0) continue;
            if (s > 0) n1++; else n2++;
            if (prev == 0) prev = s;
            else { if (s != prev) runs++; prev = s; }
        }
        int n = n1 + n2;
        if (n1 == 0 || n2 == 0 || n < 4) return new double[]{0, 1};
        double mu = 2.0 * n1 * n2 / n + 1.0;
        double varr = 2.0 * n1 * n2 * (2.0 * n1 * n2 - n) / (n * n * (n - 1.0));
        double z = (runs - mu) / Math.sqrt(varr);
        return new double[]{z, 2 * (1 - normalCdf(Math.abs(z)))};
    }

    static double[] turningPoints(double[] x) {
        int n = x.length, tp = 0;
        for (int i = 1; i < n - 1; i++) if ((x[i] - x[i - 1]) * (x[i + 1] - x[i]) < 0) tp++;
        double mu = 2.0 * (n - 2) / 3.0;
        double varr = (16.0 * n - 29.0) / 90.0;
        double z = (tp - mu) / Math.sqrt(varr);
        return new double[]{z, 2 * (1 - normalCdf(Math.abs(z)))};
    }

    static double[] differenceSign(double[] x) {
        int pos = 0, neg = 0;
        for (int i = 1; i < x.length; i++) { double d = x[i] - x[i - 1]; if (d > 0) pos++; else if (d < 0) neg++; }
        int n = pos + neg;
        double z = (pos - 0.5 * n) / Math.sqrt(0.25 * n);
        return new double[]{z, 2 * (1 - normalCdf(Math.abs(z)))};
    }

    static double[] jarqueBera(double[] x) {
        double n = x.length, s = skew(x), k = kurtosis(x);
        double jb = n / 6.0 * (s * s + (k - 3.0) * (k - 3.0) / 4.0);
        return new double[]{jb, chi2Survival(jb, 2)};
    }

    static double[] ksGaussian(double[] x) {
        double m = mean(x), s = sd(x);
        double[] c = x.clone(); Arrays.sort(c);
        int n = c.length; double d = 0;
        for (int i = 0; i < n; i++) {
            double f = normalCdf((c[i] - m) / s);
            d = Math.max(d, Math.abs(f - (i + 1.0) / n));
            d = Math.max(d, Math.abs(f - i / (double) n));
        }
        double lam = (Math.sqrt(n) + 0.12 + 0.11 / Math.sqrt(n)) * d;
        double p = 2.0;
        for (int k = 1; k <= 100; k++) p += 2.0 * ((k % 2 == 1) ? -1 : 1) * Math.exp(-2.0 * k * k * lam * lam);
        return new double[]{d, clamp(p, 0, 1)};
    }

    static double sampleEntropy(double[] x, int m, double rFactor) {
        double r = rFactor * sd(x);
        int n = x.length;
        int bm = 0, bm1 = 0;
        for (int i = 0; i <= n - m - 1; i++) {
            for (int j = i + 1; j <= n - m - 1; j++) {
                double d1 = 0, d2 = 0;
                for (int k = 0; k < m; k++) d1 = Math.max(d1, Math.abs(x[i + k] - x[j + k]));
                if (d1 <= r) bm++;
                for (int k = 0; k < m + 1; k++) d2 = Math.max(d2, Math.abs(x[i + k] - x[j + k]));
                if (d2 <= r) bm1++;
            }
        }
        return -Math.log((bm1 + 1e-12) / (bm + 1e-12));
    }

    static double hurst(double[] x) {
        int n = x.length;
        double m = mean(x);
        double[] y = new double[n], cum = new double[n];
        double s = 0;
        for (int i = 0; i < n; i++) { y[i] = x[i] - m; s += y[i]; cum[i] = s; }
        int[] sizes = {16, 32, 64, 128, 256, 512};
        double sx = 0, sy = 0, sxx = 0, sxy = 0; int cnt = 0;
        for (int size : sizes) {
            if (size > n) break;
            double accLogRS = 0; int blocks = n / size;
            for (int b = 0; b < blocks; b++) {
                double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE, mnC = Double.MAX_VALUE, mxC = -Double.MAX_VALUE;
                for (int i = 0; i < size; i++) {
                    double c = cum[b * size + i];
                    mn = Math.min(mn, c); mx = Math.max(mx, c);
                    mnC = Math.min(mnC, x[b * size + i]); mxC = Math.max(mxC, x[b * size + i]);
                }
                double meanBlock = 0;
                for (int i = 0; i < size; i++) meanBlock += x[b * size + i];
                meanBlock /= size;
                double sdev = 0;
                for (int i = 0; i < size; i++) { double d = x[b * size + i] - meanBlock; sdev += d * d; }
                sdev = Math.sqrt(sdev / size);
                if (sdev > 1e-12) accLogRS += Math.log((mx - mn) / sdev);
            }
            double logRS = accLogRS / blocks;
            double lx = Math.log(size);
            sx += lx; sy += logRS; sxx += lx * lx; sxy += lx * logRS; cnt++;
        }
        return (cnt * sxy - sx * sy) / (cnt * sxx - sx * sx);
    }

    static double[] monobit(double[] x) {
        int pos = 0, neg = 0;
        for (int i = 1; i < x.length; i++) { if (x[i] > 0) pos++; else if (x[i] < 0) neg++; }
        int n = pos + neg;
        double z = (pos - neg) / Math.sqrt(n);
        return new double[]{z, 2 * (1 - normalCdf(Math.abs(z)))};
    }

    static double[] serialCorrelation(double[] x, int lag) {
        double r = acf(x, lag), n = x.length;
        double t = r * Math.sqrt((n - 2) / Math.max(1e-12, 1 - r * r));
        return new double[]{r, 2 * (1 - normalCdf(Math.abs(t)))};
    }

    /** periodogram over freqs 1..n/2, returns [peakPeriod, peak/medianRatio, powerAtPeriod25, powerAtPeriod100] */
    static double[] spectral(double[] x) {
        int n = Math.min(x.length, 2048);
        double m = mean(x);
        double[] power = new double[n / 2];
        for (int k = 1; k < n / 2; k++) {
            double re = 0, im = 0;
            double w = 2 * Math.PI * k / n;
            for (int t = 0; t < n; t++) { double v = x[t] - m; re += v * Math.cos(w * t); im -= v * Math.sin(w * t); }
            power[k] = (re * re + im * im) / n;
        }
        double[] sorted = power.clone(); Arrays.sort(sorted);
        double median = sorted[sorted.length / 2];
        int peak = 1; for (int k = 2; k < power.length; k++) if (power[k] > power[peak]) peak = k;
        double p25 = power[Math.min(power.length - 1, Math.max(1, (int) Math.round((double) n / 25.0)))];
        double p100 = power[Math.min(power.length - 1, Math.max(1, (int) Math.round((double) n / 100.0)))];
        return new double[]{n / (double) peak, power[peak] / Math.max(1e-12, median), p25, p100};
    }

    /** Levinson-Durbin AR fit, returns coefficients a[1..p]; residuals in out[] */
    static double[] fitAR(double[] x, int p, double[] residuals) {
        double m = mean(x);
        double[] y = new double[x.length];
        for (int i = 0; i < x.length; i++) y[i] = x[i] - m;
        double[] c = new double[p + 1];
        for (int k = 0; k <= p; k++) {
            double s = 0;
            for (int i = 0; i + k < y.length; i++) s += y[i] * y[i + k];
            c[k] = s / y.length;
        }
        double[] a = new double[p + 1];
        a[0] = 1;
        double err = c[0];
        for (int i = 1; i <= p; i++) {
            double acc = c[i];
            for (int j = 1; j < i; j++) acc -= a[j] * c[i - j];
            double k = acc / err;
            double[] prev = a.clone();
            for (int j = 1; j < i; j++) a[j] = prev[j] - k * prev[i - j];
            a[i] = k;
            err *= (1 - k * k);
            if (err <= 0) { err = 1e-12; break; }
        }
        for (int t = p; t < y.length; t++) {
            double pred = 0;
            for (int j = 1; j <= p; j++) pred += a[j] * y[t - j];
            residuals[t] = y[t] - pred;
        }
        return a;
    }

    static double corr(double[] a, double[] b) {
        int n = Math.min(a.length, b.length) - 1; // noise array offset by 1 vs diff array? handled by caller
        double ma = 0, mb = 0;
        for (int i = 0; i < n; i++) { ma += a[i]; mb += b[i]; }
        ma /= n; mb /= n;
        double sa = 0, sb = 0, sab = 0;
        for (int i = 0; i < n; i++) { double da = a[i] - ma, db = b[i] - mb; sa += da * da; sb += db * db; sab += da * db; }
        return sab / Math.sqrt(sa * sb);
    }

    // ---------------------------------------------------------------- special functions
    static double normalCdf(double z) { return 0.5 * (1.0 + erf(z / Math.sqrt(2.0))); }
    static double erf(double z) {
        double t = 1.0 / (1.0 + 0.5 * Math.abs(z));
        double tau = t * Math.exp(-z * z - 1.26551223 + t * (1.00002368 + t * (0.37409196 + t * (0.09678418
            + t * (-0.18628806 + t * (0.27886807 + t * (-1.13520398 + t * (1.48851587
            + t * (-0.82215223 + t * 0.17087277)))))))));
        return z >= 0 ? 1 - tau : tau - 1;
    }
    static double lnGamma(double xx) {
        double[] cof = {76.18009172947146, -86.50532032941677, 24.01409824083091,
            -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5};
        double x = xx, y = xx, tmp = x + 5.5;
        tmp -= (x + 0.5) * Math.log(tmp);
        double ser = 1.000000000190015;
        for (int j = 0; j < 6; j++) ser += cof[j] / ++y;
        return -tmp + Math.log(2.5066282746310005 * ser / x);
    }
    static double gser(double a, double x) {
        int ITMAX = 1000; double EPS = 3e-14;
        double ap = a, sum = 1.0 / a, del = sum;
        for (int n = 1; n <= ITMAX; n++) { ap += 1; del *= x / ap; sum += del; if (Math.abs(del) < Math.abs(sum) * EPS) break; }
        return sum * Math.exp(-x + a * Math.log(x) - lnGamma(a));
    }
    static double gcf(double a, double x) {
        int ITMAX = 1000; double EPS = 3e-14, FPMIN = 1e-300;
        double b = x + 1 - a, c = 1 / FPMIN, d = 1 / b, h = d;
        for (int i = 1; i <= ITMAX; i++) {
            double an = -i * (i - a);
            b += 2;
            d = an * d + b; if (Math.abs(d) < FPMIN) d = FPMIN;
            c = b + an / c; if (Math.abs(c) < FPMIN) c = FPMIN;
            d = 1 / d; double del = d * c; h *= del;
            if (Math.abs(del - 1) < EPS) break;
        }
        return Math.exp(-x + a * Math.log(x) - lnGamma(a)) * h;
    }
    static double chi2Survival(double x, int k) {
        if (x <= 0) return 1.0;
        double a = k / 2.0, xx = x / 2.0;
        if (xx < a + 1) return 1.0 - gser(a, xx);
        return gcf(a, xx);
    }

    // ---------------------------------------------------------------- reporting
    static String fmt(double v) { return String.format("%.4f", v); }

    static void channelReport(String label, double[] x, StringBuilder sb) {
        int n = x.length;
        double[] lb = {ljungBox(x, 20), ljungBoxP(x, 20)};
        double[] runs = runsTest(x);
        double[] tp = turningPoints(x);
        double[] ds = differenceSign(x);
        double[] sp = spectral(x);
        sb.append(String.format("%-10s n=%-5d mean=%9.4f sd=%8.4f ACF1=%7.4f ACF25=%7.4f ACF100=%7.4f | LB20 Q=%9.2f p=%.3e | runs p=%.3f tp p=%.3f sign p=%.3f | peakP=%.1f@P%d%n",
            label, n, mean(x), sd(x), acf(x, 1), acf(x, 25), acf(x, 100), lb[0], lb[1], runs[1], tp[1], ds[1],
            sp[1], (int) Math.round(sp[0])));
    }

    interface Test { double p(double[] x); }

    static void battery(String name, double[] x, StringBuilder sb) {
        Test[] tests = {
            s -> ljungBoxP(s, 20),
            s -> durbinWatsonP(s),
            s -> runsTest(s)[1],
            s -> turningPoints(s)[1],
            s -> differenceSign(s)[1],
            s -> jarqueBera(s)[1],
            s -> ksGaussian(s)[1],
            s -> serialCorrelation(s, 25)[1],
            s -> serialCorrelation(s, 100)[1],
            s -> monobit(s)[1],
        };
        String[] names = {"Ljung-Box(h=20)", "Durbin-Watson", "Runs", "TurningPoints", "DifferenceSign",
            "Jarque-Bera", "KS-Gaussian", "SerialLag25", "SerialLag100", "Monobit"};
        int rejects = 0;
        sb.append("  ").append(name).append('\n');
        for (int i = 0; i < tests.length; i++) {
            double p = tests[i].p(x);
            boolean rej = p < 0.05;
            if (rej) rejects++;
            sb.append(String.format("    %-16s p=%.3e %s%n", names[i], p, rej ? "REJECT H0 (pattern detected)" : "fail to reject"));
        }
        sb.append(String.format("  => %d/%d rigorous tests flag this channel%n", rejects, tests.length));
    }

    static void diagnostics(String name, double[] x, StringBuilder sb) {
        double[] sp = spectral(x);
        double se = sampleEntropy(x, 2, 0.2);
        double h = hurst(x);
        // spectral: 95% max/median of a white periodogram with M=1024 bins is ~14.3 (Exp(1) ordinates)
        boolean rejSp = sp[1] > 14.3;
        boolean rejSe = se < 1.5 || se > 2.5;
        boolean rejH = Math.abs(h - 0.5) > 0.15;
        sb.append(String.format("  %-14s spectral peak/median=%9.2f @period %5.0f %s | SampEn=%6.3f %s | Hurst=%6.3f %s%n",
            name, sp[1], sp[0], rejSp ? "FLAG" : "ok", se, rejSe ? "FLAG" : "ok", h, rejH ? "FLAG" : "ok"));
    }

    static double durbinWatsonP(double[] x) {
        double dw = durbinWatson(x);
        double n = x.length;
        double z = (1 - dw / 2.0) * Math.sqrt(n); // large-n approximation around E[dw]=2
        return 2 * (1 - normalCdf(Math.abs(z)));
    }

    static void recover(Series s, String label, StringBuilder sb) {
        int p = 25;
        double[] resid = new double[s.dyaw.length];
        double[] a = fitAR(s.dyaw, p, resid);
        double qRaw = ljungBox(s.dyaw, 20);
        double qRes = ljungBox(Arrays.copyOfRange(resid, p, resid.length), 20);
        sb.append(String.format("  %s: AR(%d) a1..a6 = ", label, p));
        for (int i = 1; i <= 6; i++) sb.append(fmt(a[i])).append(' ');
        sb.append('\n');
        double[] rt = Arrays.copyOfRange(resid, p, resid.length);
        sb.append(String.format("    raw Q20=%10.1f  ->  residual Q20=%8.1f  (%.2f%% of raw)  SampEn=%.3f  Hurst=%.3f%n",
            qRaw, qRes, 100.0 * qRes / qRaw, sampleEntropy(rt, 2, 0.2), hurst(s.dyaw)));
        sb.append(String.format("    residual LB p=%.3e => %s%n", chi2Survival(qRes, 20),
            chi2Survival(qRes, 20) > 0.05 ? "WHITE (linear pattern recovered)" : "still slightly coloured"));
        int m = Math.min(rt.length, s.noise.length - p);
        sb.append(String.format("    corr(residual, injected U(-1,1)) = %.4f%n",
            corr(Arrays.copyOfRange(rt, 0, m), Arrays.copyOfRange(s.noise, p, p + m))));

        // McLeod-Li: LB on squared residuals detects volatility clustering / nonlinear dependence
        double[] sqRaw = new double[s.dyaw.length];
        for (int i = 0; i < sqRaw.length; i++) sqRaw[i] = s.dyaw[i] * s.dyaw[i];
        double[] sqRes = new double[rt.length];
        for (int i = 0; i < rt.length; i++) sqRes[i] = rt[i] * rt[i];
        sb.append(String.format("    McLeod-Li(20) on raw^2:      Q=%10.1f p=%.3e%n",
            ljungBox(sqRaw, 20), ljungBoxP(sqRaw, 20)));
        sb.append(String.format("    McLeod-Li(20) on residual^2: Q=%10.1f p=%.3e  ACF(sqRes,1)=%.3f%n",
            ljungBox(sqRes, 20), ljungBoxP(sqRes, 20), acf(sqRes, 1)));
    }

    // ---------------------------------------------------------------- main
    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder();
        long seed = 88005553535L;

        Series idle = simulate(0, 6000, seed, 1000);
        Series strafe = simulate(1, 8000, seed, 1000);

        sb.append("================ CHANNEL STATISTICS ================\n");
        sb.append("-- IDLE target (static) --\n");
        channelReport("yaw", idle.yaw, sb);
        channelReport("dyaw", idle.dyaw, sb);
        channelReport("pitch", idle.pitch, sb);
        channelReport("dpitch", idle.dpitch, sb);
        channelReport("vx", idle.vx, sb);
        channelReport("vy", idle.vy, sb);
        channelReport("vz", idle.vz, sb);
        sb.append("-- STRAFE target (+-1.5 blocks, period 200t) --\n");
        channelReport("yaw", strafe.yaw, sb);
        channelReport("dyaw", strafe.dyaw, sb);
        channelReport("pitch", strafe.pitch, sb);
        channelReport("dpitch", strafe.dpitch, sb);
        channelReport("vx", strafe.vx, sb);
        channelReport("vy", strafe.vy, sb);
        channelReport("vz", strafe.vz, sb);

        sb.append("\n================ LJUNG-BOX BREAKDOWN (strafe dyaw, h=1..30) ================\n");
        double[] r = acfs(strafe.dyaw, 30);
        double q = 0;
        for (int k = 1; k <= 30; k++) {
            q = ljungBox(strafe.dyaw, k);
            double p = chi2Survival(q, k);
            sb.append(String.format("  k=%2d  r_k=%7.4f  Q_k=%9.2f  p=%.3e%s%n",
                k, r[k], q, p, (k == 25 || k == 20) ? "   <== key lag" : ""));
        }

        sb.append("\n================ 10 RIGOROUS TESTS + 3 CALIBRATED DIAGNOSTICS ================\n");
        battery("IDLE dyaw", idle.dyaw, sb);
        diagnostics("IDLE dyaw", idle.dyaw, sb);
        battery("STRAFE dyaw", strafe.dyaw, sb);
        diagnostics("STRAFE dyaw", strafe.dyaw, sb);
        battery("STRAFE dpitch", strafe.dpitch, sb);
        diagnostics("STRAFE dpitch", strafe.dpitch, sb);

        sb.append("\n================ THE WHITE TEMPLATE: RAW INNOVATIONS ================\n");
        sb.append("noise1 = U(-1,1), noise2 = 0.09*N(0,1); Var = 1/3 + 0.0081 = 0.3414, sd = 0.5843\n");
        channelReport("U(-1,1)", idle.noise, sb);
        channelReport("0.09N", idle.noiseG, sb);
        sb.append("  (a uniform is intentionally non-Gaussian -> Jarque-Bera rejects normality, not whiteness)\n");
        battery("U(-1,1)", idle.noise, sb);
        battery("0.09N", idle.noiseG, sb);

        sb.append("\n================ WHITE-INNOVATION RECOVERY (AR whitening) ================\n");
        recover(strafe, "STRAFE dyaw", sb);
        recover(idle, "IDLE dyaw", sb);

        sb.append("\n================ WHITE BASELINE (iid N(0,1), same n) ================\n");
        Random wr = new Random(42);
        double[] white = new double[strafe.dyaw.length];
        for (int i = 0; i < white.length; i++) white[i] = wr.nextGaussian();
        channelReport("white", white, sb);
        battery("WHITE N(0,1)", white, sb);
        diagnostics("WHITE N(0,1)", white, sb);

        sb.append("\n================ DETECTION RATE OVER 200 INDEPENDENT SESSIONS ================\n");
        int K = 200, N = 1500;
        String[] tNames = {"LB20(dyaw)", "LB20(level)", "Runs(dyaw)", "DW(dyaw)", "TurningTP(dyaw)", "Serial25(dyaw)", "Monobit(dyaw)"};
        int[] rej = new int[tNames.length];
        for (int k = 0; k < K; k++) {
            long sd0 = 1000L + k;
            Series s = simulate(1, N + 500, sd0, 500);
            if (ljungBoxP(s.dyaw, 20) < 0.05) rej[0]++;
            if (ljungBoxP(s.yaw, 20) < 0.05) rej[1]++;
            if (runsTest(s.dyaw)[1] < 0.05) rej[2]++;
            if (durbinWatsonP(s.dyaw) < 0.05) rej[3]++;
            if (turningPoints(s.dyaw)[1] < 0.05) rej[4]++;
            if (serialCorrelation(s.dyaw, 25)[1] < 0.05) rej[5]++;
            if (monobit(s.dyaw)[1] < 0.05) rej[6]++;
        }
        for (int i = 0; i < tNames.length; i++)
            sb.append(String.format("  %-16s rejected in %3d/%d sessions (%.1f%%)%n", tNames[i], rej[i], K, 100.0 * rej[i] / K));

        sb.append("\n================ SAMPLE OF EMITTED SIGNALS (first 20 ticks, idle) ================\n");
        sb.append("  tick     yaw      pitch     dyaw     dpitch    vx       vy       vz\n");
        for (int i = 0; i < 20; i++) {
            sb.append(String.format("  %4d %9.4f %9.4f %9.5f %9.5f %8.5f %8.5f %8.5f%n",
                i, idle.yaw[i], idle.pitch[i],
                i > 0 ? idle.dyaw[i - 1] : 0, i > 0 ? idle.dpitch[i - 1] : 0,
                idle.vx[i], idle.vy[i], idle.vz[i]));
        }

        System.out.println(sb);
    }
}
