package heldgrimoire;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;

import java.util.List;

@EventBusSubscriber(modid = HeldGrimoire.MODID, value = Dist.CLIENT)
public class GrimoireClient {
    // ---- Tweak these to move or resize the book ----
    private static final float BOOK_X = 0.36F;
    private static final float BOOK_Y = -0.18F;
    private static final float BOOK_Z = -0.72F;
    private static final float BOOK_SCALE = 0.0021F;
    private static final float LEAN_BACK = 20F;
    private static final float PAGE_TILT = 10F;
    private static final float FLIP_MS = 280F;

    // Vanilla book page texture, so resource packs apply too
    private static final ResourceLocation PAGE =
            ResourceLocation.withDefaultNamespace("textures/gui/book.png");
    private static final float U0 = 20 / 256F, U1 = 166 / 256F;
    private static final float V0 = 1 / 256F, V1 = 181 / 256F;
    private static final int W = 146;
    private static final int HALF_H = 90;

    private static final int INK = 0xFF3B2A1A;
    private static final int FADED = 0xFF7A6650;
    private static final int GOOD = 0xFF2E6B2E;
    private static final int BAD = 0xFF9B2C2C;

    private static int lastIndex = -1;
    private static long flipStart = 0;
    private static boolean flipForward = true;

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.isShiftKeyDown() || !isHoldingBook(player)) return;

        double scroll = event.getScrollDeltaY();
        if (scroll == 0) return;
        event.setCanceled(true);

        SpellSelectionManager spells = ClientMagicData.getSpellSelectionManager();
        if (spells == null) return;
        int count = spells.getAllSpells().size();
        if (count < 2) return;

        boolean forward = scroll < 0;
        int current = spells.getSelectionIndex();
        int next = current < 0 ? 0 : Math.floorMod(current + (forward ? 1 : -1), count);
        spells.makeSelection(next);

        lastIndex = next;
        startFlip(player, forward);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (!event.getItemStack().is(HeldGrimoire.GRIMOIRE.get())) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isInvisible()) return;
        event.setCanceled(true);

        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND
                ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1F : -1F;
        float equip = event.getEquipProgress();
        int light = event.getPackedLight();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();

        pose.pushPose();
        renderArm(mc, player, pose, buffers, light, arm, side, equip);
        pose.popPose();

        pose.pushPose();
        pose.translate(side * BOOK_X, BOOK_Y - equip * 1.2F, BOOK_Z);
        pose.mulPose(Axis.XP.rotationDegrees(-LEAN_BACK));
        // From here: x is right, y is down, negative z is toward the player
        pose.mulPose(Axis.XP.rotationDegrees(180F));
        pose.scale(BOOK_SCALE, BOOK_SCALE, BOOK_SCALE);
        renderBook(mc, player, pose, buffers, light);
        pose.popPose();
    }

    private static void renderBook(Minecraft mc, LocalPlayer player, PoseStack pose,
                                   MultiBufferSource buffers, int light) {
        SpellSelectionManager manager = ClientMagicData.getSpellSelectionManager();
        List<SpellSelectionManager.SelectionOption> spells =
                manager == null ? List.of() : manager.getAllSpells();
        int index = manager == null ? -1 : manager.getSelectionIndex();
        if (index < 0 || index >= spells.size()) index = spells.isEmpty() ? -1 : 0;

        // Also turn the page when the spell is changed some other way
        if (index != lastIndex) {
            if (lastIndex >= 0 && index >= 0) startFlip(player, index > lastIndex);
            lastIndex = index;
        }

        SpellData data = index < 0 ? null : spells.get(index).spellData;
        Font font = mc.font;

        // Left page: icon and page number
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-PAGE_TILT));
        quad(buffers, PAGE, pose, -W, -HALF_H, 0, HALF_H, U1, V0, U0, V1, 0F, light);
        if (data != null) {
            quad(buffers, data.getSpell().getSpellIconResource(), pose,
                    -105, -42, -41, 22, 0F, 0F, 1F, 1F, -0.1F, light);
            text(font, Component.literal((index + 1) + " / " + spells.size()),
                    -73, 50, 1F, 110, FADED, pose, buffers, light);
        }
        pose.popPose();

        // Right page: name and details
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(PAGE_TILT));
        quad(buffers, PAGE, pose, 0, -HALF_H, W, HALF_H, U0, V0, U1, V1, 0F, light);
        if (data == null) {
            text(font, Component.translatable("text.heldgrimoire.empty"),
                    73, -20, 1.2F, 110, FADED, pose, buffers, light);
        } else {
            AbstractSpell spell = data.getSpell();
            int cost = spell.getManaCost(data.getLevel());
            text(font, spell.getDisplayName(player),
                    73, -60, 1.9F, 114, INK, pose, buffers, light);
            text(font, Component.translatable("text.heldgrimoire.level", data.getLevel()),
                    73, 8, 1F, 110, INK, pose, buffers, light);
            text(font, Component.translatable("text.heldgrimoire.mana", cost),
                    73, 22, 1F, 110, INK, pose, buffers, light);

            String status;
            int color;
            if (ClientMagicData.getCooldownPercent(spell) > 0F) {
                status = "text.heldgrimoire.cooldown";
                color = FADED;
            } else if (ClientMagicData.getPlayerMana() < cost) {
                status = "text.heldgrimoire.no_mana";
                color = BAD;
            } else {
                status = "text.heldgrimoire.ready";
                color = GOOD;
            }
            text(font, Component.translatable(status),
                    73, 42, 1.2F, 110, color, pose, buffers, light);
        }
        pose.popPose();

        renderTurningPage(pose, buffers, light);
    }

    private static void renderTurningPage(PoseStack pose, MultiBufferSource buffers, int light) {
        float progress = (Util.getMillis() - flipStart) / FLIP_MS;
        if (progress < 0F || progress >= 1F) return;
        if (!flipForward) progress = 1F - progress;
        float angle = Mth.lerp(progress, PAGE_TILT + 2F, 178F - PAGE_TILT);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        VertexConsumer vc = buffers.getBuffer(RenderType.text(PAGE));
        Matrix4f m = pose.last().pose();
        // Front of the sheet
        vertex(vc, m, 0, HALF_H, 0, U0, V1, light);
        vertex(vc, m, W, HALF_H, 0, U1, V1, light);
        vertex(vc, m, W, -HALF_H, 0, U1, V0, light);
        vertex(vc, m, 0, -HALF_H, 0, U0, V0, light);
        // Back of the sheet
        vertex(vc, m, 0, -HALF_H, 0, U0, V0, light);
        vertex(vc, m, W, -HALF_H, 0, U1, V0, light);
        vertex(vc, m, W, HALF_H, 0, U1, V1, light);
        vertex(vc, m, 0, HALF_H, 0, U0, V1, light);
        pose.popPose();
    }

    /** Draws centered, wrapped text. */
    private static void text(Font font, Component text, float centerX, float y, float scale,
                             int maxWidth, int color, PoseStack pose,
                             MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(centerX, y, -0.1F);
        pose.scale(scale, scale, 1F);
        int lineY = 0;
        for (FormattedCharSequence line : font.split(text, (int) (maxWidth / scale))) {
            font.drawInBatch(line, -font.width(line) / 2F, lineY, color, false,
                    pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
            lineY += font.lineHeight + 1;
        }
        pose.popPose();
    }

    private static void quad(MultiBufferSource buffers, ResourceLocation texture, PoseStack pose,
                             float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1, float z, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.text(texture));
        Matrix4f m = pose.last().pose();
        vertex(vc, m, x0, y1, z, u0, v1, light);
        vertex(vc, m, x1, y1, z, u1, v1, light);
        vertex(vc, m, x1, y0, z, u1, v0, light);
        vertex(vc, m, x0, y0, z, u0, v0, light);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                               float u, float v, int light) {
        vc.addVertex(m, x, y, z).setColor(-1).setUv(u, v).setLight(light);
    }

    /** Positions the player's arm behind the book. */
    private static void renderArm(Minecraft mc, LocalPlayer player, PoseStack pose,
                                  MultiBufferSource buffers, int light,
                                  HumanoidArm arm, float side, float equip) {
        pose.translate(side * 0.125F, -0.125F, 0F);
        pose.mulPose(Axis.ZP.rotationDegrees(side * 10F));
        pose.translate(side * 0.64F, -0.6F - equip * 0.6F, -0.72F);
        pose.mulPose(Axis.YP.rotationDegrees(side * 45F));
        pose.translate(-side, 3.6F, 3.5F);
        pose.mulPose(Axis.ZP.rotationDegrees(side * 120F));
        pose.mulPose(Axis.XP.rotationDegrees(200F));
        pose.mulPose(Axis.YP.rotationDegrees(side * -135F));
        pose.translate(side * 5.6F, 0F, 0F);

        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher()
                .<AbstractClientPlayer>getRenderer(player);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, light, player);
        } else {
            renderer.renderLeftHand(pose, buffers, light, player);
        }
    }

    private static void startFlip(LocalPlayer player, boolean forward) {
        flipForward = forward;
        flipStart = Util.getMillis();
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1F);
    }

    private static boolean isHoldingBook(LocalPlayer player) {
        return player.getMainHandItem().is(HeldGrimoire.GRIMOIRE.get())
                || player.getOffhandItem().is(HeldGrimoire.GRIMOIRE.get());
    }
}
