//#if MC >= 26.3
package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * A debug-only skin for the local player (docs/status/R12-gallery.md): the dev client is offline and draws a default
 * skin, so pictures and videos of the player can't show a real one. With
 * {@code -Dlilliput_unbound.skin=/abs/skin.png} (gradle {@code -Pskin=...}) the local player, in the world, in first
 * person (its arms) and in screens that draw it (the inventory, Gulliver's starter-size picker), wears that 64 x 64
 * (or legacy 64 x 32) PNG, with {@code -Dlilliput_unbound.skinModel=classic|slim} (default classic). Read once, the way
 * vanilla prepares a downloaded skin (legacy layout converted, the base layer opaque). Without the property nothing
 * changes: {@link #skin} answers null and the mixin keeps vanilla's skin.
 */
public final class DebugSkin {
    public static final @Nullable String PATH = System.getProperty("lilliput_unbound.skin");
    public static final boolean ENABLED = PATH != null && !PATH.isBlank();
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(GulliverBlocks.MOD_ID, "debug_skin/local_player");
    private static @Nullable PlayerSkin skin;
    private static boolean tried;

    private DebugSkin() {}

    /** The skin to draw the local player with, or null for vanilla's (not enabled, not readable, or not yet on the render thread). */
    public static @Nullable PlayerSkin skin() {
        if (!ENABLED) return null;
        if (skin != null || tried) return skin;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) return null; // the texture is registered on the client thread, on its first use there
        tried = true;
        try (InputStream in = Files.newInputStream(Path.of(PATH))) {
            NativeImage image = prepare(NativeImage.read(in));
            mc.getTextureManager().register(TEXTURE, new DynamicTexture(TEXTURE::toString, image));
            String model = System.getProperty("lilliput_unbound.skinModel", "classic").trim().toLowerCase(Locale.ROOT);
            PlayerModelType type = model.equals("slim") || model.equals("alex") ? PlayerModelType.SLIM : PlayerModelType.WIDE;
            skin = new PlayerSkin(new ClientAsset.ResourceTexture(TEXTURE, TEXTURE), null, null, type, true);
            GulliverBlocks.LOGGER.info("debug skin: the local player wears {} ({})", PATH, type.getSerializedName());
        } catch (Exception e) {
            GulliverBlocks.LOGGER.error("debug skin: {} not read, the player keeps its own skin", PATH, e);
        }
        return skin;
    }

    /** Vanilla's preparation of a downloaded skin (SkinTextureDownloader.processLegacySkin): 64 x 32 to 64 x 64, base layer opaque. */
    private static NativeImage prepare(NativeImage image) {
        int w = image.getWidth(), h = image.getHeight();
        if (w != 64 || (h != 32 && h != 64)) {
            image.close();
            throw new IllegalStateException("a skin is 64 x 64 or 64 x 32, this one is " + w + " x " + h);
        }
        boolean legacy = h == 32;
        if (legacy) {
            NativeImage full = new NativeImage(64, 64, true);
            full.copyFrom(image);
            image.close();
            image = full;
            image.fillRect(0, 32, 64, 32, 0);
            image.copyRect(4, 16, 16, 32, 4, 4, true, false);
            image.copyRect(8, 16, 16, 32, 4, 4, true, false);
            image.copyRect(0, 20, 24, 32, 4, 12, true, false);
            image.copyRect(4, 20, 16, 32, 4, 12, true, false);
            image.copyRect(8, 20, 8, 32, 4, 12, true, false);
            image.copyRect(12, 20, 16, 32, 4, 12, true, false);
            image.copyRect(44, 16, -8, 32, 4, 4, true, false);
            image.copyRect(48, 16, -8, 32, 4, 4, true, false);
            image.copyRect(40, 20, 0, 32, 4, 12, true, false);
            image.copyRect(44, 20, -8, 32, 4, 12, true, false);
            image.copyRect(48, 20, -16, 32, 4, 12, true, false);
            image.copyRect(52, 20, -8, 32, 4, 12, true, false);
        }
        opaque(image, 0, 0, 32, 16);
        opaque(image, 0, 16, 64, 32);
        opaque(image, 16, 48, 48, 64);
        return image;
    }

    private static void opaque(NativeImage image, int x0, int y0, int x1, int y1) {
        for (int x = x0; x < x1; x++)
            for (int y = y0; y < y1; y++) image.setPixel(x, y, ARGB.opaque(image.getPixel(x, y)));
    }
}
//#endif
