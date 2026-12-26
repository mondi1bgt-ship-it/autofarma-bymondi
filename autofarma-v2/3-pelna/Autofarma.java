package autofarma;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class Autofarma implements ClientModInitializer {
    boolean bot = false, autoSprint = true, autoEat = true, collectDrops = true;
    private boolean eating = false;
    int range = 24, limit = 64;
    private boolean aiming = false;
    private float aimYaw, aimPitch;
    private long lastFrame;
    final Trip trip = new Trip(this);

    @Override
    public void onInitializeClient() {
        KeyBinding botKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.autofarma.bot", GLFW.GLFW_KEY_K, "category.autofarma"));
        KeyBinding sprintKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.autofarma.sprint", GLFW.GLFW_KEY_O, "category.autofarma"));

        KeyBinding ecKey = key("ec", GLFW.GLFW_KEY_J),
                pointKey = key("point", GLFW.GLFW_KEY_B), goKey = key("go", GLFW.GLFW_KEY_L);

        KeyBinding menuKey = key("menu", GLFW.GLFW_KEY_RIGHT_SHIFT);

        WorldRenderEvents.START.register(context -> smooth(MinecraftClient.getInstance()));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (botKey.wasPressed()) {
                toggleBot(mc);
            }
            while (sprintKey.wasPressed()) {
                autoSprint = !autoSprint;
                say(mc, "auto sprint " + (autoSprint ? "WLACZONY" : "WYLACZONY"));
            }
            if (mc.player == null || mc.world == null) return;
            aiming = false;
            while (menuKey.wasPressed()) mc.setScreen(new Menu(this));
            while (ecKey.wasPressed()) trip.setEnderChest(mc);
            while (pointKey.wasPressed()) trip.setPoint(mc);
            while (goKey.wasPressed()) {
                trip.start(mc);
            }
            if (trip.screenTick(mc)) return;
            if (mc.currentScreen != null) return;
            if (bot) tick(mc);
            else if (trip.step != Trip.Step.NONE) trip.tick(mc, true);
            ClientPlayerEntity p = mc.player;
            if (autoSprint && mc.options.forwardKey.isPressed() && p.getHungerManager().getFoodLevel() > 6
                    && !p.isSneaking() && !p.isUsingItem() && !p.horizontalCollision) {
                p.setSprinting(true);
            }
        });
    }

    private void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;

        // jedzenie z paska
        if (autoEat && p.getHungerManager().getFoodLevel() <= 14) {
            for (int i = 0; i < 9; i++) {
                if (p.getInventory().getStack(i).get(DataComponentTypes.FOOD) != null) {
                    p.getInventory().selectedSlot = i;
                    mc.options.forwardKey.setPressed(false);
                    mc.options.useKey.setPressed(true);
                    eating = true;
                    return;
                }
            }
        }
        if (eating) stop(mc);

        if (trip.step != Trip.Step.NONE) {
            trip.tick(mc, true);
            return;
        }

        Entity mob = null, item = null;
        for (Entity e : mc.world.getEntities()) {
            double d = p.distanceTo(e);
            if (e instanceof Monster && e.isAlive() && d <= range && p.canSee(e)
                    && !(e instanceof EndermanEntity) && !(e instanceof ZombifiedPiglinEntity)) {
                if (mob == null || d < p.distanceTo(mob)) mob = e;
            }
            if (collectDrops && e instanceof ItemEntity && e.isAlive() && d < 10 && Math.abs(e.getY() - p.getY()) < 2) {
                if (item == null || d < p.distanceTo(item)) item = e;
            }
        }

        // najpierw drop, chyba ze mob jest w zasiegu ciosu
        boolean fight = mob != null && (item == null || p.distanceTo(mob) <= 3.2);
        Entity target = fight ? mob : item;
        if (trip.tick(mc, target != null)) return;
        if (target == null) {
            stop(mc);
            p.sendMessage(Text.literal("Autofarma: szukam"), true);
            return;
        }
        p.sendMessage(Text.literal("Autofarma: " + (fight ? "bije " : "zbieram ") + target.getName().getString()), true);

        float diff = look(p, target.getBoundingBox().getCenter());

        boolean walk = Math.abs(diff) < 40 && (!fight || p.distanceTo(mob) > 2.8);
        mc.options.forwardKey.setPressed(walk);
        mc.options.jumpKey.setPressed(p.horizontalCollision || p.isTouchingWater());

        if (fight && p.distanceTo(mob) <= 3.0 && Math.abs(diff) < 25
                && p.getAttackCooldownProgress(0.5f) >= 1.0f) {
            mc.interactionManager.attackEntity(p, mob);
            p.swingHand(Hand.MAIN_HAND);
        }
    }

    void toggleBot(MinecraftClient mc) {
        bot = !bot;
        stop(mc);
        trip.cancel();
        say(mc, "bot " + (bot ? "WLACZONY" : "WYLACZONY"));
    }

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.autofarma." + name, code, "category.autofarma"));
    }

    // ustawia cel; sam obrot robi smooth() co klatke
    float look(ClientPlayerEntity p, Vec3d target) {
        Vec3d d = target.subtract(p.getEyePos());
        aimYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f;
        aimPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        aiming = true;
        return MathHelper.wrapDegrees(aimYaw - p.getYaw());
    }

    private void smooth(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrame) / 1_000_000_000f, 0.05f);
        lastFrame = now;
        ClientPlayerEntity p = mc.player;
        if (!aiming || p == null || mc.currentScreen != null) return;
        float part = 1f - (float) Math.exp(-10f * dt);
        float max = 320f * dt;
        p.setYaw(p.getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(aimYaw - p.getYaw()) * part, -max, max));
        p.setPitch(p.getPitch() + MathHelper.clamp((aimPitch - p.getPitch()) * part, -max, max));
        p.setHeadYaw(p.getYaw());
    }

    void status(MinecraftClient mc, String text) {
        mc.player.sendMessage(Text.literal("Autofarma: " + text), true);
    }

    private void stop(MinecraftClient mc) {
        eating = false;
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.useKey.setPressed(false);
    }

    void say(MinecraftClient mc, String text) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("Autofarma: " + text), false);
    }
}
