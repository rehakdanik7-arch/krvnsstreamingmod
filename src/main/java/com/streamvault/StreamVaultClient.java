package com.streamvault;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class StreamVaultClient implements ClientModInitializer {
    private static final int GREEN = 0xFF3DDC84, RED = 0xFFFF4D5A, GRAY = 0xFF9A9AB0, WHITE = 0xFFFFFFFF, GOLD = 0xFFFFD25A;
    private boolean middleWasDown, pendingOpen;

    @Override
    public void onInitializeClient() {
        StatsData.load();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudRenderCallback.EVENT.register(this::renderHud);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) StatsData.onMessage(message.getString());
        });
    }

    /** Checked every tick AND every frame so quick taps are not missed. */
    private void poll(MinecraftClient mc) {
        if (mc.getWindow() == null) return;
        boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        if (down && !middleWasDown) pendingOpen = true;
        middleWasDown = down;
    }

    private void tick(MinecraftClient client) {
        poll(client);
        if (pendingOpen) {
            pendingOpen = false;
            if (client.currentScreen == null && client.player != null) client.setScreen(new VaultScreen());
        }
        AuctionState.tick(client);
    }

    private void row(DrawContext ctx, TextRenderer tr, int x, int w, int y, String left, String right, int lc, int rc) {
        ctx.drawTextWithShadow(tr, Text.literal(left), x + 8, y, lc);
        ctx.drawTextWithShadow(tr, Text.literal(right), x + w - 8 - tr.getWidth(right), y, rc);
    }

    private void renderHud(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        poll(mc);
        if (mc.options.hudHidden || mc.player == null) return;

        TextRenderer tr = mc.textRenderer;
        long now = System.currentTimeMillis();
        boolean auc = AuctionState.active || AuctionState.showEnded;
        boolean flash = !auc && StatsData.lastTx != null && now - StatsData.lastTxTime < 5000;
        int feedRows = auc ? Math.min(4, AuctionState.feed.size()) : 0;
        int rows = (StatsData.hud ? 2 : 0) + (flash ? 1 : 0) + (auc ? 2 + feedRows : 0);
        if (rows == 0) return;

        int w = 190, h = 10 + rows * 11 + (auc && StatsData.hud ? 4 : 0);
        int x = ctx.getScaledWindowWidth() / 2 - w / 2, y = 4;
        Fx.rrect(ctx, x, y, w, h, 0xCC0F0F18);
        Fx.flow(ctx, x + 1, y, w - 2, 2);
        int ty = y + 7;

        if (StatsData.hud) {
            row(ctx, tr, x, w, ty, "Balance", StatsData.fmt(StatsData.balance()), GRAY, WHITE);
            ty += 11;
            double p = StatsData.profit();
            int pc = p >= 0 ? GREEN : RED;
            row(ctx, tr, x, w, ty, p >= 0 ? "Profit" : "Down", (p >= 0 ? "+" : "") + StatsData.fmt(p), pc, pc);
            ty += 11;
            if (auc) {
                ctx.fill(x + 8, ty, x + w - 8, ty + 1, 0xFF2A2A44);
                ty += 4;
            }
        }
        if (flash) {
            StatsData.Tx t = StatsData.lastTx;
            String s = (t.in ? "+ " : "- ") + StatsData.fmt(t.amt) + (t.in ? " from " : " to ") + t.who;
            ctx.drawCenteredTextWithShadow(tr, Text.literal(s), x + w / 2, ty, t.in ? GREEN : RED);
            ty += 11;
        }
        if (auc) {
            String what = AuctionState.amount + "x " + AuctionState.name(AuctionState.item);
            String tag = AuctionState.testing ? " (TEST)" : "";
            if (AuctionState.active) {
                long left = AuctionState.remaining();
                row(ctx, tr, x, w, ty, what + tag, AuctionState.time(left), WHITE, left <= 10_000 ? RED : 0xFFFFE066);
            } else {
                row(ctx, tr, x, w, ty, what + tag, "ENDED", WHITE, RED);
            }
            ty += 11;
            if (AuctionState.topName != null) {
                String lead = (AuctionState.active ? "Winning: " : "Winner: ") + AuctionState.topName;
                row(ctx, tr, x, w, ty, lead, StatsData.fmt(AuctionState.topBid), GOLD, GOLD);
            } else if (AuctionState.active) {
                row(ctx, tr, x, w, ty, "No bids yet", "min " + StatsData.fmt(AuctionState.startPrice), GRAY, GRAY);
            } else {
                row(ctx, tr, x, w, ty, "No bids", "", GRAY, GRAY);
            }
            ty += 11;

            int n = AuctionState.feed.size();
            for (int i = 0; i < feedRows; i++) {
                AuctionState.Bid b = AuctionState.feed.get(n - 1 - i);
                long age = now - b.time;
                if (age < 1800) {
                    int alpha = (int) (0x77 * (1 - age / 1800f));
                    Fx.rrect(ctx, x + 3, ty - 2, w - 6, 11, (alpha << 24) | 0x8F7BFF);
                }
                boolean lead = AuctionState.isLeader(b);
                String left = b.who + (lead ? "  LEAD" : "");
                row(ctx, tr, x, w, ty, left, StatsData.fmt(b.amt), lead ? GOLD : GRAY, lead ? GOLD : WHITE);
                ty += 11;
            }
        }
    }
}
