package pl.tracker;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class TrackerClient implements ClientModInitializer {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static String targetName = null;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            dispatcher.register(literal("namierz")
                    .then(argument("nick", StringArgumentType.word())
                            .suggests((ctx, builder) -> {
                                ctx.getSource().getPlayerNames().forEach(builder::suggest);
                                return builder.buildFuture();
                            })
                            .executes(ctx -> {
                                targetName = StringArgumentType.getString(ctx, "nick");
                                ctx.getSource().sendFeedback(Text.literal("Namierzam: " + targetName));
                                return 1;
                            })));
            dispatcher.register(literal("namierzstop").executes(ctx -> {
                targetName = null;
                ctx.getSource().sendFeedback(Text.literal("Namierzanie wyłączone"));
                return 1;
            }));
        });

        HudRenderCallback.EVENT.register((context, tickCounter) -> renderHud(context));
        WorldRenderEvents.AFTER_ENTITIES.register(TrackerClient::renderLabel);
    }

    private static PlayerEntity findTarget(MinecraftClient client) {
        if (targetName == null || client.world == null) return null;
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player != client.player && player.getGameProfile().getName().equalsIgnoreCase(targetName)) {
                return player;
            }
        }
        return null;
    }

    // Napis na ekranie: odległość, kierunek i kordy
    private static void renderHud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (targetName == null || client.player == null || client.options.hudHidden) return;

        PlayerEntity target = findTarget(client);
        String line;
        if (target == null) {
            line = targetName + ": poza zasięgiem";
        } else {
            double dx = target.getX() - client.player.getX();
            double dz = target.getZ() - client.player.getZ();
            float angle = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = MathHelper.wrapDegrees(angle - client.player.getYaw());
            String arrow = ARROWS[Math.floorMod(Math.round(diff / 45f), 8)];
            line = String.format("%s %s  %.0f m  (X %d, Y %d, Z %d)",
                    arrow, targetName, client.player.distanceTo(target),
                    target.getBlockX(), target.getBlockY(), target.getBlockZ());
        }
        int x = (context.getScaledWindowWidth() - client.textRenderer.getWidth(line)) / 2;
        context.drawTextWithShadow(client.textRenderer, line, x, 10, 0xFFFFFF55);
    }

    // Napis nad głową namierzanego gracza
    private static void renderLabel(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity target = findTarget(client);
        MatrixStack matrices = context.matrixStack();
        if (target == null || client.player == null || matrices == null || context.consumers() == null) return;

        float delta = context.tickCounter().getTickDelta(false);
        Vec3d pos = target.getLerpedPos(delta)
                .add(0, target.getHeight() + 0.9, 0)
                .subtract(context.camera().getPos());
        Text text = Text.literal(String.format("%.0f m", client.player.distanceTo(target)));

        matrices.push();
        matrices.translate(pos.x, pos.y, pos.z);
        matrices.multiply(context.camera().getRotation());
        matrices.scale(0.025f, -0.025f, 0.025f);
        client.textRenderer.draw(text, -client.textRenderer.getWidth(text) / 2f, 0, 0xFFFFFF55, false,
                matrices.peek().getPositionMatrix(), context.consumers(),
                TextRenderer.TextLayerType.SEE_THROUGH, 0x60000000,
                LightmapTextureManager.MAX_LIGHT_COORDINATE);
        matrices.pop();
    }
}
