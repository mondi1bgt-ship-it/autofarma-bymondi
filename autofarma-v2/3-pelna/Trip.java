package autofarma;

import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

// odkladanie do ender chesta i powrot na punkt
class Trip {
    enum Step { NONE, EC, BACK }

    private final Autofarma mod;
    Step step = Step.NONE;
    private BlockPos ec;
    private Vec3d ecStand, point, lastPos;
    private int time, wait, slot, stuck, idle, cooldown;

    Trip(Autofarma mod) { this.mod = mod; }

    void setEnderChest(MinecraftClient mc) {
        if (mc.crosshairTarget instanceof BlockHitResult hit
                && mc.world.getBlockEntity(hit.getBlockPos()) instanceof EnderChestBlockEntity) {
            ec = hit.getBlockPos();
            ecStand = mc.player.getPos();
            mod.say(mc, "zapisano ender chest");
        } else {
            mod.say(mc, "popatrz z bliska na ender chest i nacisnij J");
        }
    }

    void setPoint(MinecraftClient mc) {
        point = mc.player.getPos();
        mod.say(mc, "zapisano punkt powrotu");
    }

    void start(MinecraftClient mc) {
        if (ec == null) {
            mod.say(mc, "najpierw ustaw ender chest (J)");
            return;
        }
        mod.say(mc, "ide odlozyc przedmioty");
        go(Step.EC);
    }

    void cancel() {
        step = Step.NONE;
        idle = 0;
    }

    private void go(Step next) {
        step = next;
        time = wait = stuck = 0;
        slot = -1;
        lastPos = null;
    }

    // true = bot jest w drodze i nie ma teraz walczyc
    boolean tick(MinecraftClient mc, boolean busy) {
        ClientPlayerEntity p = mc.player;
        if (cooldown > 0) cooldown--;

        if (step == Step.NONE) {
            idle = busy ? 0 : idle + 1;
            if (cooldown == 0 && ec != null && socks(p) >= mod.limit) {
                cooldown = 20 * 60;
                start(mc);
            } else if (idle > 60 && point != null && distance(p, point) > 3) {
                go(Step.BACK);
            }
            return step != Step.NONE;
        }

        if (step == Step.BACK) {
            if (distance(p, point) <= 0.8) {
                release(mc);
                mod.say(mc, "jestem na punkcie");
                cancel();
            } else {
                walk(mc, point, "wracam na punkt");
            }
            return true;
        }

        // ender chest: wystarczy byc w zasiegu reki
        Vec3d center = Vec3d.ofCenter(ec);
        if (p.getEyePos().distanceTo(center) > 3.5) {
            walk(mc, ecStand, "ide do ender chesta");
            return true;
        }
        release(mc);
        mod.status(mc, "otwieram ender chest");
        float diff = mod.look(p, center);
        if (Math.abs(diff) < 10 && wait++ % 20 == 5) {
            Vec3d out = p.getEyePos().subtract(center);
            Direction side = Direction.getFacing(out.x, out.y, out.z);
            mc.interactionManager.interactBlock(p, Hand.MAIN_HAND,
                    new BlockHitResult(center, side, ec, false));
            p.swingHand(Hand.MAIN_HAND);
        }
        if (++time > 200) fail(mc, "ender chest sie nie otwiera");
        return true;
    }

    boolean screenTick(MinecraftClient mc) {
        if (step != Step.EC || !(mc.currentScreen instanceof HandledScreen<?> screen)
                || !(screen.getScreenHandler() instanceof GenericContainerScreenHandler handler)) return false;
        if (slot < 0) {
            slot = handler.getRows() * 9;  // pierwszy slot gracza
            wait = 10;
        }
        if (wait-- > 0) return true;
        wait = 4;

        while (slot < handler.slots.size()) {
            int i = slot++;
            ItemStack stack = handler.getSlot(i).getStack();
            // jedzenie, miecz, narzedzia i zbroja zostaja
            if (stack.isEmpty() || stack.get(DataComponentTypes.FOOD) != null || stack.isDamageable()) continue;
            mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            return true;
        }
        mc.player.closeHandledScreen();
        mod.say(mc, "odlozone");
        if (point != null) go(Step.BACK);
        else cancel();
        return true;
    }

    private void walk(MinecraftClient mc, Vec3d to, String label) {
        ClientPlayerEntity p = mc.player;
        mod.status(mc, label);
        float diff = mod.look(p, new Vec3d(to.x, p.getEyeY(), to.z));
        mc.options.forwardKey.setPressed(Math.abs(diff) < 35);

        // jesli stoi w miejscu, sprobuj skoczyc
        stuck = lastPos != null && p.getPos().squaredDistanceTo(lastPos) < 0.001 ? stuck + 1 : 0;
        lastPos = p.getPos();
        mc.options.jumpKey.setPressed(p.horizontalCollision || p.isTouchingWater() || stuck > 20);

        if (++time > 20 * 45) fail(mc, "nie moge dojsc, czy po drodze jest sciana?");
    }

    private static double distance(ClientPlayerEntity p, Vec3d to) {
        double dx = to.x - p.getX(), dz = to.z - p.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void release(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
    }

    private void fail(MinecraftClient mc, String why) {
        release(mc);
        mod.say(mc, why);
        cooldown = 20 * 300;
        if (step == Step.EC && point != null) go(Step.BACK);
        else cancel();
    }

    private static int socks(ClientPlayerEntity p) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (s.getName().getString().toLowerCase().contains("skarpe")) n += s.getCount();
        }
        return n;
    }
}
