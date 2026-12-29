/**
 * CPT-21C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) : écran de
 * confirmation d'un import JSON complet (Sauvegarde), consommant l'analyse de CPT-21B
 * (POST /budget/import/analyze). N'apparaît que si l'analyse relève un compte inconnu ou une
 * ambiguïté à trancher (voir BudgetStore#importParsedBudget côté appelant) ; l'annulation à tout
 * moment ne déclenche aucune écriture, ni locale ni serveur.
 */
(function (exports) {
  'use strict';

  const {
    useState,
    useEffect
  } = React;
  const {
    C,
    radius,
    space,
    fontSize,
    Modal,
    Button
  } = exports.C ? exports : window.BudgetApp || {};

  /**
   * @param {boolean} open
   * @param {{unknownAccounts:Array<{id:string,label:string,transactionCount:number,pendingOperationCount:number}>, fallbackAccountRequired:boolean, unassignedTransactionCount:number, unassignedPendingOperationCount:number}} analysis
   * @param {Array<{id:string,label:string,status:'ACTIF'|'CLOS'}>} existingAccounts Comptes déjà en
   *   base (actifs et clos), pour le choix du compte de repli — même liste que celle consommée par
   *   l'action « Déplacer vers un autre compte » (CPT-10).
   * @param {Function} onConfirm ({accountIdsToImport: string[], fallbackAccountId: string|null}) => void
   * @param {Function} onCancel () => void, annule sans aucune écriture
   */
  function ImportAccountChoiceModal({ open, analysis, existingAccounts, onConfirm, onCancel }) {
    const unknownAccounts = (analysis && analysis.unknownAccounts) || [];
    const fallbackRequired = !!(analysis && analysis.fallbackAccountRequired);

    const [selected, setSelected] = useState({});
    const [fallbackAccountId, setFallbackAccountId] = useState("");

    useEffect(() => {
      if (!open) return;
      // Par défaut, chaque compte inconnu est importé : aucune perte de données tolérée (section
      // 3.7) — l'utilisateur décoche explicitement ceux qu'il veut ignorer.
      const initial = {};
      unknownAccounts.forEach(a => { initial[a.id] = true; });
      setSelected(initial);
      setFallbackAccountId("");
      // Volontairement limité à l'ouverture de la modale : recalculer à chaque rendu romprait la
      // saisie de l'utilisateur en cours.
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [open, analysis]);

    if (!open || !analysis) return null;

    const toggle = id => setSelected(prev => ({ ...prev, [id]: !prev[id] }));
    const accountsToCreate = unknownAccounts.filter(a => selected[a.id]);
    // Compte de repli : comptes déjà en base (actifs ou clos, même liste que CPT-10) et comptes
    // inconnus choisis pour l'import (ils existeront bien une fois l'import confirmé) — même
    // périmètre que celui validé côté backend (DefaultBudgetImportUseCase#resolveFallback).
    const fallbackCandidates = [
      ...(existingAccounts || []).map(a => ({ id: a.id, label: a.label, closed: a.status === "CLOS" })),
      ...accountsToCreate.map(a => ({ id: a.id, label: a.label, closed: false, isNew: true }))
    ];
    const canConfirm = !fallbackRequired || !!fallbackAccountId;

    return React.createElement(Modal, {
      open: true,
      size: "md",
      title: "Comptes à confirmer avant import",
      subtitle: "CPT-21 : cette sauvegarde référence des comptes inconnus ou des lignes sans compte.",
      onClose: onCancel,
      footer: React.createElement(React.Fragment, null,
        React.createElement(Button, {
          variant: "ghost",
          size: "sm",
          onClick: onCancel
        }, "Annuler"),
        React.createElement(Button, {
          variant: "primary",
          size: "sm",
          disabled: !canConfirm,
          onClick: () => onConfirm({
            accountIdsToImport: accountsToCreate.map(a => a.id),
            fallbackAccountId: fallbackRequired ? fallbackAccountId : null
          })
        }, "Importer")
      )
    }, React.createElement("div", {
      style: { display: "flex", flexDirection: "column", gap: space?.md || 12 }
    },
      unknownAccounts.length > 0 && React.createElement("div", null,
        React.createElement("div", {
          style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278", marginBottom: space?.xs || 4 }
        }, "Comptes inconnus de cette sauvegarde : à importer (créés tels quels) ou à ignorer (leurs lignes sont alors exclues)."),
        unknownAccounts.map(a => React.createElement("label", {
          key: a.id,
          style: {
            display: "flex",
            alignItems: "center",
            gap: space?.sm || 8,
            padding: `${space?.xs || 4}px 0`,
            cursor: "pointer"
          }
        },
          React.createElement("input", {
            type: "checkbox",
            checked: !!selected[a.id],
            onChange: () => toggle(a.id)
          }),
          React.createElement("span", {
            style: { fontSize: fontSize?.base || 13, color: C?.ink || "#232A2E" }
          }, `${a.label} — ${a.transactionCount || 0} transaction(s), ${a.pendingOperationCount || 0} opération(s) en attente`)
        ))
      ),
      fallbackRequired && React.createElement("div", null,
        React.createElement("label", {
          style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278" }
        }, `Compte des lignes sans compte (${analysis.unassignedTransactionCount || 0} transaction(s), `
          + `${analysis.unassignedPendingOperationCount || 0} opération(s) en attente) :`),
        React.createElement("select", {
          value: fallbackAccountId,
          onChange: e => setFallbackAccountId(e.target.value),
          style: {
            width: "100%",
            boxSizing: "border-box",
            padding: `${space?.sm || 8}px ${space?.md || 12}px`,
            borderRadius: radius?.sm || 4,
            border: `1px solid ${C?.line || "#DED6C4"}`,
            fontSize: fontSize?.base || 13,
            marginTop: space?.xs || 4
          }
        },
          React.createElement("option", { value: "" }, "— choisir —"),
          fallbackCandidates.map(a => React.createElement("option", {
            key: a.id,
            value: a.id
          }, a.closed ? `${a.label} (clos)` : (a.isNew ? `${a.label} (nouveau)` : a.label)))
        )
      )
    ));
  }

  exports.ImportAccountChoiceModal = ImportAccountChoiceModal;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);
