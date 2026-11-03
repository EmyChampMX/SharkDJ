import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * Muestra la imagen del tiburon conservando su proporcion y difuminando un borde hacia negro,
 * para que se funda con el fondo (la imagen original viene recortada abajo).
 * Si la imagen no existe, queda un espacio negro vacio.
 */
public class ImagenBanner extends JComponent {

    private final BufferedImage imagen;
    private final boolean desvanecerDerecha;
    private final boolean desvanecerAbajo;
    private BufferedImage cache;

    private ImagenBanner(BufferedImage imagen, int ancho, int alto, boolean der, boolean abajo) {
        this.imagen = imagen;
        this.desvanecerDerecha = der;
        this.desvanecerAbajo = abajo;
        setPreferredSize(new Dimension(ancho, alto));
        setMinimumSize(new Dimension(ancho, alto));
        setOpaque(true);
    }

    /** Altura fija; el ancho sale de la proporcion de la imagen. */
    public static ImagenBanner porAltura(BufferedImage img, int alto, boolean desvanecerDerecha, boolean desvanecerAbajo) {
        int ancho = img == null ? 0 : (int) Math.round(alto * (double) img.getWidth() / img.getHeight());
        return new ImagenBanner(img, ancho, alto, desvanecerDerecha, desvanecerAbajo);
    }

    /** Ancho fijo; el alto sale de la proporcion de la imagen. */
    public static ImagenBanner porAncho(BufferedImage img, int ancho, boolean desvanecerDerecha, boolean desvanecerAbajo) {
        int alto = img == null ? 0 : (int) Math.round(ancho * (double) img.getHeight() / img.getWidth());
        return new ImagenBanner(img, ancho, alto, desvanecerDerecha, desvanecerAbajo);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int w = getWidth(), h = getHeight();
        g2.setColor(Tema.NEGRO);
        g2.fillRect(0, 0, w, h);

        if (imagen != null && w > 0 && h > 0) {
            if (cache == null || cache.getWidth() != w || cache.getHeight() != h) {
                cache = escalar(imagen, w, h);
            }
            g2.drawImage(cache, 0, 0, null);

            Color transparente = new Color(0, 0, 0, 0);
            if (desvanecerDerecha) {
                int zona = (int) (w * 0.35);
                g2.setPaint(new GradientPaint(w - zona, 0, transparente, w, 0, Tema.NEGRO));
                g2.fillRect(w - zona, 0, zona, h);
            }
            if (desvanecerAbajo) {
                int zona = (int) (h * 0.30);
                g2.setPaint(new GradientPaint(0, h - zona, transparente, 0, h, Tema.NEGRO));
                g2.fillRect(0, h - zona, w, zona);
            }
        }
        g2.dispose();
    }

    /** Reduce en pasos (mitad a mitad) para que no se vea dentada. */
    private static BufferedImage escalar(BufferedImage origen, int w, int h) {
        BufferedImage actual = origen;
        int cw = origen.getWidth(), ch = origen.getHeight();
        while (cw / 2 >= w && ch / 2 >= h) {
            cw /= 2;
            ch /= 2;
            BufferedImage tmp = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = tmp.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(actual, 0, 0, cw, ch, null);
            g.dispose();
            actual = tmp;
        }
        BufferedImage fin = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = fin.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(actual, 0, 0, w, h, null);
        g.dispose();
        return fin;
    }
}
