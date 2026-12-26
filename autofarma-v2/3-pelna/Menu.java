package autofarma;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class Menu extends Screen {
    private static final int W = 400, H = 258, SIDE = 112, CARD_W = 272, CARD_H = 42;
    private static final int ACCENT = 0xFF8B5CF6, ACCENT2 = 0xFF22D3EE, BG = 0xF80D0F16,
            PANEL = 0xFF12151F, CARD = 0xFF191D2A, HOVER = 0xFF232839,
            GRAY = 0xFF8A90A6, WHITE = 0xFFFFFFFF, OFF = 0xFF343A4F;
    private static final String[] TABS = {"Walka", "Gracz", "Ender chest", "Powrót"};
    private static final Item[] ICONS = {Items.DIAMOND_SWORD, Items.GOLDEN_APPLE, Items.ENDER_CHEST, Items.COMPASS};
    private static int tab = 0;

    private final Autofarma mod;
    private final Map<String, Float> anim = new HashMap<>();
    private final long opened = Util.getMeasuringTimeMs();
    private long last = opened;
    private float step;

    private record Card(String name, String info, Item icon, Boolean on, Runnable click,
                        String value, Runnable minus, Runnable plus) {
        Card(String name, String info, Item icon, Boolean on, Runnable click) {
            this(name, info, icon, on, click, null, null, null);
        }
    }

    Menu(Autofarma mod) {
        super(Text.literal("Autofarma"));
        this.mod = mod;
    }

    private List<Card> cards() {
        return switch (tab) {
            case 0 -> List.of(
                    new Card("Bot", "Chodzi i bije moby  [K]", Items.NETHERITE_SWORD, mod.bot,
                            () -> mod.toggleBot(client)),
                    new Card("Zbieranie dropu", "Podnosi przedmioty z ziemi", Items.HOPPER, mod.collectDrops,
                            () -> mod.collectDrops = !mod.collectDrops),
                    new Card("Zasięg", "Kratki do moba", Items.SPYGLASS, null, () -> {},
                            String.valueOf(mod.range),
                            () -> mod.range = Math.max(4, mod.range - 4),
                            () -> mod.range = Math.min(64, mod.range + 4)));
            case 1 -> List.of(
                    new Card("Auto sprint", "Biega, gdy idziesz  [O]", Items.FEATHER, mod.autoSprint,
                            () -> mod.autoSprint = !mod.autoSprint),
                    new Card("Auto jedzenie", "Je z paska, gdy głodny", Items.COOKED_BEEF, mod.autoEat,
                            () -> mod.autoEat = !mod.autoEat));
            case 2 -> List.of(
                    new Card("Limit skarpet", "Potem odkłada sam", Items.CHEST, null, () -> {},
                            String.valueOf(mod.limit),
                            () -> mod.limit = Math.max(8, mod.limit - 8),
                            () -> mod.limit = Math.min(640, mod.limit + 8)),
                    new Card("Odłóż teraz", "Najpierw zapisz skrzynię [J]", Items.ENDER_CHEST, null, () -> {
                        mod.trip.start(client);
                        close();
                    }));
            default -> List.of(
                    new Card("Ustaw punkt", "Tu, gdzie stoisz  [B]", Items.RECOVERY_COMPASS, null,
                            () -> mod.trip.setPoint(client)));
        };
    }

    // ---------- uklad i animacje ----------
    private float scale() { return Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / H)); }
    private double localX(double x) { return (x - width / 2.0) / scale() + W / 2.0; }
    private double localY(double y) { return (y - height / 2.0) / scale() + H / 2.0; }
    private static int cardY(int i) { return 58 + i * (CARD_H + 8); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private float ease(String key, boolean on) {
        float target = on ? 1f : 0f;
        float value = anim.getOrDefault(key, target);
        value += (target - value) * step;
        anim.put(key, value);
        return value;
    }

    private static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int x = (a >>> shift) & 255, y = (b >>> shift) & 255;
            result |= Math.round(x + (y - x) * t) << shift;
        }
        return result;
    }

    // prostokat z zaokraglonymi rogami
    private static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int cut = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            c.fill(x + cut, y + i, x + w - cut, y + i + 1, color);
            c.fill(x + cut, y + h - i - 1, x + w - cut, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    // ---------- rysowanie ----------
    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta);
        long now = Util.getMeasuringTimeMs();
        step = 1f - (float) Math.exp(-(now - last) / 60f);
        last = now;
        float open = Math.min(1f, (now - opened) / 180f);
        float pop = scale() * (0.92f + 0.08f * (1 - (1 - open) * (1 - open)));
        double mx = localX(mouseX), my = localY(mouseY);

        c.getMatrices().push();
        c.getMatrices().translate(width / 2f, height / 2f, 0f);
        c.getMatrices().scale(pop, pop, 1f);
        c.getMatrices().translate(-W / 2f, -H / 2f, 0f);

        round(c, -3, -3, W + 6, H + 6, 11, 0x338B5CF6);
        round(c, -1, -1, W + 2, H + 2, 9, 0x888B5CF6);
        round(c, 0, 0, W, H, 8, BG);
        round(c, 6, 6, SIDE - 8, H - 12, 6, PANEL);

        round(c, 14, 14, 22, 22, 5, ACCENT);
        c.drawItem(new ItemStack(Items.NETHERITE_HOE), 17, 17);
        c.drawTextWithShadow(textRenderer, Text.literal("Autofarma").formatted(Formatting.BOLD), 42, 17, WHITE);
        c.drawTextWithShadow(textRenderer, "by mondi", 42, 28, GRAY);

        for (int i = 0; i < TABS.length; i++) {
            int y = 50 + i * 28;
            float t = ease("tab" + i, i == tab);
            float h = ease("hov" + i, inside(mx, my, 12, y, SIDE - 20, 24));
            round(c, 12, y, SIDE - 20, 24, 5, mix(mix(PANEL, CARD, h), HOVER, t));
            if (t > 0.05f) round(c, 12, y + 12 - (int) (7 * t), 3, (int) (14 * t), 1, ACCENT2);
            c.drawItem(new ItemStack(ICONS[i]), 19, y + 4);
            c.drawTextWithShadow(textRenderer, TABS[i], 39, y + 8, mix(GRAY, WHITE, t));
        }

        c.fillGradient(SIDE + 6, 6, W - 6, 48, 0x558B5CF6, 0x008B5CF6);
        c.drawTextWithShadow(textRenderer, Text.literal(TABS[tab]).formatted(Formatting.BOLD), SIDE + 14, 18, WHITE);
        c.drawTextWithShadow(textRenderer, "Kliknij kafelek, aby użyć", SIDE + 14, 32, GRAY);

        List<Card> cards = cards();
        for (int i = 0; i < cards.size(); i++) {
            Card card = cards.get(i);
            int x = SIDE + 8, y = cardY(i);
            float h = ease("c" + card.name(), inside(mx, my, x, y, CARD_W, CARD_H));
            float on = ease("s" + card.name(), Boolean.TRUE.equals(card.on()));
            round(c, x - 1, y - 1, CARD_W + 2, CARD_H + 2, 7, mix(0x00000000, 0x998B5CF6, h));
            round(c, x, y, CARD_W, CARD_H, 6, mix(CARD, HOVER, h));
            round(c, x + 8, y + 9, 24, 24, 5, mix(OFF, ACCENT, on));
            c.drawItem(new ItemStack(card.icon()), x + 12, y + 13);
            c.drawTextWithShadow(textRenderer, card.name(), x + 40, y + 11, WHITE);
            c.drawTextWithShadow(textRenderer, card.info(), x + 40, y + 24, GRAY);
            if (card.value() != null) {
                round(c, x + CARD_W - 84, y + 12, 18, 18, 5, inside(mx, my, x + CARD_W - 84, y + 12, 18, 18) ? ACCENT : OFF);
                round(c, x + CARD_W - 26, y + 12, 18, 18, 5, inside(mx, my, x + CARD_W - 26, y + 12, 18, 18) ? ACCENT : OFF);
                c.drawCenteredTextWithShadow(textRenderer, "-", x + CARD_W - 75, y + 17, WHITE);
                c.drawCenteredTextWithShadow(textRenderer, "+", x + CARD_W - 17, y + 17, WHITE);
                c.drawCenteredTextWithShadow(textRenderer, card.value(), x + CARD_W - 46, y + 17, WHITE);
            } else if (card.on() != null) {
                int sx = x + CARD_W - 40;
                round(c, sx, y + 13, 30, 16, 8, mix(OFF, ACCENT, on));
                round(c, sx + 2 + Math.round(14 * on), y + 15, 12, 12, 6, WHITE);
            } else {
                round(c, x + CARD_W - 48, y + 12, 38, 18, 6, mix(ACCENT, ACCENT2, h));
                c.drawCenteredTextWithShadow(textRenderer, "OK", x + CARD_W - 29, y + 17, WHITE);
            }
        }

        // pasek stanu
        round(c, SIDE + 8, H - 40, CARD_W, 32, 6, PANEL);
        float running = ease("run", mod.bot);
        round(c, SIDE + 18, H - 28, 8, 8, 4, mix(0xFFF87171, 0xFF4ADE80, running));
        c.drawTextWithShadow(textRenderer, mod.bot ? "Bot działa" : "Bot wyłączony", SIDE + 32, H - 28, WHITE);
        if (client.player != null) {
            int food = client.player.getHungerManager().getFoodLevel();
            c.drawItem(new ItemStack(Items.COOKED_BEEF), W - 112, H - 32);
            round(c, W - 92, H - 27, 70, 6, 3, OFF);
            if (food > 0) round(c, W - 92, H - 27, Math.max(6, food * 70 / 20), 6, 3, ACCENT2);
        }
        c.getMatrices().pop();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        double mx = localX(mouseX), my = localY(mouseY);
        for (int i = 0; i < TABS.length; i++) {
            if (inside(mx, my, 12, 50 + i * 28, SIDE - 20, 24)) {
                tab = i;
                return true;
            }
        }
        List<Card> cards = cards();
        for (int i = 0; i < cards.size(); i++) {
            if (inside(mx, my, SIDE + 8, cardY(i), CARD_W, CARD_H)) {
                Card card = cards.get(i);
                if (card.value() == null) card.click().run();
                else if (inside(mx, my, SIDE + 8 + CARD_W - 84, cardY(i) + 12, 18, 18)) card.minus().run();
                else if (inside(mx, my, SIDE + 8 + CARD_W - 26, cardY(i) + 12, 18, 18)) card.plus().run();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldPause() { return false; }
}
