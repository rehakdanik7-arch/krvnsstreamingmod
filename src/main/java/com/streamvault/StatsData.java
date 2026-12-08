package com.streamvault;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Balance tracking, automatic payment detection, saving, and money parsing/formatting. */
public final class StatsData {
    public static double start, received, paidOut;
    public static boolean hud = true;
    public static final List<Tx> history = new ArrayList<>();
    public static Tx lastTx;
    public static long lastTxTime;
    public static String unmatched = "";

    public static class Tx {
        public boolean in;
        public String who;
        public double amt;
    }

    private static class Data {
        double start, received, paidOut;
        boolean hud = true;
        List<Tx> history = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("streamvault.json");

    private static final String PRE = "^(?:\\[[^\\]]*\\]\\s*)*";
    private static final String NAME = "([A-Za-z0-9_.]{2,20})";
    private static final String NUM = "([0-9][0-9,]*(?:\\.[0-9]+)?)";
    private static final String SUF = "\\s*([kmbt])?(?![A-Za-z])";
    private static final int CI = Pattern.CASE_INSENSITIVE;

    // "Steve paid you $5K"
    private static final Pattern IN1 = Pattern.compile(PRE + NAME + "\\s+(?:has\\s+)?(?:paid|sent)\\s+you\\s+\\$?" + NUM + SUF, CI);
    // "You received $5K from Steve"
    private static final Pattern IN2 = Pattern.compile(PRE + "you\\s+(?:have\\s+)?received\\s+\\$?" + NUM + SUF + "\\s+from\\s+" + NAME, CI);
    // "You paid Steve $5K"
    private static final Pattern OUT = Pattern.compile(PRE + "you\\s+(?:have\\s+)?(?:paid|sent)\\s+" + NAME + "\\s+\\$?" + NUM + SUF, CI);

    private StatsData() { }

    // ---------- model ----------
    public static double balance() { return start + received - paidOut; }
    public static double profit() { return received - paidOut; }

    public static void record(boolean in, String who, double amt) {
        Tx t = new Tx();
        t.in = in;
        t.who = who;
        t.amt = amt;
        if (in) received += amt; else paidOut += amt;
        history.add(t);
        while (history.size() > 40) history.remove(0);
        lastTx = t;
        lastTxTime = System.currentTimeMillis();
        save();
        if (in) AuctionState.onPayment(who, amt);
    }

    public static boolean undoLast() {
        if (history.isEmpty()) return false;
        Tx t = history.remove(history.size() - 1);
        if (t.in) received -= t.amt; else paidOut -= t.amt;
        lastTx = null;
        save();
        return true;
    }

    public static void reset() {
        received = 0;
        paidOut = 0;
        history.clear();
        lastTx = null;
        save();
    }

    // ---------- chat detection ----------
    public static void onMessage(String raw) {
        if (raw == null) return;
        String t = raw.replaceAll("\u00a7.", "").trim();
        Matcher m;
        if ((m = IN1.matcher(t)).find()) {
            record(true, m.group(1), amount(m.group(2), m.group(3)));
        } else if ((m = IN2.matcher(t)).find()) {
            record(true, m.group(3), amount(m.group(1), m.group(2)));
        } else if ((m = OUT.matcher(t)).find()) {
            record(false, m.group(1), amount(m.group(2), m.group(3)));
        } else {
            String low = t.toLowerCase(Locale.ROOT);
            if (t.contains("$") && (low.contains("paid") || low.contains("received") || low.contains("sent you"))) {
                unmatched = t.length() > 100 ? t.substring(0, 100) : t;
            }
        }
    }

    private static double amount(String num, String suf) {
        double v = Double.parseDouble(num.replace(",", ""));
        if (suf != null) {
            switch (suf.toLowerCase(Locale.ROOT)) {
                case "k" -> v *= 1e3;
                case "m" -> v *= 1e6;
                case "b" -> v *= 1e9;
                case "t" -> v *= 1e12;
                default -> { }
            }
        }
        return v;
    }

    // ---------- saving ----------
    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Data d = GSON.fromJson(Files.readString(FILE), Data.class);
                if (d != null) {
                    start = d.start;
                    received = d.received;
                    paidOut = d.paidOut;
                    hud = d.hud;
                    history.clear();
                    if (d.history != null) history.addAll(d.history);
                }
            }
        } catch (Exception ignored) { }
    }

    public static void save() {
        try {
            Data d = new Data();
            d.start = start;
            d.received = received;
            d.paidOut = paidOut;
            d.hud = hud;
            d.history = new ArrayList<>(history);
            Files.writeString(FILE, GSON.toJson(d));
        } catch (Exception ignored) { }
    }

    // ---------- money text ----------
    /** Parses 5000, 25k, 1.5m, 2b, $1,000. Returns -1 if invalid. */
    public static double parse(String s) {
        if (s == null) return -1;
        String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "").replace("_", "");
        if (t.isEmpty()) return -1;
        double mult = 1;
        switch (t.charAt(t.length() - 1)) {
            case 'k' -> mult = 1e3;
            case 'm' -> mult = 1e6;
            case 'b' -> mult = 1e9;
            case 't' -> mult = 1e12;
            default -> { }
        }
        if (mult != 1) t = t.substring(0, t.length() - 1);
        try {
            double v = Double.parseDouble(t) * mult;
            return v >= 0 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static String fmt(double v) {
        String sign = v < 0 ? "-" : "";
        double a = Math.abs(v);
        String body;
        if (a >= 1e12) body = trim(a / 1e12) + "T";
        else if (a >= 1e9) body = trim(a / 1e9) + "B";
        else if (a >= 1e6) body = trim(a / 1e6) + "M";
        else if (a >= 1e3) body = trim(a / 1e3) + "K";
        else body = trim(a);
        return sign + "$" + body;
    }

    private static String trim(double d) {
        String s = String.format(Locale.ROOT, "%.2f", d);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
