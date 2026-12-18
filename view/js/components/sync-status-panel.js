/**
 * Indicateur visuel de connectivité + panneau de revue de la file "à valider"
 * (voir sync-status.js pour le détail des deux files : auto / validate).
 */
(function (exports) {
  'use strict';

  const {
    useState,
    useEffect,
    useCallback
  } = React;
  const {
    C,
    radius,
    space,
    fontSize,
    fontWeight,
    Banner,
    Drawer,
    Button,
    EmptyState
  } = exports.C ? exports : window.BudgetApp || {};

  function getSyncStatus() {
    return (typeof window !== 'undefined' && window.BudgetApp && window.BudgetApp.SyncStatus) || null;
  }

  /**
   * Bandeau compact affiché en haut de la zone de contenu. Ne s'affiche que
   * s'il y a quelque chose à signaler (hors-ligne et/ou modifications à
   * valider) — invisible en fonctionnement normal.
   */
  function SyncStatusBanner({ onOpenReview }) {
    const [state, setState] = useState(() => {
      const s = getSyncStatus();
      return s ? s.getState() : { online: true, autoCount: 0, validateCount: 0 };
    });

    useEffect(() => {
      const s = getSyncStatus();
      if (!s) return undefined;
      setState(s.getState());
      return s.subscribe(setState);
    }, []);

    if (state.online && state.autoCount === 0 && state.validateCount === 0) {
      return null;
    }

    const isOffline = !state.online;
    const bg = isOffline ? (C?.brickSoft || '#F4E4DF') : (C?.goldSoft || '#F0EAD3');
    const fg = isOffline ? (C?.brick || '#A8503C') : (C?.gold || '#93802E');

    let message;
    if (isOffline) {
      const total = state.autoCount + state.validateCount;
      message = total > 0
        ? `Hors-ligne — ${total} modification${total > 1 ? 's' : ''} en attente d'envoi au serveur`
        : "Hors-ligne — connexion au serveur indisponible";
    } else {
      const parts = [];
      if (state.autoCount > 0) {
        parts.push(`Serveur joignable, mais ${state.autoCount} modification${state.autoCount > 1 ? 's' : ''} non enregistrée${state.autoCount > 1 ? 's' : ''}`
          + (state.lastError ? ` (${state.lastError})` : ' — nouvelle tentative en cours'));
      }
      if (state.validateCount > 0) {
        parts.push(`${state.validateCount} modification${state.validateCount > 1 ? 's' : ''} à valider avant envoi au serveur`);
      }
      message = parts.join(' — ');
    }

    const bannerActions = React.createElement(React.Fragment, null,
      state.autoCount > 0 && state.lastError && React.createElement('button', {
        type: 'button',
        onClick: () => {
          const s = getSyncStatus();
          if (s && s.clearAutoQueue) {
            s.clearAutoQueue();
          } else if (typeof localStorage !== 'undefined') {
            try {
              const raw = localStorage.getItem('budgetapp.syncQueue.v1');
              const parsed = raw ? JSON.parse(raw) : {};
              parsed.auto = [];
              localStorage.setItem('budgetapp.syncQueue.v1', JSON.stringify(parsed));
              window.location.reload();
            } catch (e) {}
          }
        },
        title: "Vider les modifications automatiques en échec (par exemple requêtes invalides mémorisées)",
        style: {
          background: 'transparent',
          border: `1px solid ${fg}`,
          color: fg,
          borderRadius: radius?.sm || 6,
          padding: '4px 10px',
          fontSize: fontSize?.sm || 12,
          fontWeight: fontWeight?.medium || 600,
          cursor: 'pointer'
        }
      }, 'Ignorer les erreurs'),
      state.validateCount > 0 && React.createElement('button', {
        type: 'button',
        onClick: onOpenReview,
        style: {
          background: 'transparent',
          border: `1px solid ${fg}`,
          color: fg,
          borderRadius: radius?.sm || 6,
          padding: '4px 12px',
          fontSize: fontSize?.sm || 12,
          fontWeight: fontWeight?.strong || 700,
          cursor: 'pointer'
        }
      }, 'Vérifier')
    );

    return React.createElement(Banner, {
      variant: isOffline ? 'error' : 'warning',
      actions: bannerActions
    },
      React.createElement('div', {
        style: { display: 'flex', alignItems: 'center', gap: space?.sm || 8, fontWeight: fontWeight?.medium || 600 }
      },
        React.createElement('span', {
          "aria-hidden": "true",
          style: {
            width: 8,
            height: 8,
            borderRadius: '50%',
            background: fg,
            display: 'inline-block',
            flexShrink: 0
          }
        }),
        React.createElement('span', null, message)
      )
    );
  }

  /**
   * Compare deux objets champ par champ (niveau racine) et retourne les
   * champs dont la valeur diffère. Suffisant pour les enregistrements
   * relativement plats manipulés ici (ligne de patrimoine, données de
   * retraite) sans avoir à implémenter un différentiel générique récursif.
   */
  function diffFields(before, after) {
    const beforeObj = before && typeof before === 'object' ? before : {};
    const afterObj = after && typeof after === 'object' ? after : {};
    const keys = new Set([...Object.keys(beforeObj), ...Object.keys(afterObj)]);
    const rows = [];
    keys.forEach(function (k) {
      const a = beforeObj[k];
      const b = afterObj[k];
      if (JSON.stringify(a) !== JSON.stringify(b)) {
        rows.push({ field: k, local: a, server: b });
      }
    });
    return rows;
  }

  function formatDiffValue(v) {
    if (v === undefined || v === null) return '—';
    if (typeof v === 'object') return JSON.stringify(v);
    return String(v);
  }

  /**
   * Panneau de revue de la file "à valider" : remplacements complets
   * d'objet/ligne, jamais rejoués sans confirmation explicite. Pour chaque
   * entrée, l'utilisateur peut vérifier s'il y a eu dérive côté serveur
   * pendant la coupure, puis choisir d'envoyer, de forcer l'envoi malgré la
   * dérive détectée, ou d'abandonner sa modification locale.
   */
  function SyncReviewModal({ isOpen, onClose }) {
    const [items, setItems] = useState([]);
    const [driftById, setDriftById] = useState({});
    const [busyId, setBusyId] = useState(null);

    const refresh = useCallback(function () {
      const s = getSyncStatus();
      setItems(s ? s.getValidateQueue() : []);
    }, []);

    useEffect(() => {
      if (!isOpen) return undefined;
      refresh();
      const s = getSyncStatus();
      if (!s) return undefined;
      return s.subscribe(refresh);
    }, [isOpen, refresh]);

    if (!isOpen) return null;

    const syncStatus = getSyncStatus();

    function clearDrift(id) {
      setDriftById(function (prev) {
        const next = Object.assign({}, prev);
        delete next[id];
        return next;
      });
    }

    async function handleCheck(id) {
      if (!syncStatus) return;
      setBusyId(id);
      try {
        const res = await syncStatus.resolveValidateItem(id, {
          onDrift: function (serverValue) {
            setDriftById(function (prev) {
              return Object.assign({}, prev, { [id]: serverValue });
            });
          }
        });
        if (res && res.sent) clearDrift(id);
      } finally {
        setBusyId(null);
        refresh();
      }
    }

    async function handleForceSend(id) {
      if (!syncStatus) return;
      setBusyId(id);
      try {
        await syncStatus.resolveValidateItem(id, { force: true });
        clearDrift(id);
      } finally {
        setBusyId(null);
        refresh();
      }
    }

    function handleDiscard(id) {
      if (!syncStatus) return;
      syncStatus.discardValidateItem(id);
      clearDrift(id);
      refresh();
    }

    return React.createElement(Drawer, {
      open: isOpen,
      onClose: onClose,
      size: 'lg',
      title: 'Modifications à valider',
      subtitle: "Ces modifications n'ont pas encore été envoyées au serveur"
    },
      React.createElement('div', {
        style: { display: 'flex', flexDirection: 'column', gap: space?.lg || 16 }
      },
        items.length === 0
          ? React.createElement(EmptyState, {
              title: 'Aucune modification en attente',
              description: 'Toutes vos modifications locales ont été synchronisées avec le serveur.'
            })
          : items.map(function (item) {
              const drift = driftById[item.id];
              const rows = drift ? diffFields(item.beforeSnapshot, drift) : [];
              const isBusy = busyId === item.id;
              return React.createElement('div', {
                key: item.id,
                style: {
                  border: `1px solid ${C?.line || '#DED6C4'}`,
                  borderRadius: radius?.md || 8,
                  padding: space?.md + 2 || 14,
                  background: C?.panel || '#FFFFFF'
                }
              },
                React.createElement('div', { style: { fontWeight: fontWeight?.medium || 600, marginBottom: space?.xs || 4 } }, item.description),
                React.createElement('div', {
                  style: { fontSize: fontSize?.sm || 12, color: C?.inkSoft || '#6B7278', marginBottom: space?.sm + 2 || 10 }
                }, 'Modifié le ' + new Date(item.createdAt).toLocaleString('fr-FR')),
                drift && React.createElement('div', {
                  style: {
                    background: C?.brickSoft || '#F4E4DF',
                    border: `1px solid ${C?.brick || '#A8503C'}`,
                    borderRadius: radius?.sm || 6,
                    padding: space?.sm + 2 || 10,
                    marginBottom: space?.sm + 2 || 10,
                    fontSize: fontSize?.sm || 12
                  }
                },
                  React.createElement('div', {
                    style: { fontWeight: fontWeight?.strong || 700, color: C?.brick || '#A8503C', marginBottom: space?.xs + 2 || 6 }
                  }, '⚠️ Cette donnée a été modifiée sur le serveur depuis votre coupure'),
                  rows.length > 0
                    ? React.createElement('table', { style: { width: '100%', borderCollapse: 'collapse' } },
                        React.createElement('thead', null,
                          React.createElement('tr', null,
                            React.createElement('th', { style: { textAlign: 'left', padding: '2px 6px' } }, 'Champ'),
                            React.createElement('th', { style: { textAlign: 'left', padding: '2px 6px' } }, 'Votre version'),
                            React.createElement('th', { style: { textAlign: 'left', padding: '2px 6px' } }, 'Version serveur')
                          )
                        ),
                        React.createElement('tbody', null,
                          rows.map(function (r) {
                            return React.createElement('tr', { key: r.field },
                              React.createElement('td', { style: { padding: '2px 6px', fontWeight: fontWeight?.medium || 600 } }, r.field),
                              React.createElement('td', { style: { padding: '2px 6px' } }, formatDiffValue(r.local)),
                              React.createElement('td', { style: { padding: '2px 6px' } }, formatDiffValue(r.server))
                            );
                          })
                        )
                      )
                    : React.createElement('div', null, 'Différence détectée dans des champs calculés ou imbriqués.')
                ),
                React.createElement('div', { style: { display: 'flex', gap: space?.sm || 8, flexWrap: 'wrap' } },
                  !drift && React.createElement(Button, {
                    variant: 'primary',
                    size: 'sm',
                    disabled: isBusy,
                    onClick: function () { handleCheck(item.id); }
                  }, isBusy ? 'Vérification…' : 'Vérifier & envoyer'),
                  drift && React.createElement(Button, {
                    variant: 'danger',
                    size: 'sm',
                    disabled: isBusy,
                    onClick: function () { handleForceSend(item.id); }
                  }, 'Envoyer quand même (écrase le serveur)'),
                  React.createElement(Button, {
                    variant: 'ghost',
                    size: 'sm',
                    disabled: isBusy,
                    onClick: function () { handleDiscard(item.id); }
                  }, drift ? 'Garder la version du serveur (abandonner ma modif)' : 'Abandonner ma modification')
                )
              );
            })
      )
    );
  }

  exports.SyncStatusBanner = SyncStatusBanner;
  exports.SyncReviewModal = SyncReviewModal;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);
