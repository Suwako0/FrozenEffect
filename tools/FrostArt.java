import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Random;
import javax.imageio.ImageIO;

class FrostArt {
    static void save(BufferedImage im, String path) throws Exception {
        File f = new File("src/main/resources/assets/forzeneffect/textures/"+path+".png");
        f.getParentFile().mkdirs();
        ImageIO.write(im,"png",f);
    }
    static void flake(Graphics2D g,int x,int y,int r,int alpha) {
        var old=g.getTransform();
        g.translate(x,y);
        g.setColor(new Color(215,252,255,alpha));
        g.setStroke(new BasicStroke(Math.max(1,r/10f),1,1));
        for(int i=0;i<6;i++){
            g.drawLine(0,0,0,r);
            for(int s:new int[]{1,-1}){
                g.drawLine(0,r*3/5,s*r/4,r*4/5);
                g.drawLine(0,r/4,s*r/6,r*2/5);
            }
            g.rotate(Math.PI/3);
        }
        g.setTransform(old);
    }
    // Dots are transparent. Keep the same pixel grid for world and particle sprites.
    static BufferedImage sprite(int[] palette, String... rows) {
        var image = new BufferedImage(rows[0].length(), rows.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++) {
            if (rows[y].length() != image.getWidth()) throw new IllegalArgumentException(rows[y]);
            for (int x = 0; x < image.getWidth(); x++) {
                char pixel = rows[y].charAt(x);
                if (pixel != '.') image.setRGB(x, y, palette[pixel - '0']);
            }
        }
        return image;
    }

    static BufferedImage ice() {
        return sprite(new int[]{0x768bc4ff, 0x8981b5ef, 0xaaafe3ff, 0xc9d4f6ff, 0xe8f7ffff},
                "3322233332233322",
                "3211000000223123",
                "2100000002331003",
                "2100000024310002",
                "3000000243100012",
                "2000002310001012",
                "2000002100000123",
                "2000210000001223",
                "3102310000013202",
                "3023100000021003",
                "2231000000000013",
                "2310000100000012",
                "3100000000001233",
                "3000000000112322",
                "2111000112233323",
                "2322223333322232");
    }

    // Uneven ledges with extra frost in the corners. Sample whole pixels only.
    static int[] edge(int length, int base, Random random) {
        int[] depth = new int[length];
        for (int x = 0; x < length;) {
            int run = 2 + random.nextInt(5);
            int peak = random.nextInt(5);
            for (int i = 0; i < run && x < length; i++, x++) {
                int corner = Math.max(0, 29 - Math.min(x, length - 1 - x));
                depth[x] = base + corner * corner / 52 + Math.max(0, peak - i);
            }
        }
        return depth;
    }

    static BufferedImage rime(BufferedImage snow) {
        int w = 192, h = 108;
        var im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random random = new Random(111);
        int[] top = edge(w, 7, random), bottom = edge(w, 4, random);
        int[] left = edge(h, 9, random), right = edge(h, 9, random);
        int[] frost = {0x32a9ddff, 0x5599d3ff, 0x7596ccf9, 0x929fd8ff,
                       0xb0b1e2ff, 0xc2d5f6ff, 0xe2edffff};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int depth = Math.max(Math.max(top[x]-y, bottom[x]-(h-1-y)),
                                 Math.max(left[y]-x, right[y]-(w-1-x)));
            if (depth < 0) continue;
            int shade = depth / 2;
            if ((x+y) % 23 < 2 && (x/7+y/5) % 3 != 0) shade += 2;
            if (random.nextInt(12) == 0) shade++;
            im.setRGB(x, y, frost[Math.min(shade, frost.length-1)]);
        }
        var g = im.createGraphics();
        // Large crystals alternate with small glints and isolated frost pixels.
        for (int side = 0; side < 4; side++) {
            int[] border = switch (side) {
                case 0 -> top;
                case 1 -> bottom;
                case 2 -> left;
                default -> right;
            };
            for (int i = 8; i < border.length - 6; i += 4 + random.nextInt(5)) {
                int d = border[i] + random.nextInt(6) - 2;
                int x = side < 2 ? i : side == 2 ? d : w-1-d;
                int y = side >= 2 ? i : side == 0 ? d : h-1-d;
                g.setColor(new Color(222, 248, 255, 120 + random.nextInt(100)));
                if (random.nextBoolean()) {
                    g.fillRect(x-1, y, 3, 1);
                    g.fillRect(x, y-1, 1, 3);
                } else g.fillRect(x, y, 1, 1);
            }
        }
        g.setComposite(AlphaComposite.SrcOver.derive(.83f));
        for (int[] pos : new int[][]{{15,13},{49,8},{121,10},{174,12},{10,43},
                {180,63},{15,94},{71,103},{145,101},{173,93}}) {
            g.drawImage(snow, pos[0]-4, pos[1]-4, null);
        }
        g.dispose();
        return im;
    }

    public static void main(String[] args) throws Exception {
        int[] crystal = {0xff6aabeb, 0xff94d6ff, 0xffc6f3ff, 0xfff4ffff};
        var snow = sprite(crystal,
                "....2....",
                ".2.232.2.",
                "..3.3.3..",
                ".2.232.2.",
                "233333332",
                ".2.232.2.",
                "..3.3.3..",
                ".1.232.1.",
                "....1....");
        save(snow, "fx/flake");
        save(snow, "particle/fx/flake");
        save(sprite(crystal,
                ".....33.",
                "....321.",
                "..33221.",
                ".322110.",
                ".32110..",
                "..210...",
                "..10....",
                "..0....."), "particle/fx/shard");
        save(ice(), "fx/ice");
        save(rime(snow), "fx/rime");

        var im = new BufferedImage(32,32,2);
        var g = im.createGraphics();
        g.setColor(new Color(0x194274));
        g.fillPolygon(new int[]{16,29,29,16,3,3},new int[]{0,7,24,31,24,7},6);
        g.setColor(new Color(0x88e7ff));
        g.fillPolygon(new int[]{16,27,27,16,5,5},new int[]{2,8,23,29,23,8},6);
        g.setColor(new Color(0xdfffff));
        g.fillPolygon(new int[]{16,27,16,5},new int[]{2,8,13,8},4);
        g.setColor(new Color(0x258cbe));
        g.fillPolygon(new int[]{16,27,27,16},new int[]{13,8,23,29},4);
        g.setColor(new Color(0x459ed4));g.fillRect(8,14,3,7);
        flake(g,16,16,10,255);
        g.setColor(Color.WHITE);
        g.fillRect(4,5,2,8);g.fillRect(1,8,8,2);g.fillRect(26,20,2,6);g.fillRect(24,22,6,2);
        save(im,"mob_effect/forzen");
    }
}
