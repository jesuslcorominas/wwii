# Tokens de diseño

`tokens.json` recoge los tokens de la cabecera de `../DESIGN.md` en formato
[DTCG](https://www.designtokens.org/), versión estable
[2025.10](https://www.designtokens.org/tr/2025.10/) (módulos Format y Color), más los de movimiento.
Lo genera `../tools/tokens.py`; no se edita a mano.

## Forma de los valores

- **Colores**: objeto en sRGB, con los componentes entre 0 y 1 y el hexadecimal al lado, por ejemplo
  `{"colorSpace": "srgb", "components": [0.851, 0.6431, 0.2549], "hex": "#d9a441"}`. El
  transparente es negro con `"alpha": 0`.
- **Dimensiones**: objeto `{"value": 44, "unit": "px"}`. También cada tramo de `dashArray` y el
  `fontSize` y `letterSpacing` de la tipografía.
- **Duraciones**: objeto `{"value": 250, "unit": "ms"}`.
- **Tipografía**: los cinco campos que exige DTCG (`fontFamily`, `fontSize`, `fontWeight`,
  `letterSpacing` y `lineHeight`). Si `DESIGN.md` no da interletrado, sale 0 px, que es lo mismo que
  no tenerlo. `lineHeight` es un multiplicador del tamaño de letra.

## Unidades

DTCG solo admite `px` y `rem` en las dimensiones, y `DESIGN.md` mide en `dp` y `sp`. Por eso:

- Las dimensiones salen en `px`, con 1 dp = 1 sp = 1 px en la densidad de referencia (mdpi).
- La medida original se guarda en `$extensions["com.wwii.compose"]`, por ejemplo `"44dp"`. El tema
  de Compose lee la unidad de ahí: `dp` para medidas, `sp` para tamaños de letra.
- En la tipografía, el interletrado de `DESIGN.md` va en `em`. En `$value` se pasa a `px` con el
  tamaño del estilo, y la extensión conserva el valor en `em`, que es lo que usa Compose. Las
  propiedades que DTCG no recoge, como `textTransform` o `fontStyle`, también van en la extensión.
- El código de las fichas (`counter-code`) se mide en unidades de la rejilla de 64 de la ficha:
  `$value` lo da en `px` sobre una ficha de 64 px, y la extensión guarda `"11.5/64"` para que se
  escale con el tamaño de la ficha en pantalla.
- Los trazos discontinuos (`borderDash`) son `strokeStyle` con `dashArray` en `px`.

Ejemplo:

```json
"label-sm": {
  "$type": "typography",
  "$value": {
    "fontFamily": "Inter",
    "fontSize": { "value": 11, "unit": "px" },
    "fontWeight": 600,
    "letterSpacing": { "value": 1.32, "unit": "px" },
    "lineHeight": 1.2
  },
  "$extensions": { "com.wwii.compose": { "fontSize": "11sp", "letterSpacing": "0.12em", "textTransform": "uppercase" } }
}
```

Los alias (`{colors.primary}`) heredan el tipo del token al que apuntan.

## Validación

`../tools/validate_tokens.py` comprueba el fichero contra DTCG 2025.10: tipos, forma de cada valor,
nombres y alias. Con `--design` comprueba además que el fichero es exactamente lo que genera
`tokens.py` desde `DESIGN.md`. La CI lo ejecuta en cada PR (job `lint`).

El validador es más estricto que DTCG en un punto: no admite `$extends` (herencia de grupos),
`$root` (token raíz de un grupo) ni referencias `$ref` (JSON Pointer). `tokens.py` no los genera; si
algún día hacen falta, hay que enseñárselos antes al validador, porque un fichero que los use daría
error aunque sea válido según la especificación.

Desde la raíz del repo:

```bash
python3 docs/diseno/tools/validate_tokens.py docs/diseno/tokens/tokens.json --design docs/diseno/DESIGN.md
```
