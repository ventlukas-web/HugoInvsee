package net.hugoinvsee;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class HugoInvSeeClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("hugoinvsee");

    /** Wie weit man einen Spieler anschauen kann (Blöcke). */
    private static final double MAX_DISTANCE = 64.0;
    /** Mindestabstand zwischen zwei Befehlen (Ticks), gegen Spam/Kick. */
    private static final int COOLDOWN_TICKS = 10;

    private static KeyBinding invseeKey;
    private static int cooldown = 0;

    @Override
    public void onInitializeClient() {
        AutoUpdater.checkAsync();

        // Hinweis im Chat, wenn ein Update geladen wurde
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            String v = AutoUpdater.downloadedVersion;
            if (v != null) {
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("[HugoInvSee] Update " + v
                                + " geladen - wird nach dem Neustart aktiv.").formatted(Formatting.AQUA), false);
                    }
                });
            }
        });

        invseeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.hugoinvsee.invsee",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_I,
                KeyBinding.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (cooldown > 0) cooldown--;
            while (invseeKey.wasPressed()) {
                if (cooldown == 0) {
                    runInvsee(client);
                }
            }
        });
    }

    private static void runInvsee(MinecraftClient client) {
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null || client.getNetworkHandler() == null) return;

        AbstractClientPlayerEntity target = findTargetedPlayer(client, self);
        if (target == null) {
            self.sendMessage(Text.literal("Kein Spieler im Blick").formatted(Formatting.RED), true);
            return;
        }

        String name = target.getName().getString();
        client.getNetworkHandler().sendChatCommand("invsee " + name);
        self.sendMessage(Text.literal("/invsee " + name).formatted(Formatting.GREEN), true);
        cooldown = COOLDOWN_TICKS;
    }

    /** Sucht den Spieler, den man mit dem Fadenkreuz anschaut (nicht durch Wände). */
    private static AbstractClientPlayerEntity findTargetedPlayer(MinecraftClient client, ClientPlayerEntity self) {
        Vec3d start = self.getCameraPosVec(1.0f);
        Vec3d end = start.add(self.getRotationVec(1.0f).multiply(MAX_DISTANCE));

        // Wände/Blöcke begrenzen die Sicht
        BlockHitResult blockHit = client.world.raycast(new RaycastContext(
                start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, self));
        double maxSq = blockHit.getType() == HitResult.Type.MISS
                ? MAX_DISTANCE * MAX_DISTANCE
                : start.squaredDistanceTo(blockHit.getPos());

        AbstractClientPlayerEntity best = null;
        double bestSq = maxSq;
        for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
            if (other == self || other.isSpectator()) continue;
            Box box = other.getBoundingBox().expand(other.getTargetingMargin() + 0.1);
            Optional<Vec3d> hit = box.raycast(start, end);
            double distSq;
            if (box.contains(start)) {
                distSq = 0;
            } else if (hit.isPresent()) {
                distSq = start.squaredDistanceTo(hit.get());
            } else {
                continue;
            }
            if (distSq < bestSq) {
                bestSq = distSq;
                best = other;
            }
        }
        return best;
    }
}
