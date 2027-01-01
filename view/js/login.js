/** Formulaires de la page de connexion (mode MULTI_USER). */
(function () {
  'use strict';
  var message = document.getElementById('message');
  var linkToken = null;

  function show(id) {
    document.querySelectorAll('section').forEach(function (s) { s.hidden = s.id !== id; });
  }
  function say(text) { message.textContent = text; }
  function reveal() { document.getElementById('connexion').scrollIntoView(); }

  function call(path, body) {
    return fetch(window.API_BASE_URL + path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    }).then(function (response) {
      return response.text().then(function (text) {
        var data = {};
        try { data = text ? JSON.parse(text) : {}; } catch (e) { /* réponse non JSON */ }
        if (!response.ok) {
          var error = new Error(data.message || 'Erreur ' + response.status);
          error.code = data.code;
          throw error;
        }
        return data;
      });
    });
  }

  function onSubmit(selector, handler) {
    var form = document.querySelector(selector);
    form.addEventListener('submit', function (event) {
      event.preventDefault();
      say('');
      handler(form).catch(function (error) { say(error.message); });
    });
  }

  /** Aucun cache local ne doit passer d'un compte à l'autre sur un même navigateur. */
  function clearLocalData() {
    ['budget_familial_data_v1', 'budget_familial_retained_balance', 'budgetapp.syncQueue.v1']
      .forEach(function (key) { try { localStorage.removeItem(key); } catch (e) { /* stockage indisponible */ } });
  }

  function login(form, forceReplace) {
    return call('/auth/login', {
      email: form.elements.email.value,
      password: form.elements.password.value,
      mfaCode: form.elements.mfaCode.value,
      forceReplace: forceReplace
    }).then(function () {
      clearLocalData();
      window.location.assign('overview.html');
    }).catch(function (error) {
      if (error.code === 'MFA_REQUIRED') {
        form.elements.mfaCode.hidden = false;
        form.elements.mfaCode.focus();
      } else if (error.code === 'WORKSPACE_LOCKED' && !forceReplace
          && window.confirm('Cet espace est ouvert sur une autre session. La fermer et continuer ?')) {
        return login(form, true);
      }
      throw error;
    });
  }

  onSubmit('#login form', function (form) { return login(form, false); });

  onSubmit('#register form', function (form) {
    return call('/auth/register', {
      email: form.elements.email.value,
      password: form.elements.password.value,
      workspaceName: form.elements.workspaceName.value
    }).then(function () {
      form.reset();
      show('login');
      say('Compte créé. Cliquez sur le lien reçu par e-mail avant de vous connecter.');
    });
  });

  onSubmit('#invite form', function (form) {
    return call('/invitations/accept', {
      token: linkToken,
      email: form.elements.email.value,
      password: form.elements.password.value
    }).then(function () {
      form.reset();
      show('login');
      say('Compte créé. Cliquez sur le lien reçu par e-mail avant de vous connecter.');
    });
  });

  function emailRequest(selector, path) {
    onSubmit(selector, function (form) {
      return call(path, { email: form.elements.email.value }).then(function () {
        show('login');
        say('Si le compte est concerné, un e-mail vient d’être envoyé.');
      });
    });
  }
  emailRequest('#forgot form', '/auth/password-reset/request');
  emailRequest('#resend form', '/auth/verify-email/resend');

  onSubmit('#reset form', function (form) {
    return call('/auth/password-reset/confirm', { token: linkToken, password: form.elements.password.value })
      .then(function () {
        show('login');
        say('Mot de passe modifié, vous pouvez vous connecter.');
      });
  });

  document.querySelectorAll('[data-show]').forEach(function (link) {
    link.addEventListener('click', function (event) {
      event.preventDefault();
      say('');
      show(link.dataset.show);
      reveal();
    });
  });

  var hash = window.location.hash.slice(1);
  var fragment = new URLSearchParams(hash);
  // Les jetons ne restent pas dans l'historique.
  window.history.replaceState(null, '', window.location.pathname);
  if (fragment.get('verify')) {
    call('/auth/verify-email', { token: fragment.get('verify') })
      .then(function () { say('Adresse validée, vous pouvez vous connecter.'); })
      .catch(function (error) { say(error.message); })
      .then(reveal);
  } else if (fragment.get('reset') || fragment.get('invite')) {
    linkToken = fragment.get('reset') || fragment.get('invite');
    show(fragment.get('reset') ? 'reset' : 'invite');
    reveal();
  } else {
    fetch(window.API_BASE_URL + '/auth/me').then(function (response) {
      if (response.ok) window.location.replace('overview.html');
    });
    if (hash === 'connexion') reveal();
  }
})();
