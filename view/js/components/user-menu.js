/** Bloc utilisateur en pied de menu (mode MULTI_USER) : compte, données et déconnexion. */
(function (exports) {
  'use strict';
  const { useState, useEffect, useRef } = React;
  const h = React.createElement;

  /** Le cookie CSRF n'est posé qu'en MULTI_USER : aucun appel superflu en SINGLE_USER. */
  const isMultiUser = () => typeof document !== 'undefined' && /(?:^|;\s*)XSRF-TOKEN=/.test(document.cookie);

  function logout() {
    fetch(window.API_BASE_URL + '/auth/logout', { method: 'POST' }).then(response => {
      if (!response.ok) return;
      ['budget_familial_data_v1', 'budget_familial_retained_balance', 'budgetapp.syncQueue.v1']
        .forEach(key => localStorage.removeItem(key));
      window.location.assign('login.html#connexion');
    }).catch(() => window.alert('Déconnexion impossible : serveur injoignable.'));
  }

  function UserMenu({ onExport, onImport, onReset }) {
    const [open, setOpen] = useState(false);
    const [account, setAccount] = useState(null);
    useEffect(() => {
      fetch(window.API_BASE_URL + '/my-account')
        .then(response => (response.ok ? response.json() : null))
        .then(setAccount)
        .catch(() => {});
    }, []);
    const ref = useRef(null);
    // Le menu est en pied de barre : le faire défiler pour que ses entrées restent visibles.
    useEffect(() => { if (open) ref.current.scrollIntoView({ block: 'end' }); }, [open]);
    const name = (account && account.workspaceName) || 'Mon compte';
    const item = (label, onClick, extra) => h('button', {
      type: 'button', className: 'user-menu-item', onClick: () => { setOpen(false); onClick(); }, ...extra
    }, label);

    return h('div', { className: 'user-menu', ref },
      open && h('div', { className: 'user-menu-list' },
        item('Mon compte', () => window.location.assign('account.html')),
        item('Exporter (JSON)', onExport),
        item('Importer (JSON)', onImport),
        item('Réinitialiser', onReset),
        item('Se déconnecter', logout)),
      h('button', {
        type: 'button', className: 'user-menu-trigger', 'aria-expanded': open, title: name,
        onClick: () => setOpen(!open)
      },
        h('span', { className: 'user-menu-avatar' }, name.charAt(0).toUpperCase()),
        h('span', { className: 'sidebar-btn-label' }, name)));
  }

  exports.UserMenu = UserMenu;
  exports.isMultiUser = isMultiUser;
})(window.BudgetApp = window.BudgetApp || {});
