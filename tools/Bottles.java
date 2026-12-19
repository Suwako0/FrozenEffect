import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

// Freezing potion icons derived from the vanilla 16px potion art.
// Layer 0 is multiplied by the effect colour. Layer 1 keeps the frost pure white.
class Bottles {
    static final Map<Integer, Integer> GLASS = Map.of(
            0xff5d8fc2, 0xff265084, // bottle outline
            0xffb3cfec, 0xffa6e3ff, // glass body
            0xffd4e5f7, 0xffecfcff, // highlight
            0xff8badd0, 0xff508ecb, // shaded glass
            0xffd46d49, 0xff858cdb, // cork top
            0xffa94725, 0xff525799, // cork
            0xff973716, 0xff343b74, // cork shade
            0xffccafa5, 0xffbfeeff  // lip
    );
    static final Map<Integer, Integer> LIQUID = Map.of(
            0xff636363, 0xff327aca,
            0xff949494, 0xff419ee9,
            0xff9a9a9a, 0xff44b1ed,
            0xffa6a6a6, 0xff54caf8,
            0xffaaaaaa, 0xff60d4fc,
            0xffc5c5c5, 0xff80f8ff,
            0xffffffff, 0xffdaffff
    );

    static BufferedImage base(String name) throws Exception {
        return ImageIO.read(new File("tools/vanilla/" + name + ".png"));
    }

    static BufferedImage remap(BufferedImage src, Map<Integer, Integer> palette) {
        var out = new BufferedImage(16, 16, 2);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = src.getRGB(x, y);
            out.setRGB(x, y, palette.getOrDefault(c, c));
        }
        return out;
    }

    static void px(Graphics2D g, int color, int... xy) {
        g.setColor(new Color(color, true));
        for (int i = 0; i < xy.length; i += 2) g.fillRect(xy[i], xy[i + 1], 1, 1);
    }

    static BufferedImage preview(BufferedImage glass, BufferedImage liquid) {
        var tinted = new BufferedImage(16, 16, 2);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = liquid.getRGB(x, y);
            int a = (c >>> 24) & 255;
            if (a == 0) { tinted.setRGB(x, y, c); continue; }
            int r = ((c >> 16) & 255) * 0x86 / 255;
            int gr = ((c >> 8) & 255) * 0xE4 / 255;
            int b = (c & 255) * 0xFF / 255;
            tinted.setRGB(x, y, new Color(r, gr, b, a).getRGB());
        }
        var g = tinted.createGraphics();
        g.drawImage(glass, 0, 0, null);
        g.dispose();
        return tinted;
    }

    static BufferedImage bottle(String id, String vanilla) throws Exception {
        var glass = remap(base(vanilla), GLASS);
        var liquid = remap(base("potion_overlay"), LIQUID);
        var g = glass.createGraphics();
        // A four-point crystal with ice-blue tips on the front of the glass.
        px(g, 0xffaff6ff, 9,9, 7,11, 11,11, 9,13);
        px(g, 0xffffffff, 9,10, 8,11, 9,11, 10,11, 9,12);
        switch (vanilla) {
            case "potion" -> {
                px(g, 0xffffffff, 7,2, 8,1, 7,3);
                px(g, 0xff94d7ff, 7,1, 9,5);
            }
            case "splash_potion" -> {
                px(g, 0xffffffff, 10,3, 11,2, 12,1, 13,6);
                px(g, 0xff99e6ff, 11,1, 12,5);
            }
            case "lingering_potion" -> {
                px(g, 0xffffffff, 7,4, 9,4, 8,6);
                px(g, 0xff99e6ff, 6,5, 10,5);
            }
        }
        g.dispose();
        FrostArt.save(glass, "item/" + id);
        FrostArt.save(liquid, "item/" + id + "_liquid");
        return preview(glass, liquid);
    }

    public static void main(String[] args) throws Exception {
        var sheet = new BufferedImage(576, 192, BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        g.setColor(new Color(0xc6c6c6));
        g.fillRect(0, 0, 576, 192);
        int x = 0;
        for (String prefix : new String[]{"", "splash_", "lingering_"}) {
            var icon = bottle(prefix + "forzen", prefix + "potion");
            g.drawImage(icon, x, 0, 192, 192, null);
            x += 192;
        }
        g.dispose();
        ImageIO.write(sheet, "png", new File("build/frozen-potions.png"));
    }
}
