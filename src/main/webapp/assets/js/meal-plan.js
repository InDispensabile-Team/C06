/* Menu Settimanale: generazione asincrona (spinner non bloccante) e modale ConsumedForm. */
(function () {
  'use strict';

  var TIMEOUT_MS = 31000;
  var GENERATE_ERROR = 'Errore durante la generazione del piano: riprovare';
  var UNIT_LABELS = { GRAMS: 'g', KILOGRAMS: 'kg', MILLILITERS: 'ml', LITERS: 'l', PIECES: 'pz' };
  var DAY_LABELS = { MONDAY: 'Lunedi', TUESDAY: 'Martedi', WEDNESDAY: 'Mercoledi', THURSDAY: 'Giovedi',
    FRIDAY: 'Venerdi', SATURDAY: 'Sabato', SUNDAY: 'Domenica' };

  function showFlash(kind, text) {
    var box = document.getElementById('mealPlanFlash');
    if (!box) { return; }
    box.textContent = '';
    var div = document.createElement('div');
    div.className = 'alert ' + (kind === 'error' ? 'alert-ind-error' : 'alert-ind-success');
    div.setAttribute('role', kind === 'error' ? 'alert' : 'status');
    div.textContent = text;
    box.appendChild(div);
  }

  function setBusy(busy) {
    var btn = document.getElementById('generateBtn');
    var spinner = document.getElementById('generateSpinner');
    var wait = document.getElementById('generateWait');
    if (btn) { btn.disabled = busy; }
    if (spinner) { spinner.classList.toggle('show', busy); }
    if (wait) { wait.classList.toggle('d-none', !busy); }
  }

  function localizeDays() {
    document.querySelectorAll('.meal-day').forEach(function (h) {
      var label = DAY_LABELS[h.getAttribute('data-day')];
      if (label) { h.textContent = label; }
    });
  }

  function initGenerate() {
    var form = document.getElementById('generateForm');
    if (!form || form.dataset.bound === '1') { return; }
    form.dataset.bound = '1';
    form.addEventListener('submit', function (ev) {
      if (!window.fetch || !window.URLSearchParams) { return; } // fallback: submit classico
      ev.preventDefault();
      setBusy(true);
      var controller = window.AbortController ? new AbortController() : null;
      var timer = controller ? setTimeout(function () { controller.abort(); }, TIMEOUT_MS) : null;
      fetch(form.action, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams(new FormData(form)).toString(),
        signal: controller ? controller.signal : undefined
      }).then(function (resp) {
        if (!resp.ok) { throw new Error('http'); }
        return resp.text();
      }).then(function (html) {
        // Il server risponde con redirect a /meal-plan (PRG): sostituisce solo il contenuto del piano.
        var doc = new DOMParser().parseFromString(html, 'text/html');
        var fresh = doc.getElementById('mealPlanRoot');
        var current = document.getElementById('mealPlanRoot');
        if (!fresh || !current) { window.location.reload(); return; }
        current.replaceWith(fresh);
        localizeDays();
        initGenerate();
      }).catch(function () {
        setBusy(false);
        showFlash('error', GENERATE_ERROR);
      }).then(function () {
        if (timer) { clearTimeout(timer); }
      });
    });
  }

  function addDoseRow(container, li) {
    var foodId = li.getAttribute('data-food-id');
    var row = document.createElement('div');
    row.className = 'mb-2';
    var label = document.createElement('label');
    label.className = 'form-label mb-1';
    label.setAttribute('for', 'dose_' + foodId);
    var unit = UNIT_LABELS[li.getAttribute('data-unit')] || li.getAttribute('data-unit') || '';
    label.textContent = (li.getAttribute('data-name') || ('Ingrediente ' + foodId)) + (unit ? ' (' + unit + ')' : '');
    var input = document.createElement('input');
    input.type = 'number';
    input.step = 'any';
    input.min = '0';
    input.className = 'form-control';
    input.id = 'dose_' + foodId;
    input.name = 'dose_' + foodId;
    input.value = li.getAttribute('data-qty');
    row.appendChild(label);
    row.appendChild(input);
    container.appendChild(row);
  }

  function initModal() {
    var modalEl = document.getElementById('consumedModal');
    if (!modalEl) { return; }
    var modal = window.bootstrap ? bootstrap.Modal.getOrCreateInstance(modalEl) : null;
    // delegation: resta valida dopo la sostituzione del contenuto via fetch
    document.addEventListener('click', function (ev) {
      var btn = ev.target.closest ? ev.target.closest('.js-cooked') : null;
      if (!btn) { return; }
      var slot = btn.closest('.meal-slot');
      if (!slot) { return; }
      document.getElementById('consumedMealId').value = slot.getAttribute('data-meal-id');
      document.getElementById('consumedModalTitle').textContent = slot.getAttribute('data-meal-name') || 'Riepilogo pasto';
      var container = document.getElementById('consumedIngredients');
      container.textContent = '';
      var items = slot.querySelectorAll('.meal-ingredients li');
      if (items.length === 0) {
        var p = document.createElement('p');
        p.className = 'text-muted-soft mb-0';
        p.textContent = 'Nessun ingrediente da scalare.';
        container.appendChild(p);
      }
      items.forEach(function (li) { addDoseRow(container, li); });
      if (modal) { modal.show(); }
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    localizeDays();
    initGenerate();
    initModal();
  });
}());
