package cn.cordys.crm.health.report;

import org.apache.fontbox.ttf.CmapLookup;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;

import java.io.Closeable;
import java.io.IOException;

/**
 * 以页顶为纵坐标原点的绘图封装，屏蔽 PDF 自身的左下角坐标系。
 */
final class PdfCanvas implements Closeable {

    private static final float BASELINE_RATIO = 0.88f;
    private static final float KAPPA = 0.55228475f;
    private static final int ROUND = 1;
    private static final float[] NO_DASH = {};
    private static final float[] WHITE = {1, 1, 1};

    private final PDPageContentStream content;
    private final PDType0Font font;
    private final CmapLookup cmap;
    private final float pageHeight;

    PdfCanvas(PDPageContentStream content, PDType0Font font, float pageHeight) {
        this.content = content;
        this.font = font;
        this.cmap = font.getCmapLookup();
        this.pageHeight = pageHeight;
    }

    float width(String text, float size) throws IOException {
        return font.getStringWidth(printable(text)) / 1000f * size;
    }

    String ellipsize(String text, float size, float maxWidth) throws IOException {
        String value = printable(text);
        if (width(value, size) <= maxWidth) {
            return value;
        }
        int[] codePoints = value.codePoints().toArray();
        int end = codePoints.length;
        while (end > 0 && width(new String(codePoints, 0, end) + "…", size) > maxWidth) {
            end--;
        }
        return new String(codePoints, 0, end) + "…";
    }

    void text(String text, float x, float top, float size, float[] color) throws IOException {
        String value = printable(text);
        if (value.isEmpty()) {
            return;
        }
        content.setNonStrokingColor(color[0], color[1], color[2]);
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, pageHeight - top - BASELINE_RATIO * size);
        content.showText(value);
        content.endText();
    }

    void textCentered(String text, float centerX, float top, float size, float[] color) throws IOException {
        String value = printable(text);
        text(value, centerX - width(value, size) / 2, top, size, color);
    }

    void textRight(String text, float right, float top, float size, float[] color) throws IOException {
        String value = printable(text);
        text(value, right - width(value, size), top, size, color);
    }

    void fillRect(float x, float top, float w, float h, float[] color) throws IOException {
        fillRect(x, top, w, h, color, 1f);
    }

    void fillRect(float x, float top, float w, float h, float[] color, float alpha) throws IOException {
        PDExtendedGraphicsState state = new PDExtendedGraphicsState();
        state.setNonStrokingAlphaConstant(alpha);
        content.saveGraphicsState();
        content.setGraphicsStateParameters(state);
        content.setNonStrokingColor(color[0], color[1], color[2]);
        content.addRect(x, pageHeight - top - h, w, h);
        content.fill();
        content.restoreGraphicsState();
    }

    void textCenteredOnPlate(String text, float centerX, float top, float size, float[] color) throws IOException {
        float textWidth = width(text, size);
        fillRect(centerX - textWidth / 2 - 1, top - 0.5f, textWidth + 2, size * 0.9f + 1, WHITE);
        textCentered(text, centerX, top, size, color);
    }

    void strokeRect(float x, float top, float w, float h, float[] color, float lineWidth) throws IOException {
        content.setStrokingColor(color[0], color[1], color[2]);
        content.setLineWidth(lineWidth);
        content.addRect(x, pageHeight - top - h, w, h);
        content.stroke();
    }

    void strokeLine(float x1, float top1, float x2, float top2, float[] color, float lineWidth, float[] dash)
        throws IOException {
        content.setStrokingColor(color[0], color[1], color[2]);
        content.setLineWidth(lineWidth);
        content.setLineCapStyle(ROUND);
        content.setLineDashPattern(dash == null ? NO_DASH : dash, 0);
        content.moveTo(x1, pageHeight - top1);
        content.lineTo(x2, pageHeight - top2);
        content.stroke();
        content.setLineDashPattern(NO_DASH, 0);
    }

    void strokePath(float[] xs, float[] tops, float[] color, float lineWidth) throws IOException {
        content.setStrokingColor(color[0], color[1], color[2]);
        content.setLineWidth(lineWidth);
        content.setLineCapStyle(ROUND);
        content.setLineJoinStyle(ROUND);
        content.moveTo(xs[0], pageHeight - tops[0]);
        for (int i = 1; i < xs.length; i++) {
            content.lineTo(xs[i], pageHeight - tops[i]);
        }
        content.stroke();
    }

    void fillCircle(float centerX, float top, float radius, float[] color) throws IOException {
        float y = pageHeight - top;
        float k = KAPPA * radius;
        content.setNonStrokingColor(color[0], color[1], color[2]);
        content.moveTo(centerX + radius, y);
        content.curveTo(centerX + radius, y + k, centerX + k, y + radius, centerX, y + radius);
        content.curveTo(centerX - k, y + radius, centerX - radius, y + k, centerX - radius, y);
        content.curveTo(centerX - radius, y - k, centerX - k, y - radius, centerX, y - radius);
        content.curveTo(centerX + k, y - radius, centerX + radius, y - k, centerX + radius, y);
        content.fill();
    }

    private String printable(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        text.codePoints().filter(cp -> cp == '\t' || isDrawable(cp))
            .forEach(cp -> builder.appendCodePoint(cp == '\t' ? ' ' : cp));
        return builder.toString();
    }

    private boolean isDrawable(int codePoint) {
        if (codePoint == '\t') {
            return true;
        }
        return !Character.isISOControl(codePoint) && cmap.getGlyphId(codePoint) != 0;
    }

    @Override
    public void close() throws IOException {
        content.close();
    }
}
