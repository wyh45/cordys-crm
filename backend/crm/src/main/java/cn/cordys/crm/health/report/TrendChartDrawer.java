package cn.cordys.crm.health.report;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 单个指标的历年趋势小图：上半是柱状图，下半是折线图，两图共用同一套 y 轴刻度。
 */
public final class TrendChartDrawer {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yy-MM");
    private static final float[] GRID_DASH = {2, 2};
    private static final float[] RED = rgb(0xd6, 0x30, 0x31);
    private static final float[] BLUE = rgb(0x09, 0x84, 0xe3);
    private static final float[] GREEN = rgb(0x00, 0xb8, 0x94);
    private static final float[] TEXT = rgb(0x33, 0x33, 0x33);
    private static final float[] MUTED = rgb(0x6b, 0x77, 0x74);
    private static final float[] GRID = rgb(0xcc, 0xd8, 0xd3);

    private static final float TITLE_HEIGHT = 17;
    private static final float CHART_GAP = 6;
    private static final float AXIS_GUTTER = 30;
    private static final float RIGHT_PADDING = 5;
    private static final float DATE_ROW = 11;
    private static final float MARKER_RADIUS = 2.3f;

    public record Point(String date, String label, double value, boolean abnormal) {
    }

    private record Scale(float low, float step, int decimals, int ticks) {
        float top() {
            return low + ticks * step;
        }
    }

    public void draw(PdfCanvas canvas, float x, float top, float w, float h, Map<String, Object> item)
        throws IOException {
        List<Point> points = pointsOf(item);
        String unit = item.get("unit") == null ? "" : item.get("unit").toString().trim();
        String title = canvas.ellipsize(item.get("itemName") + (unit.isEmpty() ? "" : "（" + unit + "）"), 10.5f, w);
        canvas.textCentered(title, x + w / 2, top, 10.5f, TEXT);
        if (points.isEmpty()) {
            return;
        }

        Double refLow = doubleOf(item.get("refLow"));
        Double refHigh = doubleOf(item.get("refHigh"));
        Scale scale = scaleOf(points, refLow, refHigh);
        float chartHeight = (h - TITLE_HEIGHT - CHART_GAP) / 2;
        drawChart(canvas, x, top + TITLE_HEIGHT, w, chartHeight, points, scale, refLow, refHigh, false);
        drawChart(canvas, x, top + TITLE_HEIGHT + chartHeight + CHART_GAP, w, chartHeight, points, scale, refLow,
            refHigh, true);
    }

    static List<Point> pointsOf(Map<String, Object> item) {
        List<Point> points = new ArrayList<>();
        if (!(item.get("points") instanceof List<?> rows)) {
            return points;
        }
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> record) || !(record.get("numeric") instanceof Number numeric)) {
                continue;
            }
            Object flag = record.get("resultFlag");
            boolean abnormal = Boolean.TRUE.equals(record.get("isAbnormal"));
            String arrow = abnormal && ("↑".equals(flag) || "↓".equals(flag)) ? flag.toString() : "";
            long millis = record.get("examDate") instanceof Number date ? date.longValue() : 0L;
            String day = millis > 0
                ? DATE_FORMAT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate())
                : "--";
            Object rawValue = record.get("resultValue");
            String label = rawValue == null || rawValue.toString().isBlank()
                ? BigDecimal.valueOf(numeric.doubleValue()).stripTrailingZeros().toPlainString()
                : rawValue.toString().trim();
            points.add(new Point(day, label + arrow, numeric.doubleValue(), abnormal));
        }
        return points;
    }

    private void drawChart(PdfCanvas canvas, float x, float top, float w, float h, List<Point> points, Scale scale,
                           Double refLow, Double refHigh, boolean line) throws IOException {
        float plotX = x + AXIS_GUTTER;
        float plotWidth = w - AXIS_GUTTER - RIGHT_PADDING;
        float plotTop = top + 1;
        float plotBottom = top + h - DATE_ROW;
        float plotHeight = plotBottom - plotTop;
        float slot = plotWidth / points.size();

        float bandLow = refLow == null ? scale.low() : Math.max(scale.low(), refLow.floatValue());
        float bandHigh = refHigh == null ? scale.top() : Math.min(scale.top(), refHigh.floatValue());
        if (bandHigh - bandLow > 0.01f) {
            float bandTop = yOf(bandHigh, scale, plotBottom, plotHeight);
            canvas.fillRect(plotX, bandTop, plotWidth, yOf(bandLow, scale, plotBottom, plotHeight) - bandTop,
                GREEN, 0.15f);
        }

        for (int i = 0; i <= scale.ticks(); i++) {
            float value = scale.low() + i * scale.step();
            float y = yOf(value, scale, plotBottom, plotHeight);
            canvas.strokeLine(plotX, y, plotX + plotWidth, y, GRID, 0.5f, i == 0 ? null : GRID_DASH);
            canvas.textRight(BigDecimal.valueOf(value).setScale(scale.decimals(), RoundingMode.HALF_UP).toPlainString(),
                plotX - 3, y - 2.2f, 6f, MUTED);
        }

        float[] xs = new float[points.size()];
        float[] ys = new float[points.size()];
        float barWidth = Math.min(slot * 0.55f, 22f);
        for (int i = 0; i < points.size(); i++) {
            Point point = points.get(i);
            xs[i] = plotX + slot * (i + 0.5f);
            ys[i] = yOf(point.value(), scale, plotBottom, plotHeight);
            float[] color = point.abnormal() ? RED : BLUE;
            if (line) {
                canvas.fillCircle(xs[i], ys[i], MARKER_RADIUS, color);
            } else {
                canvas.fillRect(xs[i] - barWidth / 2, ys[i], barWidth, plotBottom - ys[i], color);
            }
        }
        if (line) {
            canvas.strokePath(xs, ys, BLUE, 1.2f);
            for (int i = 0; i < points.size(); i++) {
                canvas.fillCircle(xs[i], ys[i], MARKER_RADIUS, points.get(i).abnormal() ? RED : BLUE);
            }
        }

        float labelSize = Math.max(5f, Math.min(7f, slot * 0.38f));
        float widestLabel = 0;
        for (Point point : points) {
            widestLabel = Math.max(widestLabel, canvas.width(point.label(), labelSize));
        }
        int labelStride = (int) Math.ceil((widestLabel + 1.5f) / slot);
        for (int step = 0; step < points.size(); step += labelStride) {
            int i = points.size() - 1 - step;
            float rise = 0;
            if (line) {
                float reach = Math.min(1f, canvas.width(points.get(i).label(), labelSize) / 2 / slot);
                if (i > 0) {
                    rise = Math.max(rise, ys[i] - ys[i - 1]);
                }
                if (i + 1 < points.size()) {
                    rise = Math.max(rise, ys[i] - ys[i + 1]);
                }
                rise = Math.max(0, rise) * reach;
            }
            canvas.textCenteredOnPlate(points.get(i).label(), xs[i], ys[i] - rise - labelSize - 1.5f, labelSize,
                TEXT);
        }

        float dateSize = 6f;
        int stride = (int) Math.ceil((canvas.width(points.get(0).date(), dateSize) + 4) / slot);
        for (int i = 0; i < points.size(); i += stride) {
            String date = points.get(i).date();
            if (i == 0 && points.size() > 1) {
                canvas.text(date, plotX, plotBottom + 1.5f, dateSize, MUTED);
            } else if (points.size() > 1 && i + stride >= points.size()) {
                canvas.textRight(date, plotX + plotWidth, plotBottom + 1.5f, dateSize, MUTED);
            } else {
                canvas.textCentered(date, xs[i], plotBottom + 1.5f, dateSize, MUTED);
            }
        }
    }

    private static float yOf(double value, Scale scale, float plotBottom, float plotHeight) {
        float ratio = (float) ((value - scale.low()) / (scale.ticks() * scale.step()));
        return plotBottom - Math.max(0f, Math.min(1f, ratio)) * plotHeight;
    }

    private static Scale scaleOf(List<Point> points, Double refLow, Double refHigh) {
        double high = 0;
        double low = 0;
        for (Point point : points) {
            high = Math.max(high, point.value());
            low = Math.min(low, point.value());
        }
        if (refHigh != null) {
            high = Math.max(high, refHigh);
        }
        if (refLow != null && refLow < 0) {
            low = Math.min(low, refLow);
        }
        double span = high - low;
        if (span <= 0) {
            span = 1;
        }
        double rawStep = span * 1.15 / 4;
        int exponent = (int) Math.floor(Math.log10(rawStep));
        double base = Math.pow(10, exponent);
        double[] candidates = {1, 2, 2.5, 5, 10};
        double nice = candidates[candidates.length - 1];
        for (double candidate : candidates) {
            if (rawStep / base <= candidate + 1e-9) {
                nice = candidate;
                break;
            }
        }
        float step = (float) (nice * base);
        int ticks = Math.max(1, (int) Math.ceil(span * 1.15 / step - 1e-4));
        int decimals = Math.max(0, nice == 2.5 ? 1 - exponent : -exponent);
        return new Scale((float) low, step, decimals, ticks);
    }

    private static Double doubleOf(Object value) {
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[]{r / 255f, g / 255f, b / 255f};
    }
}
