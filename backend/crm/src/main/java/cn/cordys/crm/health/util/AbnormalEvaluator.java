package cn.cordys.crm.health.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AbnormalEvaluator {

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern RANGE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[-~－—~]\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern UPPER = Pattern.compile("[<≤＜]\\s*=?\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern LOWER = Pattern.compile("[>≥＞]\\s*=?\\s*(\\d+(?:\\.\\d+)?)");

    // 影像/定性结论中的异常关键词（体检系统 resultFlag 常为空，数值判定覆盖不到这些记录）
    private static final Pattern ABNORMAL_KEYWORDS = Pattern.compile(
        "脂肪肝|结节|囊肿|息肉|结石|钙化|斑块|占位|包块|肌瘤|腺瘤|血管瘤|脂肪瘤|"
        + "糜烂|溃疡|积液|磨玻璃|增生|阳性|反流|隆起|狭窄|扩张|肿大|混浊|"
        + "偏高|增高|升高|增大|肥大|增厚|增粗|偏低|减低|降低|紊乱");

    // 关键词前方出现否定描述则不算异常（如"未见结节""无囊肿"）
    private static final Pattern NEGATION = Pattern.compile("未见|未发现|未探及|未检出|未及|无|除外|排除");

    private AbnormalEvaluator() {}

    public static Boolean isAbnormal(String examItem, String resultValue, String referenceRange, String resultFlag) {
        // 体检系统用 ▲ 前缀标记异常指标
        if (examItem != null && examItem.trim().startsWith("▲")) return true;
        if (isAbnormalFlag(resultFlag)) return true;

        Double value = extractNumber(resultValue);
        double[] bounds = parseReferenceRange(referenceRange);
        if (value != null && bounds != null) {
            if (!Double.isNaN(bounds[0]) && value < bounds[0]) return true;
            if (!Double.isNaN(bounds[1]) && value > bounds[1]) return true;
            return false;
        }
        // 数值或参考范围不可用时回退文本判定（"抗体阳性"为保护性指标，跳过）
        Matcher m = ABNORMAL_KEYWORDS.matcher(resultValue == null ? "" : resultValue);
        while (m.find()) {
            if (m.group().equals("阳性")
                && resultValue.substring(Math.max(0, m.start() - 4), m.start()).contains("抗体")) {
                continue;
            }
            String before = resultValue.substring(Math.max(0, m.start() - 10), m.start());
            if (NEGATION.matcher(before).find()) continue;
            return true;
        }
        return false;
    }

    private static boolean isAbnormalFlag(String flag) {
        if (flag == null) return false;
        String f = flag.trim();
        return f.equals("↑") || f.equals("↓") || f.equals("H") || f.equals("L")
            || f.equals("+") || f.equals("高") || f.equals("低");
    }

    public static Double extractNumber(String s) {
        if (s == null) return null;
        Matcher m = NUMBER.matcher(s);
        if (m.find()) {
            try { return Double.parseDouble(m.group()); } catch (Exception e) { return null; }
        }
        return null;
    }

    public static double[] parseReferenceRange(String ref) {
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
            try {
                return new double[]{Double.NaN, Double.parseDouble(m.group(1))};
            } catch (Exception e) {}
        }
        m = LOWER.matcher(r);
        if (m.find()) {
            try {
                return new double[]{Double.parseDouble(m.group(1)), Double.NaN};
            } catch (Exception e) {}
        }
        return null;
    }
}
