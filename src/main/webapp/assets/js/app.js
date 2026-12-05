(function () {
    'use strict';

    // Toggle visibilita' password: <button data-toggle-password="#id">
    document.querySelectorAll('[data-toggle-password]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var input = document.querySelector(btn.getAttribute('data-toggle-password'));
            if (input) { input.type = input.type === 'password' ? 'text' : 'password'; }
        });
    });

    // Validazione live password (RNF_F_02): input[data-password-rules] + #passwordRules
    var pwd = document.querySelector('[data-password-rules]');
    var rulesBox = document.getElementById('passwordRules');
    if (pwd && rulesBox) {
        pwd.addEventListener('input', function () {
            var v = pwd.value, miss = [];
            if (v.length < 8) { miss.push('almeno 8 caratteri'); }
            if (!/[A-Z]/.test(v)) { miss.push('almeno 1 maiuscola'); }
            if (!/[0-9]/.test(v)) { miss.push('almeno 1 numero'); }
            if (!/[^a-zA-Z0-9]/.test(v)) { miss.push('almeno 1 carattere speciale'); }
            rulesBox.textContent = miss.length ? 'Regole mancanti: ' + miss.join(', ') : '';
        });
    }

    // Conferma password coincidente
    var confirm = document.getElementById('confirmPassword');
    if (pwd && confirm) {
        confirm.addEventListener('input', function () {
            confirm.setCustomValidity(confirm.value === pwd.value ? '' : 'Le password non coincidono');
        });
    }

    // Onboarding tour (RNF_U_02): attivo se body[data-onboarding="true"]
    // Unica chiave persistente per tooltip/tour: "1" = completato o gia' superato dall'utente.
    var ONB_KEY = 'indispensabile_tour_done';
    var ONB_LEGACY_KEY = 'indispensabile_onboarding_done';
    function onboardingDone() {
        try {
            var ls = window.localStorage;
            if (ls.getItem(ONB_LEGACY_KEY) === 'true') { ls.setItem(ONB_KEY, '1'); }
            return ls.getItem(ONB_KEY) === '1';
        } catch (e) { return false; }
    }
    function persistOnboardingServer() {
        var url = document.body.getAttribute('data-onboarding-url');
        var contextPath = document.body.getAttribute('data-ctx') || '';
        if (!url || !window.fetch) { return; }
        // POST /profile action=completeOnboarding: 204 se AJAX (X-Requested-With); keepalive sopravvive al submit del form
        fetch(contextPath + url, {
            method: 'POST', keepalive: true,
            headers: { 'X-Requested-With': 'fetch', 'Content-Type': 'application/x-www-form-urlencoded' },
            body: 'action=completeOnboarding'
        }).then(function (r) {
            if (!r.ok && window.console) { console.warn('Onboarding non salvato: HTTP ' + r.status); }
        }).catch(function (e) { if (window.console) { console.warn('Onboarding non salvato', e); } });
    }
    function markOnboardingDone() {
        try { window.localStorage.setItem(ONB_KEY, '1'); } catch (e) { /* storage non disponibile */ }
    }
    // Prima interazione utile (aggiunta prodotto in dispensa/lista spesa): il tour non deve ricomparire dopo il POST
    document.querySelectorAll('form[data-food-autocomplete]').forEach(function (f) {
        f.addEventListener('submit', function () {
            if (document.body.getAttribute('data-onboarding') === 'true' && !onboardingDone()) {
                markOnboardingDone();
                persistOnboardingServer();
            } else {
                markOnboardingDone();
            }
        });
    });
    function startTour() {
        var steps = Array.prototype.slice.call(document.querySelectorAll('[data-onboarding-step]'))
            .sort(function (a, b) { return Number(a.dataset.onboardingStep) - Number(b.dataset.onboardingStep); });
        if (!steps.length) { return; }
        var i = 0, tip = document.createElement('div');
        tip.className = 'onb-tip';
        tip.setAttribute('role', 'dialog');
        document.body.appendChild(tip);

        function finish() {
            steps.forEach(function (s) { s.classList.remove('onb-highlight'); });
            tip.remove();
            markOnboardingDone();
            persistOnboardingServer();
        }
        function show() {
            steps.forEach(function (s) { s.classList.remove('onb-highlight'); });
            var el = steps[i];
            tip.classList.add('is-active');
            el.classList.add('onb-highlight');
            el.scrollIntoView({ block: 'center', behavior: 'smooth' });
            tip.textContent = '';
            var p = document.createElement('p');
            p.className = 'mb-2';
            p.textContent = el.getAttribute('data-onboarding-text') || '';
            var nav = document.createElement('div');
            nav.className = 'd-flex justify-content-between gap-2';
            var skip = document.createElement('button');
            skip.type = 'button'; skip.className = 'btn btn-sm btn-beige'; skip.textContent = 'Salta';
            skip.addEventListener('click', finish);
            var next = document.createElement('button');
            next.type = 'button'; next.className = 'btn btn-sm btn-forest';
            next.textContent = i === steps.length - 1 ? 'Fine' : 'Avanti';
            next.addEventListener('click', function () { if (i === steps.length - 1) { finish(); } else { i++; show(); } });
            nav.appendChild(skip); nav.appendChild(next);
            tip.appendChild(p); tip.appendChild(nav);
            var r = el.getBoundingClientRect();
            tip.style.top = (window.scrollY + Math.min(r.bottom + 12, window.innerHeight - 140)) + 'px';
            tip.style.left = Math.max(8, Math.min(window.scrollX + r.left, window.innerWidth - 336)) + 'px';
        }
        show();
    }
    if (document.body.getAttribute('data-onboarding') === 'true' && !onboardingDone()) { startTour(); }
})();
