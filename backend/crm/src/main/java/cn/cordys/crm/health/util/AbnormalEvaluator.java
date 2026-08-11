package cn.cordys.crm.health.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AbnormalEvaluator {

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern RANGE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[-~－—~]\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern UPPER = Pattern.compile("[<≤＜]\\s*=?\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern LOWER = Pattern.compile("[>≥＞]\\s*=?\\s*(\\d+(?:\\.\\d+)?)");

    private AbnormalEvaluator() {}

    public static Boolean isAbnormal(String resultValue, String referenceRange, String resultFlag) {
        if (isAbnormalFlag(resultFlag)) return true;

        Double value = extractNumber(resultValue);
        if (value == null) return isAbnormalFlag(resultFlag);

        double[] bounds = parseReferenceRange(referenceRange);
        if (bounds == null) return isAbnormalFlag(resultFlag);

        if (!Double.isNaN(bounds[0]) && value < bounds[0]) return true;
        if (!Double.isNaN(bounds[1]) && value > bounds[1]) return true;
        return false;
    }

    private static boolean isAbnormalFlag(String flag) {
        if (flag == null) return false;
        String f = flag.trim();
        return f.equals("↑") || f.equals("↓") || f.equals("H") || f.equals("L")
            || f.equals("+") || f.equals("高") || f.equals("低");
    }

    private static Double extractNumber(String s) {
        if (s == null) return null;
        Matcher m = NUMBER.matcher(s);
        if (m.find()) {
            try { return Double.parseDouble(m.group()); } catch (Exception e) { return null; }
        }
        return null;
    }

    private static double[] parseReferenceRange(String ref) {
        if (ref == null || ref.isBlank()) return null;
        String r = ref.trim();
        Matcher m = RANGE.matcher(r);
        if (m.find()) {
            try {
                return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
            } catch (Exception e) { return null; }
        }
        m = UPPER.matcher(r);
        if (m.find()) {
            try { return new double[]{Double.NaN, Double.parseDouble(m.group(1))}; } catch (Exception e) {}
        }
        m = LOWER.matcher(r);
        if (m.find()) {
            try { return new double[]{Double.parseDouble(m.group(1)), Double.NaN}; } catch (Exception e) {}
        }
        return null;
    }
}
