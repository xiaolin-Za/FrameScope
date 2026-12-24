package local.calmpad.remote;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure-Java summary of `ps -A -o UID,PID,PPID,RSS,STAT,TIME+,NAME`. */
public final class ProcessSummary {
    public double appRssMiB = Double.NaN;
    public int backgroundProcesses = 0;
    public String backgroundTop = "";

    public static ProcessSummary analyze(String ps, String foregroundPackage) {
        ProcessSummary out = new ProcessSummary();
        if (ps == null || foregroundPackage == null || foregroundPackage.isEmpty()) return out;
        double foregroundKb = 0;
        Map<String, Long> bg = new HashMap<>();
        int bgCount = 0;
        for (String raw : ps.split("\\R")) {
            String[] t = raw.trim().split("\\s+");
            if (t.length < 7) continue;
            int uid;
            long rssKb;
            try { uid = Integer.parseInt(t[0]); rssKb = Long.parseLong(t[3]); }
            catch (NumberFormatException e) { continue; }
            if (uid < 10000 || uid >= 200000 || rssKb <= 0) continue;
            String name = t[6];
            int colon = name.indexOf(':');
            String pkg = colon > 0 ? name.substring(0, colon) : name;
            if (pkg.equals(foregroundPackage)) {
                foregroundKb += rssKb;
            } else if (!pkg.equals("local.calmpad")) {
                // local.calmpad is the opt-in agent service; do not list it as the target's background app.
                bgCount++;
                Long current = bg.get(pkg);
                bg.put(pkg, current == null ? rssKb : current + rssKb);
            }
        }
        out.backgroundProcesses = bgCount;
        out.appRssMiB = foregroundKb / 1024d;
        List<Map.Entry<String, Long>> rows = new ArrayList<>(bg.entrySet());
        rows.sort(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue).reversed());
        StringBuilder top = new StringBuilder();
        for (int i = 0; i < Math.min(3, rows.size()); i++) {
            if (top.length() > 0) top.append(" · ");
            top.append(rows.get(i).getKey()).append(' ')
                    .append(String.format(Locale.US, "%.0f", rows.get(i).getValue() / 1024d)).append("M");
        }
        out.backgroundTop = top.toString();
        return out;
    }
}
