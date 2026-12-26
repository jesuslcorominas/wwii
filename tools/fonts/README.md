# Fuente de los titulares

`headline_font.py` genera `ui/src/commonMain/composeResources/font/newspaper_headline.ttf`, la letra de la
cabecera y del titular en la portada del fin de partida. Sale de Playfair Display (SIL OFL 1.1).

La licencia reserva el nombre de la original: una versión modificada no puede llevarlo. Por eso el fichero y
su nombre interno son otros («Mesa de Mando Titulares»). Dentro conserva el aviso de copyright y la licencia, y
el texto completo está en `files/licenses/newspaper-headline-OFL.txt`.

## Qué recorta

- Un solo peso, 800, de los que tiene la fuente variable.
- Las letras latinas con sus marcas, que cubren español, inglés y los nombres de ciudades europeas, y la
  puntuación de un texto.
- El espaciado entre pares y las ligaduras. El resto de funciones tipográficas no se usa.

De 301 KB pasa a unos 54 KB.

## Cómo se repite

Hace falta `hb-subset`, de HarfBuzz (generada con la 14.2.0), y Python 3 sin paquetes.

1. Descarga `PlayfairDisplay[wght].ttf` de
   [google/fonts](https://github.com/google/fonts/tree/main/ofl/playfairdisplay), fuera del repositorio. La usada
   tiene este SHA-256: `c40f2293766a503bc70cce9e512ef844a4ccb7cbcde792fe2ea31d191917d8d6`.
2. Ejecuta, desde la raíz:

   ```bash
   python3 tools/fonts/headline_font.py <original.ttf> ui/src/commonMain/composeResources/font/newspaper_headline.ttf
   ```

`NewspaperFontTest` comprueba que la fuente tiene todos los caracteres de los titulares, de la cabecera y de
los nombres de los mapas, y que no lleva el nombre reservado. Si falla por un carácter nuevo, añádelo a
`CHARACTERS` y vuelve a generarla.
