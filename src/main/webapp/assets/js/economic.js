/* Dashboard economica "Salva-Euro": grafico a colonne Chart.js (SC_GEC_12). */
(function () {
  'use strict';
  var canvas = document.getElementById('economicChart');
  if (!canvas) { return; }
  var empty = document.getElementById('economicChartEmpty');

  function showMessage(text) {
    if (empty) {
      empty.textContent = text;
      empty.classList.remove('d-none');
    }
  }

  var data;
  try {
    data = JSON.parse(canvas.getAttribute('data-chart') || '');
  } catch (e) {
    showMessage('Impossibile caricare il grafico.');
    return;
  }
  if (!data || !Array.isArray(data.labels) || !Array.isArray(data.totals)) {
    showMessage('Impossibile caricare il grafico.');
    return;
  }
  if (typeof Chart === 'undefined') {
    showMessage('Libreria grafici non disponibile.');
    return;
  }
  if (data.labels.length === 0) {
    showMessage('Nessuna spesa registrata.');
  }

  new Chart(canvas, {
    type: 'bar',
    data: {
      labels: data.labels.map(String),
      datasets: [{
        label: 'Spesa (€)',
        data: data.totals.map(Number),
        backgroundColor: '#4a6b3a',
        borderColor: '#2f4a25',
        borderWidth: 1,
        borderRadius: 6
      }]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      scales: { y: { beginAtZero: true } },
      plugins: { legend: { display: false } }
    }
  });
}());
