package com.streamvault;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/** The current auction. Payments you receive while it runs count as bids. */
public final class AuctionState {
    public static class Bid {
        public String who;
        public double amt;
        public long time;
    }

    // remembered setup choices
    public static Item selItem = Items.DIAMOND;
    public static int selAmount = 1;
    public static int selSeconds = 60;
    public static String selPriceText = "1000";
    public static boolean announce = true;
    public static boolean countPayments = true;

    // running auction
    public static boolean active, showEnded, testing;
    public static Item item = Items.DIAMOND;
    public static int amount = 1;
    public static double startPrice, topBid;
    public static String topName;
    public static long endMillis, endedAt, startedAt;
    public static final List<Bid> feed = new ArrayList<>();
    private static boolean tenSecSent;
    private static int testStep;

    // fake bids for the TEST button: {fraction of the timer, amount}
    private static final double[][] TEST_BIDS = {{0.10, 1e5}, {0.25, 1e6}, {0.45, 2e7}, {0.70, 1e8}};
    private static final String[] TEST_NAMES = {"Steve", "Alex", "Notch", "Herobrine"};

    private AuctionState() { }

    public static String name(Item i) {
        return new ItemStack(i).getName().getString();
    }

    public static String time(long millis) {
        long s = Math.max(0, (millis + 999) / 1000);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    public static long remaining() {
        return Math.max(0, endMillis - System.currentTimeMillis());
    }

    public static void start(MinecraftClient c, double price) {
        begin(c, price, false);
    }

    public static void startTest(MinecraftClient c, double price) {
        begin(c, price, true);
    }

    private static void begin(MinecraftClient c, double price, boolean test) {
        item = selItem;
        amount = selAmount;
        startPrice = price;
        topBid = 0;
        topName = null;
        feed.clear();
        testing = test;
        testStep = 0;
        startedAt = System.currentTimeMillis();
        endMillis = startedAt + selSeconds * 1000L;
        active = true;
        showEnded = false;
        tenSecSent = false;
        if (announce && !test) {
            say(c, "[Auction] " + amount + "x " + name(item) + " | Min bid: " + StatsData.fmt(price)
                    + " | Ends in " + time(selSeconds * 1000L) + " - /pay me to bid!");
        }
    }

    public static void stop() {
        active = false;
        showEnded = false;
        testing = false;
    }

    /** Called for every payment you receive. */
    public static void onPayment(String who, double amt) {
        if (!active || !countPayments || testing) return;
        addBid(who, amt);
    }

    private static void addBid(String who, double amt) {
        Bid b = new Bid();
        b.who = who;
        b.amt = amt;
        b.time = System.currentTimeMillis();
        feed.add(b);
        while (feed.size() > 20) feed.remove(0);
        if (amt >= startPrice && amt > topBid) {
            topBid = amt;
            topName = who;
        }
    }

    public static boolean isLeader(Bid b) {
        return topName != null && b.who.equals(topName) && b.amt == topBid;
    }

    public static void tick(MinecraftClient c) {
        long now = System.currentTimeMillis();
        if (active) {
            long left = endMillis - now;
            if (testing) {
                double elapsed = (double) (now - startedAt) / (endMillis - startedAt);
                while (testStep < TEST_BIDS.length && elapsed >= TEST_BIDS[testStep][0]) {
                    addBid(TEST_NAMES[testStep], TEST_BIDS[testStep][1]);
                    testStep++;
                }
            }
            if (announce && !testing && !tenSecSent && left <= 10_000 && left > 0) {
                tenSecSent = true;
                say(c, "[Auction] 10 seconds left! Top bid: " + (topName == null ? "none" : StatsData.fmt(topBid) + " (" + topName + ")"));
            }
            if (left <= 0) {
                active = false;
                showEnded = true;
                endedAt = now;
                if (announce && !testing) {
                    say(c, topName == null
                            ? "[Auction] Ended with no bids."
                            : "[Auction] SOLD! " + topName + " wins " + amount + "x " + name(item) + " for " + StatsData.fmt(topBid) + "!");
                }
            }
        } else if (showEnded && now - endedAt > 20_000) {
            showEnded = false;
            testing = false;
        }
    }

    private static void say(MinecraftClient c, String msg) {
        if (c.player != null && c.player.networkHandler != null) {
            c.player.networkHandler.sendChatMessage(msg);
        }
    }
}
