package forge.toolbox;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * Card pictures for the modern UI, scaled once to the exact pixel size they are shown at, with their
 * rounded corners baked into the alpha channel.
 * <p>
 * Drawing a picture through a rounded clip, or with bicubic interpolation, makes Java2D leave the
 * GPU for a slow software loop on every paint (tens of milliseconds for a hand of cards). A baked
 * picture is a plain blit: draw it without a clip, at its size or with bilinear scaling.
 */
public final class RoundedImages {
    private RoundedImages() { }

    /** A w x h pixel copy of {@code src} with corners of the given radius (in pixels) cut away. */
    public static BufferedImage bake(final BufferedImage src, final int w, final int h, final float radius) {
        final BufferedImage scaled = scale(src, Math.max(1, w), Math.max(1, h));
        final BufferedImage out = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Float(0, 0, w, h, radius * 2, radius * 2));
        g.setComposite(AlphaComposite.SrcIn);
        g.drawImage(scaled, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Good-quality downscale (halving steps, then bicubic), or a bicubic upscale. */
    public static BufferedImage scale(BufferedImage src, final int w, final int h) {
        if (src.getWidth() == w && src.getHeight() == h) { return src; }
        int cw = src.getWidth(), ch = src.getHeight();
        while (cw / 2 >= w && ch / 2 >= h) {
            cw /= 2;
            ch /= 2;
            src = draw(src, cw, ch, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        return draw(src, w, h, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static BufferedImage draw(final BufferedImage src, final int w, final int h, final Object interpolation) {
        final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** The screen's pixel density for this graphics context (2 on a Retina display), ignoring any zoom it has. */
    public static double deviceScale(final Graphics2D g) {
        final GraphicsConfiguration gc = g.getDeviceConfiguration();
        return gc == null ? 1 : gc.getDefaultTransform().getScaleX();
    }
}
