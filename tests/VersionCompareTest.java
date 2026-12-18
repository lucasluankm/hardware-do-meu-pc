import com.lucas.hardware.VersionCompare;

public class VersionCompareTest {
    private static void check(String a, String b, int expectedSign) {
        int result = Integer.signum(VersionCompare.compare(a, b));
        if (result != expectedSign) {
            throw new AssertionError(a + " vs " + b + ": esperado " + expectedSign + ", veio " + result);
        }
    }

    public static void main(String[] args) {
        check("v1.0", "1.0", 0);
        check("v1.1", "1.0", 1);
        check("v1.2", "1.1", 1);
        check("v1.1", "1.2", -1);
        check("v1.0.1", "1.0", 1);
        check("v2.0", "1.9.9", 1);
        check("v1.0", "1.1", -1);
        check("1.10", "1.9", 1);
        System.out.println("VersionCompareTest OK");
    }
}
