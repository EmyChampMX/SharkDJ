# SharkDJ — Reproductor MP3 por UDP (Práctica 2: control de flujo)

Cliente con interfaz gráfica + servidor, en Java, usando **datagramas (UDP)** con
**Ventana Deslizante** y **Retroceder-N** para transmitir los MP3 de forma confiable.

## Archivos
| Archivo | Qué hace |
|---|---|
| `ServidorMusica.java` | **Servidor**: lee los MP3, clasifica por género/artista y los envía con Retroceder-N |
| `LectorID3.java` | Lee etiquetas ID3v1 / ID3v2 (título, artista, álbum, género) y estima la duración |
| `ClienteMusica.java` | **Cliente**: hilo receptor, receptor Retroceder-N, reintentos |
| `Protocolo.java` | Tipos de mensaje y formato de cada datagrama (cliente y servidor lo comparten) |
| `VentanaConexion` / `PanelConexion` | Ventana de conexión (imagen, IP, puerto) |
| `VentanaReproductor` / `PanelReproductor` | Ventana principal (búsqueda, géneros, tabla, controles, descarga) |
| `ReproductorMP3.java` | Reproducir / pausar / detener con JLayer |
| `Tema`, `BotonAcento`, `ChipFiltro`, `ImagenBanner` | Tema oscuro y componentes visuales |
| `Cancion.java` | Datos de una canción |
| `sharkdj.jpg` | Imagen del tiburón (debe estar en la carpeta desde donde se ejecuta) |

## Compilar y ejecutar
Requiere JDK 17+ y `jlayer.jar` en esta carpeta.
```
javac -encoding UTF-8 -cp jlayer.jar *.java
```
Linux/Mac (en Windows cambiar `:` por `;`):
```
java -cp ".:jlayer.jar" ServidorMusica 5000 mp3_servidor 8     # terminal 1: servidor
java -cp ".:jlayer.jar" ClienteMusica                          # terminal 2: cliente
```
Parámetros del servidor: `[puerto] [carpeta] [ventana] [probPerdida]` (por defecto `5000 mp3_servidor 8 0.0`).

## Servidor: biblioteca de canciones
- Pon los MP3 en `mp3_servidor/` (se leen también las subcarpetas).
- Título, artista, álbum y género salen de las etiquetas **ID3v2** (v2.2, v2.3, v2.4) o **ID3v1**.
- Si faltan: el título sale del nombre del archivo (`Artista - Titulo.mp3` también separa el artista) y
  el género, del nombre de la subcarpeta (o "Sin clasificar").
- Al arrancar imprime la biblioteca clasificada por género y artista.
- El botón **Actualizar lista** del cliente vuelve a leer la carpeta: se pueden agregar canciones sin reiniciar.
- Atiende varios clientes a la vez.
- Los MP3 no se suben a GitHub (`.gitignore`).

## Demostrar Retroceder-N
Se puede simular pérdida de paquetes (valor entre 0 y 1):
```
java -cp ".:jlayer.jar" ServidorMusica 5000 mp3_servidor 8 0.1   # el servidor pierde 10% de los paquetes que envía
java -cp ".:jlayer.jar" ClienteMusica 0.1                        # el cliente descarta 10% de los que recibe
```
En la consola del servidor aparece `timeout: retrocedo al paquete N`, y en la del cliente
`Paquete X fuera de orden (esperaba N): se descarta`. Con pérdidas altas la descarga tarda más (es lo esperado).

## Protocolo (resumen; detalle en el comentario de `Protocolo.java`)
| Dirección | Mensaje | Campos |
|---|---|---|
| C → S | `SOLICITUD_LISTA` | — |
| C → S | `SOLICITUD_CANCION` | UTF id |
| C → S | `ACK` | int siguienteEsperado (acumulativo) |
| C → S | `CANCELAR` | — |
| S → C | `INFO_CANCION` | int índice, int total, UTF id, título, artista, álbum, género, int duración |
| S → C | `DATOS` | int seq, int totalPaquetes, long tamArchivo, int len, bytes |
| S → C | `ERROR` | UTF mensaje |

Retroceder-N: el servidor puede tener hasta `ventana` paquetes sin confirmar; `ACK(n)` confirma todo lo anterior a `n`
y desliza la ventana. El cliente solo acepta el paquete que espera y descarta los demás. Si vence el temporizador sin que
avance la base, el servidor vuelve a enviar desde la base.
