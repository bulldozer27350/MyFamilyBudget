/**
 * Composants React de base pour les formulaires, cartes et tableaux
 */
(function (exports) {
  'use strict';

  const {
    useState,
    useEffect,
    useRef
  } = React;
  const C = exports.C || window.BudgetApp && window.BudgetApp.C || {};

  // Délai (ms) avant qu'une saisie clavier ne soit répercutée au parent (state + sauvegarde /
  // synchronisation serveur). Évite un appel réseau à chaque frappe sur les champs texte/nombre.
  const FIELD_DEBOUNCE_MS = 500;

  function Field({
    type = "text",
    value,
    onChange,
    options,
    align = "left",
    mono,
    placeholder
  }) {
    // Les champs "select", "color" et "checkbox" déclenchent un choix ponctuel (pas une frappe
    // continue) : pas besoin de debounce, on répercute immédiatement.
    const isDebounced = type !== "select" && type !== "color" && type !== "checkbox";
    const [localValue, setLocalValue] = useState(value ?? "");
    const debounceTimerRef = useRef(null);
    const isTypingRef = useRef(false);

    // Garde le champ synchronisé si la valeur change depuis l'extérieur (recalcul, undo, sync
    // multi-onglets...), sauf pendant que l'utilisateur est en train de taper : on ne veut pas
    // écraser sa saisie en cours. La checkbox n'a pas de notion de frappe (isDebounced=false),
    // mais a tout de même besoin de ce rattrapage pour rester en phase avec le serveur.
    useEffect(() => {
      if ((isDebounced || type === "checkbox") && !isTypingRef.current) {
        setLocalValue(value ?? "");
      }
    }, [value, isDebounced, type]);

    useEffect(() => {
      return () => {
        if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
      };
    }, []);

    function handleDebouncedChange(v) {
      setLocalValue(v);
      isTypingRef.current = true;
      if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
      debounceTimerRef.current = setTimeout(() => {
        debounceTimerRef.current = null;
        isTypingRef.current = false;
        onChange(v);
      }, FIELD_DEBOUNCE_MS);
    }

    function flushDebouncedChange() {
      if (debounceTimerRef.current) {
        clearTimeout(debounceTimerRef.current);
        debounceTimerRef.current = null;
        isTypingRef.current = false;
        onChange(localValue);
      }
    }

    const base = {
      width: "100%",
      background: "transparent",
      border: "none",
      outline: "none",
      fontSize: 13,
      color: C.ink || "#232A2E",
      textAlign: align,
      fontFamily: mono ? "'IBM Plex Mono', monospace" : "inherit",
      padding: "6px 4px"
    };
    if (type === "select") {
      const opts = (options || []).map(o => typeof o === "object" && o !== null ? o : {
        value: o,
        label: o
      });
      return /*#__PURE__*/React.createElement("select", {
        style: {
          ...base,
          cursor: "pointer"
        },
        value: value,
        onChange: e => onChange(e.target.value)
      }, opts.map(o => /*#__PURE__*/React.createElement("option", {
        key: o.value,
        value: o.value
      }, o.label)));
    }
    if (type === "color") {
      return /*#__PURE__*/React.createElement("div", {
        style: {
          display: "flex",
          alignItems: "center",
          gap: 6
        }
      }, /*#__PURE__*/React.createElement("input", {
        type: "color",
        value: value || "#2F5D50",
        onChange: e => onChange(e.target.value),
        style: {
          border: "none",
          width: 28,
          height: 26,
          padding: 0,
          cursor: "pointer",
          background: "transparent",
          borderRadius: 4
        }
      }), /*#__PURE__*/React.createElement("span", {
        style: {
          fontSize: 11,
          fontFamily: "'IBM Plex Mono', monospace",
          color: C.inkSoft || "#6B7278"
        }
      }, value || "#2F5D50"));
    }
    if (type === "checkbox") {
      // Contrôlé depuis `localValue` (et non `value` directement) : la case doit refléter le
      // clic immédiatement, sans attendre l'aller-retour serveur qui ramène `value` à jour
      // (voir onUpdateCell dans les vues appelantes, en particulier CashflowView qui ne relit
      // son modèle que via un fetch asynchrone). Sans ce tampon local, React réaffiche l'état
      // non coché le temps de la relecture et un clic programmatique (test e2e) voit la case
      // revenir à son état précédent juste après le clic.
      return /*#__PURE__*/React.createElement("div", {
        style: {
          display: "flex",
          justifyContent: align === "center" ? "center" : align === "right" ? "flex-end" : "flex-start"
        }
      }, /*#__PURE__*/React.createElement("input", {
        type: "checkbox",
        checked: !!localValue,
        onChange: e => {
          const checked = e.target.checked;
          setLocalValue(checked);
          onChange(checked);
        }
      }));
    }
    // type "text" / "number" / "date" arrivent ici : saisie debouncée (voir handleDebouncedChange).
    return /*#__PURE__*/React.createElement("input", {
      type: type,
      style: base,
      value: localValue ?? "",
      placeholder: placeholder,
      onChange: e => handleDebouncedChange(e.target.value),
      onBlur: flushDebouncedChange
    });
  }
  // Les taux sont stockés en fractions (0.035) mais saisis et affichés en pourcentage (3.5).
  // Jusqu'à 3 décimales affichées (ex. taux de crédit à 0,751 %) : on arrondit pour éviter les
  // artefacts de virgule flottante, puis on retire les zéros superflus (0.8 reste "0.8").
  function fractionToPercentInput(fraction) {
    const isUnset = fraction === undefined || fraction === null || fraction === "";
    return isUnset ? "" : parseFloat(((Number(fraction) || 0) * 100).toFixed(3)).toString();
  }
  // Saisie en pourcentage -> fraction (vide => null). Arrondi à 8 décimales, la précision des
  // colonnes de taux en base, pour ne pas envoyer 0.07200000000000001 au serveur.
  function percentInputToFraction(input) {
    if (input === "" || input === null || input === undefined) return null;
    return parseFloat(((parseFloat(input) || 0) / 100).toFixed(8));
  }

  // Champ de saisie d'un taux : reçoit et renvoie une FRACTION, mais l'utilisateur tape un
  // pourcentage (3.5 pour 3,5 %). Même conversion que les colonnes type "percent" d'EditableTable.
  function PercentField({
    value,
    onChange,
    ...rest
  }) {
    return /*#__PURE__*/React.createElement(Field, {
      ...rest,
      type: "number",
      value: fractionToPercentInput(value),
      onChange: v => onChange(percentInputToFraction(v))
    });
  }
  function FieldHint({
    label,
    text,
    color
  }) {
    const [open, setOpen] = useState(false);
    return /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        gap: 5,
        marginBottom: 4
      }
    }, /*#__PURE__*/React.createElement("label", {
      style: {
        fontSize: 11,
        color: color || C.inkSoft || "#6B7278"
      }
    }, label), /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => setOpen(o => !o),
      "aria-label": "Explication",
      style: {
        border: `1px solid ${C.line || "#DED6C4"}`,
        background: open ? C.panelAlt || "#EFEAE0" : "transparent",
        color: C.inkSoft || "#6B7278",
        width: 15,
        height: 15,
        borderRadius: "50%",
        cursor: "pointer",
        fontSize: 10,
        lineHeight: "13px",
        padding: 0,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        flexShrink: 0
      }
    }, "ⓘ")), open && /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 11.5,
        color: C.inkSoft || "#6B7278",
        background: C.panelAlt || "#EFEAE0",
        border: `1px solid ${C.line || "#DED6C4"}`,
        borderRadius: 6,
        padding: "8px 10px",
        marginBottom: 6,
        lineHeight: 1.55
      }
    }, text));
  }
  function IconBtn({
    onClick,
    title,
    children,
    danger
  }) {
    return /*#__PURE__*/React.createElement("button", {
      onClick: onClick,
      title: title,
      style: {
        border: "none",
        background: "transparent",
        cursor: "pointer",
        color: danger ? C.brick || "#A8503C" : C.inkSoft || "#6B7278",
        padding: 6,
        borderRadius: 6,
        display: "flex",
        alignItems: "center",
        fontSize: 15
      },
      onMouseEnter: e => e.currentTarget.style.background = danger ? C.brickSoft || "#F4E4DF" : C.panelAlt || "#EFEAE0",
      onMouseLeave: e => e.currentTarget.style.background = "transparent"
    }, children);
  }
  function SectionCard({
    title,
    subtitle,
    right,
    children,
    collapsible,
    defaultCollapsed
  }) {
    const [collapsed, setCollapsed] = useState(!!collapsible && !!defaultCollapsed);
    const isCollapsed = !!collapsible && collapsed;
    const toggle = () => collapsible && setCollapsed(c => !c);
    return /*#__PURE__*/React.createElement("div", {
      style: {
        background: C.panel || "#FFFFFF",
        border: `1px solid ${C.line || "#DED6C4"}`,
        borderRadius: 10,
        marginBottom: 20
      }
    }, /*#__PURE__*/React.createElement("div", {
      onClick: collapsible ? toggle : undefined,
      role: collapsible ? "button" : undefined,
      "aria-expanded": collapsible ? !isCollapsed : undefined,
      style: {
        display: "flex",
        justifyContent: "space-between",
        alignItems: "flex-start",
        padding: "16px 20px",
        borderBottom: isCollapsed ? "none" : `1px solid ${C.line || "#DED6C4"}`,
        cursor: collapsible ? "pointer" : "default",
        userSelect: collapsible ? "none" : "auto"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "flex-start",
        gap: 8
      }
    }, collapsible && /*#__PURE__*/React.createElement("span", {
      style: {
        display: "inline-block",
        marginTop: 3,
        fontSize: 12,
        color: C.inkSoft || "#6B7278",
        transform: isCollapsed ? "rotate(-90deg)" : "rotate(0deg)",
        transition: "transform 0.15s ease"
      }
    }, "▾"), /*#__PURE__*/React.createElement("div", null, /*#__PURE__*/React.createElement("div", {
      style: {
        fontFamily: "'Newsreader', serif",
        fontSize: 18,
        color: C.ink || "#232A2E",
        fontWeight: 600
      }
    }, title), subtitle && /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12.5,
        color: C.inkSoft || "#6B7278",
        marginTop: 3
      }
    }, subtitle))), right && /*#__PURE__*/React.createElement("div", {
      onClick: e => e.stopPropagation()
    }, right)), !isCollapsed && /*#__PURE__*/React.createElement("div", {
      style: {
        padding: 20
      }
    }, children));
  }
  function EditableTable({
    columns,
    rows,
    onCell,
    onAdd,
    onRemove,
    renderRowActions
  }) {
    return /*#__PURE__*/React.createElement("div", {
      style: {
        overflowX: "auto"
      }
    }, /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 13
      }
    }, /*#__PURE__*/React.createElement("thead", null, /*#__PURE__*/React.createElement("tr", null, columns.map(c => /*#__PURE__*/React.createElement("th", {
      key: c.key,
      title: c.title,
      style: {
        textAlign: c.align || "left",
        fontSize: 11,
        letterSpacing: 0.4,
        textTransform: "uppercase",
        color: C.inkSoft || "#6B7278",
        fontWeight: 600,
        padding: "0 6px 8px",
        borderBottom: `1px solid ${C.line || "#DED6C4"}`,
        cursor: c.title ? "help" : undefined
      }
    }, c.label)), /*#__PURE__*/React.createElement("th", {
      style: {
        width: 32,
        borderBottom: `1px solid ${C.line || "#DED6C4"}`
      }
    }))), /*#__PURE__*/React.createElement("tbody", null, (rows || []).map(row => /*#__PURE__*/React.createElement("tr", {
      key: row.id,
      style: {
        borderBottom: `1px solid ${C.line || "#DED6C4"}`
      }
    }, columns.map(c => {
      let val = row[c.key];
      let onChange = v => onCell(row.id, c.key, v);
      if (c.type === "percent") {
        val = fractionToPercentInput(val);
        onChange = v => onCell(row.id, c.key, percentInputToFraction(v));
      }
      return /*#__PURE__*/React.createElement("td", {
        key: c.key,
        style: {
          padding: "2px 6px"
        }
      }, c.type === "readonly" || c.readOnly ? /*#__PURE__*/React.createElement("div", {
        style: {
          textAlign: c.align || "left",
          fontFamily: c.mono !== false ? "'IBM Plex Mono', monospace" : "inherit",
          fontSize: 13,
          padding: "6px 4px",
          color: C.inkSoft || "#6B7278"
        }
      }, val ?? "") : /*#__PURE__*/React.createElement(Field, {
        type: c.type === "percent" ? "number" : c.type,
        value: val,
        onChange: onChange,
        options: c.options,
        align: c.align,
        mono: c.type === "number" || c.type === "percent",
        placeholder: c.placeholder
      }));
    }), /*#__PURE__*/React.createElement("td", {
      style: {
        whiteSpace: "nowrap"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        justifyContent: "flex-end"
      }
    }, renderRowActions && renderRowActions(row), /*#__PURE__*/React.createElement(IconBtn, {
      title: "Supprimer la ligne",
      danger: true,
      onClick: () => onRemove(row.id)
    }, "✕"))))))), /*#__PURE__*/React.createElement("button", {
      onClick: onAdd,
      style: {
        marginTop: 12,
        display: "flex",
        alignItems: "center",
        gap: 6,
        fontSize: 12.5,
        color: C.pine || "#2F5D50",
        background: C.pineSoft || "#E3ECE8",
        border: "none",
        borderRadius: 7,
        padding: "7px 12px",
        cursor: "pointer",
        fontWeight: 600
      }
    }, "+ Ajouter une ligne"));
  }
  function KPI({
    label,
    value,
    accent,
    sub
  }) {
    return /*#__PURE__*/React.createElement("div", {
      style: {
        background: C.panel || "#FFFFFF",
        border: `1px solid ${C.line || "#DED6C4"}`,
        borderRadius: 10,
        padding: "16px 18px",
        flex: 1,
        minWidth: 180
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 11.5,
        textTransform: "uppercase",
        letterSpacing: 0.5,
        color: C.inkSoft || "#6B7278",
        fontWeight: 600
      }
    }, label), /*#__PURE__*/React.createElement("div", {
      style: {
        fontFamily: "'IBM Plex Mono', monospace",
        fontSize: 24,
        color: accent || C.ink || "#232A2E",
        marginTop: 6,
        fontWeight: 600
      }
    }, value), sub && /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: 12,
        color: C.inkSoft || "#6B7278",
        marginTop: 4
      }
    }, sub));
  }
  exports.Field = Field;
  exports.PercentField = PercentField;
  exports.FieldHint = FieldHint;
  exports.IconBtn = IconBtn;
  exports.SectionCard = SectionCard;
  exports.EditableTable = EditableTable;
  exports.KPI = KPI;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);