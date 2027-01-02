// Sustituto mínimo del runtime del lienzo (support.js) para exportar artboards a PNG.
// Solo cubre lo que usan los mocks: {{ expr }} en texto y atributos, <sc-for> y <sc-if>,
// y el renderVals() del bloque <script data-dc-script>. No es el runtime real.
class DCLogic {}

function evalIn(expr, scope) {
  const keys = Object.keys(scope);
  return new Function(...keys, 'return (' + expr + ');')(...keys.map(k => scope[k]));
}

function interpolate(text, scope) {
  return text.replace(/\{\{\s*([\s\S]+?)\s*\}\}/g, (_, e) => {
    const v = evalIn(e, scope);
    return v == null ? '' : String(v);
  });
}

function single(attr) {
  const m = /^\s*\{\{\s*([\s\S]+?)\s*\}\}\s*$/.exec(attr || '');
  return m ? m[1] : null;
}

function render(node, scope) {
  for (const child of Array.from(node.childNodes)) {
    if (child.nodeType === Node.TEXT_NODE) {
      if (child.nodeValue.includes('{{')) child.nodeValue = interpolate(child.nodeValue, scope);
      continue;
    }
    if (child.nodeType !== Node.ELEMENT_NODE) continue;
    const tag = child.localName.toLowerCase();
    if (tag === 'sc-for') {
      const list = evalIn(single(child.getAttribute('list')), scope) || [];
      const as = child.getAttribute('as') || 'item';
      for (const item of list) {
        const holder = child.cloneNode(true);
        render(holder, Object.assign({}, scope, { [as]: item }));
        while (holder.firstChild) node.insertBefore(holder.firstChild, child);
      }
      child.remove();
      continue;
    }
    if (tag === 'sc-if') {
      if (evalIn(single(child.getAttribute('value')), scope)) {
        render(child, scope);
        while (child.firstChild) node.insertBefore(child.firstChild, child);
      }
      child.remove();
      continue;
    }
    for (const a of Array.from(child.attributes)) {
      if (a.value.includes('{{')) child.setAttribute(a.name, interpolate(a.value, scope));
    }
    render(child, scope);
  }
}

document.addEventListener('DOMContentLoaded', () => {
  const script = document.querySelector('script[data-dc-script]');
  let vals = {};
  if (script) {
    const Component = new Function('DCLogic', script.textContent + '\nreturn Component;')(DCLogic);
    const instance = new Component();
    vals = typeof instance.renderVals === 'function' ? instance.renderVals() : {};
  }
  const root = document.querySelector('x-dc');
  if (root) render(root, vals);
  document.documentElement.dataset.rendered = '1';
});
