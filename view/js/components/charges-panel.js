/**
 * Charges récurrentes (Trésorerie) : tableau allégé + tiroir d'édition.
 *
 * Remplace le EditableTable (9 colonnes) par un tableau compact (Nom, Montant, Certaine,
 * Commentaire) et un tiroir latéral droit qui expose tous les champs de la charge, sur le même
 * modèle que les tiroirs Crédits (loans-panel.js) et Objectifs (objectif-card.js) : un clic sur
 * une ligne ouvre le tiroir, chaque champ y sauvegarde immédiatement (pas de bouton
 * "Enregistrer", comme pour les autres tableaux de la page Trésorerie).
 *
 * Le bouton "+" réutilise l'ajout existant (onAdd, qui crée une ligne par défaut côté back/local)
 * puis ouvre automatiquement le tiroir sur la ligne nouvellement créée, détectée par différence
 * d'identifiants avant/après l'appel.
 *
 * Une charge est affichée sur un fond légèrement différent quand elle n'est pas active
 * aujourd'hui : une date de début ou de fin absente est traitée comme une absence de borne de ce
 * côté (pas comme "toujours inactive"), contrairement à la convention de monthsActiveInYear()
 * dans calculations.js qui sert aux projections annuelles et non à cet indicateur visuel.
 *
 * "Mois d'échéance" se saisit via une grille de cases à cocher (3 colonnes) plutôt qu'en texte
 * libre, avec un bouton "Tout sélectionner" ; au moins un mois doit rester coché. Le format stocké
 * (dueMonthsDisplay, ex. "1,3,6" ou vide = tous les mois) ne change pas, pour rester compatible
 * avec la validation existante dans cashflow-view.js (onCell, champ "dueMonthsDisplay").
 *
 * "Charge certaine" utilise un interrupteur à bascule (Switch) plutôt qu'une case à cocher native,
 * moins lisible seule dans le tiroir.
 */
(function (exports) {
  'use strict';

  const { useState, useRef, useEffect } = React;
  const h = React.createElement;
  const BA = exports.C ? exports : (window.BudgetApp || {});
  const C = BA.C || {};
  const { Field, PercentField, IconBtn } = BA;
  const eur = BA.eur || (v => `${Number(v) || 0} €`);

  // ---------------------------------------------------------------------------
  // Styles & petits composants partagés (mêmes tokens que loans-panel.js / objectif-card.js)
  // ---------------------------------------------------------------------------

  const line = C.line || '#DED6C4';
  const ink = C.ink || '#232A2E';
  const inkSoft = C.inkSoft || '#6B7278';
  const pine = C.pine || '#2F5D50';
  const pineSoft = C.pineSoft || '#E3ECE8';
  const brick = C.brick || '#A8503C';
  const paper = C.paper || '#F6F3EC';
  const panel = C.panel || '#FFFFFF';
  const panelAlt = C.panelAlt || '#EFEAE0';

  const inputBox = { border: `1px solid ${line}`, borderRadius: 7, padding: '2px 6px', background: '#fff' };
  const buttonBase = { fontSize: 12.5, borderRadius: 7, padding: '7px 12px', cursor: 'pointer', fontWeight: 600, border: 'none' };
  const primaryButton = { ...buttonBase, background: pine, color: '#fff' };
  const softButton = { ...buttonBase, background: pineSoft, color: pine };
  const dangerButton = { ...buttonBase, background: 'transparent', color: brick, border: `1px solid ${brick}` };

  function Labeled({ label, hint, children }) {
    return h('div', null,
      h('label', { style: { display: 'block', fontSize: 11, color: inkSoft, marginBottom: 4 } }, label),
      h('div', { style: inputBox }, children),
      hint ? h('div', { style: { fontSize: 10.5, color: inkSoft, marginTop: 3 } }, hint) : null);
  }

  function Block({ title, children }) {
    return h('div', { style: { background: paper, borderRadius: 10, padding: 16, border: `1px solid ${line}`, marginBottom: 16 } },
      h('div', { style: { fontSize: 12, fontWeight: 700, textTransform: 'uppercase', letterSpacing: 0.5, color: pine, marginBottom: 12 } }, title),
      children);
  }

  const toTextOrEmpty = v => (v === null || v === undefined) ? '' : v;

  /** Active aujourd'hui si la date du jour est dans [start, end] ; une borne absente ne restreint pas. */
  function isChargeActiveToday(row) {
    const today = new Date();
    if (row.start) {
      const start = new Date(row.start);
      if (!isNaN(start) && today < start) return false;
    }
    if (row.end) {
      const end = new Date(row.end);
      if (!isNaN(end) && today > end) return false;
    }
    return true;
  }

  /** Interrupteur à bascule (remplace la case à cocher native, peu lisible pour un champ isolé). */
  function Switch({ value, onChange }) {
    return h('button', {
      type: 'button', role: 'switch', 'aria-checked': !!value, onClick: () => onChange(!value),
      style: {
        position: 'relative', width: 44, height: 24, borderRadius: 999, border: 'none', padding: 0,
        cursor: 'pointer', flexShrink: 0, background: value ? pine : line, transition: 'background 150ms ease'
      }
    }, h('span', {
      style: {
        position: 'absolute', top: 2, left: value ? 22 : 2, width: 20, height: 20, borderRadius: '50%',
        background: '#fff', boxShadow: '0 1px 2px rgba(0, 0, 0, 0.3)', transition: 'left 150ms ease'
      }
    }));
  }

  const MONTH_LABELS = ['Janv.', 'Févr.', 'Mars', 'Avr.', 'Mai', 'Juin', 'Juil.', 'Août', 'Sept.', 'Oct.', 'Nov.', 'Déc.'];

  /** dueMonthsDisplay ("1,3,6" ou vide) -> ensemble des mois cochés ; vide = les 12 mois (convention existante). */
  function parseDueMonths(display) {
    const trimmed = String(display ?? '').trim();
    if (!trimmed) return new Set([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]);
    return new Set(trimmed.split(/[,\s]+/).filter(Boolean).map(Number).filter(n => n >= 1 && n <= 12));
  }

  /** Ensemble de mois -> dueMonthsDisplay ; les 12 mois se simplifient en chaîne vide. */
  function formatDueMonths(selected) {
    return selected.size >= 12 ? '' : Array.from(selected).sort((a, b) => a - b).join(',');
  }

  /** Grille de cases à cocher (3 colonnes) pour choisir les mois d'échéance, avec "Tout sélectionner". */
  function DueMonthsGrid({ value, onChange }) {
    const selected = parseDueMonths(value);
    const toggle = m => {
      const next = new Set(selected);
      if (next.has(m)) {
        if (next.size <= 1) return; // au moins un mois doit rester coché
        next.delete(m);
      } else {
        next.add(m);
      }
      onChange(formatDueMonths(next));
    };
    return h('div', null,
      h('div', { style: { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '6px 10px', marginBottom: 8 } },
        MONTH_LABELS.map((label, idx) => {
          const m = idx + 1;
          return h('label', { key: m, style: { display: 'flex', alignItems: 'center', gap: 6, fontSize: 12.5, color: ink, cursor: 'pointer' } },
            h('input', {
              type: 'checkbox', checked: selected.has(m), onChange: () => toggle(m),
              style: { accentColor: pine, width: 14, height: 14, cursor: 'pointer' }
            }),
            label);
        })),
      h('button', {
        type: 'button', onClick: () => onChange(''),
        style: { ...softButton, padding: '4px 10px', fontSize: 11.5 }
      }, 'Tout sélectionner'));
  }

  // ---------------------------------------------------------------------------
  // Tableau allégé
  // ---------------------------------------------------------------------------

  function ChargeRow({ row, onOpen, onRemove }) {
    const active = isChargeActiveToday(row);
    const amount = row.certain ? row.amountPerOccurrence : eur(Number(row.monthly) || 0);
    const amountSuffix = row.certain ? '/ échéance' : '/ mois';
    return h('tr', {
      onClick: onOpen,
      style: { borderBottom: `1px solid ${line}`, cursor: 'pointer', background: active ? 'transparent' : panelAlt }
    },
      h('td', { style: { padding: '8px 6px', fontWeight: 600, color: ink } }, row.label || '(sans nom)'),
      h('td', { style: { padding: '8px 6px', textAlign: 'right', fontFamily: "'IBM Plex Mono', monospace", whiteSpace: 'nowrap' } },
        amount, h('span', { style: { color: inkSoft, fontSize: 11, marginLeft: 4 } }, amountSuffix)),
      h('td', { style: { padding: '8px 6px', textAlign: 'center' } },
        row.certain
          ? h('span', { style: { fontSize: 10.5, fontWeight: 700, color: pine, background: pineSoft, borderRadius: 999, padding: '2px 8px', whiteSpace: 'nowrap' } }, 'Certaine')
          : h('span', { style: { fontSize: 11, color: inkSoft } }, '—')),
      h('td', {
        style: {
          padding: '8px 6px', color: inkSoft, fontSize: 12.5, maxWidth: 260,
          overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap'
        },
        title: row.notes || ''
      }, row.notes || ''),
      h('td', { style: { padding: '8px 6px', whiteSpace: 'nowrap', textAlign: 'right' } },
        h(IconBtn, { title: 'Supprimer la ligne', danger: true, onClick: e => { e.stopPropagation(); onRemove(row.id); } }, '✕')));
  }

  // ---------------------------------------------------------------------------
  // Tiroir d'édition
  // ---------------------------------------------------------------------------

  function ChargeDrawer({ row, categoryOptions, onChange, onClose, onRemove }) {
    if (!row) return null;
    return h('div', { style: { position: 'fixed', top: 0, left: 0, right: 0, bottom: 0, zIndex: 1000, display: 'flex', justifyContent: 'flex-end', background: 'rgba(0, 0, 0, 0.4)', backdropFilter: 'blur(2px)' } },
      h('div', { style: { flex: 1 }, onClick: onClose }),
      h('div', { style: { width: 560, maxWidth: '92vw', height: '100%', background: panel, boxShadow: '-4px 0 24px rgba(0, 0, 0, 0.15)', display: 'flex', flexDirection: 'column' } },
        h('div', { style: { padding: '18px 24px', borderBottom: `1px solid ${line}`, display: 'flex', justifyContent: 'space-between', alignItems: 'center', background: paper } },
          h('div', null,
            h('h3', { style: { margin: 0, fontFamily: "'Newsreader', serif", fontSize: 20, color: ink } }, row.label || 'Charge récurrente'),
            h('div', { style: { fontSize: 12, color: inkSoft, marginTop: 2 } }, 'Montant, échéances et période d\'activité')),
          h('button', { type: 'button', onClick: onClose, 'aria-label': 'Fermer', style: { border: 'none', background: 'transparent', fontSize: 20, cursor: 'pointer', color: inkSoft } }, '✕')),

        h('div', { style: { flex: 1, overflowY: 'auto', padding: 24 } },
          h(Block, { title: '1. Identification' },
            h('div', { style: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, marginBottom: 14 } },
              h(Labeled, { label: 'Libellé' },
                h(Field, { type: 'text', value: toTextOrEmpty(row.label), onChange: v => onChange('label', v) })),
              h(Labeled, { label: 'Catégorie bancaire' },
                h(Field, { type: 'select', value: toTextOrEmpty(row.categoryId), onChange: v => onChange('categoryId', v), options: categoryOptions }))),
            h('div', { style: { display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 16 } },
              h('div', null,
                h('div', { style: { fontSize: 13, fontWeight: 600, color: ink } }, 'Charge certaine'),
                h('div', { style: { fontSize: 10.5, color: inkSoft, marginTop: 2, maxWidth: 400 } }, 'Montant et date connus à l\'avance : éligible à l\'import direct dans les opérations en cours de Pointage, mois par mois.')),
              h(Switch, { value: !!row.certain, onChange: v => onChange('certain', v) }))),

          h(Block, { title: '2. Montant et échéances' },
            h('div', { style: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, marginBottom: 14 } },
              h(Labeled, { label: '€ / mois' },
                h(Field, { type: 'number', mono: true, align: 'right', value: row.monthly, onChange: v => onChange('monthly', v) })),
              h(Labeled, { label: 'Croissance annuelle %', hint: 'Sans taux saisi, la charge suit l\'inflation ; mettez 0 % pour la geler explicitement.' },
                h(PercentField, { mono: true, align: 'right', value: row.growthRate, onChange: v => onChange('growthRate', v) }))),
            h('label', { style: { display: 'block', fontSize: 11, color: inkSoft, marginBottom: 6 } }, 'Mois d\'échéance'),
            h(DueMonthsGrid, { value: row.dueMonthsDisplay, onChange: v => onChange('dueMonthsDisplay', v) }),
            h('div', { style: { fontSize: 10.5, color: inkSoft, marginTop: 8 } },
              'Soit ', h('strong', null, row.amountPerOccurrence ?? ''), ' par échéance (', parseDueMonths(row.dueMonthsDisplay).size, ' fois par an).')),

          h(Block, { title: '3. Période d\'activité' },
            h('div', { style: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12 } },
              h(Labeled, { label: 'Début' },
                h(Field, { type: 'date', value: toTextOrEmpty(row.start), onChange: v => onChange('start', v) })),
              h(Labeled, { label: 'Fin' },
                h(Field, { type: 'date', value: toTextOrEmpty(row.end), onChange: v => onChange('end', v) })))),

          h(Block, { title: '4. Commentaire' },
            h(Labeled, { label: 'Notes' },
              h(Field, { type: 'text', value: toTextOrEmpty(row.notes), onChange: v => onChange('notes', v) })))),

        h('div', { style: { padding: '14px 24px', borderTop: `1px solid ${line}`, display: 'flex', justifyContent: 'space-between', gap: 8, background: paper } },
          h('button', { type: 'button', onClick: onRemove, style: dangerButton }, 'Supprimer'),
          h('button', { type: 'button', onClick: onClose, style: primaryButton }, 'Fermer'))));
  }

  // ---------------------------------------------------------------------------
  // Panneau : tableau + tiroir
  // ---------------------------------------------------------------------------

  /**
   * @param {object[]} rows               lignes de charges (déjà enrichies : dueMonthsDisplay,
   *                                       amountPerOccurrence — voir cashflow-view.js)
   * @param {object[]} categoryOptions    options de la liste déroulante "Catégorie bancaire"
   * @param {(id:string, field:string, value:any) => void} onCell
   * @param {() => void} onAdd
   * @param {(id:string) => void} onRemove
   */
  function ChargesPanel({ rows, categoryOptions, onCell, onAdd, onRemove }) {
    const [openId, setOpenId] = useState(null);
    const pendingAddRef = useRef(false);
    const prevIdsRef = useRef(null);

    useEffect(() => {
      if (pendingAddRef.current && prevIdsRef.current) {
        const newRow = (rows || []).find(r => !prevIdsRef.current.has(r.id));
        if (newRow) {
          pendingAddRef.current = false;
          prevIdsRef.current = null;
          setOpenId(newRow.id);
        }
      }
    }, [rows]);

    const active = (rows || []).find(r => r.id === openId) || null;
    const close = () => setOpenId(null);
    const add = () => {
      prevIdsRef.current = new Set((rows || []).map(r => r.id));
      pendingAddRef.current = true;
      onAdd();
    };

    return h(React.Fragment, null,
      h('div', { style: { overflowX: 'auto' } },
        h('table', { style: { width: '100%', borderCollapse: 'collapse', fontSize: 13 } },
          h('thead', null, h('tr', null,
            h('th', { style: { textAlign: 'left', fontSize: 11, letterSpacing: 0.4, textTransform: 'uppercase', color: inkSoft, fontWeight: 600, padding: '0 6px 8px', borderBottom: `1px solid ${line}` } }, 'Nom'),
            h('th', { style: { textAlign: 'right', fontSize: 11, letterSpacing: 0.4, textTransform: 'uppercase', color: inkSoft, fontWeight: 600, padding: '0 6px 8px', borderBottom: `1px solid ${line}` } }, 'Montant'),
            h('th', { style: { textAlign: 'center', fontSize: 11, letterSpacing: 0.4, textTransform: 'uppercase', color: inkSoft, fontWeight: 600, padding: '0 6px 8px', borderBottom: `1px solid ${line}` } }, 'Certaine'),
            h('th', { style: { textAlign: 'left', fontSize: 11, letterSpacing: 0.4, textTransform: 'uppercase', color: inkSoft, fontWeight: 600, padding: '0 6px 8px', borderBottom: `1px solid ${line}` } }, 'Commentaire'),
            h('th', { style: { width: 32, borderBottom: `1px solid ${line}` } }))),
          h('tbody', null, (rows || []).length === 0
            ? h('tr', null, h('td', { colSpan: 5, style: { padding: '10px 6px', color: inkSoft, fontStyle: 'italic' } }, 'Aucune charge récurrente enregistrée pour l\'instant.'))
            : rows.map(row => h(ChargeRow, { key: row.id, row, onOpen: () => setOpenId(row.id), onRemove }))))),
      h('button', {
        type: 'button', onClick: add,
        style: { marginTop: 12, display: 'flex', alignItems: 'center', gap: 6, ...softButton }
      }, '+ Ajouter une dépense récurrente'),
      active
        ? h(ChargeDrawer, {
          row: active, categoryOptions,
          onChange: (field, value) => onCell(active.id, field, value),
          onClose: close,
          onRemove: () => { onRemove(active.id); close(); }
        })
        : null);
  }

  exports.ChargesPanel = ChargesPanel;
})(typeof window !== 'undefined' ? (window.BudgetApp = window.BudgetApp || {}) : module.exports);
