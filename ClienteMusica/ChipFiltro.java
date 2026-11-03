import javax.swing.*;
import java.awt.*;

/** Boton tipo "pastilla" para elegir por que campo se busca (Todo / Nombre / Artista / Genero). */
public class ChipFiltro extends JToggleButton {

    public ChipFiltro(String texto) {
        super(texto);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setFont(getFont().deriveFont(Font.BOLD, 12f));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();

        Color relleno, texto;
        if (isSelected()) {
            relleno = Tema.NARANJA;
            texto = Tema.TEXTO_OSCURO;
        } else {
            relleno = getModel().isRollover() ? new Color(0x2A3160) : Tema.PANEL_2;
            texto = getModel().isRollover() ? Tema.TEXTO : Tema.TEXTO_SUAVE;
        }
        g2.setColor(relleno);
        g2.fillRoundRect(0, 0, w - 1, h - 1, h, h);
        if (!isSelected()) {
            g2.setColor(Tema.MORADO);
            g2.drawRoundRect(0, 0, w - 1, h - 1, h, h);
        }

        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(texto);
        g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                (h - fm.getHeight()) / 2 + fm.getAscent());
        g2.dispose();
    }
}
