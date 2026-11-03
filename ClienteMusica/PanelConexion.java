import javax.swing.*;
import java.awt.*;

/** Contenido de la ventana de conexion: imagen del tiburon, IP, puerto y boton Conectar. */
public class PanelConexion extends JPanel {

    private final JTextField txtIp = new JTextField("localhost", 12);
    private final JTextField txtPuerto = new JTextField("5000", 5);
    private final BotonAcento btnConectar = new BotonAcento("Conectar", Tema.NARANJA, Tema.TEXTO_OSCURO);
    private final JLabel lblEstado = new JLabel("Escribe la IP y el puerto del servidor", SwingConstants.CENTER);

    public PanelConexion() {
        setLayout(new BorderLayout());
        setBackground(Tema.NEGRO);

        add(ImagenBanner.porAncho(Tema.logo(), 480, false, true), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setBorder(BorderFactory.createEmptyBorder(0, 24, 22, 24));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);

        JLabel titulo = new JLabel("SharkDJ", SwingConstants.CENTER);
        titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, 38f));
        titulo.setForeground(Tema.NARANJA);
        g.gridx = 0; g.gridy = 0; g.gridwidth = 4;
        g.fill = GridBagConstraints.HORIZONTAL;
        form.add(titulo, g);

        JLabel sub = new JLabel("Reproductor de musica por UDP", SwingConstants.CENTER);
        sub.setFont(sub.getFont().deriveFont(Font.PLAIN, 15f));
        sub.setForeground(Tema.AZUL);
        g.gridy = 1;
        g.insets = new Insets(0, 4, 14, 4);
        form.add(sub, g);

        g.insets = new Insets(4, 4, 4, 4);
        g.gridy = 2; g.gridwidth = 1; g.fill = GridBagConstraints.NONE;
        g.anchor = GridBagConstraints.EAST;
        g.gridx = 0; form.add(etiqueta("IP del servidor"), g);
        g.anchor = GridBagConstraints.WEST;
        g.gridx = 1; form.add(txtIp, g);
        g.anchor = GridBagConstraints.EAST;
        g.gridx = 2; form.add(etiqueta("Puerto"), g);
        g.anchor = GridBagConstraints.WEST;
        g.gridx = 3; form.add(txtPuerto, g);

        g.gridx = 0; g.gridy = 3; g.gridwidth = 4;
        g.anchor = GridBagConstraints.CENTER;
        g.insets = new Insets(14, 4, 6, 4);
        form.add(btnConectar, g);

        lblEstado.setForeground(Tema.TEXTO_SUAVE);
        g.gridy = 4;
        g.insets = new Insets(4, 4, 0, 4);
        g.fill = GridBagConstraints.HORIZONTAL;
        form.add(lblEstado, g);

        add(form, BorderLayout.CENTER);
        btnConectar.addActionListener(e -> conectar());
    }

    private static JLabel etiqueta(String texto) {
        JLabel l = new JLabel(texto);
        l.setForeground(Tema.TEXTO);
        return l;
    }

    public JButton botonConectar() {
        return btnConectar;
    }

    private void conectar() {
        String ip = txtIp.getText().trim();
        int puerto;
        try {
            puerto = Integer.parseInt(txtPuerto.getText().trim());
            if (puerto < 1 || puerto > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            lblEstado.setText("El puerto debe ser un numero entre 1 y 65535");
            return;
        }
        if (ip.isEmpty()) {
            lblEstado.setText("Escribe la IP del servidor");
            return;
        }
        btnConectar.setEnabled(false);
        ClienteMusica.conectar(ip, puerto);
    }

    /** Cualquier hilo. */
    public void setEstado(String mensaje) {
        SwingUtilities.invokeLater(() -> lblEstado.setText(mensaje));
    }

    /** Muestra un error y vuelve a habilitar el boton. Cualquier hilo. */
    public void error(String mensaje) {
        SwingUtilities.invokeLater(() -> {
            lblEstado.setText(mensaje);
            btnConectar.setEnabled(true);
        });
    }
}
