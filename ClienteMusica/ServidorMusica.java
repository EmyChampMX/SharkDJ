import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * SERVIDOR del reproductor MP3 (Practica 2: control de flujo).
 *
 *   java ServidorMusica [puerto] [carpeta] [ventana] [probPerdida]
 *   java ServidorMusica 5000 mp3_servidor 8 0.0
 *
 *  - Lee los MP3 de la carpeta (y subcarpetas), obtiene titulo / artista / album / genero de las
 *    etiquetas ID3v1 / ID3v2 y los clasifica por genero y artista.
 *  - SOLICITUD_LISTA   -> manda un INFO_CANCION por cancion (vuelve a leer la carpeta, asi que se
 *                         pueden agregar canciones sin reiniciar el servidor).
 *  - SOLICITUD_CANCION -> transfiere el archivo con VENTANA DESLIZANTE y RETROCEDER-N:
 *        base      = primer paquete sin confirmar
 *        siguiente = proximo paquete a enviar
 *        se pueden tener hasta "ventana" paquetes sin confirmar
 *        ACK(n)    = el cliente ya tiene todos los paquetes < n  -> base = n
 *        si pasa el temporizador sin que avance la base -> siguiente = base (se reenvia la ventana)
 *  - Atiende varios clientes a la vez: un hilo por transferencia; el hilo principal es el unico que
 *    lee el socket y reparte los ACK segun la direccion IP:puerto del cliente.
 */
public class ServidorMusica {

    /** Lo que hay en la carpeta en este momento. */
    record Biblioteca(List<Cancion> canciones, Map<String, File> archivos) { }

    static DatagramSocket socket;
    static File carpeta;
    static int ventana = 8;
    static double probPerdida = 0.0;
    static int timeoutAckMs = 300;
    static final int MAX_TIMEOUTS = 20;       // 20 x 300 ms sin avanzar -> se abandona

    static volatile Biblioteca biblioteca = new Biblioteca(List.of(), Map.of());
    static final Map<String, Cancion> cacheTags = new HashMap<>();
    static final Map<String, Transferencia> transferencias = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        int puerto = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        carpeta = new File(args.length > 1 ? args[1] : "mp3_servidor");
        ventana = args.length > 2 ? Math.max(1, Integer.parseInt(args[2])) : 8;
        probPerdida = args.length > 3 ? Double.parseDouble(args[3]) : 0.0;

        if (!carpeta.isDirectory()) {
            System.out.println("Aviso: la carpeta '" + carpeta + "' no existe; se crea vacia.");
            carpeta.mkdirs();
        }
        escanear();

        socket = new DatagramSocket(puerto);
        System.out.println("Servidor escuchando en el puerto " + puerto + "  (ventana=" + ventana
                + ", timeout=" + timeoutAckMs + " ms, perdida simulada=" + probPerdida + ")");

        for (;;) {
            try {
                byte[] b = new byte[Protocolo.TAM_BUFFER];
                DatagramPacket p = new DatagramPacket(b, b.length);
                socket.receive(p);
                DataInputStream dis = new DataInputStream(new ByteArrayInputStream(p.getData(), 0, p.getLength()));
                int tipo = dis.readInt();
                String clave = p.getAddress().getHostAddress() + ":" + p.getPort();

                if (tipo == Protocolo.SOLICITUD_LISTA) {

                    escanear();
                    enviarLista(p.getAddress(), p.getPort());

                } else if (tipo == Protocolo.SOLICITUD_CANCION) {

                    solicitudCancion(dis.readUTF(), clave, p.getAddress(), p.getPort());

                } else if (tipo == Protocolo.ACK) {

                    int n = dis.readInt();
                    Transferencia t = transferencias.get(clave);
                    if (t != null) t.acks.offer(n);

                } else if (tipo == Protocolo.CANCELAR) {

                    Transferencia t = transferencias.get(clave);
                    if (t != null) {
                        System.out.println("[" + clave + "] cancelo la descarga");
                        t.cancelar();
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    // =====================================================================
    //  Biblioteca: lectura de ID3 y clasificacion
    // =====================================================================

    static void escanear() throws IOException {
        List<Cancion> lista = new ArrayList<>();
        Map<String, File> archivos = new HashMap<>();
        Path raiz = carpeta.toPath();

        List<Path> mp3s;
        try (Stream<Path> s = Files.walk(raiz)) {
            mp3s = s.filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase().endsWith(".mp3"))
                    .sorted().collect(Collectors.toList());
        }
        for (Path p : mp3s) {
            File f = p.toFile();
            if (f.length() == 0) continue;
            Path rel = raiz.relativize(p);
            String id = rel.toString().replace('\\', '/');
            if (id.length() > 200) {
                System.out.println("Se omite (ruta demasiado larga): " + id);
                continue;
            }
            String clave = id + "|" + f.length() + "|" + f.lastModified();
            Cancion c = cacheTags.get(clave);
            if (c == null) {
                String generoCarpeta = rel.getParent() == null ? null : rel.getParent().getFileName().toString();
                c = LectorID3.leer(f, id, generoCarpeta);
                cacheTags.put(clave, c);
            }
            lista.add(c);
            archivos.put(id, f);
        }

        // clasificacion: genero -> artista -> titulo
        Comparator<String> ci = String.CASE_INSENSITIVE_ORDER;
        lista.sort(Comparator.comparing(Cancion::genero, ci)
                .thenComparing(Cancion::artista, ci)
                .thenComparing(Cancion::titulo, ci));

        Biblioteca nueva = new Biblioteca(List.copyOf(lista), Map.copyOf(archivos));
        boolean cambio = !nueva.canciones().equals(biblioteca.canciones());
        biblioteca = nueva;
        if (cambio) imprimirBiblioteca(nueva);
    }

    static void imprimirBiblioteca(Biblioteca b) {
        System.out.println();
        System.out.println("=== Biblioteca: " + b.canciones().size() + " canciones ===");
        String generoActual = null;
        for (Cancion c : b.canciones()) {
            if (!c.genero().equals(generoActual)) {
                generoActual = c.genero();
                long n = b.canciones().stream().filter(x -> x.genero().equals(c.genero())).count();
                System.out.println("[" + generoActual + "] (" + n + ")");
            }
            System.out.println("    " + c.artista() + " - " + c.titulo() + "  (" + c.duracionFormateada() + ")");
        }
        Map<String, Long> porArtista = b.canciones().stream()
                .collect(Collectors.groupingBy(Cancion::artista, () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER),
                        Collectors.counting()));
        System.out.println("Artistas: " + porArtista);
        System.out.println();
    }

    // =====================================================================
    //  Lista de canciones
    // =====================================================================

    static void enviarLista(InetAddress dir, int pto) throws Exception {
        List<Cancion> canciones = biblioteca.canciones();
        System.out.println("[" + dir.getHostAddress() + ":" + pto + "] pidio la lista (" + canciones.size() + " canciones)");

        if (canciones.isEmpty()) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            dos.writeInt(Protocolo.INFO_CANCION);
            dos.writeInt(-1);
            dos.writeInt(0);                       // total = 0 -> no hay canciones
            for (int i = 0; i < 5; i++) dos.writeUTF("");
            dos.writeInt(0);
            dos.flush();
            enviar(baos.toByteArray(), dir, pto);
            return;
        }
        for (int i = 0; i < canciones.size(); i++) {
            Cancion c = canciones.get(i);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            dos.writeInt(Protocolo.INFO_CANCION);
            dos.writeInt(i);
            dos.writeInt(canciones.size());
            dos.writeUTF(c.id());
            dos.writeUTF(c.titulo());
            dos.writeUTF(c.artista());
            dos.writeUTF(c.album());
            dos.writeUTF(c.genero());
            dos.writeInt(c.duracionSeg());
            dos.flush();
            enviar(baos.toByteArray(), dir, pto);
            Thread.sleep(2);                       // para no saturar el buffer del cliente
        }
    }

    // =====================================================================
    //  Transferencia de una cancion (emisor Retroceder-N)
    // =====================================================================

    static void solicitudCancion(String id, String clave, InetAddress dir, int pto) throws Exception {
        Transferencia previa = transferencias.get(clave);
        if (previa != null) {
            if (previa.id.equals(id)) {
                System.out.println("[" + clave + "] solicitud repetida de '" + id + "': ya se esta enviando");
                return;
            }
            previa.cancelar();
        }
        File f = biblioteca.archivos().get(id);
        if (f == null) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            dos.writeInt(Protocolo.ERROR);
            dos.writeUTF("No existe la cancion '" + id + "' en el servidor");
            dos.flush();
            enviar(baos.toByteArray(), dir, pto);
            System.out.println("[" + clave + "] pidio una cancion inexistente: " + id);
            return;
        }
        Transferencia t = new Transferencia(clave, id, dir, pto, Files.readAllBytes(f.toPath()));
        transferencias.put(clave, t);
        Thread hilo = new Thread(t, "transferencia-" + clave);
        hilo.setDaemon(true);
        hilo.start();
    }

    static class Transferencia implements Runnable {
        final String clave, id;
        final InetAddress dir;
        final int pto;
        final byte[] datos;
        final int total;
        final BlockingQueue<Integer> acks = new LinkedBlockingQueue<>();
        volatile boolean cancelada = false;

        Transferencia(String clave, String id, InetAddress dir, int pto, byte[] datos) {
            this.clave = clave;
            this.id = id;
            this.dir = dir;
            this.pto = pto;
            this.datos = datos;
            this.total = (datos.length + Protocolo.TAM_DATOS - 1) / Protocolo.TAM_DATOS;
        }

        void cancelar() {
            cancelada = true;
            acks.offer(-1);                        // despierta al hilo si esta esperando
        }

        @Override
        public void run() {
            long t0 = System.currentTimeMillis();
            int base = 0, siguiente = 0, timeouts = 0, retransmisiones = 0;
            long ultimoAvance = System.currentTimeMillis();
            System.out.println("[" + clave + "] enviando '" + id + "' (" + datos.length + " bytes, "
                    + total + " paquetes, ventana " + ventana + ")");
            try {
                while (base < total && !cancelada) {
                    // 1) llenar la ventana
                    while (siguiente < base + ventana && siguiente < total) {
                        enviarDatos(siguiente);
                        siguiente++;
                    }
                    // 2) esperar un ACK, pero no mas alla del temporizador
                    long espera = ultimoAvance + timeoutAckMs - System.currentTimeMillis();
                    Integer ack = espera > 0 ? acks.poll(espera, TimeUnit.MILLISECONDS) : null;

                    if (ack != null && ack > base && ack <= total) {
                        base = ack;                // ACK acumulativo: la ventana se desliza
                        if (siguiente < base) siguiente = base;
                        ultimoAvance = System.currentTimeMillis();
                        timeouts = 0;
                    }
                    // un ACK repetido (ack == base) se ignora: Retroceder-N espera al temporizador

                    // 3) temporizador: no avanzo la base -> retroceder a la base
                    if (!cancelada && base < total
                            && System.currentTimeMillis() - ultimoAvance >= timeoutAckMs) {
                        if (++timeouts > MAX_TIMEOUTS) {
                            System.out.println("[" + clave + "] el cliente dejo de responder; se abandona '" + id + "'");
                            return;
                        }
                        System.out.println("[" + clave + "] timeout: retrocedo al paquete " + base
                                + " (habia enviado hasta el " + (siguiente - 1) + ")");
                        siguiente = base;
                        retransmisiones++;
                        ultimoAvance = System.currentTimeMillis();
                    }
                }
                if (base >= total) {
                    System.out.println("[" + clave + "] '" + id + "' completa en "
                            + (System.currentTimeMillis() - t0) + " ms (" + retransmisiones + " retrocesos)");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                transferencias.remove(clave, this);
            }
        }

        void enviarDatos(int seq) throws Exception {
            if (Math.random() < probPerdida) {
                System.out.println("[simulado] el servidor pierde el paquete " + seq);
                return;
            }
            int ini = seq * Protocolo.TAM_DATOS;
            int len = Math.min(Protocolo.TAM_DATOS, datos.length - ini);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            dos.writeInt(Protocolo.DATOS);
            dos.writeInt(seq);
            dos.writeInt(total);
            dos.writeLong(datos.length);
            dos.writeInt(len);
            dos.write(datos, ini, len);
            dos.flush();
            enviar(baos.toByteArray(), dir, pto);
        }
    }

    static void enviar(byte[] b, InetAddress dir, int pto) throws Exception {
        socket.send(new DatagramPacket(b, b.length, dir, pto));
    }
}
