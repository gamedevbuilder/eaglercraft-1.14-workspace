/** Minimal replacement for Minecraft's Mth helpers required by the isolated JAR noise oracle. */
public final class aiy {
    private aiy() {}
    public static long c(double d) { long i=(long)d; return d < (double)i ? i-1L : i; }
    public static int b(double d) { int i=(int)d; return d < (double)i ? i-1 : i; }
    public static double i(double d) { return d*d*d*(d*(d*6.0D-15.0D)+10.0D); }
    public static double j(double d) { return 30.0D*d*d*(d-1.0D)*(d-1.0D); }
    public static double a(double x, double y, double z,
                           double v000, double v100, double v010, double v110,
                           double v001, double v101, double v011, double v111) {
        double low = lerp(y, lerp(x, v000, v100), lerp(x, v010, v110));
        double high = lerp(y, lerp(x, v001, v101), lerp(x, v011, v111));
        return lerp(z, low, high);
    }
    public static double a(double a, double b, double c, double d, double e, double f) {
        return lerp(a, lerp(b, c, d), lerp(e, f, 0.0D));
    }
    private static double lerp(double t, double a, double b) { return a + t * (b - a); }
}
