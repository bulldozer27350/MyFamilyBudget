/** Page « Mon compte » (mode MULTI_USER) : profil, sécurité, invitations, données et suppression. */
(function (exports) {
  'use strict';
  const { useState, useEffect, useCallback } = React;
  const h = React.createElement;
  const STATUS = { PENDING: 'En attente', ACCEPTED: 'Acceptée', EXPIRED: 'Expirée', REVOKED: 'Révoquée' };
  const day = iso => new Date(iso).toLocaleDateString('fr-FR');

  function call(path, method = 'GET', body) {
    return fetch(window.API_BASE_URL + path, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body)
    }).then(async response => {
      const text = await response.text();
      let data = {};
      try { data = text ? JSON.parse(text) : {}; } catch (e) { /* réponse non JSON */ }
      if (!response.ok) throw new Error(data.message || 'Erreur ' + response.status);
      return data;
    });
  }

  /** Composants déclarés au niveau du module : les champs gardent le focus pendant la saisie. */
  function Form({ fields, submit, onSubmit, danger }) {
    const [message, setMessage] = useState('');
    const handle = event => {
      event.preventDefault();
      const form = event.target;
      const values = Object.fromEntries(new FormData(form));
      setMessage('');
      Promise.resolve(onSubmit(values, form))
        .then(done => setMessage(done || ''))
        .catch(error => setMessage(error.message));
    };
    return h(React.Fragment, null,
      h('form', { onSubmit: handle },
        fields.map(f => h('input', { key: f.name, required: true, 'aria-label': f.placeholder, ...f })),
        h('button', { type: 'submit', className: danger ? 'danger' : undefined }, submit)),
      message && h('p', { className: 'msg', role: 'status' }, message));
  }

  function Section({ title, className, children }) {
    return h('section', { className }, h('h2', null, title), children);
  }

  function Mfa({ enabled, reload }) {
    const [secret, setSecret] = useState(null);
    const [codes, setCodes] = useState(null);
    const [error, setError] = useState('');
    const enroll = () => call('/auth/mfa/enroll', 'POST').then(setSecret).catch(e => setError(e.message));
    const codeField = [{ name: 'code', placeholder: 'Code de double authentification', autoComplete: 'one-time-code' }];
    return h(Section, { title: 'Double authentification' },
      h('p', null, enabled ? 'Activée.' : 'Désactivée.'),
      enabled && h(Form, {
        key: 'off', fields: codeField, submit: 'Désactiver', danger: true,
        onSubmit: v => call('/auth/mfa/disable', 'POST', v).then(() => { setCodes(null); reload(); })
      }),
      !enabled && !secret && h('button', { type: 'button', onClick: enroll }, 'Activer'),
      !enabled && secret && h(React.Fragment, null,
        h('p', null, 'Ajoutez cette clé dans votre application d’authentification : ', h('code', null, secret.secretBase32),
          ' (', h('a', { href: secret.otpAuthUri }, 'ouvrir l’application'), ')'),
        h(Form, {
          key: 'on', fields: codeField, submit: 'Confirmer',
          onSubmit: v => call('/auth/mfa/confirm', 'POST', v).then(data => {
            setCodes(data.recoveryCodes);
            setSecret(null);
            reload();
          })
        })),
      codes && h('p', { className: 'msg' }, 'Conservez ces codes de secours, ils ne seront plus affichés :\n' + codes.join('\n')),
      error && h('p', { className: 'msg' }, error));
  }

  function importSnapshot(file) {
    return file.text().then(text => {
      const json = JSON.parse(text.replace(/^\uFEFF/, ''));
      const envelope = json.schemaVersion ? json : {
        schemaVersion: '1.0', exportedAt: new Date().toISOString(), sourceMode: 'SINGLE_USER', data: json
      };
      if (!window.confirm('Remplacer toutes les données de cet espace ?')) return 'Import annulé.';
      return call('/workspaces/snapshot/import?confirmReplace=true', 'POST', envelope).then(() => {
        exports.BudgetStore.forgetRetainedBalance?.();
        localStorage.removeItem('budget_familial_data_v1');
        window.location.assign('overview.html');
      });
    });
  }

  function AccountView() {
    const [account, setAccount] = useState(null);
    const [invitations, setInvitations] = useState([]);
    const [error, setError] = useState('');
    const reload = useCallback(() => Promise.all([call('/my-account'), call('/my-account/invitations')])
      .then(([a, list]) => { setAccount(a); setInvitations(list); setError(''); })
      .catch(e => setError(e.message)), []);
    useEffect(() => { reload(); }, [reload]);

    if (!account) {
      return h('div', { className: 'account' }, h('p', null,
        error ? 'Compte indisponible (il n’existe qu’en mode multi-utilisateurs) : ' + error : 'Chargement…'));
    }
    const password = (name, placeholder, autoComplete = 'new-password') => ({ name, placeholder, type: 'password', autoComplete });

    return h('div', { className: 'account' },
      h('h1', null, 'Mon compte'),
      account.deletionScheduledAt && h(Section, { title: 'Suppression programmée', className: 'warn' },
        h('p', null, 'Cet espace sera supprimé le ' + day(account.deletionScheduledAt) + '.'),
        h('button', { type: 'button', onClick: () => call('/my-account/deletion/cancel', 'POST').then(reload).catch(e => setError(e.message)) },
          'Annuler la suppression')),
      error && h('p', { className: 'msg' }, error),

      h(Section, { title: 'Profil' },
        h('p', null, 'Adresse e-mail : ', h('strong', null, account.email)),
        h(Form, {
          fields: [{ name: 'name', placeholder: 'Nom de la famille', defaultValue: account.workspaceName, maxLength: 100 }],
          submit: 'Renommer',
          onSubmit: v => call('/my-account/workspace', 'PUT', v).then(() => window.location.reload())
        })),

      h(Section, { title: 'Mot de passe' },
        h(Form, {
          fields: [password('currentPassword', 'Mot de passe actuel', 'current-password'),
            password('newPassword', 'Nouveau (12 caractères min.)')],
          submit: 'Modifier',
          onSubmit: (v, form) => call('/my-account/password', 'POST', v).then(() => {
            form.reset();
            return 'Mot de passe modifié. Vos autres sessions sont fermées.';
          })
        })),

      h(Mfa, { enabled: account.mfaEnabled, reload }),

      h(Section, { title: 'Inviter un membre' },
        h(Form, {
          fields: [{ name: 'email', type: 'email', placeholder: 'Adresse e-mail à inviter' }],
          submit: 'Envoyer l’invitation',
          onSubmit: (v, form) => call('/my-account/invitations', 'POST', v).then(() => {
            form.reset();
            reload();
            return 'Invitation envoyée (valable 7 jours).';
          })
        })),

      h(Section, { title: 'Suivi des invitations' },
        invitations.length === 0 ? h('p', null, 'Aucune invitation pour le moment.') : h('ul', null,
          invitations.map(i => h('li', { key: i.id },
            h('span', null, i.email),
            h('span', null, STATUS[i.status] || i.status),
            h('span', null, 'envoyée le ' + day(i.createdAt) + (i.status === 'PENDING' ? ', expire le ' + day(i.expiresAt) : '')),
            i.status === 'PENDING' && h('button', {
              type: 'button', className: 'danger',
              onClick: () => call('/my-account/invitations/' + i.id, 'DELETE').then(reload).catch(e => setError(e.message))
            }, 'Révoquer'))))),

      h(Section, { title: 'Reprendre un export mono-utilisateur' },
        h('p', null, 'Remplace toutes les données de cet espace par le contenu du fichier JSON.'),
        h(Form, {
          fields: [{ name: 'file', type: 'file', accept: '.json,application/json', placeholder: 'Fichier JSON' }],
          submit: 'Importer',
          onSubmit: v => importSnapshot(v.file)
        })),

      h(Section, { title: 'Supprimer mon compte' },
        h('p', null, 'S’il reste d’autres membres, votre compte est supprimé immédiatement et les données partagées sont conservées. '
          + 'Si vous êtes le seul membre, l’espace est supprimé après un délai de 7 jours, annulable ici.'),
        h(Form, {
          fields: [password('password', 'Mot de passe actuel', 'current-password'),
            ...(account.mfaEnabled ? [{ name: 'mfaCode', placeholder: 'Code de double authentification' }] : [])],
          submit: 'Supprimer mon compte', danger: true,
          onSubmit: (v, form) => {
            if (!window.confirm('Confirmer la suppression de votre compte ?')) return '';
            return call('/my-account/delete', 'POST', v).then(result => {
              if (result.accountDeleted) {
                localStorage.removeItem('budget_familial_data_v1');
                window.location.assign('login.html');
                return '';
              }
              form.reset();
              reload();
              return 'Suppression programmée.';
            });
          }
        })));
  }

  exports.AccountView = AccountView;
})(window.BudgetApp = window.BudgetApp || {});
