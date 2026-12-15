import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * ImgDiff a.png b.png out.png [x y w h]: pixel diff counts (AE, pixels off by more than 8/255, max and mean per-channel
 * delta) and a side-by-side image (a | b | differing pixels in red).
 */
public class ImgDiff {
    public static void main(String[] args) throws Exception {
        BufferedImage a = ImageIO.read(new File(args[0])), b = ImageIO.read(new File(args[1]));
        int x0 = 0, y0 = 0, w = a.getWidth(), h = a.getHeight();
        if (args.length >= 7) {
            x0 = Integer.parseInt(args[3]); y0 = Integer.parseInt(args[4]);
            w = Integer.parseInt(args[5]); h = Integer.parseInt(args[6]);
        }
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            System.out.printf("SIZE MISMATCH %dx%d vs %dx%d%n", a.getWidth(), a.getHeight(), b.getWidth(), b.getHeight());
            return;
        }
        BufferedImage out = new BufferedImage(w * 3, h, BufferedImage.TYPE_INT_RGB);
        long ae = 0, gt8 = 0, sum = 0; int max = 0, minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int pa = a.getRGB(x0 + x, y0 + y), pb = b.getRGB(x0 + x, y0 + y);
                int d = 0;
                for (int s = 0; s < 24; s += 8) {
                    int c = Math.abs(((pa >> s) & 255) - ((pb >> s) & 255));
                    d = Math.max(d, c);
                    sum += c;
                }
                out.setRGB(x, y, pa); out.setRGB(w + x, y, pb);
                int g = ((pa >> 16 & 255) + (pa >> 8 & 255) + (pa & 255)) / 12;
                out.setRGB(2 * w + x, y, d == 0 ? (g << 16 | g << 8 | g) : 0xFF0000);
                if (d > 0) {
                    ae++; max = Math.max(max, d);
                    if (d > 8) gt8++;
                    minX = Math.min(minX, x); minY = Math.min(minY, y); maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
                }
            }
        ImageIO.write(out, "png", new File(args[2]));
        System.out.printf(Locale.ROOT, "%s vs %s: %dx%d px, AE=%d (%.3f%%), >8=%d, maxDelta=%d, mean=%.4f%s%n", new File(args[0]).getName(),
                new File(args[1]).getName(), w, h, ae, 100.0 * ae / (w * (double) h), gt8, max, sum / (3.0 * w * h),
                ae == 0 ? "" : String.format(Locale.ROOT, ", bbox=(%d,%d)-(%d,%d)", minX, minY, maxX, maxY));
    }
}
