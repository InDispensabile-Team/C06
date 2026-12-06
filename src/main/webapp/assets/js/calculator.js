/*
 * Calcolatrice rapida (Lista Spesa e Dashboard Salva-Euro) + totale stimato del checkout.
 * Nessuna valutazione dinamica di codice: l espressione e valutata da un parser ricorsivo discendente su token numerici.
 * Markup: [data-calc-open][data-calc-target="#idInput"], modale #calcModal (fragments/calculator-modal.jspf).
 */
(function () {
  'use strict';

  var OPS = '+-×÷';

  /** Valuta "a op b op c" con precedenza (x, :) su (+, -). Restituisce NaN se non valida. */
  function evaluate(expr) {
    var tokens = tokenize(expr);
    if (!tokens) { return NaN; }
    var pos = 0;

    function term() {
      var v = factor();
      while (pos < tokens.length && (tokens[pos] === '×' || tokens[pos] === '÷')) {
        var op = tokens[pos++];
        var r = factor();
        v = op === '×' ? v * r : v / r;
      }
      return v;
    }
    function sum() {
      var v = term();
      while (pos < tokens.length && (tokens[pos] === '+' || tokens[pos] === '-')) {
        var op = tokens[pos++];
        var r = term();
        v = op === '+' ? v + r : v - r;
      }
      return v;
    }
    function factor() {
      var t = tokens[pos++];
      if (t === '-') { return -factor(); }
      return typeof t === 'number' ? t : NaN;
    }

    var result = sum();
    return pos === tokens.length && isFinite(result) ? result : NaN;
  }

  function tokenize(expr) {
    var tokens = [];
    var num = '';
    for (var i = 0; i < expr.length; i++) {
      var ch = expr.charAt(i);
      if ((ch >= '0' && ch <= '9') || ch === '.') {
        num += ch;
      } else if (OPS.indexOf(ch) > -1) {
        if (num !== '') {
          var n = Number(num);
          if (isNaN(n)) { return null; }
          tokens.push(n);
          num = '';
        }
        tokens.push(ch);
      } else {
        return null;
      }
    }
    if (num !== '') {
      var last = Number(num);
      if (isNaN(last)) { return null; }
      tokens.push(last);
    }
    return tokens;
  }

  function format(value) {
    return (Math.round(value * 100) / 100).toFixed(2);
  }

  function fire(input, type) {
    input.dispatchEvent(new Event(type, { bubbles: true }));
  }

  var modalEl = document.getElementById('calcModal');
  if (modalEl && window.bootstrap) {
    var display = document.getElementById('calcDisplay');
    var useBtn = document.getElementById('calcUse');
    var modal = window.bootstrap.Modal.getOrCreateInstance(modalEl);
    var expr = '';
    var targetInput = null;
    var parentModal = null;

    var show = function (text) { display.textContent = text === '' ? '0' : text; };

    var press = function (key) {
      if (key === 'C') {
        expr = '';
      } else if (key === 'back') {
        expr = expr.slice(0, -1);
      } else if (key === '=') {
        var r = evaluate(expr);
        if (isNaN(r)) { show('Errore'); expr = ''; return; }
        expr = r.toFixed(2).replace(/\.?0+$/, '');
      } else if (OPS.indexOf(key) > -1) {
        if (expr === '' && key !== '-') { return; }
        if (expr === '-') { return; }
        var lastCh = expr.slice(-1);
        if (key === '-' && (lastCh === '\u00d7' || lastCh === '\u00f7')) {
          expr += key; // meno unario dopo x o :
        } else if (OPS.indexOf(lastCh) > -1) {
          expr = expr.slice(0, -1) + key;
        } else {
          expr += key;
        }
      } else {
        expr += key;
      }
      show(expr);
    };

    modalEl.querySelectorAll('[data-calc-key]').forEach(function (btn) {
      btn.addEventListener('click', function () { press(btn.getAttribute('data-calc-key')); });
    });

    useBtn.addEventListener('click', function () {
      var value = evaluate(expr);
      if (isNaN(value) || value < 0) { show('Errore'); expr = ''; return; }
      if (targetInput) {
        targetInput.value = format(value);
        fire(targetInput, 'input');
        fire(targetInput, 'change');
      }
      modal.hide();
    });

    modalEl.addEventListener('hidden.bs.modal', function () {
      // se aperta da dentro un'altra modale (checkout), la riapre
      if (parentModal) {
        window.bootstrap.Modal.getOrCreateInstance(parentModal).show();
        parentModal = null;
      }
    });

    document.querySelectorAll('[data-calc-open]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var sel = btn.getAttribute('data-calc-target');
        targetInput = sel ? document.querySelector(sel) : null;
        expr = '';
        show('');
        useBtn.disabled = !targetInput;
        parentModal = btn.closest('.modal');
        if (parentModal) {
          // Bootstrap non supporta bene modali annidate: chiude la modale ospite e la ripristina dopo
          parentModal.addEventListener('hidden.bs.modal', function () { modal.show(); }, { once: true });
          window.bootstrap.Modal.getOrCreateInstance(parentModal).hide();
        } else {
          modal.show();
        }
      });
    });
  }

  // Totale stimato del checkout: somma dei prezzi riga (se presenti), altrimenti il totale inserito.
  var estimate = document.getElementById('estimatedTotal');
  var total = document.getElementById('totalSpent');
  var lines = document.querySelectorAll('[data-line-price]');
  if (estimate && total) {
    var update = function () {
      var sum = 0;
      var any = false;
      lines.forEach(function (l) {
        var v = parseFloat(l.value);
        if (!isNaN(v) && v > 0) { sum += v; any = true; }
      });
      estimate.textContent = format(any ? sum : (parseFloat(total.value) || 0));
      return { any: any, sum: sum };
    };
    lines.forEach(function (l) {
      l.addEventListener('input', function () {
        var r = update();
        if (r.any) { total.value = format(r.sum); }
      });
    });
    total.addEventListener('input', update);
    update();
  }
}());
