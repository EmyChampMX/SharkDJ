import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.List;

/**
 * Contenido de la ventana principal (estilo reproductor de musica):
 * cabecera con el tiburon, busqueda, generos, tabla de canciones y controles.
 *
 * Los metodos publicos (mostrarCatalogo, progresoDescarga, ...) los llama ClienteMusica
 * desde su hilo; todos pasan al hilo de Swing con invokeLater.
 */
public class PanelReproductor extends JPanel {

    private static final String TODOS_LOS_GENEROS = "Todos los generos";

    private final ReproductorMP3 reproductor = new ReproductorMP3();

    private List<Cancion> catalogo = List.of();
    private List<Cancion> visibles = List.of();
    private Cancion cancionActual;
    private boolean descargando;

    // --- componentes ---
    private final JTextField txtBusqueda = new JTextField(20);
    private String criterioBusqueda = "Todo";   // Todo / Nombre / Artista / Genero (lo cambian los chips)
    private final BotonAcento btnActualizar = new BotonAcento("Actualizar lista", Tema.AZUL, Color.WHITE);
    private final DefaultListModel<String> modeloGeneros = new DefaultListModel<>();
    private final JList<String> listaGeneros = new JList<>(modeloGeneros);
    private final ModeloCanciones modeloTabla = new ModeloCanciones();
    private final JTable tabla = new JTable(modeloTabla);

    private final JLabel lblAhoraSuena = new JLabel("Selecciona una cancion");
    private final JProgressBar barraReproduccion = Tema.barra(0, 1000, Tema.NARANJA);
    private final JLabel lblTiempo = new JLabel("00:00 / 00:00");
    private final BotonAcento btnReproducir = new BotonAcento("Reproducir", Tema.NARANJA, Tema.TEXTO_OSCURO);
    private final BotonAcento btnPausa = new BotonAcento("Pausar", Tema.AZUL, Color.WHITE);
    private final BotonAcento btnDetener = new BotonAcento("Detener", Tema.MORADO, Color.WHITE);
    private final BotonAcento btnCancelar = new BotonAcento("Cancelar descarga", new Color(0x3A3F6B), Tema.TEXTO);
    private final BotonAcento btnGuardar = new BotonAcento("Descargar cancion", Tema.NARANJA, Tema.TEXTO_OSCURO);
    private File archivoActual;          // mp3 recibido de la cancion actual (temporal)
    private boolean arrastrandoBarra;    // el usuario esta moviendo la barra de tiempo
    private final JProgressBar barraDescarga = Tema.barra(0, 100, Tema.AZUL);
    private final JLabel lblEstado = new JLabel(" ");
    private final Timer temporizador = new Timer(250, e -> refrescarProgresoReproduccion());

    public PanelReproductor(List<Cancion> catalogoInicial) {
        construirInterfaz();
        conectarEventos();
        actualizarBotones();

        catalogo = catalogoInicial;
        poblarGeneros();
        aplicarFiltros();
        lblEstado.setText(catalogo.size() + " canciones disponibles en el servidor.");
    }

    /** La ventana lo llama al cerrarse. */
    public void alCerrar() {
        reproductor.detener();
    }

    // =====================================================================
    //  Metodos que llama ClienteMusica (cualquier hilo)
    // =====================================================================

    public void mostrarCatalogo(List<Cancion> lista) {
        SwingUtilities.invokeLater(() -> {
            catalogo = lista;
            poblarGeneros();
            aplicarFiltros();
            btnActualizar.setEnabled(true);
            lblEstado.setText(catalogo.size() + " canciones disponibles en el servidor.");
        });
    }

    public void catalogoFallo(String mensaje) {
        SwingUtilities.invokeLater(() -> {
            btnActualizar.setEnabled(true);
            lblEstado.setText("No se pudo obtener la lista de canciones.");
            mostrarError("Lista de canciones", mensaje);
        });
    }

    public void progresoDescarga(long recibidos, long totales) {
        SwingUtilities.invokeLater(() -> {
            if (!descargando || cancionActual == null) return;
            if (totales > 0) {
                int pct = (int) Math.min(100, recibidos * 100 / totales);
                barraDescarga.setIndeterminate(false);
                barraDescarga.setValue(pct);
                barraDescarga.setString(pct + " %");
                lblEstado.setText(String.format("Recibiendo \"%s\": %d KB de %d KB",
                        cancionActual.titulo(), recibidos / 1024, totales / 1024));
            } else {
                barraDescarga.setIndeterminate(true);
                lblEstado.setText(String.format("Recibiendo \"%s\": %d KB",
                        cancionActual.titulo(), recibidos / 1024));
            }
        });
    }

    public void descargaCompleta(Cancion c, File mp3) {
        SwingUtilities.invokeLater(() -> {
            if (!descargando) return;
            descargando = false;
            barraDescarga.setIndeterminate(false);
            barraDescarga.setValue(100);
            barraDescarga.setString("Completa");
            iniciarReproduccion(c, mp3);
            actualizarBotones();
        });
    }

    public void descargaFallida(String mensaje) {
        SwingUtilities.invokeLater(() -> {
            if (!descargando) return;
            descargando = false;
            barraDescarga.setIndeterminate(false);
            barraDescarga.setValue(0);
            barraDescarga.setString("Error");
            lblAhoraSuena.setText("Selecciona una cancion");
            lblEstado.setText("Fallo la descarga.");
            actualizarBotones();
            mostrarError("No se pudo recibir la cancion", mensaje);
        });
    }

    // =====================================================================
    //  Construccion de la interfaz
    // =====================================================================

    private void construirInterfaz() {
        setLayout(new BorderLayout());
        setBackground(Tema.FONDO);

        // ----- Norte: cabecera con el tiburon + barra de busqueda -----
        JPanel norte = new JPanel(new BorderLayout());
        norte.setOpaque(false);
        norte.add(crearCabecera(), BorderLayout.NORTH);
        norte.add(crearBusqueda(), BorderLayout.SOUTH);
        add(norte, BorderLayout.NORTH);

        // ----- Centro: generos + tabla -----
        JPanel centro = new JPanel(new BorderLayout(10, 0));
        centro.setOpaque(false);
        centro.setBorder(BorderFactory.createEmptyBorder(0, 12, 6, 12));

        listaGeneros.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listaGeneros.setFixedCellHeight(26);
        JScrollPane spGeneros = new JScrollPane(listaGeneros);
        spGeneros.setBorder(Tema.seccion("Generos"));
        spGeneros.setOpaque(false);
        spGeneros.setPreferredSize(new Dimension(180, 0));
        centro.add(spGeneros, BorderLayout.WEST);

        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.setAutoCreateRowSorter(true);
        tabla.setRowHeight(28);
        tabla.setShowGrid(false);
        tabla.setIntercellSpacing(new Dimension(0, 0));
        tabla.setFillsViewportHeight(true);
        tabla.getTableHeader().setFont(tabla.getTableHeader().getFont().deriveFont(Font.BOLD));
        tabla.getColumnModel().getColumn(0).setPreferredWidth(220);
        tabla.getColumnModel().getColumn(1).setPreferredWidth(160);
        tabla.getColumnModel().getColumn(2).setPreferredWidth(160);
        tabla.getColumnModel().getColumn(3).setPreferredWidth(100);
        tabla.getColumnModel().getColumn(4).setPreferredWidth(85);
        JScrollPane spTabla = new JScrollPane(tabla);
        spTabla.setColumnHeaderView(tabla.getTableHeader());
        spTabla.setBorder(Tema.seccion("Canciones disponibles"));
        spTabla.setOpaque(false);
        centro.add(spTabla, BorderLayout.CENTER);
        add(centro, BorderLayout.CENTER);

        // ----- Sur: reproductor -----
        add(crearReproductor(), BorderLayout.SOUTH);
    }

    private JComponent crearCabecera() {
        JPanel cab = new JPanel(new BorderLayout(16, 0));
        cab.setBackground(Tema.NEGRO);
        cab.setBorder(BorderFactory.createMatteBorder(0, 0, 3, 0, Tema.NARANJA));

        cab.add(ImagenBanner.porAltura(Tema.logo(), 140, true, true), BorderLayout.WEST);

        JLabel titulo = new JLabel("SharkDJ");
        titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, 44f));
        titulo.setForeground(Tema.NARANJA);
        JLabel subtitulo = new JLabel("Reproductor de musica por UDP");
        subtitulo.setFont(subtitulo.getFont().deriveFont(Font.PLAIN, 16f));
        subtitulo.setForeground(Tema.AZUL);
        JLabel detalle = new JLabel("Ventana deslizante  \u2022  Retroceder-N");
        detalle.setFont(detalle.getFont().deriveFont(Font.PLAIN, 12f));
        detalle.setForeground(Tema.TEXTO_SUAVE);

        JPanel textos = new JPanel();
        textos.setOpaque(false);
        textos.setLayout(new BoxLayout(textos, BoxLayout.Y_AXIS));
        textos.add(Box.createVerticalGlue());
        textos.add(titulo);
        textos.add(subtitulo);
        textos.add(Box.createVerticalStrut(2));
        textos.add(detalle);
        textos.add(Box.createVerticalGlue());
        cab.add(textos, BorderLayout.CENTER);
        return cab;
    }

    private JComponent crearBusqueda() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JLabel lbl = new JLabel("Buscar:");
        lbl.setForeground(Tema.TEXTO);
        JLabel por = new JLabel("por");
        por.setForeground(Tema.TEXTO_SUAVE);
        p.add(lbl);
        p.add(txtBusqueda);
        p.add(por);
        p.add(crearChips());
        p.add(btnActualizar);
        return p;
    }

    private JComponent crearChips() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        ButtonGroup grupo = new ButtonGroup();
        for (String nombre : new String[]{"Todo", "Nombre", "Artista", "Genero"}) {
            ChipFiltro chip = new ChipFiltro(nombre);
            if (nombre.equals(criterioBusqueda)) chip.setSelected(true);
            chip.addActionListener(e -> {
                criterioBusqueda = nombre;
                aplicarFiltros();
            });
            grupo.add(chip);
            p.add(chip);
        }
        return p;
    }

    private JComponent crearReproductor() {
        JPanel sur = new JPanel();
        sur.setLayout(new BoxLayout(sur, BoxLayout.Y_AXIS));
        sur.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 12, 12, 12), Tema.seccion("Reproductor")));
        sur.setOpaque(false);

        lblAhoraSuena.setFont(lblAhoraSuena.getFont().deriveFont(Font.BOLD, 16f));
        lblAhoraSuena.setForeground(Tema.TEXTO);
        lblAhoraSuena.setAlignmentX(Component.LEFT_ALIGNMENT);
        sur.add(lblAhoraSuena);
        sur.add(Box.createVerticalStrut(6));

        JPanel filaTiempo = new JPanel(new BorderLayout(8, 0));
        filaTiempo.setOpaque(false);
        filaTiempo.add(barraReproduccion, BorderLayout.CENTER);
        lblTiempo.setForeground(Tema.TEXTO_SUAVE);
        filaTiempo.add(lblTiempo, BorderLayout.EAST);
        filaTiempo.setAlignmentX(Component.LEFT_ALIGNMENT);
        sur.add(filaTiempo);
        sur.add(Box.createVerticalStrut(8));

        JPanel filaBotones = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filaBotones.setOpaque(false);
        filaBotones.add(btnReproducir);
        filaBotones.add(btnPausa);
        filaBotones.add(btnDetener);
        filaBotones.add(btnCancelar);
        filaBotones.add(btnGuardar);
        filaBotones.setAlignmentX(Component.LEFT_ALIGNMENT);
        sur.add(filaBotones);
        sur.add(Box.createVerticalStrut(8));

        JPanel filaDescarga = new JPanel(new BorderLayout(8, 0));
        filaDescarga.setOpaque(false);
        JLabel lblDesc = new JLabel("Descarga:");
        lblDesc.setForeground(Tema.TEXTO_SUAVE);
        filaDescarga.add(lblDesc, BorderLayout.WEST);
        barraDescarga.setStringPainted(true);
        filaDescarga.add(barraDescarga, BorderLayout.CENTER);
        filaDescarga.setAlignmentX(Component.LEFT_ALIGNMENT);
        sur.add(filaDescarga);
        sur.add(Box.createVerticalStrut(6));

        lblEstado.setForeground(Tema.TEXTO_SUAVE);
        lblEstado.setAlignmentX(Component.LEFT_ALIGNMENT);
        sur.add(lblEstado);
        return sur;
    }

    private void conectarEventos() {
        txtBusqueda.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e)  { aplicarFiltros(); }
            public void removeUpdate(DocumentEvent e)  { aplicarFiltros(); }
            public void changedUpdate(DocumentEvent e) { aplicarFiltros(); }
        });
        listaGeneros.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) aplicarFiltros();
        });

        btnActualizar.addActionListener(e -> {
            btnActualizar.setEnabled(false);
            lblEstado.setText("Solicitando la lista de canciones al servidor...");
            ClienteMusica.pedirLista();
        });

        tabla.getSelectionModel().addListSelectionListener(e -> actualizarBotones());
        tabla.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) solicitarSeleccionada();
            }
        });

        btnReproducir.addActionListener(e -> solicitarSeleccionada());
        btnPausa.addActionListener(e -> alternarPausa());
        btnDetener.addActionListener(e -> detenerReproduccion());
        btnCancelar.addActionListener(e -> cancelarDescarga());
        btnGuardar.addActionListener(e -> guardarCancionActual());

        // Barra de tiempo: clic o arrastre para escoger el punto de la cancion
        barraReproduccion.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        barraReproduccion.setToolTipText("Haz clic o arrastra para adelantar / regresar");
        MouseAdapter buscador = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (!sePuedeBuscar()) return;
                arrastrandoBarra = true;
                previsualizarBusqueda(e.getX());
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (arrastrandoBarra) previsualizarBusqueda(e.getX());
            }
            @Override public void mouseReleased(MouseEvent e) {
                if (!arrastrandoBarra) return;
                arrastrandoBarra = false;
                long segundos = segundosEn(e.getX());
                try {
                    reproductor.buscar(segundos * 1000L);
                } catch (IOException ex) {
                    mostrarError("No se pudo mover la cancion", ex.getMessage());
                }
                refrescarProgresoReproduccion();
            }
        };
        barraReproduccion.addMouseListener(buscador);
        barraReproduccion.addMouseMotionListener(buscador);
    }

    private boolean sePuedeBuscar() {
        return cancionActual != null && cancionActual.duracionSeg() > 0
                && reproductor.estado() != ReproductorMP3.Estado.DETENIDO;
    }

    /** Segundo de la cancion que corresponde a la posicion x de la barra. */
    private long segundosEn(int x) {
        double fraccion = Math.max(0, Math.min(1, x / (double) Math.max(1, barraReproduccion.getWidth())));
        return Math.round(fraccion * cancionActual.duracionSeg());
    }

    private void previsualizarBusqueda(int x) {
        long seg = segundosEn(x);
        barraReproduccion.setValue((int) (seg * 1000L / cancionActual.duracionSeg()));
        lblTiempo.setText(Cancion.formatearTiempo(seg) + " / " + cancionActual.duracionFormateada());
    }

    /** Copia el mp3 de la cancion actual a donde el usuario elija. */
    private void guardarCancionActual() {
        if (archivoActual == null || cancionActual == null || !archivoActual.exists()) return;
        String nombre = cancionActual.artista().equals("Desconocido")
                ? cancionActual.titulo()
                : cancionActual.artista() + " - " + cancionActual.titulo();
        nombre = nombre.replaceAll("[\\\\/:*?\"<>|]", "_") + ".mp3";

        JFileChooser selector = new JFileChooser();
        selector.setDialogTitle("Guardar cancion");
        selector.setSelectedFile(new File(System.getProperty("user.home"), nombre));
        if (selector.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File destino = selector.getSelectedFile();
        if (!destino.getName().toLowerCase().endsWith(".mp3")) {
            destino = new File(destino.getParentFile(), destino.getName() + ".mp3");
        }
        if (destino.exists() && JOptionPane.showConfirmDialog(this,
                "\"" + destino.getName() + "\" ya existe. ¿Reemplazarlo?", "Guardar cancion",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            java.nio.file.Files.copy(archivoActual.toPath(), destino.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            lblEstado.setText("Cancion guardada en " + destino.getAbsolutePath());
        } catch (IOException ex) {
            mostrarError("No se pudo guardar la cancion", ex.getMessage());
        }
    }

    // =====================================================================
    //  Busqueda / filtros
    // =====================================================================

    private void poblarGeneros() {
        String previo = listaGeneros.getSelectedValue();
        modeloGeneros.clear();
        modeloGeneros.addElement(TODOS_LOS_GENEROS);
        catalogo.stream()
                .map(Cancion::genero)
                .filter(g -> g != null && !g.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(modeloGeneros::addElement);
        int idx = previo == null ? 0 : modeloGeneros.indexOf(previo);
        listaGeneros.setSelectedIndex(Math.max(idx, 0));
    }

    private void aplicarFiltros() {
        final String texto = normalizar(txtBusqueda.getText());
        final String criterio = criterioBusqueda;
        final String genero = listaGeneros.getSelectedValue();

        visibles = catalogo.stream()
                .filter(c -> genero == null || genero.equals(TODOS_LOS_GENEROS)
                        || genero.equalsIgnoreCase(c.genero()))
                .filter(c -> texto.isEmpty() || coincide(c, texto, criterio))
                .toList();
        modeloTabla.setDatos(visibles);
        actualizarBotones();
    }

    private static boolean coincide(Cancion c, String texto, String criterio) {
        boolean nombre  = normalizar(c.titulo()).contains(texto);
        boolean artista = normalizar(c.artista()).contains(texto);
        boolean genero  = normalizar(c.genero()).contains(texto);
        return switch (criterio) {
            case "Nombre"  -> nombre;
            case "Artista" -> artista;
            case "Genero"  -> genero;
            default        -> nombre || artista || genero;
        };
    }

    /** Minusculas y sin acentos, para que "sabor a mi" encuentre "Sabor a Mi". */
    private static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase().trim();
    }

    // =====================================================================
    //  Pedir cancion al servidor y reproducir
    // =====================================================================

    private Cancion cancionSeleccionada() {
        int fila = tabla.getSelectedRow();
        if (fila < 0) return null;
        return visibles.get(tabla.convertRowIndexToModel(fila));
    }

    private void solicitarSeleccionada() {
        Cancion c = cancionSeleccionada();
        if (c == null || descargando) return;

        detenerReproduccion();
        cancionActual = c;
        archivoActual = null;
        descargando = true;
        lblAhoraSuena.setText("Solicitando: " + c.titulo() + " - " + c.artista());
        lblEstado.setText("Solicitando \"" + c.titulo() + "\" al servidor...");
        barraDescarga.setValue(0);
        barraDescarga.setString(null);
        barraDescarga.setIndeterminate(true);
        actualizarBotones();

        ClienteMusica.pedirCancion(c);   // de aqui en adelante responde el hilo del cliente
    }

    private void cancelarDescarga() {
        if (!descargando) return;
        ClienteMusica.cancelar();
        descargando = false;
        barraDescarga.setIndeterminate(false);
        barraDescarga.setValue(0);
        barraDescarga.setString("Cancelada");
        lblAhoraSuena.setText("Descarga cancelada");
        lblEstado.setText("Descarga cancelada por el usuario.");
        actualizarBotones();
    }

    private void iniciarReproduccion(Cancion c, File mp3) {
        try {
            reproductor.reproducir(mp3, () -> SwingUtilities.invokeLater(this::alTerminarCancion));
            archivoActual = mp3;
            lblAhoraSuena.setText("Reproduciendo: " + c.titulo() + " - " + c.artista());
            lblEstado.setText("Cancion recibida. Reproduciendo.");
            temporizador.start();
        } catch (IOException e) {
            lblAhoraSuena.setText("Selecciona una cancion");
            mostrarError("No se pudo reproducir el archivo", e.getMessage());
        }
    }

    // =====================================================================
    //  Controles de reproduccion
    // =====================================================================

    private void alternarPausa() {
        try {
            switch (reproductor.estado()) {
                case REPRODUCIENDO -> {
                    reproductor.pausar();
                    lblEstado.setText("En pausa.");
                }
                case PAUSADO -> {
                    reproductor.reanudar();
                    lblEstado.setText("Reproduciendo.");
                }
                default -> { }
            }
        } catch (IOException e) {
            mostrarError("No se pudo reanudar la reproduccion", e.getMessage());
        }
        actualizarBotones();
    }

    private void detenerReproduccion() {
        reproductor.detener();
        temporizador.stop();
        barraReproduccion.setValue(0);
        lblTiempo.setText("00:00 / " + (cancionActual != null ? cancionActual.duracionFormateada() : "00:00"));
        actualizarBotones();
    }

    private void alTerminarCancion() {
        temporizador.stop();
        barraReproduccion.setValue(0);
        lblAhoraSuena.setText("Reproduccion finalizada");
        lblEstado.setText("La cancion termino.");
        actualizarBotones();
    }

    private void refrescarProgresoReproduccion() {
        if (cancionActual == null || arrastrandoBarra) return;
        long posSeg = reproductor.posicionMs() / 1000;
        int total = cancionActual.duracionSeg();
        if (total > 0) {
            barraReproduccion.setValue((int) Math.min(1000, posSeg * 1000L / total));
        }
        lblTiempo.setText(Cancion.formatearTiempo(posSeg) + " / " + cancionActual.duracionFormateada());
    }

    private void actualizarBotones() {
        ReproductorMP3.Estado est = reproductor.estado();
        boolean hayFila = tabla.getSelectedRow() >= 0;
        btnReproducir.setEnabled(hayFila && !descargando);
        btnPausa.setEnabled(est != ReproductorMP3.Estado.DETENIDO);
        btnPausa.setText(est == ReproductorMP3.Estado.PAUSADO ? "Reanudar" : "Pausar");
        btnDetener.setEnabled(est != ReproductorMP3.Estado.DETENIDO);
        btnCancelar.setEnabled(descargando);
        btnGuardar.setEnabled(archivoActual != null && !descargando);
    }

    private void mostrarError(String titulo, String detalle) {
        if (detalle == null || detalle.isBlank()) detalle = "Error desconocido";
        JOptionPane.showMessageDialog(this, detalle, titulo, JOptionPane.ERROR_MESSAGE);
    }

    // =====================================================================
    //  Modelo de la tabla
    // =====================================================================

    private static class ModeloCanciones extends AbstractTableModel {
        private static final String[] COLUMNAS = {"Titulo", "Artista", "Album", "Genero", "Duracion"};
        private List<Cancion> datos = List.of();

        void setDatos(List<Cancion> nuevos) {
            this.datos = nuevos;
            fireTableDataChanged();
        }

        @Override public int getRowCount()    { return datos.size(); }
        @Override public int getColumnCount() { return COLUMNAS.length; }
        @Override public String getColumnName(int c) { return COLUMNAS[c]; }

        @Override public Object getValueAt(int fila, int col) {
            Cancion c = datos.get(fila);
            return switch (col) {
                case 0 -> c.titulo();
                case 1 -> c.artista();
                case 2 -> c.album();
                case 3 -> c.genero();
                default -> c.duracionFormateada();
            };
        }
    }
}
