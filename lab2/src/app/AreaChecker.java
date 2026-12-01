package app;

import java.math.BigDecimal;

public final class AreaChecker {
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private AreaChecker() {
    }

    public static boolean isHit(BigDecimal x, BigDecimal y, BigDecimal r) {
        return inRectangle(x, y, r)
                || inTriangle(x, y, r)
                || inQuarterCircle(x, y, r);
    }

    private static boolean inRectangle(BigDecimal x, BigDecimal y, BigDecimal r) {
        BigDecimal left = r.negate();
        return x.compareTo(left) >= 0
                && x.signum() <= 0
                && y.compareTo(left) >= 0
                && y.signum() <= 0;
    }

    private static boolean inTriangle(BigDecimal x, BigDecimal y, BigDecimal r) {
        return x.signum() <= 0
                && y.signum() >= 0
                && y.multiply(TWO).compareTo(x.add(r)) <= 0;
    }

    private static boolean inQuarterCircle(BigDecimal x, BigDecimal y, BigDecimal r) {
        BigDecimal radius = r.divide(TWO);
        return x.signum() >= 0
                && y.signum() >= 0
                && x.multiply(x).add(y.multiply(y)).compareTo(radius.multiply(radius)) <= 0;
    }
}
