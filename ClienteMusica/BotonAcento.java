import javax.swing.*;
import java.awt.*;

/** Boton redondeado de color. Se dibuja solo, asi se ve igual en cualquier Look and Feel. */
public class BotonAcento extends JButton {

    private final Color color;
    private final Color colorTexto;

    public BotonAcento(String texto, Color color, Color colorTexto) {
        super(texto);
        this.color = color;
        this.colorTexto = colorTexto;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setFont(getFont().deriveFont(Font.BOLD, 13f));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();

        Color base, texto;
        if (!isEnabled()) {
            base = new Color(0x262B4A);
            texto = new Color(0x6B7299);
        } else {
            base = getModel().isPressed() ? color.darker()
                 : getModel().isRollover() ? Tema.aclarar(color) : color;
            texto = colorTexto;
        }
        g2.setPaint(new GradientPaint(0, 0, Tema.aclarar(base), 0, h, base));
        g2.fillRoundRect(0, 0, w, h, 18, 18);

        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        String t = getText();
        int x = (w - fm.stringWidth(t)) / 2;
        int y = (h - fm.getHeight()) / 2 + fm.getAscent();
        g2.setColor(texto);
        g2.drawString(t, x, y);
        g2.dispose();
    }
}
