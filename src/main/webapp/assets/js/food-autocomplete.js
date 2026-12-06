/*
 * Autocompletamento alimenti condiviso (Dispensa e Lista della Spesa).
 * Markup atteso (tutti gli attributi data-* dentro un contenitore [data-food-autocomplete]):
 *   [data-fa-category]  <select> opzionale "Tipologia" (senza name: non viene inviato)
 *   [data-fa-name]      <input type="text"> del nome (resta testo libero; name POST invariato)
 *   [data-fa-quantity]  <input type="number"> della quantita' (placeholder aggiornato in base all'unita')
 *   [data-fa-unit]      suffisso unita' (g / ml / pz) dell'input-group
 *   [data-fa-list]      <ul class="fa-menu" hidden> riempita con i suggerimenti (dropdown custom)
 * Catalogo offline: stessi alimenti di seed.sql + alimenti comuni; nessuna chiamata di rete.
 */
(function () {
  'use strict';

  var MAX_SUGGESTIONS = 12;
  var DEFAULT_UNIT = 'g';
  var PLACEHOLDERS = { g: 'es. 250', ml: 'es. 200', pz: 'es. 2' };

  var CATALOG = [
    { name: 'Acciughe', category: 'pesce', unit: 'g' },
    { name: 'Aceto balsamico', category: 'dispensa', unit: 'ml' },
    { name: 'Aceto di mele', category: 'dispensa', unit: 'ml' },
    { name: 'Acqua naturale', category: 'dispensa', unit: 'ml' },
    { name: 'Aglio', category: 'verdure', unit: 'g' },
    { name: 'Albicocche', category: 'frutta', unit: 'g' },
    { name: 'Ananas', category: 'frutta', unit: 'g' },
    { name: 'Anguria', category: 'frutta', unit: 'g' },
    { name: 'Arancia', category: 'frutta', unit: 'pz' },
    { name: 'Avocado', category: 'frutta', unit: 'pz' },
    { name: 'Banana', category: 'frutta', unit: 'pz' },
    { name: 'Bevanda di avena', category: 'dispensa', unit: 'ml' },
    { name: 'Bevanda di soia', category: 'dispensa', unit: 'ml' },
    { name: 'Bietole', category: 'verdure', unit: 'g' },
    { name: 'Biscotti secchi', category: 'dispensa', unit: 'g' },
    { name: 'Bistecca di manzo', category: 'carne', unit: 'g' },
    { name: 'Branzino', category: 'pesce', unit: 'g' },
    { name: 'Bresaola', category: 'carne', unit: 'g' },
    { name: 'Broccoli', category: 'verdure', unit: 'g' },
    { name: 'Brodo vegetale', category: 'dispensa', unit: 'ml' },
    { name: 'Burro', category: 'latticini', unit: 'g' },
    { name: 'Burro di arachidi', category: 'dispensa', unit: 'g' },
    { name: 'Caffe espresso', category: 'dispensa', unit: 'ml' },
    { name: 'Calamari', category: 'pesce', unit: 'g' },
    { name: 'Carciofi', category: 'verdure', unit: 'pz' },
    { name: 'Carne macinata di manzo', category: 'carne', unit: 'g' },
    { name: 'Carote', category: 'verdure', unit: 'g' },
    { name: 'Cavolfiore', category: 'verdure', unit: 'g' },
    { name: 'Ceci in scatola', category: 'legumi', unit: 'g' },
    { name: 'Cetrioli', category: 'verdure', unit: 'g' },
    { name: 'Ciliegie', category: 'frutta', unit: 'g' },
    { name: 'Cioccolato fondente 70%', category: 'dispensa', unit: 'g' },
    { name: 'Cipolla', category: 'verdure', unit: 'g' },
    { name: 'Cipollotto', category: 'verdure', unit: 'g' },
    { name: 'Concentrato di pomodoro', category: 'dispensa', unit: 'g' },
    { name: 'Cornflakes', category: 'pasta', unit: 'g' },
    { name: 'Cosce di pollo', category: 'carne', unit: 'g' },
    { name: 'Couscous', category: 'pasta', unit: 'g' },
    { name: 'Cozze', category: 'pesce', unit: 'g' },
    { name: 'Crema spalmabile alle nocciole', category: 'dispensa', unit: 'g' },
    { name: 'Edamame', category: 'legumi', unit: 'g' },
    { name: 'Fagioli borlotti', category: 'legumi', unit: 'g' },
    { name: 'Fagioli cannellini', category: 'legumi', unit: 'g' },
    { name: 'Fagioli neri', category: 'legumi', unit: 'g' },
    { name: 'Fagiolini', category: 'verdure', unit: 'g' },
    { name: 'Farina 00', category: 'pasta', unit: 'g' },
    { name: 'Farro', category: 'pasta', unit: 'g' },
    { name: 'Fave', category: 'legumi', unit: 'g' },
    { name: 'Fesa di tacchino', category: 'carne', unit: 'g' },
    { name: 'Feta', category: 'latticini', unit: 'g' },
    { name: 'Fette biscottate', category: 'pasta', unit: 'pz' },
    { name: 'Fichi', category: 'frutta', unit: 'pz' },
    { name: 'Filetto di merluzzo', category: 'pesce', unit: 'g' },
    { name: 'Finocchi', category: 'verdure', unit: 'g' },
    { name: 'Fiocchi di avena', category: 'pasta', unit: 'g' },
    { name: 'Formaggio spalmabile', category: 'latticini', unit: 'g' },
    { name: 'Fragole', category: 'frutta', unit: 'g' },
    { name: 'Funghi champignon', category: 'verdure', unit: 'g' },
    { name: 'Fusilli', category: 'pasta', unit: 'g' },
    { name: 'Gallette di riso', category: 'pasta', unit: 'pz' },
    { name: 'Gamberi', category: 'pesce', unit: 'g' },
    { name: 'Gorgonzola', category: 'latticini', unit: 'g' },
    { name: 'Grana Padano', category: 'latticini', unit: 'g' },
    { name: 'Hamburger di manzo', category: 'carne', unit: 'pz' },
    { name: 'Hummus', category: 'legumi', unit: 'g' },
    { name: 'Insalata lattuga', category: 'verdure', unit: 'g' },
    { name: 'Kefir', category: 'latticini', unit: 'ml' },
    { name: 'Kiwi', category: 'frutta', unit: 'pz' },
    { name: 'Latte', category: 'latticini', unit: 'ml' },
    { name: 'Latte di soia', category: 'latticini', unit: 'ml' },
    { name: 'Lenticchie', category: 'legumi', unit: 'g' },
    { name: 'Lenticchie rosse', category: 'legumi', unit: 'g' },
    { name: 'Lievito di birra', category: 'dispensa', unit: 'g' },
    { name: 'Limone', category: 'frutta', unit: 'pz' },
    { name: 'Lonza di maiale', category: 'carne', unit: 'g' },
    { name: 'Mais in scatola', category: 'verdure', unit: 'g' },
    { name: 'Mandarini', category: 'frutta', unit: 'pz' },
    { name: 'Mandorle', category: 'dispensa', unit: 'g' },
    { name: 'Marmellata di fragole', category: 'dispensa', unit: 'g' },
    { name: 'Mascarpone', category: 'latticini', unit: 'g' },
    { name: 'Mela', category: 'frutta', unit: 'pz' },
    { name: 'Melanzane', category: 'verdure', unit: 'g' },
    { name: 'Melone', category: 'frutta', unit: 'g' },
    { name: 'Merluzzo surgelato', category: 'pesce', unit: 'g' },
    { name: 'Miele', category: 'dispensa', unit: 'g' },
    { name: 'Mirtilli', category: 'frutta', unit: 'g' },
    { name: 'Mortadella', category: 'carne', unit: 'g' },
    { name: 'Mozzarella', category: 'latticini', unit: 'g' },
    { name: 'Noci sgusciate', category: 'dispensa', unit: 'g' },
    { name: 'Olio di semi', category: 'dispensa', unit: 'ml' },
    { name: 'Olio EVO', category: 'dispensa', unit: 'ml' },
    { name: 'Orata', category: 'pesce', unit: 'g' },
    { name: 'Origano', category: 'dispensa', unit: 'g' },
    { name: 'Orzo perlato', category: 'pasta', unit: 'g' },
    { name: 'Pancetta a cubetti', category: 'carne', unit: 'g' },
    { name: 'Pane bianco', category: 'pasta', unit: 'g' },
    { name: 'Pane Integrale', category: 'pasta', unit: 'g' },
    { name: 'Pangrattato', category: 'dispensa', unit: 'g' },
    { name: 'Panna da cucina', category: 'latticini', unit: 'ml' },
    { name: 'Parmigiano Reggiano', category: 'latticini', unit: 'g' },
    { name: 'Passata di pomodoro', category: 'verdure', unit: 'ml' },
    { name: 'Pasta', category: 'pasta', unit: 'g' },
    { name: 'Pasta integrale', category: 'pasta', unit: 'g' },
    { name: 'Patate', category: 'verdure', unit: 'g' },
    { name: 'Pelati', category: 'verdure', unit: 'g' },
    { name: 'Penne rigate', category: 'pasta', unit: 'g' },
    { name: 'Pepe nero', category: 'dispensa', unit: 'g' },
    { name: 'Peperoni', category: 'verdure', unit: 'g' },
    { name: 'Pera', category: 'frutta', unit: 'pz' },
    { name: 'Pesca', category: 'frutta', unit: 'pz' },
    { name: 'Pesto alla genovese', category: 'dispensa', unit: 'g' },
    { name: 'Petto di pollo', category: 'carne', unit: 'g' },
    { name: 'Petto di tacchino', category: 'carne', unit: 'g' },
    { name: 'Piadina', category: 'pasta', unit: 'pz' },
    { name: 'Piselli surgelati', category: 'legumi', unit: 'g' },
    { name: 'Pistacchi sgusciati', category: 'dispensa', unit: 'g' },
    { name: 'Polenta istantanea', category: 'pasta', unit: 'g' },
    { name: 'Pomodori', category: 'verdure', unit: 'g' },
    { name: 'Pomodorini', category: 'verdure', unit: 'g' },
    { name: 'Prosciutto cotto', category: 'carne', unit: 'g' },
    { name: 'Prosciutto crudo', category: 'carne', unit: 'g' },
    { name: 'Prugne', category: 'frutta', unit: 'pz' },
    { name: 'Quinoa', category: 'pasta', unit: 'g' },
    { name: 'Radicchio', category: 'verdure', unit: 'g' },
    { name: 'Ricotta vaccina', category: 'latticini', unit: 'g' },
    { name: 'Rigatoni', category: 'pasta', unit: 'g' },
    { name: 'Riso Basmati', category: 'pasta', unit: 'g' },
    { name: 'Riso Carnaroli', category: 'pasta', unit: 'g' },
    { name: 'Rucola', category: 'verdure', unit: 'g' },
    { name: 'Sale fino', category: 'dispensa', unit: 'g' },
    { name: 'Sale grosso', category: 'dispensa', unit: 'g' },
    { name: 'Salmone affumicato', category: 'pesce', unit: 'g' },
    { name: 'Salmone fresco', category: 'pesce', unit: 'g' },
    { name: 'Salsa di soia', category: 'dispensa', unit: 'ml' },
    { name: 'Salsiccia di maiale', category: 'carne', unit: 'g' },
    { name: 'Scamorza', category: 'latticini', unit: 'g' },
    { name: 'Sedano', category: 'verdure', unit: 'g' },
    { name: 'Sgombro in scatola', category: 'pesce', unit: 'g' },
    { name: 'Spaghetti', category: 'pasta', unit: 'g' },
    { name: 'Speck', category: 'carne', unit: 'g' },
    { name: 'Spinaci', category: 'verdure', unit: 'g' },
    { name: 'Stracchino', category: 'latticini', unit: 'g' },
    { name: 'Succo di arancia', category: 'dispensa', unit: 'ml' },
    { name: 'Tagliatelle', category: 'pasta', unit: 'g' },
    { name: 'Te verde', category: 'dispensa', unit: 'ml' },
    { name: 'Tofu al naturale', category: 'legumi', unit: 'g' },
    { name: 'Tonno fresco', category: 'pesce', unit: 'g' },
    { name: 'Tonno in scatola', category: 'pesce', unit: 'g' },
    { name: 'Tonno sott\'olio', category: 'pesce', unit: 'g' },
    { name: 'Uova', category: 'latticini', unit: 'pz' },
    { name: 'Uova di gallina', category: 'latticini', unit: 'pz' },
    { name: 'Uva', category: 'frutta', unit: 'g' },
    { name: 'Wurstel', category: 'carne', unit: 'pz' },
    { name: 'Yogurt bianco naturale', category: 'latticini', unit: 'g' },
    { name: 'Yogurt Greco alla Vaniglia', category: 'latticini', unit: 'g' },
    { name: 'Zucca', category: 'verdure', unit: 'g' },
    { name: 'Zucchero di canna', category: 'dispensa', unit: 'g' },
    { name: 'Zucchero semolato', category: 'dispensa', unit: 'g' },
    { name: 'Zucchine', category: 'verdure', unit: 'g' },
    { name: 'Zucchine trifolate', category: 'verdure', unit: 'g' }
  ];

  function normalize(text) {
    var t = String(text || '').toLowerCase().trim();
    return t.normalize ? t.normalize('NFD').replace(/[\u0300-\u036f]/g, '') : t;
  }

  var INDEX = CATALOG.map(function (f) {
    return { name: f.name, category: f.category, unit: f.unit, key: normalize(f.name) };
  });

  function suggest(query, category) {
    var q = normalize(query);
    var starts = [];
    var contains = [];
    INDEX.forEach(function (f) {
      if (category && category !== 'all' && f.category !== category) { return; }
      if (q === '') { return; }
      if (f.key.indexOf(q) === 0) {
        starts.push(f);
      } else if (f.key.indexOf(q) > -1) {
        contains.push(f);
      }
    });
    return starts.concat(contains).slice(0, MAX_SUGGESTIONS);
  }

  function findExact(name) {
    var key = normalize(name);
    for (var i = 0; i < INDEX.length; i++) {
      if (INDEX[i].key === key) { return INDEX[i]; }
    }
    return null;
  }

  function setUnit(box, unit) {
    var suffix = box.querySelector('[data-fa-unit]');
    var qty = box.querySelector('[data-fa-quantity]');
    if (suffix) { suffix.textContent = unit; }
    if (qty) { qty.placeholder = PLACEHOLDERS[unit] || 'es. 250'; }
  }

  // Dropdown custom (al posto di <datalist>): evita la sovrapposizione con i suggerimenti Contatti di macOS.
  function fillList(box, items, onPick) {
    var list = box.querySelector('[data-fa-list]');
    if (!list) { return; }
    list.textContent = '';
    items.forEach(function (f) {
      var li = document.createElement('li');
      li.setAttribute('role', 'presentation');
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'fa-option';
      btn.setAttribute('role', 'option');
      btn.tabIndex = -1;
      btn.id = list.id + '-opt' + list.children.length;
      btn.textContent = f.name + ' (' + f.unit + ')';
      // mousedown: scatta prima del blur dell'input, cosi' la selezione non viene persa
      btn.addEventListener('mousedown', function (ev) { ev.preventDefault(); onPick(f); });
      li.appendChild(btn);
      list.appendChild(li);
    });
    list.hidden = items.length === 0;
    setExpanded(box, items.length > 0);
  }

  function setExpanded(box, open) {
    var input = box.querySelector('[data-fa-name]');
    if (input) {
      input.setAttribute('aria-expanded', open ? 'true' : 'false');
      if (!open) { input.removeAttribute('aria-activedescendant'); }
    }
  }

  function closeList(box) {
    var list = box.querySelector('[data-fa-list]');
    if (list) { list.hidden = true; }
    setExpanded(box, false);
  }

  function bind(box) {
    var nameInput = box.querySelector('[data-fa-name]');
    var categorySelect = box.querySelector('[data-fa-category]');
    if (!nameInput || box.dataset.faBound === '1') { return; }
    box.dataset.faBound = '1';
    setUnit(box, DEFAULT_UNIT);

    function pick(f) {
      nameInput.value = f.name;
      setUnit(box, f.unit);
      closeList(box);
      var qty = box.querySelector('[data-fa-quantity]');
      if (qty) { qty.focus(); }
    }

    var active = -1;
    function highlight(next) {
      var opts = box.querySelectorAll('.fa-option');
      if (!opts.length) { return; }
      active = (next + opts.length) % opts.length;
      opts.forEach(function (o, i) { o.classList.toggle('active', i === active); });
      nameInput.setAttribute('aria-activedescendant', opts[active].id);
      opts[active].scrollIntoView({ block: 'nearest' });
    }

    function refresh() {
      active = -1;
      var category = categorySelect ? categorySelect.value : 'all';
      fillList(box, suggest(nameInput.value, category), pick);
      var exact = findExact(nameInput.value);
      setUnit(box, exact ? exact.unit : DEFAULT_UNIT);
    }

    nameInput.addEventListener('input', refresh);
    nameInput.addEventListener('focus', refresh);
    nameInput.addEventListener('click', refresh);
    nameInput.addEventListener('blur', function () { closeList(box); });
    nameInput.addEventListener('keydown', function (ev) {
      var open = !box.querySelector('[data-fa-list]').hidden;
      if (ev.key === 'Escape') { closeList(box); }
      if (ev.key === 'ArrowDown') { ev.preventDefault(); if (open) { highlight(active + 1); } else { refresh(); } }
      if (ev.key === 'ArrowUp' && open) { ev.preventDefault(); highlight(active - 1); }
      if (ev.key === 'Enter' && open && active > -1) {
        ev.preventDefault();
        box.querySelectorAll('.fa-option')[active].dispatchEvent(new MouseEvent('mousedown', { cancelable: true }));
      }
    });
    var menu = box.querySelector('[data-fa-list]');
    if (menu) { menu.addEventListener('mousedown', function (ev) { ev.preventDefault(); }); }
    if (categorySelect) {
      categorySelect.addEventListener('change', function () {
        if (document.activeElement === nameInput) { refresh(); } else { closeList(box); setUnit(box, (findExact(nameInput.value) || { unit: DEFAULT_UNIT }).unit); }
      });
    }
  }

  document.addEventListener('DOMContentLoaded', function () {
    document.querySelectorAll('[data-food-autocomplete]').forEach(bind);
  });

  window.FoodAutocomplete = { suggest: suggest, catalog: INDEX };
}());
