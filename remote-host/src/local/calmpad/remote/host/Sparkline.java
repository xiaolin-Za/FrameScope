package local.calmpad.remote.host;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Dependency-free live chart drawn with Java2D. */
final class Sparkline extends javax.swing.JComponent {
    private static final class Series {
        final String name;
        final Color color;
        final Deque<Double> values = new ArrayDeque<>();
        Series(String name, Color color) { this.name = name; this.color = color; }
    }

    private final String title;
    private final int capacity;
    private final List<Series> series = new ArrayList<>();
    private final Deque<String> infos = new ArrayDeque<>();
    private final double floor, ceiling;
    private int hoverIndex = -1;

    Sparkline(String title, int capacity, double floor, double ceiling) {
        this.title = title;
        this.capacity = capacity;
        this.floor = floor;
        this.ceiling = ceiling;
        setOpaque(false);
        setPreferredSize(new java.awt.Dimension(340, 220));
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseMoved(MouseEvent e) { updateHover(e.getX()); }
        });
        addMouseListener(new MouseAdapter() {
            @Override public void mouseExited(MouseEvent e) { hoverIndex = -1; repaint(); }
        });
    }

    void addSeries(String name, Color color) { series.add(new Series(name, color)); }

    void addInfo(String info) {
        infos.addLast(info == null ? "" : info);
        while (infos.size() > capacity) infos.removeFirst();
    }

    private void updateHover(int mouseX) {
        int w = getWidth(), h = getHeight();
        if (series.isEmpty() || getWidth() <= 0) return;
        int count = series.get(0).values.size();
        double left = 48, right = w - 16;
        double spacing = (right - left) / Math.max(1, capacity - 1);
        int index = count - 1 - (int) Math.round((right - mouseX) / spacing);
        int next = (mouseX >= left && mouseX <= right && index >= 0 && index < count) ? index : -1;
        if (next != hoverIndex) { hoverIndex = next; repaint(); }
    }

    void addValues(double... values) {
        for (int i = 0; i < series.size(); i++) {
            Series s = series.get(i);
            s.values.addLast(i < values.length ? values[i] : Double.NaN);
            while (s.values.size() > capacity) s.values.removeFirst();
        }
    }

    void clear() { for (Series s : series) s.values.clear(); infos.clear(); hoverIndex = -1; repaint(); }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(HostApp.PANEL);
            g.fillRoundRect(0, 0, w, h, 18, 18);
            g.setColor(HostApp.BORDER);
            g.drawRoundRect(0, 0, w - 1, h - 1, 18, 18);

            g.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 13));
            g.setColor(HostApp.TEXT);
            g.drawString(title, 18, 27);

            double min, max;
            if (Double.isNaN(floor) && Double.isNaN(ceiling)) {
                // Signed measurement (battery net power): include zero and pad both sides.
                double dataMin = 0, dataMax = 0;
                for (Series s : series) for (double v : s.values) if (Double.isFinite(v)) {
                    dataMin = Math.min(dataMin, v); dataMax = Math.max(dataMax, v);
                }
                if (dataMin == 0 && dataMax == 0) { min = 0; max = 10; }
                else if (dataMin >= 0) { min = 0; max = niceMax(dataMax * 1.12); }
                else if (dataMax <= 0) { min = -niceMax(-dataMin * 1.12); max = 0; }
                else { double pad = (dataMax - dataMin) * .12; min = dataMin - pad; max = dataMax + pad; }
            } else {
                min = floor;
                max = ceiling > 0 ? ceiling : Double.NEGATIVE_INFINITY;
                if (ceiling <= 0) {
                    for (Series s : series) for (double v : s.values) if (Double.isFinite(v)) max = Math.max(max, v);
                    if (!Double.isFinite(max)) max = 60;
                    max = niceMax(max * 1.12);
                }
            }

            Font legendFont = new Font("Microsoft YaHei UI", Font.PLAIN, 11);
            g.setFont(legendFont);
            FontMetrics fm = g.getFontMetrics();
            int legendX = w - 16;
            for (int i = series.size() - 1; i >= 0; i--) {
                Series s = series.get(i);
                Double last = s.values.peekLast();
                String label = s.name + " " + (last != null && Double.isFinite(last)
                        ? String.format(java.util.Locale.US, "%.1f", last) : "—");
                int tw = fm.stringWidth(label);
                legendX -= tw;
                g.setColor(HostApp.MUTED);
                g.drawString(label, legendX, 26);
                legendX -= 10;
                g.setColor(s.color);
                g.fillOval(legendX, 18, 6, 6);
                legendX -= 14;
            }

            int left = 48, right = w - 16, top = 46, bottom = h - 25;
            int pw = Math.max(1, right - left), ph = Math.max(1, bottom - top);
            g.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 10));
            for (int i = 0; i <= 4; i++) {
                int y = top + (int) Math.round(ph * i / 4d);
                g.setColor(HostApp.GRID);
                g.drawLine(left, y, right, y);
                double tick = max - (max - min) * i / 4d;
                String text = String.format(java.util.Locale.US, max - min <= 10 ? "%.1f" : "%.0f", tick);
                g.setColor(HostApp.DIM);
                g.drawString(text, 10, y + 4);
            }
            if (right > left) {
                g.setColor(HostApp.GRID);
                g.drawLine(left, top, left, bottom);
                g.drawLine(left, bottom, right, bottom);
            }

            int count = series.isEmpty() ? 0 : series.get(0).values.size();
            int latestIndex = -1;
            double spacing = pw / (double) (capacity - 1);
            for (Series s : series) {
                Path2D path = new Path2D.Double();
                boolean open = false;
                int i = 0;
                for (double value : s.values) {
                    if (!Double.isFinite(value)) { open = false; i++; continue; }
                    double x = right - (count - 1 - i) * spacing;
                    x = Math.max(left, Math.min(right, x));
                    double y = bottom - (Math.max(min, Math.min(max, value)) - min) / (max - min) * ph;
                    if (!open) { path.moveTo(x, y); open = true; }
                    else path.lineTo(x, y);
                    latestIndex = Math.max(latestIndex, i);
                    i++;
                }
                g.setColor(s.color);
                g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(path);
            }
            if (latestIndex < 0) {
                g.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 12));
                g.setColor(HostApp.DIM);
                String msg = "等待有效数据…";
                FontMetrics m = g.getFontMetrics();
                g.drawString(msg, left + (pw - m.stringWidth(msg)) / 2, top + ph / 2);
            }
            if (hoverIndex >= 0 && hoverIndex < count && !infos.isEmpty()) {
                double hoverSpacing = pw / (double) Math.max(1, capacity - 1);
                int hx = (int) Math.round(right - (count - 1 - hoverIndex) * hoverSpacing);
                hx = Math.max(left, Math.min(right, hx));
                g.setColor(new Color(0xd7eff8f4, true));
                g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                        1f, new float[]{4f, 4f}, 0f));
                g.drawLine(hx, top, hx, bottom);
                g.setStroke(new BasicStroke(1f));
                for (Series s : series) {
                    if (hoverIndex >= s.values.size()) continue;
                    int k = 0; double value = Double.NaN;
                    for (double v : s.values) { if (k == hoverIndex) { value = v; break; } k++; }
                    if (!Double.isFinite(value)) continue;
                    int y = (int) Math.round(bottom - (Math.max(min, Math.min(max, value)) - min) / (max - min) * ph);
                    g.setColor(new Color(0x10251d));
                    g.fillOval(hx - 5, y - 5, 10, 10);
                    g.setColor(s.color);
                    g.fillOval(hx - 3, y - 3, 6, 6);
                }
                String[] infoLines = infos.peekLast() == null ? new String[]{""} : infos.peekLast().split("\\n");
                // ArrayDeque has no indexed get; find the hover snapshot.
                int pos = 0;
                for (String info : infos) {
                    if (pos == hoverIndex) { infoLines = info.split("\\n"); break; }
                    pos++;
                }
                g.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 11));
                FontMetrics fmInfo = g.getFontMetrics();
                int maxWidth = 0;
                for (String line : infoLines) maxWidth = Math.max(maxWidth, fmInfo.stringWidth(line));
                int boxW = Math.min(maxWidth + 24, w - 28);
                int boxH = infoLines.length * 18 + 18;
                int boxX = hx + 14;
                if (boxX + boxW > w - 8) boxX = hx - boxW - 14;
                boxX = Math.max(8, boxX);
                int boxY = top + 8;
                g.setColor(new Color(5, 17, 14, 242));
                g.fillRoundRect(boxX, boxY, boxW, boxH, 12, 12);
                g.setColor(new Color(0x4b7d6b));
                g.drawRoundRect(boxX, boxY, boxW, boxH, 12, 12);
                g.setColor(new Color(0xeaf6f1));
                int ty = boxY + 20;
                for (String line : infoLines) { g.drawString(line, boxX + 12, ty); ty += 18; }
            }
        } finally {
            g.dispose();
        }
    }

    private static double niceMax(double value) {
        if (value <= 3) return Math.ceil(value * 2) / 2;
        if (value <= 10) return Math.ceil(value);
        double step = value <= 30 ? 5 : value <= 120 ? 15 : value <= 240 ? 30 : 60;
        return Math.ceil(value / step) * step;
    }
}
