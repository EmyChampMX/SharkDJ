import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee la informacion de un MP3 sin librerias externas:
 *   - ID3v2 (v2.2, v2.3 y v2.4) al principio del archivo: titulo, artista, album, genero
 *   - ID3v1 (ultimos 128 bytes) como respaldo
 *   - duracion: cabecera Xing/Info si existe; si no, estimada por el bitrate (CBR)
 *
 * Si algo no viene en las etiquetas se usa el nombre del archivo ("Artista - Titulo.mp3")
 * y, para el genero, el nombre de la carpeta donde esta el archivo.
 */
public class LectorID3 {

    static final int MAX_TEXTO = 100;   // para que cada INFO_CANCION quepa en un datagrama

    /** Generos de ID3v1 (0-79) mas las extensiones de Winamp (80-125). */
    static final String[] GENEROS = {
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal",
        "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial",
        "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk",
        "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic",
        "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
        "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret", "New Wave", "Psychadelic", "Rave", "Showtunes",
        "Trailer", "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
        "Folk", "Folk-Rock", "National Folk", "Swing", "Fast Fusion", "Bebob", "Latin", "Revival", "Celtic", "Bluegrass",
        "Avantgarde", "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock", "Big Band", "Chorus", "Easy Listening", "Acoustic",
        "Humour", "Speech", "Chanson", "Opera", "Chamber Music", "Sonata", "Symphony", "Booty Bass", "Primus", "Porn Groove",
        "Satire", "Slow Jam", "Club", "Tango", "Samba", "Folklore", "Ballad", "Power Ballad", "Rhythmic Soul", "Freestyle",
        "Duet", "Punk Rock", "Drum Solo", "A capella", "Euro-House", "Dance Hall"
    };

    static final int[] BITRATE_MPEG1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    static final int[] BITRATE_MPEG2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};

    /**
     * @param f             archivo .mp3
     * @param id            identificador que se manda al cliente (ruta relativa)
     * @param generoCarpeta genero deducido de la carpeta, o null
     */
    public static Cancion leer(File f, String id, String generoCarpeta) {
        String titulo = null, artista = null, album = null, genero = null;
        int duracion = 0;

        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long largo = raf.length();
            long inicioAudio = 0;
            long finAudio = largo;

            // ---------- ID3v2 (al principio) ----------
            if (largo >= 10) {
                byte[] cab = new byte[10];
                raf.seek(0);
                raf.readFully(cab);
                if (cab[0] == 'I' && cab[1] == 'D' && cab[2] == '3') {
                    int version = cab[3] & 0xFF;
                    int flags = cab[5] & 0xFF;
                    long tam = sincroseguro(cab, 6);
                    inicioAudio = 10 + tam + ((version == 4 && (flags & 0x10) != 0) ? 10 : 0);
                    String[] v2 = leerV2(raf, version, flags, 10 + tam);
                    titulo = v2[0];
                    artista = v2[1];
                    album = v2[2];
                    genero = v2[3];
                }
            }

            // ---------- ID3v1 (ultimos 128 bytes) ----------
            if (largo >= 128 + inicioAudio) {
                byte[] t = new byte[128];
                raf.seek(largo - 128);
                raf.readFully(t);
                if (t[0] == 'T' && t[1] == 'A' && t[2] == 'G') {
                    finAudio = largo - 128;
                    if (vacio(titulo))  titulo  = limpiar(new String(t, 3, 30, StandardCharsets.ISO_8859_1));
                    if (vacio(artista)) artista = limpiar(new String(t, 33, 30, StandardCharsets.ISO_8859_1));
                    if (vacio(album))   album   = limpiar(new String(t, 63, 30, StandardCharsets.ISO_8859_1));
                    if (vacio(genero))  genero  = porNumero(t[127] & 0xFF);
                }
            }

            duracion = duracion(raf, inicioAudio, finAudio);
        } catch (Exception e) {
            System.out.println("Aviso: no se pudieron leer las etiquetas de " + f.getName() + " (" + e + ")");
        }

        // ---------- respaldos ----------
        String nombre = f.getName().replaceFirst("(?i)\\.mp3$", "");
        if (vacio(titulo)) {
            titulo = nombre;
            int sep = nombre.indexOf(" - ");
            if (vacio(artista) && sep > 0) {
                artista = nombre.substring(0, sep).trim();
                titulo = nombre.substring(sep + 3).trim();
            }
        }
        if (vacio(artista)) artista = "Desconocido";
        if (album == null) album = "";
        if (vacio(genero)) genero = vacio(generoCarpeta) ? "Sin clasificar" : generoCarpeta;

        return new Cancion(id, recortar(titulo), recortar(artista), recortar(album), recortar(genero), duracion);
    }

    // =====================================================================
    //  ID3v2
    // =====================================================================

    /** Devuelve {titulo, artista, album, genero}; lo que no encuentre queda en null. */
    private static String[] leerV2(RandomAccessFile raf, int version, int flags, long fin) throws IOException {
        String[] r = new String[4];
        if (version < 2 || version > 4) return r;
        long pos = 10;

        // cabecera extendida (v2.3 / v2.4): se salta
        if (version >= 3 && (flags & 0x40) != 0) {
            byte[] e = new byte[4];
            raf.seek(10);
            raf.readFully(e);
            pos += (version == 4) ? sincroseguro(e, 0) : (leerInt(e, 0) + 4L);
        }

        int tamCab = (version == 2) ? 6 : 10;
        while (pos + tamCab <= fin) {
            byte[] fh = new byte[tamCab];
            raf.seek(pos);
            raf.readFully(fh);
            if (fh[0] == 0) break;                                  // relleno
            String fid;
            long tam;
            if (version == 2) {
                fid = new String(fh, 0, 3, StandardCharsets.ISO_8859_1);
                tam = ((fh[3] & 0xFF) << 16) | ((fh[4] & 0xFF) << 8) | (fh[5] & 0xFF);
            } else {
                fid = new String(fh, 0, 4, StandardCharsets.ISO_8859_1);
                tam = (version == 4) ? sincroseguro(fh, 4) : leerInt(fh, 4);
            }
            pos += tamCab;
            if (tam <= 0 || pos + tam > fin) break;

            int campo = campoDe(fid);
            if (campo >= 0 && tam < 4096 && r[campo] == null) {
                byte[] datos = new byte[(int) tam];
                raf.seek(pos);
                raf.readFully(datos);
                String texto = decodificar(datos);
                r[campo] = (campo == 3) ? generoDeTexto(texto) : texto;
            }
            pos += tam;                                             // las imagenes (APIC) etc. se saltan
        }
        return r;
    }

    /** 0 = titulo, 1 = artista, 2 = album, 3 = genero, -1 = otro frame. */
    private static int campoDe(String id) {
        switch (id) {
            case "TIT2": case "TT2": return 0;
            case "TPE1": case "TP1": return 1;
            case "TALB": case "TAL": return 2;
            case "TCON": case "TCO": return 3;
            default: return -1;
        }
    }

    private static String decodificar(byte[] d) {
        if (d.length < 2) return "";
        Charset cs;
        switch (d[0]) {
            case 1:  cs = StandardCharsets.UTF_16;    break;   // con BOM
            case 2:  cs = StandardCharsets.UTF_16BE;  break;
            case 3:  cs = StandardCharsets.UTF_8;     break;
            default: cs = StandardCharsets.ISO_8859_1;
        }
        return limpiar(new String(d, 1, d.length - 1, cs));
    }

    /** TCON puede venir como "(17)", "(17)Rock", "17" o "Rock". */
    private static String generoDeTexto(String t) {
        if (t == null) return null;
        Matcher m = Pattern.compile("^\\((\\d{1,3})\\)(.*)$").matcher(t);
        if (m.matches()) {
            String resto = m.group(2).trim();
            if (!resto.isEmpty() && !resto.startsWith("(")) return resto;
            return porNumero(Integer.parseInt(m.group(1)));
        }
        if (t.matches("\\d{1,3}")) return porNumero(Integer.parseInt(t));
        return t;
    }

    private static String porNumero(int n) {
        return (n >= 0 && n < GENEROS.length) ? GENEROS[n] : null;
    }

    // =====================================================================
    //  Duracion
    // =====================================================================

    private static int duracion(RandomAccessFile raf, long inicio, long fin) throws IOException {
        int n = (int) Math.min(16384, fin - inicio);
        if (n < 8) return 0;
        byte[] b = new byte[n];
        raf.seek(inicio);
        raf.readFully(b);

        for (int i = 0; i + 4 <= n; i++) {
            if ((b[i] & 0xFF) != 0xFF || (b[i + 1] & 0xE0) != 0xE0) continue;
            int ver = (b[i + 1] >> 3) & 3;          // 3 = MPEG1, 2 = MPEG2, 0 = MPEG2.5
            int capa = (b[i + 1] >> 1) & 3;         // 1 = Layer III
            int brIdx = (b[i + 2] >> 4) & 0xF;
            int srIdx = (b[i + 2] >> 2) & 3;
            if (ver == 1 || capa != 1 || brIdx == 0 || brIdx == 15 || srIdx == 3) continue;

            boolean mpeg1 = (ver == 3);
            int bitrate = (mpeg1 ? BITRATE_MPEG1 : BITRATE_MPEG2)[brIdx] * 1000;
            int[] tasas = mpeg1 ? new int[]{44100, 48000, 32000}
                        : ver == 2 ? new int[]{22050, 24000, 16000}
                        : new int[]{11025, 12000, 8000};
            int sr = tasas[srIdx];
            int muestras = mpeg1 ? 1152 : 576;
            boolean mono = ((b[i + 3] >> 6) & 3) == 3;
            int lado = mpeg1 ? (mono ? 17 : 32) : (mono ? 9 : 17);

            // cabecera Xing / Info: trae el numero exacto de frames
            int x = i + 4 + lado;
            if (x + 12 <= n) {
                String marca = new String(b, x, 4, StandardCharsets.ISO_8859_1);
                if (marca.equals("Xing") || marca.equals("Info")) {
                    long banderas = leerInt(b, x + 4);
                    if ((banderas & 1) != 0) {
                        long frames = leerInt(b, x + 8);
                        return (int) Math.round((double) frames * muestras / sr);
                    }
                }
            }
            // si no, se estima suponiendo bitrate constante
            return (int) Math.round((fin - inicio - i) * 8.0 / bitrate);
        }
        return 0;
    }

    // =====================================================================
    //  Auxiliares
    // =====================================================================

    private static long sincroseguro(byte[] b, int off) {
        return ((long) (b[off] & 0x7F) << 21) | ((b[off + 1] & 0x7F) << 14)
             | ((b[off + 2] & 0x7F) << 7) | (b[off + 3] & 0x7F);
    }

    private static long leerInt(byte[] b, int off) {
        return ((long) (b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
             | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String limpiar(String s) {
        s = s.replace("\uFEFF", "");
        int fin = s.length();
        while (fin > 0 && (s.charAt(fin - 1) == '\0' || s.charAt(fin - 1) == ' ')) fin--;
        return s.substring(0, fin).replace("\0", ", ").trim();
    }

    private static String recortar(String s) {
        return s.length() <= MAX_TEXTO ? s : s.substring(0, MAX_TEXTO);
    }
}
