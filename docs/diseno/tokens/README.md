# Tokens de diseño

`tokens.json` recoge los tokens de la cabecera de `../DESIGN.md` en formato
[DTCG](https://www.designtokens.org/), más los de movimiento. Lo genera `../tools/tokens.py`; no se
edita a mano.

## Unidades

DTCG solo admite `px` y `rem` en las dimensiones, y `DESIGN.md` mide en `dp` y `sp`. Por eso:

- Las dimensiones salen en `px`, con 1 dp = 1 sp = 1 px en la densidad de referencia (mdpi).
- La medida original se guarda en `$extensions["com.wwii.compose"]`, por ejemplo `"44dp"`. El tema
  de Compose lee la unidad de ahí: `dp` para medidas, `sp` para tamaños de letra.
- En la tipografía, el interletrado de `DESIGN.md` va en `em`. En `$value` se pasa a `px` con el
  tamaño del estilo, y la extensión conserva el valor en `em`, que es lo que usa Compose. Las
  propiedades que DTCG no recoge, como `textTransform`, también van en la extensión.
- Los trazos discontinuos (`borderDash`) son `strokeStyle` con `dashArray` en `px`.

Ejemplo:

```json
"label-sm": {
  "$type": "typography",
  "$value": { "fontFamily": "Inter", "fontSize": "11px", "fontWeight": 600, "lineHeight": 1.2, "letterSpacing": "1.32px" },
  "$extensions": { "com.wwii.compose": { "fontSize": "11sp", "letterSpacing": "0.12em", "textTransform": "uppercase" } }
}
```

Los alias (`{colors.primary}`) heredan el tipo del token al que apuntan.
