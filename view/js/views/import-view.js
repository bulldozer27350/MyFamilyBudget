/**
 * Vue Import (ImportBankView : Import CSV bancaire, Mapping, Déduplication, Catégorisation & Règles)
 */
(function (exports) {
  'use strict';

  const {
    useState,
    useMemo,
    useEffect,
    useCallback
  } = React;
  const {
    C,
    eurExact,
    uid,
    radius,
    space,
    fontSize
  } = exports.C ? exports : window.BudgetApp || {};
  const {
    parseCSVText,
    parseDateWithFormat,
    parseAmountText,
    transactionDedupeKey,
    ruleKeyFromLabel,
    applyRulesToTransactions
  } = exports.parseCSVText ? exports : window.BudgetApp || {};
  const {
    BudgetApi
  } = exports.BudgetApi ? exports : window.BudgetApp || {};
  const {
    SectionCard,
    EditableTable,
    Button,
    fileButtonStyle,
    Badge,
    Callout,
    EmptyState,
    LoadingState
  } = exports.SectionCard ? exports : window.BudgetApp || {};
  const {
    Modal,
    ConfirmDialog
  } = exports.Modal ? exports : window.BudgetApp || {};
  const {
    fontWeight
  } = exports.fontWeight ? exports : window.BudgetApp || {};
  const DATE_FORMAT_OPTIONS = ["DD/MM/YYYY", "YYYY-MM-DD", "MM/DD/YYYY", "DD-MM-YYYY", "DD.MM.YYYY"];
  const DELIMITER_OPTIONS = [{
    value: ";",
    label: "Point-virgule ( ; )"
  }, {
    value: ",",
    label: "Virgule ( , )"
  }, {
    value: "\t",
    label: "Tabulation"
  }];
  const inputStyle = {
    border: `1px solid ${C?.line || "#DED6C4"}`,
    borderRadius: 7,
    padding: "8px 10px",
    fontSize: 14,
    width: 140
  };
  const btnSmStyle = {
    fontSize: 11,
    padding: "3px 8px",
    borderRadius: 5,
    border: `1px solid ${C?.line || "#DED6C4"}`,
    background: C?.panelAlt || "#EFEAE0",
    color: C?.ink || "#232A2E",
    cursor: "pointer"
  };

  /**
   * Tableau générique triable et filtrable
   */
  function SortFilterTable({
    rows,
    columns,
    emptyLabel,
    renderRow,
    maxHeight = 480,
    defaultSort = {
      key: null,
      dir: "desc"
    },
    pageSize = 150,
    // Filtres gérés par le parent (ex. recherche côté serveur, appliquée avant la pagination), un par
    // colonne concernée : [{ key, value, onChange, loading, options? }]. Chacune de ces colonnes n'est
    // alors pas refiltrée localement (les `rows` reçues sont déjà le résultat filtré) : seul l'affichage
    // de son champ est délégué à `value`/`onChange` au lieu de l'état de filtre local. `options`, quand
    // présent, fait afficher un <select> (comme `col.filterOptions` pour un filtre local) plutôt qu'un
    // champ texte.
    externalFilters = [],
    // Tri géré par le parent (ex. tri côté serveur, appliqué avant la pagination), pour un sous-ensemble de
    // colonnes : { sortableKeys: [...], value: { key, dir }, onChange }. Quand présent, les `rows` reçues
    // sont déjà le résultat trié (aucun tri local n'est appliqué en plus) ; seules les colonnes listées dans
    // `sortableKeys` restent cliquables pour trier (les autres, ex. une colonne sans ordre total simple,
    // perdent leur en-tête cliquable plutôt que de reproduire le même défaut sur cette seule colonne).
    externalSort = null
  }) {
    const [sortConfig, setSortConfig] = useState(defaultSort);
    const [filters, setFilters] = useState({});
    const [visibleCount, setVisibleCount] = useState(pageSize);
    const externalFilterKeys = externalFilters.map(ef => ef.key);
    const activeExternalFilterCount = externalFilters.filter(ef => String(ef.value || "").trim() !== "").length;
    const activeFilterCount = Object.values(filters).filter(v => v && String(v).trim() !== "").length
      + activeExternalFilterCount;
    const filteredSorted = useMemo(() => {
      let result = rows || [];
      const localFilterColumns = columns.filter(c => !externalFilterKeys.includes(c.key));
      const hasActiveLocalFilter = Object.values(filters).some(v => v && String(v).trim() !== "");
      if (hasActiveLocalFilter) {
        result = result.filter(r => localFilterColumns.every(col => {
          const term = (filters[col.key] || "").trim().toLowerCase();
          if (!term) return true;
          if (col.filterValue) {
            const fv = col.filterValue(r);
            if (Array.isArray(fv)) {
              return fv.map(v => String(v).toLowerCase()).includes(term.toLowerCase());
            }
            return String(fv).toLowerCase() === term.toLowerCase();
          }
          return String(col.display ? col.display(r) : col.value(r)).toLowerCase().includes(term);
        }));
      }
      // Si le tri est délégué au serveur, les `rows` reçues sont déjà dans l'ordre demandé : un tri local
      // en plus, sur la seule page déjà renvoyée, reproduirait exactement le défaut corrigé (un tri qui ne
      // porte que sur la page affichée plutôt que sur l'ensemble des résultats).
      if (!externalSort && sortConfig.key) {
        const col = columns.find(c => c.key === sortConfig.key);
        result = [...result].sort((a, b) => {
          const va = col.value(a),
            vb = col.value(b);
          const cmp = col.numeric ? (Number(va) || 0) - (Number(vb) || 0) : String(va).localeCompare(String(vb), "fr");
          return sortConfig.dir === "asc" ? cmp : -cmp;
        });
      }
      return result;
    }, [rows, columns, filters, externalFilterKeys, sortConfig, externalSort]);
    const effectiveSortConfig = externalSort ? externalSort.value : sortConfig;
    const isSortable = col => !externalSort || externalSort.sortableKeys.includes(col.key);
    const handleSort = key => {
      if (!isSortable({ key })) return;
      const current = externalSort ? externalSort.value : sortConfig;
      const next = current.key === key
        ? { key, dir: current.dir === "asc" ? "desc" : "asc" }
        : { key, dir: "asc" };
      if (externalSort) {
        externalSort.onChange(next);
      } else {
        setSortConfig(next);
      }
    };

    // Un changement de filtre ou de tri repart du haut de la liste : au-delà de
    // quelques centaines de transactions, construire une <tr> par ligne pour la
    // totalité du résultat filtré ralentit le rendu (et le ralentira d'autant plus que
    // le nombre total de transactions augmentera au fil des années) pour un bénéfice nul,
    // l'utilisateur ne regardant de toute façon qu'une poignée de lignes à la fois. On ne
    // réinitialise volontairement pas sur un simple changement de `rows` (ex. : une
    // catégorisation qui met à jour une ligne) afin de ne pas faire "sauter" l'affichage
    // pendant une série de catégorisations.
    useEffect(() => {
      setVisibleCount(pageSize);
    }, [filters, sortConfig, pageSize]);
    // Rendu de la cellule de filtre d'une colonne : un <select> si un filtre externe (serveur) déclare
    // des `options`, ou si la colonne déclare des `filterOptions` (filtre local) ; un champ texte sinon.
    // Extrait du rendu principal (plutôt qu'un ternaire/IIFE en ligne) pour rester lisible.
    const renderFilterCell = col => {
      const ext = externalFilters.find(ef => ef.key === col.key);
      const selectOptions = (ext && ext.options) || col.filterOptions;
      const commonStyle = {
        width: "100%",
        fontSize: 11,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: 4,
        background: C?.panel || "#FFFFFF"
      };
      if (selectOptions) {
        return /*#__PURE__*/React.createElement("select", {
          value: ext ? ext.value : (filters[col.key] || ""),
          onChange: e => {
            if (ext) {
              ext.onChange(e.target.value);
            } else {
              setFilters(f => ({ ...f, [col.key]: e.target.value }));
            }
          },
          style: { ...commonStyle, padding: "3px 4px" }
        }, /*#__PURE__*/React.createElement("option", {
          value: ""
        }, "Tous"), selectOptions.map(o => /*#__PURE__*/React.createElement("option", {
          key: o.value,
          value: o.value
        }, o.label)));
      }
      return /*#__PURE__*/React.createElement("input", {
        type: "text",
        value: ext ? ext.value : (filters[col.key] || ""),
        onChange: e => {
          if (ext) {
            ext.onChange(e.target.value);
          } else {
            setFilters(f => ({ ...f, [col.key]: e.target.value }));
          }
        },
        placeholder: (ext && ext.loading) ? "Recherche…" : "Filtrer…",
        style: { ...commonStyle, padding: "3px 6px", textAlign: col.align, boxSizing: "border-box" }
      });
    };
    const visibleRows = filteredSorted.slice(0, visibleCount);
    const hasMore = filteredSorted.length > visibleRows.length;

    return /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        gap: 14,
        flexWrap: "wrap",
        marginBottom: 10,
        fontSize: 12,
        color: C?.inkSoft || "#6B7278",
        alignItems: "center"
      }
    }, /*#__PURE__*/React.createElement("span", null, /*#__PURE__*/React.createElement("strong", {
      style: {
        color: C?.ink || "#232A2E"
      }
    }, hasMore ? `${visibleRows.length} / ${filteredSorted.length}` : filteredSorted.length), activeFilterCount > 0 ? ` sur ${(rows || []).length}` : ""), activeFilterCount > 0 && /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "sm",
      onClick: () => {
        setFilters({});
        externalFilters.forEach(ef => ef.onChange(""));
      }
    }, "✕ Réinitialiser les filtres")),
    // Le tableau reste affiché même sans ligne : les filtres serveur vident `rows`, et l'utilisateur
    // doit garder les en-têtes et les champs de saisie pour corriger sa recherche.
    /*#__PURE__*/React.createElement("div", {
      style: {
        maxHeight,
        overflow: "auto",
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: 8
      }
    }, /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 12,
        minWidth: 760
      }
    }, /*#__PURE__*/React.createElement("thead", {
      style: {
        position: "sticky",
        top: 0,
        background: C?.panelAlt || "#EFEAE0",
        zIndex: 1
      }
    }, /*#__PURE__*/React.createElement("tr", null, columns.map(col => {
      const sortable = isSortable(col);
      return /*#__PURE__*/React.createElement("th", {
      key: col.key,
      onClick: sortable ? () => handleSort(col.key) : undefined,
      title: sortable ? "Cliquer pour trier" : undefined,
      style: {
        textAlign: col.align,
        padding: "8px 7px",
        color: effectiveSortConfig.key === col.key ? C?.pine || "#2F5D50" : C?.inkSoft || "#6B7278",
        fontSize: 10.5,
        textTransform: "uppercase",
        letterSpacing: 0.3,
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`,
        whiteSpace: "nowrap",
        cursor: sortable ? "pointer" : "default",
        userSelect: "none"
      }
    }, col.label, effectiveSortConfig.key === col.key ? effectiveSortConfig.dir === "asc" ? " ▲" : " ▼" : "");
    })), /*#__PURE__*/React.createElement("tr", null, columns.map(col => /*#__PURE__*/React.createElement("th", {
      key: col.key,
      style: {
        padding: "4px 7px",
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`,
        background: C?.panelAlt || "#EFEAE0"
      }
    }, renderFilterCell(col))))), /*#__PURE__*/React.createElement("tbody", null, filteredSorted.length === 0 ? /*#__PURE__*/React.createElement("tr", null, /*#__PURE__*/React.createElement("td", {
      colSpan: columns.length,
      style: {
        padding: "16px 7px",
        textAlign: "center",
        color: C?.inkSoft || "#6B7278"
      }
    }, activeFilterCount > 0 ? "Aucun résultat ne correspond à votre recherche." : emptyLabel)) : visibleRows.map(r => renderRow(r))))), hasMore && /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "sm",
      onClick: () => setVisibleCount(c => c + pageSize),
      style: {
        marginTop: space?.sm + 2 || 10
      }
    }, `Afficher ${Math.min(pageSize, filteredSorted.length - visibleRows.length)} ligne(s) de plus (${filteredSorted.length - visibleRows.length} restante(s))`));
  }

  /**
   * Modale de ventilation des dépenses (splits)
   */
  function SplitModal({
    transaction,
    categories,
    onSave,
    onClose
  }) {
    const targetTotal = Math.abs(Number(transaction?.amount) || 0);
    const isExpense = (Number(transaction?.amount) || 0) < 0;

    const [splits, setSplits] = useState(() => {
      if (transaction?.splits && transaction.splits.length > 0) {
        return transaction.splits.map(s => ({
          id: s.id || uid(),
          categoryId: s.categoryId || "",
          amount: Math.abs(Number(s.amount) || 0),
          label: s.label || ""
        }));
      }
      const half = Math.round((targetTotal / 2) * 100) / 100;
      const remainder = Math.round((targetTotal - half) * 100) / 100;
      return [
        { id: uid(), categoryId: transaction?.categoryId || categories[0]?.id || "", amount: half, label: "" },
        { id: uid(), categoryId: categories[1]?.id || categories[0]?.id || "", amount: remainder, label: "" }
      ];
    });

    const [errorMsg, setErrorMsg] = useState("");

    const currentSum = useMemo(() => {
      return splits.reduce((sum, s) => sum + (Number(s.amount) || 0), 0);
    }, [splits]);

    const reliquat = Math.round((targetTotal - currentSum) * 100) / 100;
    const isBalanced = Math.abs(reliquat) < 0.005;

    const updateSplit = (id, field, value) => {
      setSplits(prev => prev.map(s => {
        if (s.id !== id) return s;
        if (field === "amount") {
          const num = parseFloat(String(value).replace(",", "."));
          return { ...s, amount: isNaN(num) ? "" : num };
        }
        return { ...s, [field]: value };
      }));
    };

    const addLine = () => {
      const nextAmount = reliquat > 0 ? reliquat : 0;
      setSplits(prev => [
        ...prev,
        { id: uid(), categoryId: categories[0]?.id || "", amount: nextAmount, label: "" }
      ]);
    };

    const removeLine = id => {
      if (splits.length <= 1) return;
      setSplits(prev => prev.filter(s => s.id !== id));
    };

    const fillRemaining = id => {
      const otherSum = splits.filter(s => s.id !== id).reduce((sum, s) => sum + (Number(s.amount) || 0), 0);
      const rest = Math.max(0, Math.round((targetTotal - otherSum) * 100) / 100);
      updateSplit(id, "amount", rest);
    };

    const handleSave = () => {
      if (!isBalanced) {
        setErrorMsg(`La ventilation n'est pas équilibrée. Il reste ${eurExact(reliquat)} à ventiler.`);
        return;
      }
      if (splits.some(s => !s.categoryId)) {
        setErrorMsg("Veuillez sélectionner une catégorie pour chaque sous-ligne.");
        return;
      }
      if (splits.some(s => (Number(s.amount) || 0) <= 0)) {
        setErrorMsg("Chaque sous-ligne doit avoir un montant strictement positif.");
        return;
      }

      const finalSplits = splits.map(s => {
        const positiveAmt = Number(s.amount) || 0;
        const signedAmt = isExpense ? -Math.abs(positiveAmt) : Math.abs(positiveAmt);
        return {
          id: s.id,
          categoryId: s.categoryId,
          amount: signedAmt,
          label: (s.label || "").trim()
        };
      });

      onSave(transaction.id, finalSplits);
    };

    const [confirmClear, setConfirmClear] = useState(false);

    const handleClearSplits = () => {
      setConfirmClear(true);
    };

    return /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement(Modal, {
      open: true,
      onClose: onClose,
      size: "lg",
      title: "✂ Ventiler une transaction",
      subtitle: /*#__PURE__*/React.createElement("span", {
        style: {
          fontSize: 13,
          color: C?.ink || "#232A2E",
          fontWeight: fontWeight?.medium || 600
        }
      }, /*#__PURE__*/React.createElement("span", {
        style: {
          fontFamily: "'IBM Plex Mono', monospace",
          color: C?.inkSoft || "#6B7278",
          marginRight: 8
        }
      }, transaction.date ? transaction.date.split("-").reverse().join("/") : ""), /*#__PURE__*/React.createElement("strong", {
        style: {
          marginRight: 10
        }
      }, transaction.label), /*#__PURE__*/React.createElement("span", {
        style: {
          fontFamily: "'IBM Plex Mono', monospace",
          fontWeight: 700,
          color: isExpense ? C?.brick || "#A8503C" : C?.pine || "#2F5D50"
      }
    }, eurExact(transaction.amount)))
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12.5,
        color: C?.inkSoft || "#6B7278",
        marginBottom: 16,
        lineHeight: 1.4
      }
    }, "Répartissez le montant de ", /*#__PURE__*/React.createElement("strong", null, eurExact(targetTotal)), " sur plusieurs catégories (ex : ticket de supermarché partagé entre Alimentation, Habillement et Entretien)."), /*#__PURE__*/React.createElement("div", {
      style: {
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: 8,
        overflow: "hidden",
        marginBottom: 16
      }
    }, /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 12.5
      }
    }, /*#__PURE__*/React.createElement("thead", null, /*#__PURE__*/React.createElement("tr", {
      style: {
        background: C?.panelAlt || "#EFEAE0",
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`
      }
    }, /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "left",
        width: 150
      }
    }, "Montant (€)"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "left",
        width: 220
      }
    }, "Catégorie"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "left"
      }
    }, "Note / Sous-libellé (optionnel)"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "center",
        width: 40
      }
    }))), /*#__PURE__*/React.createElement("tbody", null, splits.map((s, idx) => /*#__PURE__*/React.createElement("tr", {
      key: s.id || idx,
      style: {
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`
      }
    }, /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "8px 10px"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        gap: 4
      }
    }, /*#__PURE__*/React.createElement("input", {
      type: "number",
      step: "0.01",
      min: "0",
      value: s.amount !== undefined ? s.amount : "",
      onChange: e => updateSplit(s.id, "amount", e.target.value),
      placeholder: "0.00",
      style: {
        fontFamily: "'IBM Plex Mono', monospace",
        fontSize: 12.5,
        fontWeight: 600,
        padding: "5px 8px",
        borderRadius: 5,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        width: 80,
        textAlign: "right",
        boxSizing: "border-box"
      }
    }), /*#__PURE__*/React.createElement("span", {
      style: {
        fontSize: 12,
        color: C?.inkSoft || "#6B7278"
      }
    }, "€"), splits.length > 1 && !isBalanced && reliquat > 0 && /*#__PURE__*/React.createElement(Button, {
      variant: "pineOutline",
      size: "xs",
      onClick: () => fillRemaining(s.id),
      title: "Ajuster avec le reste à ventiler"
    }, "🪄 Reste"))), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "8px 10px"
      }
    }, /*#__PURE__*/React.createElement("select", {
      value: s.categoryId || "",
      onChange: e => updateSplit(s.id, "categoryId", e.target.value),
      style: {
        fontSize: 12,
        padding: "5px 8px",
        borderRadius: 5,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        width: "100%",
        background: C?.panel || "#FFFFFF",
        cursor: "pointer"
      }
    }, /*#__PURE__*/React.createElement("option", {
      value: ""
    }, "— Choisir une catégorie —"), categories.map(c => /*#__PURE__*/React.createElement("option", {
      key: c.id,
      value: c.id
    }, c.label)))), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "8px 10px"
      }
    }, /*#__PURE__*/React.createElement("input", {
      type: "text",
      value: s.label || "",
      onChange: e => updateSplit(s.id, "label", e.target.value),
      placeholder: `Note sous-ligne ${idx + 1}`,
      style: {
        fontSize: 12,
        padding: "5px 8px",
        borderRadius: 5,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        width: "100%",
        boxSizing: "border-box"
      }
    })), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "8px 10px",
        textAlign: "center"
      }
    }, splits.length > 1 && /*#__PURE__*/React.createElement(Button, {
      variant: "ghost",
      size: "xs",
      onClick: () => removeLine(s.id),
      style: {
        border: "none",
        color: C?.brick || "#A8503C"
      },
      title: "Supprimer cette sous-ligne"
    }, "✕"))))))), /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        marginBottom: 16
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "pineOutline",
      size: "sm",
      onClick: addLine
    }, "➕ Ajouter une sous-ligne")), /*#__PURE__*/React.createElement("div", {
      style: {
        padding: "12px 16px",
        borderRadius: 8,
        border: `1px solid ${isBalanced ? C?.pine || "#2F5D50" : C?.brick || "#A8503C"}`,
        background: isBalanced ? C?.pineSoft || "#E3ECE8" : C?.brickSoft || "#F4E4DF",
        color: isBalanced ? C?.pine || "#2F5D50" : C?.brick || "#A8503C",
        fontSize: 13,
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        flexWrap: "wrap",
        gap: 10
      }
    }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("strong", null, "Total ventilé : "), /*#__PURE__*/React.createElement("span", {
      style: {
        fontFamily: "'IBM Plex Mono', monospace",
        fontWeight: 700
      }
    }, eurExact(currentSum)), /*#__PURE__*/React.createElement("span", {
      style: {
        margin: "0 8px",
        color: C?.inkSoft || "#6B7278"
      }
    }, "/"), /*#__PURE__*/React.createElement("span", null, "Montant attendu : "), /*#__PURE__*/React.createElement("span", {
      style: {
        fontFamily: "'IBM Plex Mono', monospace",
        fontWeight: 700
      }
    }, eurExact(targetTotal))), /*#__PURE__*/React.createElement("div", null, isBalanced ? /*#__PURE__*/React.createElement("span", {
      style: {
        fontWeight: 700
      }
    }, "✓ Ventilation équilibrée (0,00 € restant)") : /*#__PURE__*/React.createElement("span", {
      style: {
        fontWeight: 700
      }
    }, `⚠️ Reliquat à ventiler : ${eurExact(reliquat)}`))), errorMsg && /*#__PURE__*/React.createElement("div", {
      style: {
        color: C?.brick || "#A8503C",
        fontSize: 12,
        marginTop: 8,
        fontWeight: 600
      }
    }, errorMsg), /*#__PURE__*/React.createElement("div", {
      style: {
        marginTop: 16,
        paddingTop: 14,
        borderTop: `1px solid ${C?.line || "#DED6C4"}`,
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        flexWrap: "wrap",
        gap: 10
      }
    }, /*#__PURE__*/React.createElement("div", null, transaction.splits && transaction.splits.length > 0 && /*#__PURE__*/React.createElement(Button, {
      variant: "danger",
      size: "sm",
      onClick: handleClearSplits
    }, "🗑 Supprimer la ventilation")), /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        gap: 10
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      onClick: onClose
    }, "Annuler"), /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      onClick: handleSave,
      disabled: !isBalanced || splits.length < 1
    }, "✓ Enregistrer la ventilation")))), /*#__PURE__*/React.createElement(ConfirmDialog, {
      open: confirmClear,
      title: "Supprimer la ventilation",
      message: "Voulez-vous supprimer cette ventilation et revenir à une catégorisation simple ?",
      confirmLabel: "Supprimer",
      onCancel: () => setConfirmClear(false),
      onConfirm: () => {
        setConfirmClear(false);
        onSave(transaction.id, []);
      }
    }));
  }

  /**
   * Barre d'onglets des comptes courants (CPT-05, section 3.1 du document 35 :
   * back/doc/architecture/35-backlog-comptes-courants-multiples.md). "Tous les comptes" annule le
   * filtre (comportement identique à avant CPT-05). Les comptes clos ne sont jamais des onglets
   * actifs par défaut : ils n'apparaissent qu'après activation explicite de la bascule dédiée.
   */
  function AccountTabs({
    activeAccounts,
    closedAccounts,
    showClosed,
    selectedId,
    onSelect,
    onToggleClosed,
    onManage
  }) {
    const visibleClosed = showClosed ? closedAccounts : [];
    return /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        gap: 8,
        alignItems: "center",
        flexWrap: "wrap",
        marginBottom: space?.md || 12
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "sm",
      pill: true,
      active: selectedId === "",
      onClick: () => onSelect("")
    }, "Tous les comptes"), activeAccounts.map(a => /*#__PURE__*/React.createElement(Button, {
      key: a.id,
      variant: "secondary",
      size: "sm",
      pill: true,
      active: selectedId === a.id,
      onClick: () => onSelect(a.id)
    }, a.label)), visibleClosed.map(a => /*#__PURE__*/React.createElement(Button, {
      key: a.id,
      variant: "secondary",
      size: "sm",
      pill: true,
      active: selectedId === a.id,
      onClick: () => onSelect(a.id),
      title: "Compte clos",
      style: {
        opacity: 0.65,
        fontStyle: "italic"
      }
    }, a.label, " (clos)")), closedAccounts.length > 0 && /*#__PURE__*/React.createElement(Button, {
      variant: "ghost",
      size: "sm",
      onClick: onToggleClosed
    }, showClosed ? "▲ Masquer les comptes clos" : `▼ Afficher les comptes clos (${closedAccounts.length})`), /*#__PURE__*/React.createElement(Button, {
      variant: "ghost",
      size: "sm",
      onClick: onManage
    }, "⚙ Gérer les comptes"));
  }

  /**
   * Modale de gestion des comptes courants (CPT-05 : créer / renommer / clôturer / rouvrir,
   * consommant l'API REST de CPT-04). Cycle de vie Actif/Clos uniquement (section 3.2 du document
   * 35) : aucune action de suppression n'est proposée ici.
   */
  function AccountsManagerModal({
    accounts,
    busy,
    errorMsg,
    onCreate,
    onRename,
    onCloseAccount,
    onReopenAccount,
    onUpdateBalanceSettings,
    onClose
  }) {
    const [newLabel, setNewLabel] = useState("");
    const [renamingId, setRenamingId] = useState(null);
    const [renameLabel, setRenameLabel] = useState("");
    const [confirmCloseId, setConfirmCloseId] = useState(null);
    // CPT-20C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
    // settingsOpenId = identifiant du compte dont le panneau de réglages de solde est déplié ;
    // settingsDraft = brouillon local des 4 champs pendant l'édition (initialisé depuis le compte
    // à l'ouverture du panneau, perdu si on referme sans enregistrer).
    const [settingsOpenId, setSettingsOpenId] = useState(null);
    const [settingsDraft, setSettingsDraft] = useState(null);

    const toggleBalanceSettings = a => {
      if (settingsOpenId === a.id) {
        setSettingsOpenId(null);
        setSettingsDraft(null);
        return;
      }
      setSettingsOpenId(a.id);
      setSettingsDraft({
        initialBalance: a.initialBalance ?? "",
        pivotDate: a.pivotDate || "",
        pivotMode: a.pivotMode || "auto",
        balanceAtPivotDate: a.balanceAtPivotDate ?? ""
      });
    };
    const submitBalanceSettings = () => {
      if (!settingsDraft) return;
      onUpdateBalanceSettings(settingsOpenId, {
        initialBalance: settingsDraft.initialBalance === "" ? null : Number(settingsDraft.initialBalance),
        pivotDate: settingsDraft.pivotDate || null,
        pivotMode: settingsDraft.pivotMode || null,
        balanceAtPivotDate: settingsDraft.balanceAtPivotDate === "" ? null : Number(settingsDraft.balanceAtPivotDate)
      });
      setSettingsOpenId(null);
      setSettingsDraft(null);
    };

    const sorted = useMemo(() => [...(accounts || [])].sort((a, b) =>
      (a.label || "").localeCompare(b.label || "", "fr")), [accounts]);
    const accountToClose = sorted.find(a => a.id === confirmCloseId) || null;

    const startRename = a => {
      setRenamingId(a.id);
      setRenameLabel(a.label || "");
    };
    const submitRename = () => {
      const trimmed = renameLabel.trim();
      if (!trimmed) return;
      onRename(renamingId, trimmed);
      setRenamingId(null);
    };
    const submitCreate = () => {
      const trimmed = newLabel.trim();
      if (!trimmed) return;
      onCreate(trimmed);
      setNewLabel("");
    };

    return /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement(Modal, {
      open: true,
      onClose: onClose,
      size: "md",
      title: "Gérer mes comptes courants",
      subtitle: "Créez, renommez, clôturez ou rouvrez un compte — aucun compte n'est jamais supprimé.",
      footer: /*#__PURE__*/React.createElement(Button, {
        variant: "secondary",
        onClick: onClose
      }, "Fermer")
    }, errorMsg && /*#__PURE__*/React.createElement(Callout, {
      variant: "danger",
      style: {
        marginBottom: space?.md || 12
      }
    }, errorMsg), /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        gap: 8,
        marginBottom: space?.lg || 16
      }
    }, /*#__PURE__*/React.createElement("input", {
      type: "text",
      value: newLabel,
      placeholder: "Nom du nouveau compte (ex : Compte joint)",
      onChange: e => setNewLabel(e.target.value),
      onKeyDown: e => {
        if (e.key === "Enter") submitCreate();
      },
      style: {
        flex: 1,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: radius?.sm || 7,
        padding: "8px 10px",
        fontSize: fontSize?.base || 13
      }
    }), /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      disabled: busy || !newLabel.trim(),
      onClick: submitCreate
    }, "➕ Créer")), sorted.length === 0 ? /*#__PURE__*/React.createElement(EmptyState, {
      message: "Aucun compte courant pour l'instant — créez-en un ci-dessus."
    }) : /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        flexDirection: "column",
        gap: 8
      }
    }, sorted.map(a => /*#__PURE__*/React.createElement(React.Fragment, {
      key: a.id
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        gap: 10,
        padding: "8px 10px",
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: radius?.sm || 7,
        background: a.status === "CLOS" ? (C?.panelAlt || "#EFEAE0") : (C?.panel || "#FFFFFF")
      }
    }, renamingId === a.id ? /*#__PURE__*/React.createElement("input", {
      type: "text",
      autoFocus: true,
      value: renameLabel,
      onChange: e => setRenameLabel(e.target.value),
      onKeyDown: e => {
        if (e.key === "Enter") submitRename();
        if (e.key === "Escape") setRenamingId(null);
      },
      style: {
        flex: 1,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: radius?.sm || 6,
        padding: "5px 8px",
        fontSize: fontSize?.base || 13
      }
    }) : /*#__PURE__*/React.createElement("div", {
      style: {
        flex: 1,
        fontWeight: 600,
        color: C?.ink || "#232A2E"
      }
    }, a.label), /*#__PURE__*/React.createElement(Badge, {
      variant: a.status === "CLOS" ? "neutral" : "success"
    }, a.status === "CLOS" ? "Clos" : "Actif"), renamingId === a.id ? /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      size: "xs",
      disabled: busy,
      onClick: submitRename
    }, "✓"), /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "xs",
      onClick: () => setRenamingId(null)
    }, "✕")) : /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "xs",
      disabled: busy,
      onClick: () => startRename(a)
    }, "✏ Renommer"), /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "xs",
      disabled: busy,
      onClick: () => toggleBalanceSettings(a)
    }, "⚙ Solde"), a.status === "CLOS" ? /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "xs",
      disabled: busy,
      onClick: () => onReopenAccount(a.id)
    }, "↻ Rouvrir") : /*#__PURE__*/React.createElement(Button, {
      variant: "danger",
      size: "xs",
      disabled: busy,
      onClick: () => setConfirmCloseId(a.id)
    }, "🔒 Clôturer"))), settingsOpenId === a.id && settingsDraft && /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        flexDirection: "column",
        gap: 8,
        padding: "10px 12px",
        marginTop: -4,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderTop: "none",
        borderBottomLeftRadius: radius?.sm || 7,
        borderBottomRightRadius: radius?.sm || 7,
        background: C?.panelAlt || "#EFEAE0"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: { fontSize: fontSize?.sm || 12, color: C?.sub || "#6B6558" }
    }, "Réglages de solde — solde initial utilisé en mode automatique, solde à la date pivot utilisé en mode manuel (voir aussi Paramètres > Comportement pour les anciens réglages globaux, repris une seule fois sur ce compte)."),
    /*#__PURE__*/React.createElement("label", {
      style: { display: "flex", alignItems: "center", gap: 6, fontSize: fontSize?.base || 13 }
    }, "Solde initial (mode automatique)", /*#__PURE__*/React.createElement("input", {
      type: "number",
      step: "0.01",
      value: settingsDraft.initialBalance,
      onChange: e => setSettingsDraft(prev => ({ ...prev, initialBalance: e.target.value })),
      style: { width: 120, border: `1px solid ${C?.line || "#DED6C4"}`, borderRadius: radius?.sm || 6, padding: "4px 6px" }
    })),
    /*#__PURE__*/React.createElement("label", {
      style: { display: "flex", alignItems: "center", gap: 6, fontSize: fontSize?.base || 13 }
    }, "Date pivot (AAAA-MM-DD)", /*#__PURE__*/React.createElement("input", {
      type: "date",
      value: settingsDraft.pivotDate,
      onChange: e => setSettingsDraft(prev => ({ ...prev, pivotDate: e.target.value })),
      style: { border: `1px solid ${C?.line || "#DED6C4"}`, borderRadius: radius?.sm || 6, padding: "4px 6px" }
    })),
    /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", gap: 14, fontSize: fontSize?.base || 13 }
    }, /*#__PURE__*/React.createElement("label", {
      style: { display: "flex", alignItems: "center", gap: 4 }
    }, /*#__PURE__*/React.createElement("input", {
      type: "radio",
      name: `pivotMode-${a.id}`,
      checked: settingsDraft.pivotMode === "auto",
      onChange: () => setSettingsDraft(prev => ({ ...prev, pivotMode: "auto" }))
    }), "Automatique"), /*#__PURE__*/React.createElement("label", {
      style: { display: "flex", alignItems: "center", gap: 4 }
    }, /*#__PURE__*/React.createElement("input", {
      type: "radio",
      name: `pivotMode-${a.id}`,
      checked: settingsDraft.pivotMode === "manual",
      onChange: () => setSettingsDraft(prev => ({ ...prev, pivotMode: "manual" }))
    }), "Manuel")),
    settingsDraft.pivotMode === "manual" && /*#__PURE__*/React.createElement("label", {
      style: { display: "flex", alignItems: "center", gap: 6, fontSize: fontSize?.base || 13 }
    }, "Solde à la date pivot", /*#__PURE__*/React.createElement("input", {
      type: "number",
      step: "0.01",
      value: settingsDraft.balanceAtPivotDate,
      onChange: e => setSettingsDraft(prev => ({ ...prev, balanceAtPivotDate: e.target.value })),
      style: { width: 120, border: `1px solid ${C?.line || "#DED6C4"}`, borderRadius: radius?.sm || 6, padding: "4px 6px" }
    })),
    /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", gap: 8 }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      size: "xs",
      disabled: busy,
      onClick: submitBalanceSettings
    }, "✓ Enregistrer"), /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "xs",
      onClick: () => { setSettingsOpenId(null); setSettingsDraft(null); }
    }, "✕ Annuler"))))))), /*#__PURE__*/React.createElement(ConfirmDialog, {
      open: !!accountToClose,
      title: "Clôturer ce compte",
      message: accountToClose
        ? `Le compte « ${accountToClose.label} » ne pourra plus recevoir d'import (manuel ou automatique) tant qu'il n'aura pas été rouvert. Les transactions déjà présentes restent inchangées (catégorisation, ventilation, suppression, commentaire).`
        : "",
      confirmLabel: "Clôturer",
      onCancel: () => setConfirmCloseId(null),
      onConfirm: () => {
        onCloseAccount(confirmCloseId);
        setConfirmCloseId(null);
      }
    }));
  }

  function ImportBankView({
    openHelp
  }) {
    const [bankImportData, setBankImportData] = useState(null);
    const [rawRows, setRawRows] = useState(null);
    const [colRoles, setColRoles] = useState(null);
    const [fileName, setFileName] = useState("");
    const [importSummary, setImportSummary] = useState(null);
    const [showIgnoredModal, setShowIgnoredModal] = useState(false);
    const [splitModalTx, setSplitModalTx] = useState(null);
    const [rulePrompt, setRulePrompt] = useState(null);
    // CPT-08 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
    // identifiant de la transaction en attente de confirmation de suppression définitive ;
    // null = aucune suppression en cours.
    const [confirmDeleteTxId, setConfirmDeleteTxId] = useState(null);
    // CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) :
    // moveModal = { txId, targetAccountId } tant que l'utilisateur choisit le compte cible ;
    // moveConflict = { txId, targetAccountId, existingTransaction } quand le backend a détecté un
    // doublon dans le compte de destination et attend un choix fusionner/abandonner/forcer.
    const [moveModal, setMoveModal] = useState(null);
    const [moveConflict, setMoveConflict] = useState(null);
    const [moveError, setMoveError] = useState(null);
    // CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : compte cible proposé par
    // l'écran de confirmation avant tout import manuel, en attente de validation par l'utilisateur.
    // null = pas de confirmation en cours ; { accountId } = modale ouverte sur ce compte.
    const [importConfirm, setImportConfirm] = useState(null);

    // --- CPT-05 : comptes courants (back/doc/architecture/35-backlog-comptes-courants-multiples.md) ---
    const [accounts, setAccounts] = useState(null); // null = chargement initial ; [] = aucun compte
    const [accountsLoadError, setAccountsLoadError] = useState(false);
    const [accountsRefreshToken, setAccountsRefreshToken] = useState(0);
    const refreshAccounts = useCallback(() => setAccountsRefreshToken(t => t + 1), []);
    const [selectedAccountId, setSelectedAccountId] = useState(""); // "" = tous les comptes (aucun filtre)
    const [showClosedAccounts, setShowClosedAccounts] = useState(false);
    const [showAccountsManager, setShowAccountsManager] = useState(false);
    const [accountsManagerBusy, setAccountsManagerBusy] = useState(false);
    const [accountsManagerError, setAccountsManagerError] = useState(null);

    useEffect(() => {
      let cancelled = false;
      BudgetApi.getAccounts().then(result => {
        if (cancelled) return;
        if (result === null) {
          // Backend injoignable : on affiche malgré tout la barre d'onglets ("Tous les comptes"
          // reste utilisable), avec un avertissement plutôt qu'un chargement bloqué indéfiniment.
          setAccountsLoadError(true);
          setAccounts(prev => prev === null ? [] : prev);
        } else {
          setAccountsLoadError(false);
          setAccounts(result);
        }
      });
      return () => { cancelled = true; };
    }, [accountsRefreshToken]);

    const activeAccounts = useMemo(() => (accounts || [])
      .filter(a => a.status === "ACTIF")
      .sort((a, b) => (a.label || "").localeCompare(b.label || "", "fr")), [accounts]);
    const closedAccounts = useMemo(() => (accounts || [])
      .filter(a => a.status === "CLOS")
      .sort((a, b) => (a.label || "").localeCompare(b.label || "", "fr")), [accounts]);

    const setSelectedAccountIdAndResetPage = accountId => {
      setSelectedAccountId(accountId);
      setTxPage(0);
    };

    // Si le compte sélectionné disparaît de l'affichage (bascule des comptes clos désactivée
    // pendant qu'un onglet clos était actif, compte renommé/clôturé depuis un autre onglet
    // navigateur…), revenir à "Tous les comptes" plutôt que de garder un filtre invisible dont
    // l'utilisateur ne voit plus la trace à l'écran.
    useEffect(() => {
      if (!selectedAccountId || accounts === null) return;
      const stillVisible = activeAccounts.some(a => a.id === selectedAccountId)
        || (showClosedAccounts && closedAccounts.some(a => a.id === selectedAccountId));
      if (!stillVisible) setSelectedAccountIdAndResetPage("");
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [selectedAccountId, accounts, activeAccounts, closedAccounts, showClosedAccounts]);

    const createAccount = async label => {
      setAccountsManagerBusy(true);
      setAccountsManagerError(null);
      try {
        const created = await BudgetApi.createAccount(label);
        if (!created) {
          setAccountsManagerError("Échec de la création du compte — vérifiez votre connexion et réessayez.");
          return;
        }
        refreshAccounts();
      } finally {
        setAccountsManagerBusy(false);
      }
    };
    const renameAccountAction = async (accountId, label) => {
      setAccountsManagerBusy(true);
      setAccountsManagerError(null);
      try {
        const ok = await BudgetApi.renameAccount(accountId, label);
        if (!ok) {
          setAccountsManagerError("Échec du renommage — vérifiez votre connexion et réessayez.");
          return;
        }
        refreshAccounts();
      } finally {
        setAccountsManagerBusy(false);
      }
    };
    const closeAccountAction = async accountId => {
      setAccountsManagerBusy(true);
      setAccountsManagerError(null);
      try {
        const ok = await BudgetApi.closeAccount(accountId);
        if (!ok) {
          setAccountsManagerError("Échec de la clôture — vérifiez votre connexion et réessayez.");
          return;
        }
        refreshAccounts();
      } finally {
        setAccountsManagerBusy(false);
      }
    };
    const reopenAccountAction = async accountId => {
      setAccountsManagerBusy(true);
      setAccountsManagerError(null);
      try {
        const ok = await BudgetApi.reopenAccount(accountId);
        if (!ok) {
          setAccountsManagerError("Échec de la réouverture — vérifiez votre connexion et réessayez.");
          return;
        }
        refreshAccounts();
      } finally {
        setAccountsManagerBusy(false);
      }
    };
    // CPT-20C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
    // réglages de solde par compte (solde initial, date pivot, mode pivot, solde à la date pivot).
    const updateAccountBalanceSettingsAction = async (accountId, settings) => {
      setAccountsManagerBusy(true);
      setAccountsManagerError(null);
      try {
        const ok = await BudgetApi.updateAccountBalanceSettings(accountId, settings);
        if (!ok) {
          setAccountsManagerError("Échec de l'enregistrement des réglages de solde — vérifiez votre connexion et réessayez.");
          return;
        }
        refreshAccounts();
      } finally {
        setAccountsManagerBusy(false);
      }
    };

    // --- Étape 4 : pagination serveur des transactions ---
    const TX_PAGE_SIZE = 100;
    const [txPage, setTxPage] = useState(0);
    const [txCategorizedFilter, setTxCategorizedFilter] = useState(null); // null=toutes, true=catégorisées, false=non catégorisées
    const [txPageData, setTxPageData] = useState(null); // { transactions, page, size, totalElements, totalPages }
    const [txLoading, setTxLoading] = useState(false);
    const [txRefreshToken, setTxRefreshToken] = useState(0);
    const refreshTxPage = useCallback(() => setTxRefreshToken(t => t + 1), []);
    // Filtres de colonne (libellé, date, montant) : tous appliqués côté serveur, avant la pagination (voir
    // findBankTransactions), pour que deux résultats d'un même filtre n'apparaissent jamais sur deux pages
    // distinctes — quelle que soit la colonne filtrée. Différés (debounce) pour éviter un appel réseau à
    // chaque frappe. Le filtre Catégorie (sélection, pas de frappe) n'a pas besoin de ce différé : voir
    // setTxCategoryFilter plus bas.
    const [txSearch, setTxSearch] = useState("");
    const [txDateFilter, setTxDateFilter] = useState("");
    const [txAmountFilter, setTxAmountFilter] = useState("");
    const [txCategoryFilter, setTxCategoryFilter] = useState("");
    const [txSearchDebounced, setTxSearchDebounced] = useState("");
    const [txDateFilterDebounced, setTxDateFilterDebounced] = useState("");
    const [txAmountFilterDebounced, setTxAmountFilterDebounced] = useState("");
    useEffect(() => {
      const handle = setTimeout(() => {
        setTxSearchDebounced(txSearch.trim());
        setTxDateFilterDebounced(txDateFilter.trim());
        setTxAmountFilterDebounced(txAmountFilter.trim());
        setTxPage(0);
      }, 300);
      return () => clearTimeout(handle);
    }, [txSearch, txDateFilter, txAmountFilter]);
    // Changement de catégorie : filtre par sélection (pas de frappe à différer), applique immédiatement
    // et revient en page 0 comme les autres filtres.
    const setTxCategoryFilterAndResetPage = value => {
      setTxCategoryFilter(value);
      setTxPage(0);
    };
    // Tri : appliqué côté serveur, avant la pagination (voir findBankTransactions), comme les filtres
    // ci-dessus — un clic sur un en-tête change immédiatement de tri et revient en page 0. Seules les
    // colonnes Date/Libellé/Montant sont triables côté serveur (voir SORTABLE_COLUMNS côté bank-pointage) ;
    // Catégorie / Ventilation n'a pas d'ordre total simple une fois les répartitions prises en compte et
    // n'est donc pas proposée au tri (voir sortableKeys plus bas).
    const [txSort, setTxSort] = useState({ key: "date", dir: "desc" });
    const setTxSortAndResetPage = next => {
      setTxSort(next);
      setTxPage(0);
    };

    // Charger les métadonnées (mapping, catégories, règles) via getBankImport — sans les transactions
    useEffect(() => {
      let cancelled = false;
      const loadBankImportData = async () => {
        try {
          const result = await BudgetApi.getBankImport();
          if (!cancelled) setBankImportData(result);
        } catch (error) {
          console.error("Erreur lors du chargement des données d'import:", error);
        }
      };
      loadBankImportData();

      // S'abonner aux changements. Chaque catégorisation ligne par ligne déclenche en
      // interne une notification (miroir local + synchro multi-onglets), déjà reflétée
      // immédiatement dans l'affichage par une mise à jour optimiste (cf.
      // setTransactionCategory) : il n'y a donc pas besoin de recharger l'intégralité des
      // transactions importées (pouvant dépasser le millier) à chaque clic. Les rechargements
      // sont regroupés avec un court différé afin qu'une série de catégorisations rapprochées
      // ne provoque qu'un seul rechargement complet en arrière-plan plutôt qu'un par ligne.
      let reloadTimer = null;
      const unsubscribe = BudgetApi.onBankImportChanged(() => {
        if (reloadTimer) clearTimeout(reloadTimer);
        reloadTimer = setTimeout(() => {
          loadBankImportData();
          refreshTxPage();
        }, 500);
      });

      return () => {
        cancelled = true;
        if (reloadTimer) clearTimeout(reloadTimer);
        unsubscribe();
      };
    }, [refreshTxPage]);

    // Charger la page de transactions côté serveur (étape 4)
    useEffect(() => {
      let cancelled = false;
      const loadTxPage = async () => {
        setTxLoading(true);
        try {
          const result = await BudgetApi.findBankTransactions(txCategorizedFilter, txPage, TX_PAGE_SIZE,
            txSearchDebounced, txDateFilterDebounced, txAmountFilterDebounced, txCategoryFilter,
            txSort.key, txSort.dir, selectedAccountId || null);
          if (!cancelled) setTxPageData(result);
        } catch (error) {
          console.error("Erreur lors du chargement des transactions paginées:", error);
        } finally {
          if (!cancelled) setTxLoading(false);
        }
      };
      loadTxPage();
      return () => { cancelled = true; };
    }, [txPage, txCategorizedFilter, txRefreshToken, txSearchDebounced, txDateFilterDebounced,
        txAmountFilterDebounced, txCategoryFilter, txSort, selectedAccountId]);

    const mapping = bankImportData?.columnMapping || {};
    const categories = bankImportData?.categories || [];
    const rules = bankImportData?.rules || [];
    // transactions = page courante serveur (pas le tableau complet de bankImportData)
    const transactions = txPageData?.transactions || [];
    const txTotalElements = txPageData?.totalElements ?? 0;
    const txTotalPages = txPageData?.totalPages ?? 1;
    const uncategorizedCount = txCategorizedFilter === false
      ? txTotalElements
      : (txCategorizedFilter === true ? 0 : (bankImportData?.uncategorizedCount ?? null));
    
    const updateMapping = fn => {
      const newMapping = fn(mapping);
      BudgetApi.updateBankImportMapping(newMapping).then(() => {
        setBankImportData(prev => prev ? { ...prev, columnMapping: newMapping } : null);
      });
    };
    const sortedCategories = useMemo(() => [...categories].sort((a, b) => (a.label || "").localeCompare(b.label || "", "fr")), [categories]);
    const categoryOptions = [{
      value: "",
      label: "— Non catégorisé —"
    }, ...sortedCategories.map(c => ({
      value: c.id,
      label: c.label
    }))];
    const [isConverting, setIsConverting] = useState(false);
    const [isSyncing, setIsSyncing] = useState(false);
    const [syncMessage, setSyncMessage] = useState(null);
    const [convertError, setConvertError] = useState(null);

    const processCSVText = (csvText, name) => {
      const rows = parseCSVText(String(csvText), mapping.delimiter);
      const dataRows = mapping.hasHeader ? rows.slice(1) : rows;
      setRawRows(dataRows);
      const nCols = dataRows[0] ? dataRows[0].length : 0;
      const roles = [];
      const extraLabelCols = mapping.extraLabelCols || [];
      const creditCols = mapping.creditCols || [];
      const debitCols = mapping.debitCols || [];
      for (let i = 0; i < nCols; i++) {
        if (i === mapping.dateCol) roles.push("date");else if (i === mapping.labelCol || extraLabelCols.includes(i)) roles.push("label");else if (i === mapping.typeCol) roles.push("type");else if (i === mapping.amountCol) roles.push("amount");else if (creditCols.includes(i)) roles.push("credit");else if (debitCols.includes(i)) roles.push("debit");else roles.push("ignore");
      }
      if (!roles.includes("date") && !roles.includes("label") && !roles.includes("amount")) {
        if (nCols > 0) roles[0] = "date";
        if (nCols > 1) roles[1] = "label";
        if (nCols > 2) roles[2] = "amount";
      }
      setColRoles(roles);
    };

    const handleFile = file => {
      if (!file) return;
      setFileName(file.name);
      setImportSummary(null);
      setConvertError(null);
      const lower = file.name.toLowerCase();
      if (lower.endsWith(".xls") || lower.endsWith(".xlsx")) {
        // Conversion Excel → CSV via le backend
        setIsConverting(true);
        BudgetApi.convertExcelToCsv(file)
          .then(csvText => {
            processCSVText(csvText, file.name);
            setIsConverting(false);
          })
          .catch(err => {
            setConvertError("Erreur de conversion : " + err.message);
            setIsConverting(false);
          });
      } else {
        // Fichier CSV classique — traitement local
        const reader = new FileReader();
        reader.onload = e => processCSVText(String(e.target.result), file.name);
        reader.readAsText(file, "UTF-8");
      }
    };
    const EXCLUSIVE_ROLES = new Set(["date", "type", "amount"]);
    const setRole = (colIdx, role) => {
      setColRoles(prev => prev.map((r, i) => {
        if (i === colIdx) return role;
        // Date/Type/Montant restent limités à une seule colonne ; Libellé, Crédit et Débit
        // peuvent être répartis sur plusieurs colonnes (ex. banques avec deux colonnes de
        // libellé, ou des colonnes Crédit/Débit séparées) et ne sont donc pas réinitialisés ici.
        return role !== "ignore" && EXCLUSIVE_ROLES.has(role) && r === role ? "ignore" : r;
      }));
    };
    const doImport = async accountId => {
      if (!rawRows || !colRoles) return;
      try {
        const result = await BudgetApi.importBankTransactions(rawRows, colRoles, mapping, accountId || null);
        setImportSummary(result);
        if (!result.error) {
          setRawRows(null);
          setColRoles(null);
          setFileName("");
          // Recharger les métadonnées et revenir à la page 0
          const updatedData = await BudgetApi.getBankImport();
          setBankImportData(updatedData);
          setTxPage(0);
          refreshTxPage();
        }
      } catch (error) {
        console.error("Erreur lors de l'import:", error);
        setImportSummary({
          error: "Erreur lors de l'import : " + error.message
        });
      }
    };
    /**
     * CPT-07 : écran de confirmation du compte cible avant tout import manuel (section 3.1/3.6 du
     * document 35). Aucun compte déclaré, ou liste des comptes injoignable : comportement antérieur à
     * CPT-07 conservé (import sans compte), l'écran de gestion des comptes étant lui-même inutilisable
     * dans ce cas.
     */
    const requestImport = () => {
      if (!rawRows || !colRoles) return;
      if (accountsLoadError || !accounts || activeAccounts.length === 0) {
        doImport(null);
        return;
      }
      const defaultAccountId = selectedAccountId && activeAccounts.some(a => a.id === selectedAccountId) ? selectedAccountId : activeAccounts[0].id;
      setImportConfirm({
        accountId: defaultAccountId
      });
    };
    const doSyncEnableBanking = async () => {
      setIsSyncing(true);
      setSyncMessage(null);
      try {
        const result = await BudgetApi.syncEnableBanking();
        const accounts = (result && result.accounts) || [];
        const totalImported = accounts.reduce((sum, a) => sum + (a.imported || 0), 0);
        const accountsInError = accounts.filter(a => a.error);
        if (accountsInError.length > 0) {
          setSyncMessage({
            error: `${totalImported} transaction(s) importée(s), mais échec pour : ${accountsInError.map(a => a.label).join(", ")}`
          });
        } else {
          setSyncMessage({
            success: `${totalImported} transaction(s) importée(s) sur ${accounts.length} compte(s) synchronisé(s).`
          });
        }
        const updatedData = await BudgetApi.getBankImport();
        setBankImportData(updatedData);
        setTxPage(0); // Revenir page 0 après synchro (nouvelles transactions)
        refreshTxPage();
      } catch (error) {
        console.error("Erreur lors de la synchronisation Enable Banking:", error);
        setSyncMessage({
          error: error.message
        });
      } finally {
        setIsSyncing(false);
      }
    };
    const forceImportDuplicate = async tx => {
      try {
        await BudgetApi.forceImportBankTransaction(tx);
        setImportSummary(prev => prev ? {
          ...prev,
          imported: prev.imported + 1,
          duplicates: Math.max(0, prev.duplicates - 1),
          ignoredDuplicates: (prev.ignoredDuplicates || []).filter(t => t.id !== tx.id)
        } : null);
        // Recharger les données après l'import forcé
        const updatedData = await BudgetApi.getBankImport();
        setBankImportData(updatedData);
      } catch (error) {
        console.error("Erreur lors de l'import forcé:", error);
      }
    };
    const roleLabel = {
      date: "Date",
      label: "Libellé",
      type: "Type",
      amount: "Montant (Crédit/Débit mutualisé)",
      credit: "Crédit seul",
      debit: "Débit seul",
      ignore: "Ignorer"
    };
    const recalculateRules = async () => {
      try {
        await BudgetApi.recalculateBankImportRules();
        const updatedData = await BudgetApi.getBankImport();
        setBankImportData(updatedData);
        setTxPage(0); // Revenir page 0 : les règles ont pu reclasser des transactions
        refreshTxPage();
      } catch (error) {
        console.error("Erreur lors du recalcul des règles:", error);
      }
    };
    const setTransactionCategory = async (txId, categoryId, ruleKeyword) => {
      // Mise à jour optimiste de la seule ligne concernée dans la page courante : on évite de recharger
      // l'intégralité des transactions importées (et de reconstruire tout le tableau) pour
      // un simple changement de catégorie sur une transaction.
      setTxPageData(prev => prev ? {
        ...prev,
        transactions: (prev.transactions || []).map(t => t.id === txId ? { ...t, categoryId } : t)
      } : prev);
      try {
        await BudgetApi.setBankImportTransactionCategory(txId, categoryId, ruleKeyword);
        if (ruleKeyword) {
          // Une nouvelle règle de catégorisation automatique a potentiellement été créée
          // ou modifiée côté serveur : son affichage dans la liste des règles, ainsi que
          // son application rétroactive à d'autres transactions, nécessitent de recharger
          // les données. Ce cas reste rare au regard du nombre de clics de catégorisation.
          const updatedData = await BudgetApi.getBankImport();
          setBankImportData(updatedData);
          setTxPage(0); // Recalcul global → revenir page 0
          refreshTxPage();
        }
      } catch (error) {
        console.error("Erreur lors de la mise à jour de la catégorie:", error);
        // En cas d'échec de la mise à jour serveur, on resynchronise la page courante.
        try {
          const result = await BudgetApi.findBankTransactions(txCategorizedFilter, txPage, TX_PAGE_SIZE,
            txSearchDebounced, txDateFilterDebounced, txAmountFilterDebounced, txCategoryFilter,
            txSort.key, txSort.dir, selectedAccountId || null);
          setTxPageData(result);
        } catch (reloadError) {
          console.error("Erreur lors de la resynchronisation après échec:", reloadError);
        }
      }
    };

    // CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
    // commentaire libre d'une transaction, éditable quel que soit le statut (actif/clos) du
    // compte, au même titre que la catégorisation. Sauvegarde à la perte de focus du champ
    // (onBlur), même logique de mise à jour optimiste / resynchronisation en cas d'échec que
    // setTransactionCategory.
    const updateTransactionComment = async (txId, comment) => {
      const trimmed = (comment || "").trim();
      setTxPageData(prev => prev ? {
        ...prev,
        transactions: (prev.transactions || []).map(t => t.id === txId ? { ...t, comment: trimmed } : t)
      } : prev);
      try {
        await BudgetApi.setBankTransactionComment(txId, trimmed);
      } catch (error) {
        console.error("Erreur lors de la mise à jour du commentaire:", error);
        try {
          const result = await BudgetApi.findBankTransactions(txCategorizedFilter, txPage, TX_PAGE_SIZE,
            txSearchDebounced, txDateFilterDebounced, txAmountFilterDebounced, txCategoryFilter,
            txSort.key, txSort.dir, selectedAccountId || null);
          setTxPageData(result);
        } catch (reloadError) {
          console.error("Erreur lors de la resynchronisation après échec:", reloadError);
        }
      }
    };

    // CPT-08 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
    // suppression définitive d'une transaction, autorisée quel que soit le statut (actif/clos)
    // du compte. Déclenchée après confirmation (ConfirmDialog), jamais directement par le bouton.
    const confirmDeleteTransaction = async () => {
      const txId = confirmDeleteTxId;
      setConfirmDeleteTxId(null);
      if (!txId) return;
      // Retrait optimiste de la page courante, comme setTransactionCategory : on évite de
      // recharger l'intégralité des transactions pour une suppression unitaire.
      setTxPageData(prev => prev ? {
        ...prev,
        transactions: (prev.transactions || []).filter(t => t.id !== txId),
        totalElements: Math.max(0, (prev.totalElements || 0) - 1)
      } : prev);
      try {
        await BudgetApi.deleteBankTransaction(txId);
      } catch (error) {
        console.error("Erreur lors de la suppression de la transaction:", error);
      } finally {
        // Succès ou échec : on resynchronise toujours la page courante (une suppression change
        // la pagination/le total, contrairement à une simple catégorisation ; un échec doit aussi
        // rétablir la ligne retirée de façon optimiste ci-dessus).
        refreshTxPage();
      }
    };

    // CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) :
    // déplacement d'une transaction vers un autre compte (actif ou clos — l'avertissement sur un
    // compte clos est affiché avant l'appel, dans le Modal lui-même, pas ici). Un appel sans
    // résolution peut revenir avec un conflit de doublon à trancher (moveConflict ci-dessous) ;
    // un appel avec résolution ("merge"/"abandon"/"force") le referme toujours.
    const submitMoveTransaction = async (txId, targetAccountId, resolution) => {
      setMoveError(null);
      const resolutions = resolution ? { [txId]: resolution } : undefined;
      const result = await BudgetApi.moveBankTransactions([txId], targetAccountId, resolutions);
      if (!result) {
        setMoveError("Le déplacement a échoué (compte inconnu ou backend injoignable).");
        return;
      }
      if (result.conflicts && result.conflicts.length > 0) {
        const conflict = result.conflicts[0];
        setMoveConflict({ txId, targetAccountId, existingTransaction: conflict.existingTransaction });
        return;
      }
      setMoveConflict(null);
      if (result.moved && result.moved.length > 0) {
        refreshTxPage();
      }
    };

    // Tant que le chargement initial des métadonnées (mapping, catégories, règles — voir
    // l'effet "Charger les métadonnées" ci-dessus) n'est pas arrivé, affiche l'écran de
    // chargement commun (logo animé) au lieu de rendre la vue avec des données vides.
    // Placé après la déclaration de tous les Hooks du composant (aucun Hook n'est
    // déclaré plus bas, uniquement le rendu JSX) pour respecter les règles des Hooks.
    if (bankImportData === null) {
      return /*#__PURE__*/React.createElement(LoadingState, null);
    }

    return /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        justifyContent: "space-between",
        alignItems: "flex-start",
        marginBottom: 20,
        flexWrap: "wrap",
        gap: 12
      }
    }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        gap: 10
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        fontFamily: "'Newsreader', serif",
        fontSize: 24,
        fontWeight: 600,
        color: C?.ink || "#232A2E"
      }
    }, "Import des Relevés Bancaires"), openHelp && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => openHelp("import"),
      style: {
        background: "none",
        border: `1px solid ${C?.pine || "#2F5D50"}`,
        color: C?.pine || "#2F5D50",
        borderRadius: "50%",
        width: 22,
        height: 22,
        fontSize: 12,
        fontWeight: 700,
        cursor: "pointer",
        display: "flex",
        alignItems: "center",
        justifyContent: "center"
      },
      title: "Aide sur l'import"
    }, "?")), /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12.5,
        color: C?.inkSoft || "#6B7278",
        marginTop: 3
      }
    }, "Importez vos fichiers CSV bancaires, configurez les règles d'auto-catégorisation et gérez vos catégories."))),
    /*#__PURE__*/React.createElement(AccountTabs, {
      activeAccounts: activeAccounts,
      closedAccounts: closedAccounts,
      showClosed: showClosedAccounts,
      selectedId: selectedAccountId,
      onSelect: setSelectedAccountIdAndResetPage,
      onToggleClosed: () => setShowClosedAccounts(v => !v),
      onManage: () => {
        setAccountsManagerError(null);
        setShowAccountsManager(true);
      }
    }),
    accountsLoadError && /*#__PURE__*/React.createElement(Callout, {
      variant: "danger",
      style: {
        marginBottom: space?.md || 12
      }
    }, "Impossible de charger la liste des comptes courants — vérifiez votre connexion."),
    showAccountsManager && /*#__PURE__*/React.createElement(AccountsManagerModal, {
      accounts: accounts || [],
      busy: accountsManagerBusy,
      errorMsg: accountsManagerError,
      onCreate: createAccount,
      onRename: renameAccountAction,
      onCloseAccount: closeAccountAction,
      onReopenAccount: reopenAccountAction,
      onUpdateBalanceSettings: updateAccountBalanceSettingsAction,
      onClose: () => setShowAccountsManager(false)
    }),
    /*#__PURE__*/React.createElement(SectionCard, {
      title: "Format du fichier & import",
      subtitle: "Configurez une fois le format de votre banque — réutilisé automatiquement aux imports suivants."
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        gap: 24,
        flexWrap: "wrap",
        marginBottom: 16
      }
    }, /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12,
        color: C?.inkSoft || "#6B7278",
        marginBottom: 6
      }
    }, "Séparateur de colonnes"), /*#__PURE__*/React.createElement("select", {
      value: mapping.delimiter,
      onChange: e => updateMapping(m => ({
        ...m,
        delimiter: e.target.value
      })),
      style: {
        ...inputStyle,
        width: 190,
        cursor: "pointer"
      }
    }, DELIMITER_OPTIONS.map(o => /*#__PURE__*/React.createElement("option", {
      key: o.value,
      value: o.value
    }, o.label)))), /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12,
        color: C?.inkSoft || "#6B7278",
        marginBottom: 6
      }
    }, "Format de date"), /*#__PURE__*/React.createElement("select", {
      value: mapping.dateFormat,
      onChange: e => updateMapping(m => ({
        ...m,
        dateFormat: e.target.value
      })),
      style: {
        ...inputStyle,
        width: 160,
        cursor: "pointer"
      }
    }, DATE_FORMAT_OPTIONS.map(f => /*#__PURE__*/React.createElement("option", {
      key: f,
      value: f
    }, f)))), /*#__PURE__*/React.createElement("label", {
      style: {
        display: "flex",
        alignItems: "center",
        gap: 8,
        cursor: "pointer",
        marginTop: 20
      }
    }, /*#__PURE__*/React.createElement("input", {
      type: "checkbox",
      checked: !!mapping.hasHeader,
      onChange: e => updateMapping(m => ({
        ...m,
        hasHeader: e.target.checked
      }))
    }), /*#__PURE__*/React.createElement("span", {
      style: {
        fontSize: 12.5,
        color: C?.ink || "#232A2E"
      }
    }, "La 1ère ligne du fichier est un en-tête (à ignorer)"))), /*#__PURE__*/React.createElement("div", {
      style: {
        marginBottom: 14
      }
    }, /*#__PURE__*/React.createElement("label", {
      style: {
        ...fileButtonStyle,
        opacity: isConverting ? 0.5 : 1,
        cursor: isConverting ? "default" : "pointer"
      }
    }, isConverting ? "⏳ Conversion Excel en cours…" : "📄 Choisir un fichier CSV ou Excel…", /*#__PURE__*/React.createElement("input", {
      type: "file",
      accept: ".csv,.txt,.xls,.xlsx",
      disabled: isConverting,
      style: {
        display: "none"
      },
      onChange: e => handleFile(e.target.files[0])
    })), /*#__PURE__*/React.createElement(Button, {
      variant: "pineOutline",
      size: "md",
      onClick: doSyncEnableBanking,
      disabled: isSyncing,
      title: "Récupère et importe les transactions récentes des comptes Enable Banking configurés",
      style: {
        marginLeft: space?.sm + 2 || 10
      }
    }, isSyncing ? "⏳ Synchronisation…" : "🏦 Synchroniser mes comptes"), syncMessage && /*#__PURE__*/React.createElement("div", {
      style: {
        marginTop: 8,
        fontSize: 12.5,
        color: syncMessage.error ? C?.danger || "#B3452B" : C?.pine || "#2F5D50"
      }
    }, syncMessage.error || syncMessage.success), fileName && !isConverting && /*#__PURE__*/React.createElement("span", {
      style: {
        marginLeft: 12,
        fontSize: 12.5,
        color: C?.inkSoft || "#6B7278"
      }
    }, fileName), /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 11,
        color: C?.inkSoft || "#6B7278",
        marginTop: 5
      }
    }, "Formats acceptés : CSV, TXT, Excel (.xls, .xlsx) — les fichiers Excel sont convertis automatiquement.")), convertError && /*#__PURE__*/React.createElement("div", {
      style: {
        marginBottom: 10,
        padding: "10px 14px",
        borderRadius: 7,
        background: C?.brickSoft || "#F4E4DF",
        border: `1px solid ${C?.brick || "#A8503C"}`,
        color: C?.brick || "#A8503C",
        fontSize: 12.5,
        fontWeight: 600
      }
    }, "⚠️ ", convertError), rawRows && colRoles && /*#__PURE__*/React.createElement("div", {
      style: {
        marginBottom: 14
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12.5,
        color: C?.inkSoft || "#6B7278",
        marginBottom: 8
      }
    }, "Assignez le rôle de chaque colonne détectée (aperçu des 5 premières lignes), puis validez l'import."), /*#__PURE__*/React.createElement("div", {
      style: {
        overflowX: "auto",
        border: `1px solid ${C?.line || "#DED6C4"}`,
        borderRadius: 8
      }
    }, /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 12,
        minWidth: 600
      }
    }, /*#__PURE__*/React.createElement("thead", null, /*#__PURE__*/React.createElement("tr", null, colRoles.map((role, i) => /*#__PURE__*/React.createElement("th", {
      key: i,
      style: {
        padding: "6px 8px",
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`,
        background: C?.panelAlt || "#EFEAE0"
      }
    }, /*#__PURE__*/React.createElement("select", {
      value: role,
      onChange: e => setRole(i, e.target.value),
      style: {
        fontSize: 11.5,
        padding: "3px 4px",
        borderRadius: 4,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        cursor: "pointer",
        width: "100%"
      }
    }, Object.keys(roleLabel).map(r => /*#__PURE__*/React.createElement("option", {
      key: r,
      value: r
    }, roleLabel[r]))))))), /*#__PURE__*/React.createElement("tbody", null, rawRows.slice(0, 5).map((row, ri) => /*#__PURE__*/React.createElement("tr", {
      key: ri,
      style: {
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`
      }
    }, colRoles.map((role, ci) => /*#__PURE__*/React.createElement("td", {
      key: ci,
      style: {
        padding: "6px 8px",
        color: role === "ignore" ? C?.inkSoft || "#6B7278" : C?.ink || "#232A2E",
        fontStyle: role === "ignore" ? "italic" : "normal"
      }
    }, row[ci]))))))), /*#__PURE__*/React.createElement("div", {
      style: {
        marginTop: 10,
        display: "flex",
        gap: 10,
        alignItems: "center"
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      onClick: requestImport
    }, "✓ Importer ", rawRows.length, " lignes"), /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      onClick: () => {
        setRawRows(null);
        setColRoles(null);
        setFileName("");
      }
    }, "Annuler"))), importSummary && /*#__PURE__*/React.createElement(Callout, {
      variant: importSummary.error ? "danger" : "success",
      style: {
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        flexWrap: "wrap",
        gap: space?.sm + 2 || 10
      }
    }, /*#__PURE__*/React.createElement("div", null, importSummary.error || `${importSummary.imported} transaction(s) importée(s), ${importSummary.duplicates} doublon(s) déjà présent(s) ignoré(s), ${importSummary.autoCategorized} catégorisée(s) automatiquement.`), importSummary.ignoredDuplicates && importSummary.ignoredDuplicates.length > 0 && /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      size: "xs",
      onClick: () => setShowIgnoredModal(true)
    }, "🔍 Revoir les ", importSummary.duplicates, " doublon(s) ignoré(s)")), showIgnoredModal && importSummary?.ignoredDuplicates && /*#__PURE__*/React.createElement(Modal, {
      open: true,
      onClose: () => setShowIgnoredModal(false),
      size: "lg",
      title: "🔍 Transactions ignorées lors de l'import (Doublons potentiels)",
      subtitle: `${importSummary.ignoredDuplicates.length} ligne(s) déjà présente(s).`,
      footer: /*#__PURE__*/React.createElement(Button, {
        variant: "primary",
        onClick: () => setShowIgnoredModal(false)
      }, "✓ Fermer")
    }, importSummary.ignoredDuplicates.length === 0 ? /*#__PURE__*/React.createElement(EmptyState, {
      message: "🎉 Toutes les transactions ont été intégrées !"
    }) : /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 12.5
      }
    }, /*#__PURE__*/React.createElement("thead", null, /*#__PURE__*/React.createElement("tr", {
      style: {
        borderBottom: `2px solid ${C?.line || "#DED6C4"}`,
        background: C?.panelAlt || "#EFEAE0"
      }
    }, /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "left",
        fontSize: 11,
        color: C?.inkSoft || "#6B7278"
      }
    }, "Date"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "left",
        fontSize: 11,
        color: C?.inkSoft || "#6B7278"
      }
    }, "Libellé Relevé"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "right",
        fontSize: 11,
        color: C?.inkSoft || "#6B7278"
      }
    }, "Montant (€)"), /*#__PURE__*/React.createElement("th", {
      style: {
        padding: "8px 10px",
        textAlign: "center",
        fontSize: 11,
        color: C?.inkSoft || "#6B7278"
      }
    }, "Action"))), /*#__PURE__*/React.createElement("tbody", null, importSummary.ignoredDuplicates.map(tx => /*#__PURE__*/React.createElement("tr", {
      key: tx.id,
      style: {
        borderBottom: `1px solid ${C?.line || "#DED6C4"}`
      }
    }, /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "9px 10px",
        fontFamily: "'IBM Plex Mono', monospace",
        fontSize: 11.5,
        color: C?.inkSoft || "#6B7278",
        whiteSpace: "nowrap"
      }
    }, tx.date), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "9px 10px",
        fontWeight: 600,
        color: C?.ink || "#232A2E"
      },
      title: tx.label
    }, tx.label), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "9px 10px",
        textAlign: "right",
        fontFamily: "'IBM Plex Mono', monospace",
        fontWeight: 700,
        color: tx.amount < 0 ? C?.brick || "#A8503C" : C?.pine || "#2F5D50",
        whiteSpace: "nowrap"
      }
    }, eurExact(tx.amount)), /*#__PURE__*/React.createElement("td", {
      style: {
        padding: "9px 10px",
        textAlign: "center"
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "primary",
      size: "xs",
      onClick: () => forceImportDuplicate(tx)
    }, "➕ Importer quand même")))))))), /*#__PURE__*/React.createElement(SectionCard, {
      title: "Catégories",
      subtitle: "Liste libre — créez les catégories de dépenses ou revenus nécessaires.",
      collapsible: true,
      defaultCollapsed: true
    }, /*#__PURE__*/React.createElement(EditableTable, {
      columns: [{
        key: "label",
        label: "Catégorie",
        type: "text"
      }, {
        key: "kind",
        label: "Type",
        type: "select",
        options: ["Dépense", "Revenu", "Les deux"]
      }, {
        key: "compressible",
        label: "Poste réductible",
        type: "select",
        options: ["Non", "Oui"]
      }],
      rows: sortedCategories,
      onCell: (id, field, value) => {
        BudgetApi.updateBankImportCategory(id, field, value).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      },
      onRemove: (id) => {
        BudgetApi.removeBankImportCategory(id).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      },
      onAdd: () => {
        BudgetApi.addBankImportCategory({
          id: uid(),
          label: "Nouvelle catégorie",
          kind: "Dépense",
          compressible: "Non"
        }).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      }
    })), /*#__PURE__*/React.createElement(SectionCard, {
      title: "Règles de catégorisation",
      subtitle: "Un mot-clé s'applique dès qu'il apparaît n'importe où dans le libellé bancaire.",
      collapsible: true,
      defaultCollapsed: true
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        marginBottom: 10
      }
    }, /*#__PURE__*/React.createElement(Button, {
      variant: "secondary",
      size: "sm",
      onClick: recalculateRules
    }, "↻ Réappliquer les règles aux transactions non catégorisées")), /*#__PURE__*/React.createElement(EditableTable, {
      columns: [{
        key: "matchText",
        label: "Mot-clé (libellé sans chiffres)",
        type: "text"
      }, {
        key: "categoryId",
        label: "Catégorie",
        type: "select",
        options: categoryOptions
      }],
      rows: rules,
      onCell: (id, field, value) => {
        BudgetApi.updateBankImportRule(id, field, value).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      },
      onRemove: (id) => {
        BudgetApi.removeBankImportRule(id).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      },
      onAdd: () => {
        BudgetApi.addBankImportRule({
          id: uid(),
          matchText: "",
          categoryId: categories[0]?.id || ""
        }).then(() => {
          BudgetApi.getBankImport().then(setBankImportData);
        });
      }
    })), /*#__PURE__*/React.createElement(SectionCard, {
      title: "Transactions",
      subtitle: txTotalElements > 0
        ? `${txTotalElements} transaction(s) importée(s)${uncategorizedCount ? ` — ${uncategorizedCount} non catégorisée(s)` : ""}.`
        : (txCategorizedFilter !== null || [txSearch, txDateFilter, txAmountFilter, txCategoryFilter].some(v => v.trim() !== "")
          ? "Aucune transaction ne correspond aux filtres en cours."
          : "Aucune transaction importée pour l'instant — utilisez le formulaire ci-dessus.")
    },
    /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", gap: 8, alignItems: "center", marginBottom: 12, flexWrap: "wrap" }
    },
      /*#__PURE__*/React.createElement("span", { style: { fontSize: 12, color: C?.inkSoft || "#6B7278" } }, "Filtrer :"),
      [
        { value: null, label: "Toutes" },
        { value: false, label: "⚠ Non catégorisées" },
        { value: true,  label: "✓ Catégorisées" }
      ].map(opt => /*#__PURE__*/React.createElement(Button, {
        key: String(opt.value),
        variant: "secondary",
        size: "sm",
        pill: true,
        active: txCategorizedFilter === opt.value,
        onClick: () => { setTxCategorizedFilter(opt.value); setTxPage(0); }
      }, opt.label)),
      txLoading && /*#__PURE__*/React.createElement("span", {
        style: { fontSize: 12, color: C?.inkSoft || "#6B7278", marginLeft: 8 }
      }, "⏳ Chargement…")
    ),
    /*#__PURE__*/React.createElement(SortFilterTable, {
      rows: transactions,
      emptyLabel: txLoading ? "Chargement en cours…" : "Aucune transaction pour ce filtre.",
      // Les 4 filtres de colonne (Date, Libellé, Montant, Catégorie) sont tous délégués au serveur (voir
      // findBankTransactions) : chacun porte sur l'ensemble des transactions, pas seulement sur la page
      // actuellement affichée — corrige le cas où les résultats d'un même filtre, quelle que soit la
      // colonne, se retrouvaient répartis sur plusieurs pages distinctes.
      externalFilters: [{
        key: "date",
        value: txDateFilter,
        onChange: setTxDateFilter,
        loading: txLoading
      }, {
        key: "label",
        value: txSearch,
        onChange: setTxSearch,
        loading: txLoading
      }, {
        key: "amount",
        value: txAmountFilter,
        onChange: setTxAmountFilter,
        loading: txLoading
      }, {
        key: "categoryId",
        value: txCategoryFilter,
        onChange: setTxCategoryFilterAndResetPage,
        loading: txLoading,
        options: [{
          value: "__none__",
          label: "Non catégorisé"
        }, {
          value: "__split__",
          label: "✂ Ventilées"
        }, ...sortedCategories.map(c => ({
          value: c.id,
          label: c.label
        }))]
      }],
      // Tri délégué au serveur (voir findBankTransactions), pour les mêmes raisons que les filtres
      // ci-dessus : "Catégorie / Ventilation" n'est pas listée dans sortableKeys (pas d'ordre total simple
      // une fois les répartitions sur plusieurs catégories prises en compte) et perd donc son en-tête
      // cliquable, plutôt que de reproduire sur cette seule colonne le défaut déjà corrigé ailleurs.
      externalSort: {
        sortableKeys: ["date", "label", "amount"],
        value: txSort,
        onChange: setTxSortAndResetPage
      },
      columns: [{
        key: "date",
        label: "Date",
        align: "left",
        numeric: false,
        value: t => t.date,
        display: t => t.date.split("-").reverse().join("/")
      }, {
        key: "label",
        label: "Libellé",
        align: "left",
        value: t => t.label
      }, {
        key: "amount",
        label: "Montant",
        align: "right",
        numeric: true,
        value: t => t.amount,
        display: t => eurExact(t.amount)
      }, {
        key: "categoryId",
        label: "Catégorie / Ventilation",
        align: "left",
        value: t => t.splits && t.splits.length > 0
          ? `Ventilée (${t.splits.length})`
          : (categories.find(c => c.id === t.categoryId)?.label || "")
      }],
      renderRow: t => {
        const hasSplits = Array.isArray(t.splits) && t.splits.length > 0;
        return /*#__PURE__*/React.createElement("tr", {
          key: t.id,
          style: {
            borderBottom: `1px solid ${C?.line || "#DED6C4"}`
          }
        }, /*#__PURE__*/React.createElement("td", {
          style: {
            padding: "7px",
            whiteSpace: "nowrap"
          }
        }, t.date.split("-").reverse().join("/")), /*#__PURE__*/React.createElement("td", {
          style: {
            padding: "7px"
          }
        }, /*#__PURE__*/React.createElement("div", null, t.label, hasSplits && /*#__PURE__*/React.createElement("div", {
          style: {
            fontSize: 11,
            color: C?.inkSoft || "#6B7278",
            marginTop: 4,
            paddingLeft: 8,
            borderLeft: `2px solid ${C?.pine || "#2F5D50"}`
          }
        }, t.splits.map((s, idx) => {
          const sCat = categories.find(c => c.id === s.categoryId);
          return /*#__PURE__*/React.createElement("div", {
            key: s.id || idx,
            style: {
              display: "flex",
              gap: 8,
              alignItems: "center"
            }
          }, /*#__PURE__*/React.createElement("span", {
            style: {
              fontWeight: 600
            }
          }, sCat?.label || "Non catégorisé"), s.label && /*#__PURE__*/React.createElement("span", {
            style: {
              fontStyle: "italic",
              color: C?.inkSoft || "#6B7278"
            }
          }, s.label), /*#__PURE__*/React.createElement("span", {
            style: {
              fontFamily: "'IBM Plex Mono', monospace"
            }
          }, eurExact(s.amount)));
        }))), /*#__PURE__*/React.createElement("input", {
          type: "text",
          defaultValue: t.comment || "",
          placeholder: "Commentaire…",
          title: "Commentaire (CPT-09, document 35)",
          onBlur: e => updateTransactionComment(t.id, e.target.value),
          style: {
            display: "block",
            width: "100%",
            marginTop: 4,
            fontSize: 11,
            fontStyle: "italic",
            color: C?.inkSoft || "#6B7278",
            border: "none",
            borderBottom: `1px dashed ${C?.line || "#DED6C4"}`,
            background: "transparent",
            padding: "2px 0"
          }
        })), /*#__PURE__*/React.createElement("td", {
          style: {
            padding: "7px",
            textAlign: "right",
            fontFamily: "'IBM Plex Mono', monospace",
            color: t.amount < 0 ? C?.brick || "#A8503C" : C?.pine || "#2F5D50"
          }
        }, eurExact(t.amount)), /*#__PURE__*/React.createElement("td", {
          style: {
            padding: "7px"
          }
        }, /*#__PURE__*/React.createElement("div", {
          style: {
            display: "flex",
            alignItems: "center",
            gap: 8,
            flexWrap: "wrap"
          }
        }, hasSplits ? /*#__PURE__*/React.createElement(Badge, {
          variant: "success",
          pill: false
        }, `✂ Ventilée (${t.splits.length})`) : /*#__PURE__*/React.createElement("select", {
          value: t.categoryId || "",
          onChange: e => {
            const catId = e.target.value;
            if (catId) {
              setRulePrompt({
                txId: t.id,
                categoryId: catId,
                keyword: ruleKeyFromLabel(t.label)
              });
            } else {
              setTransactionCategory(t.id, catId, null);
            }
          },
          style: {
            fontSize: 12,
            padding: "4px 6px",
            borderRadius: radius?.sm || 4,
            border: `1px solid ${C?.line || "#DED6C4"}`,
            cursor: "pointer",
            background: t.categoryId ? C?.panel || "#FFFFFF" : C?.goldSoft || "#F0EAD3"
          }
        }, categoryOptions.map(o => /*#__PURE__*/React.createElement("option", o.value === "" ? { key: o.value, value: o.value } : { key: o.value, value: o.value }, o.label))), /*#__PURE__*/React.createElement(Button, {
          variant: "secondary",
          size: "xs",
          onClick: () => setSplitModalTx(t),
          title: hasSplits ? "Modifier la ventilation" : "Ventiler cette dépense sur plusieurs catégories"
        }, hasSplits ? "✏ Modifier ventilation" : "✂ Ventiler"), /*#__PURE__*/React.createElement(Button, {
          variant: "secondary",
          size: "xs",
          onClick: () => { setMoveError(null); setMoveModal({ txId: t.id, targetAccountId: "" }); },
          title: "Déplacer cette transaction vers un autre compte (CPT-10)"
        }, "📤 Déplacer"), /*#__PURE__*/React.createElement(Button, {
          variant: "danger",
          size: "xs",
          onClick: () => setConfirmDeleteTxId(t.id),
          title: "Supprimer définitivement cette transaction (CPT-08)"
        }, "🗑 Supprimer"))));
      }
    }),
    /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", justifyContent: "center", alignItems: "center", gap: 12, marginTop: 12 }
    },
      /*#__PURE__*/React.createElement(Button, {
        variant: "secondary",
        size: "sm",
        disabled: txPage <= 0 || txLoading,
        onClick: () => setTxPage(p => Math.max(0, p - 1))
      }, "← Précédent"),
      /*#__PURE__*/React.createElement("span", {
        style: { fontSize: 12, color: C?.inkSoft || "#6B7278" }
      }, `Page ${txPage + 1} / ${txTotalPages}${txTotalElements > 0 ? ` (${txTotalElements} au total)` : ""}`),
      /*#__PURE__*/React.createElement(Button, {
        variant: "secondary",
        size: "sm",
        disabled: txPage >= txTotalPages - 1 || txLoading,
        onClick: () => setTxPage(p => Math.min(txTotalPages - 1, p + 1))
      }, "Suivant →")
    )), rulePrompt && /*#__PURE__*/React.createElement(Modal, {
      open: true,
      size: "sm",
      title: "Mémoriser une règle automatique",
      subtitle: "Les prochaines transactions contenant ce mot-clé seront classées automatiquement dans cette catégorie.",
      onClose: () => setRulePrompt(null),
      footer: /*#__PURE__*/React.createElement(React.Fragment, null,
        /*#__PURE__*/React.createElement(Button, {
          variant: "ghost",
          size: "sm",
          onClick: () => {
            const { txId, categoryId } = rulePrompt;
            setRulePrompt(null);
            setTransactionCategory(txId, categoryId, null);
          }
        }, "Cette transaction uniquement"),
        /*#__PURE__*/React.createElement(Button, {
          variant: "primary",
          size: "sm",
          onClick: () => {
            const { txId, categoryId, keyword } = rulePrompt;
            const trimmed = keyword && keyword.trim() ? keyword.trim() : null;
            setRulePrompt(null);
            setTransactionCategory(txId, categoryId, trimmed);
          }
        }, "Enregistrer et classer")
      )
    }, /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", flexDirection: "column", gap: space?.xs || 4 }
    }, /*#__PURE__*/React.createElement("label", {
      style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278" }
    }, "Mot-clé (laisser vide pour ne pas créer de règle) :"), /*#__PURE__*/React.createElement("input", {
      type: "text",
      autoFocus: true,
      value: rulePrompt.keyword || "",
      onChange: e => setRulePrompt(prev => prev ? { ...prev, keyword: e.target.value } : null),
      style: {
        width: "100%",
        boxSizing: "border-box",
        padding: `${space?.sm || 8}px ${space?.md || 12}px`,
        borderRadius: radius?.sm || 4,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        fontSize: fontSize?.base || 13
      }
    }))), importConfirm && /*#__PURE__*/React.createElement(Modal, {
      open: true,
      size: "sm",
      title: "Confirmer le compte d'import",
      subtitle: `${rawRows ? rawRows.length : 0} ligne(s) vont être importées dans le compte ci-dessous.`,
      onClose: () => setImportConfirm(null),
      footer: /*#__PURE__*/React.createElement(React.Fragment, null,
        /*#__PURE__*/React.createElement(Button, {
          variant: "ghost",
          size: "sm",
          onClick: () => setImportConfirm(null)
        }, "Annuler"),
        /*#__PURE__*/React.createElement(Button, {
          variant: "primary",
          size: "sm",
          onClick: () => {
            const accountId = importConfirm.accountId;
            setImportConfirm(null);
            doImport(accountId);
          }
        }, "Importer")
      )
    }, /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", flexDirection: "column", gap: space?.xs || 4 }
    }, /*#__PURE__*/React.createElement("label", {
      style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278" }
    }, "Compte cible :"), /*#__PURE__*/React.createElement("select", {
      value: importConfirm.accountId,
      onChange: e => setImportConfirm(prev => prev ? { ...prev, accountId: e.target.value } : null),
      style: {
        width: "100%",
        boxSizing: "border-box",
        padding: `${space?.sm || 8}px ${space?.md || 12}px`,
        borderRadius: radius?.sm || 4,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        fontSize: fontSize?.base || 13
      }
    }, activeAccounts.map(a => /*#__PURE__*/React.createElement("option", {
      key: a.id,
      value: a.id
    }, a.label))))), splitModalTx && /*#__PURE__*/React.createElement(SplitModal, {
      transaction: splitModalTx,
      categories: sortedCategories,
      onSave: async (txId, splits) => {
        await BudgetApi.updateBankTransactionSplits(txId, splits);
        setSplitModalTx(null);
        const result = await BudgetApi.findBankTransactions(txCategorizedFilter, txPage, TX_PAGE_SIZE,
          txSearchDebounced, txDateFilterDebounced, txAmountFilterDebounced, txCategoryFilter,
          txSort.key, txSort.dir, selectedAccountId || null);
        setTxPageData(result);
      },
      onClose: () => setSplitModalTx(null)
    }), confirmDeleteTxId && /*#__PURE__*/React.createElement(ConfirmDialog, {
      open: true,
      title: "Supprimer la transaction",
      message: "Supprimer définitivement cette transaction bancaire ? Cette action est irréversible.",
      confirmLabel: "Supprimer",
      onCancel: () => setConfirmDeleteTxId(null),
      onConfirm: confirmDeleteTransaction
    }), moveModal && /*#__PURE__*/React.createElement(Modal, {
      open: true,
      size: "sm",
      title: "Déplacer vers un autre compte",
      subtitle: "CPT-10 : la transaction peut être déplacée vers un compte actif ou clos.",
      onClose: () => setMoveModal(null),
      footer: /*#__PURE__*/React.createElement(React.Fragment, null,
        /*#__PURE__*/React.createElement(Button, {
          variant: "ghost",
          size: "sm",
          onClick: () => setMoveModal(null)
        }, "Annuler"),
        /*#__PURE__*/React.createElement(Button, {
          variant: "primary",
          size: "sm",
          disabled: !moveModal.targetAccountId,
          onClick: () => {
            const { txId, targetAccountId } = moveModal;
            setMoveModal(null);
            submitMoveTransaction(txId, targetAccountId, null);
          }
        }, "Déplacer")
      )
    }, /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", flexDirection: "column", gap: space?.xs || 4 }
    }, /*#__PURE__*/React.createElement("label", {
      style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278" }
    }, "Compte de destination :"), /*#__PURE__*/React.createElement("select", {
      value: moveModal.targetAccountId,
      onChange: e => setMoveModal(prev => prev ? { ...prev, targetAccountId: e.target.value } : null),
      style: {
        width: "100%",
        boxSizing: "border-box",
        padding: `${space?.sm || 8}px ${space?.md || 12}px`,
        borderRadius: radius?.sm || 4,
        border: `1px solid ${C?.line || "#DED6C4"}`,
        fontSize: fontSize?.base || 13
      }
    }, /*#__PURE__*/React.createElement("option", { value: "" }, "— choisir —"),
    (accounts || []).map(a => /*#__PURE__*/React.createElement("option", {
      key: a.id,
      value: a.id
    }, a.status === "CLOS" ? `${a.label} (clos)` : a.label))),
    moveModal.targetAccountId
      && (accounts || []).find(a => a.id === moveModal.targetAccountId)?.status === "CLOS"
      && /*#__PURE__*/React.createElement("div", {
        style: { fontSize: fontSize?.sm || 12.5, color: C?.danger || "#B3452B", marginTop: space?.xs || 4 }
      }, "⚠ Ce compte est clos : le déplacement reste possible, mais vérifiez votre choix."),
    moveError && /*#__PURE__*/React.createElement("div", {
      style: { fontSize: fontSize?.sm || 12.5, color: C?.danger || "#B3452B", marginTop: space?.xs || 4 }
    }, moveError))), moveConflict && /*#__PURE__*/React.createElement(Modal, {
      open: true,
      size: "sm",
      title: "Doublon détecté dans le compte de destination",
      subtitle: "Une transaction quasi identique existe déjà dans le compte choisi (CPT-10).",
      onClose: () => setMoveConflict(null),
      footer: /*#__PURE__*/React.createElement(React.Fragment, null,
        /*#__PURE__*/React.createElement(Button, {
          variant: "ghost",
          size: "sm",
          onClick: () => {
            const { txId, targetAccountId } = moveConflict;
            setMoveConflict(null);
            submitMoveTransaction(txId, targetAccountId, "abandon");
          }
        }, "Abandonner"),
        /*#__PURE__*/React.createElement(Button, {
          variant: "secondary",
          size: "sm",
          onClick: () => {
            const { txId, targetAccountId } = moveConflict;
            setMoveConflict(null);
            submitMoveTransaction(txId, targetAccountId, "force");
          }
        }, "Forcer (garder les deux)"),
        /*#__PURE__*/React.createElement(Button, {
          variant: "primary",
          size: "sm",
          onClick: () => {
            const { txId, targetAccountId } = moveConflict;
            setMoveConflict(null);
            submitMoveTransaction(txId, targetAccountId, "merge");
          }
        }, "Fusionner")
      )
    }, /*#__PURE__*/React.createElement("div", {
      style: { fontSize: fontSize?.sm || 12.5, color: C?.inkSoft || "#6B7278" }
    }, `Transaction déjà présente : ${moveConflict.existingTransaction?.date || ""} — `
      + `${moveConflict.existingTransaction?.label || ""} — `
      + `${moveConflict.existingTransaction?.amount != null ? moveConflict.existingTransaction.amount : ""}`)));
  }
  exports.ImportBankView = ImportBankView;
  exports.SortFilterTable = SortFilterTable;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);