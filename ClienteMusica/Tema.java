import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.basic.BasicProgressBarUI;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;

/**
 * Colores y estilo de SharkDJ (sacados de la imagen del tiburon).
 * Para quitar el tema oscuro basta con no llamar a Tema.aplicar() en ClienteMusica.main.
 */
public class Tema {

    public static final Color NEGRO       = new Color(0x000000);   // fondo de la imagen
    public static final Color FONDO       = new Color(0x0A0B14);
    public static final Color PANEL       = new Color(0x141830);
    public static final Color PANEL_2     = new Color(0x1B2040);
    public static final Color NARANJA     = new Color(0xFF7A1A);
    public static final Color AZUL        = new Color(0x2E8BD8);
    public static final Color MORADO      = new Color(0x6A4CC9);
    public static final Color TEXTO       = new Color(0xEDEFFA);
    public static final Color TEXTO_SUAVE = new Color(0x9BA3C9);
    public static final Color TEXTO_OSCURO = new Color(0x14101E);

    private static BufferedImage logo;
    private static boolean logoIntentado = false;

    /** Activa Nimbus con la paleta oscura. Llamar ANTES de crear cualquier ventana. */
    public static void aplicar() {
        try {
            UIManager.put("control", PANEL);
            UIManager.put("info", PANEL_2);
            UIManager.put("nimbusBase", new Color(0x2B2F63));
            UIManager.put("nimbusBlueGrey", new Color(0x3A3F78));
            UIManager.put("nimbusLightBackground", PANEL);
            UIManager.put("nimbusSelectionBackground", NARANJA);
            UIManager.put("nimbusSelectedText", TEXTO_OSCURO);
            UIManager.put("nimbusFocus", AZUL);
            UIManager.put("nimbusOrange", NARANJA);
            UIManager.put("text", TEXTO);
            UIManager.put("nimbusDisabledText", TEXTO_SUAVE);
            UIManager.put("Table.alternateRowColor", PANEL_2);
            UIManager.put("OptionPane.background", PANEL);
            UIManager.put("Panel.background", PANEL);
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
        } catch (Exception e) {
            // si falla, se queda con el aspecto por defecto
        }
    }

    /** Imagen del tiburon (sharkdj.jpg en la carpeta del proyecto). null si no se encuentra. */
    public static synchronized BufferedImage logo() {
        if (!logoIntentado) {
            logoIntentado = true;
            try {
                URL url = Tema.class.getResource("/sharkdj.jpg");
                if (url != null) {
                    logo = ImageIO.read(url);
                } else if (new File("sharkdj.jpg").isFile()) {
                    logo = ImageIO.read(new File("sharkdj.jpg"));
                }
            } catch (Exception e) {
                logo = null;
            }
            if (logo == null) System.out.println("Aviso: no se encontro sharkdj.jpg; se muestra sin imagen.");
        }
        return logo;
    }

    /** Borde con titulo de color para agrupar secciones. */
    public static Border seccion(String titulo) {
        Border linea = BorderFactory.createLineBorder(MORADO, 1, true);
        TitledBorder tb = BorderFactory.createTitledBorder(linea, " " + titulo + " ",
                TitledBorder.LEFT, TitledBorder.TOP,
                UIManager.getFont("Label.font").deriveFont(Font.BOLD, 12f), AZUL);
        return BorderFactory.createCompoundBorder(tb, BorderFactory.createEmptyBorder(4, 6, 6, 6));
    }

    /** Barra de progreso con el color que se pida (no depende del Look and Feel). */
    public static JProgressBar barra(int min, int max, Color relleno) {
        JProgressBar b = new JProgressBar(min, max);
        b.setUI(new BasicProgressBarUI() {
            @Override protected Color getSelectionBackground() { return TEXTO; }
            @Override protected Color getSelectionForeground() { return TEXTO_OSCURO; }
        });
        b.setForeground(relleno);
        b.setBackground(PANEL_2);
        b.setBorder(BorderFactory.createLineBorder(MORADO));
        b.setPreferredSize(new Dimension(100, 20));
        return b;
    }

    public static Color aclarar(Color c) {
        return new Color(Math.min(255, c.getRed() + (255 - c.getRed()) / 5),
                         Math.min(255, c.getGreen() + (255 - c.getGreen()) / 5),
                         Math.min(255, c.getBlue() + (255 - c.getBlue()) / 5));
    }
}
