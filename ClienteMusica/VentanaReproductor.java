import javax.swing.*;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.List;

/** Ventana principal: solo es el marco; el contenido esta en PanelReproductor. */
public class VentanaReproductor extends JFrame {

    private final PanelReproductor panel;

    public VentanaReproductor(List<Cancion> catalogoInicial) {
        super("SharkDJ - Reproductor MP3");
        panel = new PanelReproductor(catalogoInicial);
        setContentPane(panel);
        if (Tema.logo() != null) setIconImage(Tema.logo());

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                panel.alCerrar();
                ClienteMusica.cerrar();
            }
        });

        setSize(980, 700);
        setMinimumSize(new Dimension(860, 560));
        setLocationRelativeTo(null);
    }

    // ---- ClienteMusica llama a estos; se reenvian al panel ----
    public void mostrarCatalogo(List<Cancion> lista)           { panel.mostrarCatalogo(lista); }
    public void catalogoFallo(String mensaje)                  { panel.catalogoFallo(mensaje); }
    public void progresoDescarga(long recibidos, long totales) { panel.progresoDescarga(recibidos, totales); }
    public void descargaCompleta(Cancion c, File mp3)          { panel.descargaCompleta(c, mp3); }
    public void descargaFallida(String mensaje)                { panel.descargaFallida(mensaje); }
}
