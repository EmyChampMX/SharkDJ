import javax.swing.*;

/** Primera ventana: solo es el marco; el contenido esta en PanelConexion. */
public class VentanaConexion extends JFrame {

    private final PanelConexion panel = new PanelConexion();

    public VentanaConexion() {
        super("SharkDJ - Conexion");
        setContentPane(panel);
        getRootPane().setDefaultButton(panel.botonConectar());
        if (Tema.logo() != null) setIconImage(Tema.logo());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    public void setEstado(String mensaje) { panel.setEstado(mensaje); }

    public void error(String mensaje)     { panel.error(mensaje); }
}
