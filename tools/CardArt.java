import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Draws the card items (our own art) and their models. Usage: java tools/CardArt.java [sheet.png] */
public class CardArt {
    /** 14x14 pictures: # = main colour, + = light, - = dark, o = white, x = black. */
    static final String[][] ART = {
        {"spider", "B0413E", // a web with something waiting in it
         "+.....++.....+", ".+....++....+.", "..++++++++++..", "..+.+.++.+.+..", "..+..+++++.+..", "..+.+.xx.+.+..", "++++.xxxx.++++",
         "++++.xoox.++++", "..+.+.xx.+.+..", "..+..+++++.+..", "..+.+.++.+.+..", "..++++++++++..", ".+....++....+.", "+.....++.....+"},
        {"creeper", "5FBF4A", // a fuse about to go off
         ".........oo...", "........o..o..", ".......-...+o.", "......-...o+..", ".....--.......", "....####......", "..########....",
         ".##++######...", ".#++#######...", ".#+########...", ".##########...", ".#########-...", "..#######-....", "....####-....."},
        {"chicken", "F2D16B", // a feather
         "..........++..", "........++++o.", ".......+++#oo.", "......+++#o#..", ".....+++#o##..", "....+++#o##...", "....++#o###...",
         "...+++o###....", "...++o####....", "...+o###-.....", "...o###-......", "..o-..........", ".o............", "o............."},
        {"enderman", "A45CE0", // an eye in the dark
         "..............", "......--......", "....------....", "..--######--..", ".-###++++###-.", "-##+++oo+++##-", "-#+++oxxo+++#-",
         "-#+++oxxo+++#-", "-##+++oo+++##-", ".-###++++###-.", "..--######--..", "....------....", "......--......", ".............."},
        {"zombie", "4E9A8B", // a hand reaching out of the ground
         "...#..#.......", "...#..#..#....", ".#.#..#..#....", ".#.#+.#+.#....", ".#.##.##.#....", ".########.....", ".#++#####.....",
         ".#+#####-.....", "..######-.....", "...####-......", "...####-......", "--.####-.---..", "--------------", ".------------."},
        {"bat", "9C6B4F", // wings and a drop of blood
         "..............", "#............#", "##..x....x..##", "###.xx..xx.###", "####xxxxxx####", "#####xoox#####", "#-###xxxx###-#",
         "#..##xxxx##..#", "...#..xx..#...", "..............", "......rr......", ".....rrrr.....", ".....rorr.....", "......rr......"},
        {"wolf", "B9C2CC", // a paw print
         "..............", "....##..##....", "...####.###...", "...+###.###...", ".#.####.###.#.", "##..##...#..##", "###........###",
         "+##..####..###", ".#..######..#.", "...+#######...", "..++########..", "..+#########..", "..####..####..", "...--....--..."}};

    public static void main(String[] a) throws Exception {
        Path assets = Path.of("src/main/resources/assets/soulcards");
        BufferedImage sheet = new BufferedImage(ART.length * 34 * 4, 34 * 4, BufferedImage.TYPE_INT_ARGB);
        for (int n = 0; n < ART.length; n++) {
            String id = ART[n][0];
            BufferedImage img = card(ART[n]);
            ImageIO.write(img, "png", assets.resolve("textures/item/card_" + id + ".png").toFile());
            Files.writeString(assets.resolve("models/item/card_" + id + ".json"),
                "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"soulcards:item/card_" + id + "\"\n  }\n}\n");
            sheet.getGraphics().drawImage(img.getScaledInstance(128, 128, java.awt.Image.SCALE_REPLICATE), n * 136 + 4, 4, null);
        }
        if (a.length > 0) ImageIO.write(sheet, "png", new File(a[0]));
    }

    static BufferedImage card(String[] art) {
        Color main = new Color(Integer.parseInt(art[1], 16));
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        int x0 = 5, y0 = 1, w = 22, h = 30;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int edge = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y));
            boolean corner = Math.min(x, w - 1 - x) + Math.min(y, h - 1 - y) < 2;
            if (corner) continue;
            Color c = edge == 0 ? mix(main, Color.BLACK, 0.65) : edge == 1 ? mix(main, Color.WHITE, y < h / 2 ? 0.35 : 0.05)
                : edge == 2 ? mix(main, Color.BLACK, 0.55) : mix(new Color(0x2A2438), new Color(0x100D18), y / (double) h);
            img.setRGB(x0 + x, y0 + y, c.getRGB());
        }
        for (int y = 0; y < 14; y++) for (int x = 0; x < 14; x++) {
            Color c = switch (art[2 + y].charAt(x)) {
                case '#' -> main;
                case '+' -> mix(main, Color.WHITE, 0.45);
                case '-' -> mix(main, Color.BLACK, 0.4);
                case 'o' -> new Color(0xFFF8E8);
                case 'x' -> new Color(0x08060C);
                case 'r' -> new Color(0xD8283C);
                default -> null;
            };
            if (c != null) img.setRGB(9 + x, 7 + y, c.getRGB());
        }
        // a small soul flame under the picture
        for (int[] p : new int[][]{{15, 25}, {16, 25}, {14, 26}, {15, 26}, {16, 26}, {17, 26}, {15, 27}, {16, 27}, {16, 24}, {15, 23}})
            img.setRGB(p[0], p[1], (p[1] >= 26 ? new Color(0xBFF6FF) : new Color(0x4CC9E8)).getRGB());
        return img;
    }

    static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() * (1 - t) + b.getRed() * t), (int) (a.getGreen() * (1 - t) + b.getGreen() * t), (int) (a.getBlue() * (1 - t) + b.getBlue() * t));
    }
}
