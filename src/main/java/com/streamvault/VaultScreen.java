package com.streamvault;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** StreamVault main menu: Auction tab + Balance tab, drawn in a dark neon style. */
public class VaultScreen extends Screen {
    private static final int COLS = 8, ROWS = 5, CELL = 19, PER = COLS * ROWS;
    private static final int GREEN = 0xFF3DDC84, RED = 0xFFFF4D5A, GRAY = 0xFF9A9AB0, WHITE = 0xFFFFFFFF, ACCENT = 0xFF8F7BFF;
    private static List<Item> ALL;
    private static int tab = 0;

    private record Btn(int x, int y, int w, int h, Supplier<String> label, int style, BooleanSupplier on) { }

    private final List<Btn> btns = new ArrayList<>();
    private final List<int[]> boxes = new ArrayList<>();
    private List<Item> filtered = List.of();
    private int page, px, py, pw, ph, x0, x1;
    private TextFieldWidget search, priceField, setField, amtField;
    private String status = "";
    private boolean resetArmed;

    public VaultScreen() {
        super(Text.literal("Krvns Streaming Mod"));
    }

    // ---------- data ----------
    private static List<Item> allItems() {
        if (ALL == null) {
            ALL = Registries.ITEM.stream()
                    .filter(i -> i != Items.AIR)
                    .sorted(Comparator.comparing(i -> Registries.ITEM.getId(i).getPath()))
                    .toList();
        }
        return ALL;
    }

    private void applyFilter() {
        String q = search == null ? "" : search.getText().toLowerCase().trim().replace(' ', '_');
        filtered = allItems().stream()
                .filter(i -> q.isEmpty() || Registries.ITEM.getId(i).getPath().contains(q))
                .toList();
        page = Math.min(page, maxPage());
    }

    private int maxPage() {
        return Math.max(0, (filtered.size() - 1) / PER);
    }

    // ---------- widgets ----------
    private void btn(int x, int y, int w, int h, Supplier<String> label, int style, BooleanSupplier on, Runnable action) {
        ButtonWidget b = ButtonWidget.builder(Text.empty(), ignored -> action.run()).dimensions(x, y, w, h).build();
        b.setAlpha(0f);
        addDrawableChild(b);
        btns.add(new Btn(x, y, w, h, label, style, on));
    }

    private TextFieldWidget field(int x, int y, int w, int h, String hint) {
        boxes.add(new int[]{x, y, w, h});
        TextFieldWidget f = new TextFieldWidget(textRenderer, x + 5, y + (h - 8) / 2, w - 10, 10, Text.literal(hint));
        f.setDrawsBackground(false);
        f.setPlaceholder(Text.literal(hint));
        addDrawableChild(f);
        return f;
    }

    private void rebuild() {
        clearChildren();
        init();
    }

    @Override
    protected void init() {
        btns.clear();
        boxes.clear();
        pw = Math.min(width - 12, 460);
        ph = Math.min(height - 12, 222);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        x0 = px + 90;
        x1 = x0 + 168;

        btn(px + 7, py + 34, 68, 18, () -> "Auction", 4, () -> tab == 0, () -> { tab = 0; status = ""; rebuild(); });
        btn(px + 7, py + 56, 68, 18, () -> "Balance", 4, () -> tab == 1, () -> { tab = 1; status = ""; rebuild(); });
        btn(px + 7, py + ph - 25, 68, 18, () -> "Close", 2, null, this::close);

        if (tab == 0) initAuction(); else initBalance();
    }

    private void initAuction() {
        search = field(x0, py + 32, 152, 14, "Search items...");
        search.setChangedListener(s -> { page = 0; applyFilter(); });
        applyFilter();

        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int idx = r * COLS + c;
                ButtonWidget cell = ButtonWidget.builder(Text.empty(), ignored -> pick(idx))
                        .dimensions(x0 + c * CELL, py + 50 + r * CELL, CELL - 1, CELL - 1).build();
                cell.setAlpha(0f);
                addDrawableChild(cell);
            }
        }
        btn(x0, py + 148, 44, 16, () -> "<", 0, null, () -> page = Math.max(0, page - 1));
        btn(x0 + 108, py + 148, 44, 16, () -> ">", 0, null, () -> page = Math.min(maxPage(), page + 1));

        btn(x1, py + 50, 18, 16, () -> "-", 0, null, () -> AuctionState.selAmount = Math.max(1, AuctionState.selAmount - 1));
        btn(x1 + 152, py + 50, 18, 16, () -> "+", 0, null,
                () -> AuctionState.selAmount = Math.min(AuctionState.selItem.getMaxCount(), AuctionState.selAmount + 1));

        String[] tl = {"-1m", "-10s", "+10s", "+1m"};
        int[] td = {-60, -10, 10, 60};
        for (int i = 0; i < 4; i++) {
            int d = td[i];
            String lab = tl[i];
            btn(x1 + i * 43, py + 84, 40, 16, () -> lab, 0, null,
                    () -> AuctionState.selSeconds = Math.max(10, AuctionState.selSeconds + d));
        }

        priceField = field(x1, py + 120, 170, 14, "Min bid, e.g. 25k");
        priceField.setText(AuctionState.selPriceText);
        priceField.setChangedListener(s -> AuctionState.selPriceText = s);

        btn(x1, py + 140, 170, 16, () -> "Chat announce: " + (AuctionState.announce ? "ON" : "OFF"), 3,
                () -> AuctionState.announce, () -> AuctionState.announce = !AuctionState.announce);
        btn(x1, py + 159, 170, 16, () -> "Payments count as bids: " + (AuctionState.countPayments ? "ON" : "OFF"), 3,
                () -> AuctionState.countPayments, () -> AuctionState.countPayments = !AuctionState.countPayments);

        btn(x1, py + 180, 84, 18, () -> "START", 1, null, this::startAuction);
        btn(x1 + 86, py + 180, 84, 18, () -> "STOP", 2, null, () -> {
            AuctionState.stop();
            status = "Auction stopped.";
        });
        btn(x1, py + 200, 170, 16, () -> "TEST BIDS (fake, no money)", 0, null, this::startTest);
    }

    private void initBalance() {
        setField = field(x0, py + 112, 112, 14, "Real balance, e.g. 1.5m");
        btn(x0 + 116, py + 112, 36, 14, () -> "Set", 1, null, () -> {
            double v = StatsData.parse(setField.getText());
            if (v < 0) { status = "Try 5000, 25k or 1.5m."; return; }
            StatsData.start = v - StatsData.profit();
            StatsData.save();
            setField.setText("");
            status = "Balance set.";
        });

        amtField = field(x0, py + 134, 152, 14, "Manual amount (if chat is missed)");
        btn(x0, py + 152, 74, 16, () -> "+ Received", 3, () -> true, () -> manual(true));
        btn(x0 + 78, py + 152, 74, 16, () -> "- Paid out", 2, null, () -> manual(false));

        btn(x0, py + 172, 74, 16, () -> "Undo last", 0, null, () -> {
            status = StatsData.undoLast() ? "Last entry undone." : "Nothing to undo.";
        });
        btn(x0 + 78, py + 172, 74, 16, () -> resetArmed ? "Sure?" : "Reset run", 2, null, () -> {
            if (!resetArmed) { resetArmed = true; return; }
            StatsData.reset();
            resetArmed = false;
            status = "Run reset.";
        });

        btn(x1, py + 172, 170, 16, () -> "HUD: " + (StatsData.hud ? "ON" : "OFF"), 3,
                () -> StatsData.hud, () -> { StatsData.hud = !StatsData.hud; StatsData.save(); });
    }

    private void manual(boolean in) {
        double v = StatsData.parse(amtField.getText());
        if (v <= 0) { status = "Enter an amount like 5000 or 25k."; return; }
        StatsData.record(in, "manual", v);
        amtField.setText("");
        status = "";
    }

    private void pick(int idx) {
        int i = page * PER + idx;
        if (i < filtered.size()) {
            AuctionState.selItem = filtered.get(i);
            AuctionState.selAmount = Math.min(AuctionState.selAmount, AuctionState.selItem.getMaxCount());
        }
    }

    private void startAuction() {
        if (AuctionState.active) { status = "Auction already running. Press STOP first."; return; }
        double price = StatsData.parse(AuctionState.selPriceText);
        if (price < 0) { status = "Bad min bid. Try 5000, 25k or 1.5m."; return; }
        AuctionState.start(client, price);
        close();
    }

    private void startTest() {
        if (AuctionState.active) { status = "Auction already running. Press STOP first."; return; }
        double price = StatsData.parse(AuctionState.selPriceText);
        if (price < 0) { status = "Bad min bid. Try 5000, 25k or 1.5m."; return; }
        AuctionState.startTest(client, price);
        close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---------- drawing ----------
    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xA0000000);
        Fx.rrect(ctx, px - 1, py - 1, pw + 2, ph + 2, 0xFF2A2A44);
        Fx.rrect(ctx, px, py, pw, ph, 0xFF0F0F18);
        Fx.rrect(ctx, px, py, pw, 24, 0xFF14141F);
        Fx.flow(ctx, px + 1, py + 23, pw - 2, 2);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Krvns Streaming Mod"), px + 10, py + 8, WHITE);
        ctx.drawTextWithShadow(textRenderer, Text.literal("v1.0"), px + 10 + textRenderer.getWidth("Krvns Streaming Mod") + 6, py + 8, GRAY);
        Fx.rrect(ctx, px + 3, py + 28, 79, ph - 31, 0xFF121220);
        Fx.rrect(ctx, px + 86, py + 28, pw - 89, ph - 31, 0xFF131322);
        for (int[] b : boxes) {
            Fx.rrect(ctx, b[0], b[1], b[2], b[3], 0xFF1C1C2E);
            ctx.fill(b[0] + 1, b[1] + b[3] - 1, b[0] + b[2] - 1, b[1] + b[3], 0xFF6A4CF0);
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        if (tab == 0) paintAuction(ctx, mouseX, mouseY); else paintBalance(ctx);
        paintButtons(ctx, mouseX, mouseY);
        if (!status.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, Text.literal(status), x0, py + ph - 14, 0xFFFFC857);
        }
    }

    private void paintButtons(DrawContext ctx, int mx, int my) {
        for (Btn b : btns) {
            boolean hov = mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h;
            boolean on = b.on != null && b.on.getAsBoolean();
            int bg, txt = WHITE;
            switch (b.style) {
                case 1 -> bg = hov ? 0xFF7C60FF : 0xFF6A4CF0;
                case 2 -> { bg = hov ? 0xFF5E2631 : 0xFF45222B; txt = 0xFFFF8A95; }
                case 3 -> bg = on ? (hov ? 0xFF2FBF7A : 0xFF27A468) : (hov ? 0xFF34344A : 0xFF2A2A3C);
                case 4 -> bg = on ? 0xFF25234A : (hov ? 0xFF1E1E34 : 0xFF121220);
                default -> bg = hov ? 0xFF34344A : 0xFF2A2A3C;
            }
            Fx.rrect(ctx, b.x, b.y, b.w, b.h, bg);
            String label = b.label.get();
            if (b.style == 4) {
                if (on) ctx.fill(b.x, b.y + 2, b.x + 2, b.y + b.h - 2, ACCENT);
                ctx.drawTextWithShadow(textRenderer, Text.literal(label), b.x + 9, b.y + (b.h - 8) / 2, on ? WHITE : GRAY);
            } else {
                ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(label), b.x + b.w / 2, b.y + (b.h - 8) / 2 + 1, txt);
            }
        }
    }

    private void paintAuction(DrawContext ctx, int mx, int my) {
        String hover = "";
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int x = x0 + c * CELL, y = py + 50 + r * CELL;
                int i = page * PER + r * COLS + c;
                boolean hov = mx >= x && mx < x + CELL - 1 && my >= y && my < y + CELL - 1;
                Fx.rrect(ctx, x, y, CELL - 1, CELL - 1, hov ? 0xFF34344A : 0xFF1C1C2E);
                if (i >= filtered.size()) continue;
                Item it = filtered.get(i);
                ctx.drawItem(new ItemStack(it), x + 1, y + 1);
                if (it == AuctionState.selItem) {
                    ctx.fill(x, y, x + CELL - 1, y + 1, ACCENT);
                    ctx.fill(x, y + CELL - 2, x + CELL - 1, y + CELL - 1, ACCENT);
                    ctx.fill(x, y, x + 1, y + CELL - 1, ACCENT);
                    ctx.fill(x + CELL - 2, y, x + CELL - 1, y + CELL - 1, ACCENT);
                }
                if (hov) hover = AuctionState.name(it);
            }
        }
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal((page + 1) + " / " + (maxPage() + 1)), x0 + 76, py + 152, GRAY);
        if (!hover.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, Text.literal(hover), x0, py + 170, GRAY);
        }

        ctx.drawItem(new ItemStack(AuctionState.selItem), x1, py + 30);
        ctx.drawTextWithShadow(textRenderer, Text.literal(AuctionState.name(AuctionState.selItem)), x1 + 20, py + 34, WHITE);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Amount: " + AuctionState.selAmount), x1 + 85, py + 54, WHITE);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Timer: " + AuctionState.time(AuctionState.selSeconds * 1000L)), x1 + 85, py + 72, 0xFFFFE066);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Min bid (5000 / 25k / 1.5m)"), x1, py + 108, GRAY);
        if (AuctionState.active) {
            ctx.drawTextWithShadow(textRenderer, Text.literal("LIVE " + AuctionState.time(AuctionState.remaining())), x0, py + 186, GREEN);
        }
    }

    private void paintBalance(DrawContext ctx) {
        int right = x0 + 152;
        line(ctx, py + 34, "Start balance", StatsData.fmt(StatsData.start), GRAY, WHITE, right);
        line(ctx, py + 46, "+ Received", StatsData.fmt(StatsData.received), GREEN, GREEN, right);
        line(ctx, py + 58, "- Paid out", StatsData.fmt(StatsData.paidOut), RED, RED, right);
        ctx.fill(x0, py + 70, right, py + 71, 0xFF2A2A44);
        line(ctx, py + 75, "= Balance", StatsData.fmt(StatsData.balance()), WHITE, WHITE, right);
        double p = StatsData.profit();
        int pc = p >= 0 ? GREEN : RED;
        line(ctx, py + 88, p >= 0 ? "PROFIT" : "DOWN", (p >= 0 ? "+" : "") + StatsData.fmt(p), pc, pc, right);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Set to your real balance:"), x0, py + 101, GRAY);

        ctx.drawTextWithShadow(textRenderer, Text.literal("Recent payments"), x1, py + 34, GRAY);
        int n = StatsData.history.size();
        for (int i = 0; i < Math.min(7, n); i++) {
            StatsData.Tx t = StatsData.history.get(n - 1 - i);
            String s = (t.in ? "+ " : "- ") + StatsData.fmt(t.amt) + "  " + t.who;
            ctx.drawTextWithShadow(textRenderer, Text.literal(s), x1, py + 46 + i * 11, t.in ? GREEN : RED);
        }
        if (n == 0) {
            ctx.drawTextWithShadow(textRenderer, Text.literal("Waiting for payments..."), x1, py + 46, GRAY);
        }
        if (!StatsData.unmatched.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, Text.literal("Didn't understand:"), x1, py + 128, 0xFFFFC857);
            String u = StatsData.unmatched;
            ctx.drawTextWithShadow(textRenderer, Text.literal(u.substring(0, Math.min(34, u.length()))), x1, py + 139, GRAY);
            if (u.length() > 34) {
                ctx.drawTextWithShadow(textRenderer, Text.literal(u.substring(34, Math.min(68, u.length()))), x1, py + 150, GRAY);
            }
        }
    }

    private void line(DrawContext ctx, int y, String l, String r, int lc, int rc, int right) {
        ctx.drawTextWithShadow(textRenderer, Text.literal(l), x0, y, lc);
        ctx.drawTextWithShadow(textRenderer, Text.literal(r), right - textRenderer.getWidth(r), y, rc);
    }
}
