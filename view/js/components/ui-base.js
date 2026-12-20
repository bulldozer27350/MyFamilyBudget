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
  const BA = typeof window !== 'undefined' ? (window.BudgetApp = window.BudgetApp || {}) : exports;
  const C = exports.C || BA.C || {};
  const radius = exports.radius || BA.radius || { sm: 4, md: 8, lg: 12, xl: 16, pill: 999 };
  const space = exports.space || BA.space || { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, xxl: 24 };
  const duration = exports.duration || BA.duration || { fast: "0.15s", base: "0.2s", slow: "0.25s" };
  const controlState = exports.controlState || BA.controlState || {
    hoverOverlay: "rgba(0, 0, 0, 0.05)",
    activeOverlay: "rgba(0, 0, 0, 0.1)",
    disabledOpacity: 0.5,
    transition: "background-color 0.15s ease"
  };
  const progressBarTokens = exports.progressBar || BA.progressBar || {
    height: 10,
    radius: 999,
    track: C.panelAlt || "#EFEAE0",
    transition: "width 0.25s ease"
  };
  const fontFamily = exports.fontFamily || BA.fontFamily || {
    sans: "'Source Sans Pro', 'Helvetica Neue', Arial, sans-serif",
    serif: "'Newsreader', Georgia, serif",
    mono: "'IBM Plex Mono', monospace"
  };
  const fontSize = exports.fontSize || BA.fontSize || { xs: 11, sm: 12.5, base: 13, md: 16, lg: 20, xl: 24 };
  const fontWeight = exports.fontWeight || BA.fontWeight || { regular: 400, medium: 600, strong: 700 };
  const lineHeight = exports.lineHeight || BA.lineHeight || { tight: 1.3, base: 1.45, loose: 1.6 };
  const fileButtonStyle = {
    display: "inline-flex",
    alignItems: "center",
    justifyContent: "center",
    gap: space.xs + 2,
    padding: `${space.sm}px ${space.md + 2}px`,
    borderRadius: radius.md,
    fontFamily: fontFamily.sans,
    fontSize: fontSize.sm,
    fontWeight: fontWeight.medium,
    lineHeight: lineHeight.tight,
    color: C.pine || "#2F5D50",
    background: C.pineSoft || "#E3ECE8",
    border: `1px solid ${C.pine || "#2F5D50"}`,
    cursor: "pointer",
    transition: controlState.transition
  };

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
        fontSize: 15,
        transition: controlState.transition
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
    renderRowActions,
    emptyMessage,
    maxHeight,
    sortConfig,
    onSort
  }) {
    const showActions = !!(onRemove || renderRowActions);
    const list = rows || [];
    return /*#__PURE__*/React.createElement("div", {
      style: {
        overflowX: "auto",
        ...(maxHeight ? { maxHeight, overflowY: "auto" } : {})
      }
    }, /*#__PURE__*/React.createElement("table", {
      style: {
        width: "100%",
        borderCollapse: "collapse",
        fontSize: 13
      }
    }, /*#__PURE__*/React.createElement("thead", {
      style: maxHeight ? {
        position: "sticky",
        top: 0,
        background: C.panel || "#FFFFFF",
        zIndex: 1
      } : undefined
    }, /*#__PURE__*/React.createElement("tr", null, columns.map(c => {
      const isSorted = sortConfig && sortConfig.key === c.key;
      const canSort = !!(onSort && c.sortable !== false);
      return /*#__PURE__*/React.createElement("th", {
        key: c.key,
        title: c.title,
        onClick: canSort ? () => onSort(c.key) : undefined,
        style: {
          textAlign: c.align || "left",
          fontSize: 11,
          letterSpacing: 0.4,
          textTransform: "uppercase",
          color: isSorted ? (C.pine || "#2F5D50") : (C.inkSoft || "#6B7278"),
          fontWeight: 600,
          padding: "0 6px 8px",
          borderBottom: `1px solid ${C.line || "#DED6C4"}`,
          cursor: canSort ? "pointer" : (c.title ? "help" : undefined),
          userSelect: canSort ? "none" : undefined,
          whiteSpace: "nowrap"
        }
      }, c.label, isSorted ? (sortConfig.dir === "asc" ? " ▲" : " ▼") : "");
    }), showActions && /*#__PURE__*/React.createElement("th", {
      style: {
        width: 32,
        borderBottom: `1px solid ${C.line || "#DED6C4"}`
      }
    }))), /*#__PURE__*/React.createElement("tbody", null, list.length === 0 && emptyMessage ? /*#__PURE__*/React.createElement("tr", null, /*#__PURE__*/React.createElement("td", {
      colSpan: columns.length + (showActions ? 1 : 0),
      style: {
        padding: "16px 8px",
        textAlign: "center",
        color: C.inkSoft || "#6B7278",
        fontSize: fontSize.sm
      }
    }, emptyMessage)) : list.map((row, rowIdx) => /*#__PURE__*/React.createElement("tr", {
      key: row.id ?? rowIdx,
      style: {
        borderBottom: `1px solid ${C.line || "#DED6C4"}`
      }
    }, columns.map(c => {
      let val = row[c.key];
      let onChange = v => onCell && onCell(row.id, c.key, v);
      if (c.type === "percent") {
        val = fractionToPercentInput(val);
        onChange = v => onCell && onCell(row.id, c.key, percentInputToFraction(v));
      }
      const isReadonly = c.type === "readonly" || c.readOnly;
      return /*#__PURE__*/React.createElement("td", {
        key: c.key,
        style: {
          padding: isReadonly ? "6px 6px" : "2px 6px"
        }
      }, isReadonly ? /*#__PURE__*/React.createElement("div", {
        style: {
          textAlign: c.align || "left",
          fontFamily: c.mono ? "'IBM Plex Mono', monospace" : "inherit",
          fontSize: 13,
          padding: "4px 2px",
          color: (typeof c.color === "function" ? c.color(row) : c.color) || (C.ink || "#232A2E")
        }
      }, c.render ? c.render(row) : (val ?? "")) : /*#__PURE__*/React.createElement(Field, {
        type: c.type === "percent" ? "number" : c.type,
        value: val,
        onChange: onChange,
        options: c.options,
        align: c.align,
        mono: c.type === "number" || c.type === "percent",
        placeholder: c.placeholder
      }));
    }), showActions && /*#__PURE__*/React.createElement("td", {
      style: {
        whiteSpace: "nowrap"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        justifyContent: "flex-end"
      }
    }, renderRowActions && renderRowActions(row), onRemove && /*#__PURE__*/React.createElement(IconBtn, {
      title: "Supprimer la ligne",
      danger: true,
      onClick: () => onRemove(row.id)
    }, "✕"))))))), onAdd && /*#__PURE__*/React.createElement(Button, {
      variant: "pineOutline",
      size: "sm",
      onClick: onAdd,
      style: {
        marginTop: space.md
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

  function Button({
    variant,
    primary,
    active = false,
    pill = false,
    onClick,
    disabled = false,
    type = "button",
    title,
    children,
    style,
    size = "md"
  }) {
    const [hovered, setHovered] = useState(false);
    const [isPressed, setIsPressed] = useState(false);
    let resolvedVariant = variant || (primary ? "primary" : "secondary");
    if (active && resolvedVariant === "secondary") {
      resolvedVariant = "pineOutline";
    }

    const variantStyles = {
      primary: {
        background: C.pine || "#2F5D50",
        color: "#FFFFFF",
        border: `1px solid ${C.pine || "#2F5D50"}`
      },
      secondary: {
        background: C.panel || "#FFFFFF",
        color: C.ink || "#232A2E",
        border: `1px solid ${C.line || "#DED6C4"}`
      },
      ghost: {
        background: "transparent",
        color: C.inkSoft || "#6B7278",
        border: `1px solid ${C.line || "#DED6C4"}`
      },
      pineOutline: {
        background: C.pineSoft || "#E3ECE8",
        color: C.pine || "#2F5D50",
        border: `1px solid ${C.pine || "#2F5D50"}`
      },
      navy: {
        background: C.navy || "#28394A",
        color: "#FFFFFF",
        border: `1px solid ${C.navy || "#28394A"}`
      },
      info: {
        background: C.navySoft || "#E6ECF2",
        color: C.navy || "#28394A",
        border: `1px solid ${C.navy || "#28394A"}`
      },
      warning: {
        background: C.goldSoft || "#F0EAD3",
        color: C.gold || "#93802E",
        border: `1px solid ${C.gold || "#93802E"}`
      },
      danger: {
        background: C.brickSoft || "#F4E4DF",
        color: C.brick || "#A8503C",
        border: `1px solid ${C.brick || "#A8503C"}`
      },
      dangerSolid: {
        background: C.brick || "#A8503C",
        color: "#FFFFFF",
        border: `1px solid ${C.brick || "#A8503C"}`
      },
      dashed: {
        background: "transparent",
        color: C.pine || "#2F5D50",
        border: `1px dashed ${C.pine || "#2F5D50"}`
      },
      link: {
        background: "transparent",
        color: C.pine || "#2F5D50",
        border: "1px solid transparent"
      }
    };
    const vStyle = variantStyles[resolvedVariant] || variantStyles.secondary;
    const sizeMap = {
      xs: { padding: `3px ${space.sm}px`, fontSize: fontSize.xs, borderRadius: radius.sm },
      sm: { padding: `${space.xs + 1}px ${space.sm + 2}px`, fontSize: fontSize.sm, borderRadius: radius.md },
      md: { padding: `${space.sm}px ${space.md + 2}px`, fontSize: fontSize.sm, borderRadius: radius.md }
    };
    const sStyle = sizeMap[size] || sizeMap.md;
    const resolvedWeight = (pill && resolvedVariant === "secondary" && !active)
      ? fontWeight.regular
      : fontWeight.medium;

    const overlayShadow = !disabled && isPressed
      ? `inset 0 0 0 999px ${controlState.activeOverlay}`
      : (!disabled && hovered ? `inset 0 0 0 999px ${controlState.hoverOverlay}` : undefined);

    return /*#__PURE__*/React.createElement("button", {
      type: type,
      onClick: disabled ? undefined : onClick,
      disabled: disabled,
      title: title,
      onMouseEnter: () => !disabled && setHovered(true),
      onMouseLeave: () => {
        setHovered(false);
        setIsPressed(false);
      },
      onMouseDown: () => !disabled && setIsPressed(true),
      onMouseUp: () => setIsPressed(false),
      style: {
        display: "inline-flex",
        alignItems: "center",
        justifyContent: "center",
        gap: space.xs + 2,
        padding: pill && size === "sm" ? `${space.xs + 1}px ${space.md}px` : sStyle.padding,
        borderRadius: pill ? radius.pill : sStyle.borderRadius,
        fontFamily: fontFamily.sans,
        fontSize: sStyle.fontSize,
        fontWeight: resolvedWeight,
        lineHeight: lineHeight.tight,
        cursor: disabled ? "default" : "pointer",
        opacity: disabled ? controlState.disabledOpacity : 1,
        transition: controlState.transition,
        boxShadow: overlayShadow,
        ...vStyle,
        ...style
      }
    }, children);
  }

  function Badge({
    variant = "neutral",
    size = "xs",
    pill = true,
    children,
    title,
    style
  }) {
    const tones = {
      neutral: { background: C.panelAlt || "#EFEAE0", color: C.inkSoft || "#6B7278", border: `1px solid ${C.line || "#DED6C4"}` },
      success: { background: C.pineSoft || "#E3ECE8", color: C.pine || "#2F5D50", border: `1px solid ${C.pine || "#2F5D50"}` },
      warning: { background: C.goldSoft || "#F0EAD3", color: C.gold || "#93802E", border: `1px solid ${C.gold || "#93802E"}` },
      danger: { background: C.brickSoft || "#F4E4DF", color: C.brick || "#A8503C", border: `1px solid ${C.brick || "#A8503C"}` },
      info: { background: C.navySoft || "#E6ECF2", color: C.navy || "#28394A", border: `1px solid ${C.navy || "#28394A"}` },
      solidSuccess: { background: C.pine || "#2F5D50", color: "#FFFFFF", border: `1px solid ${C.pine || "#2F5D50"}` },
      solidDanger: { background: C.brick || "#A8503C", color: "#FFFFFF", border: `1px solid ${C.brick || "#A8503C"}` }
    };
    const tone = tones[variant] || tones.neutral;
    const pad = size === "sm" ? `3px ${space.sm + 2}px` : `2px ${space.sm}px`;
    return /*#__PURE__*/React.createElement("span", {
      title: title,
      style: {
        display: "inline-flex",
        alignItems: "center",
        gap: space.xs,
        padding: pad,
        borderRadius: pill ? radius.pill : radius.sm,
        fontSize: size === "sm" ? fontSize.sm : fontSize.xs,
        fontWeight: fontWeight.medium,
        lineHeight: lineHeight.tight,
        whiteSpace: "nowrap",
        ...tone,
        ...style
      }
    }, children);
  }

  function Callout({
    variant = "info",
    title,
    children,
    actions,
    style
  }) {
    const tones = {
      info: { background: C.navySoft || "#E6ECF2", color: C.navy || "#28394A", borderColor: C.navy || "#28394A" },
      success: { background: C.pineSoft || "#E3ECE8", color: C.pine || "#2F5D50", borderColor: C.pine || "#2F5D50" },
      warning: { background: C.goldSoft || "#F0EAD3", color: C.gold || "#93802E", borderColor: C.gold || "#93802E" },
      danger: { background: C.brickSoft || "#F4E4DF", color: C.brick || "#A8503C", borderColor: C.brick || "#A8503C" }
    };
    const tone = tones[variant] || tones.info;
    return /*#__PURE__*/React.createElement("div", {
      style: {
        background: tone.background,
        color: tone.color,
        border: `1px solid ${tone.borderColor}`,
        borderLeft: `4px solid ${tone.borderColor}`,
        borderRadius: radius.md,
        padding: `${space.md}px ${space.lg}px`,
        fontSize: fontSize.base,
        lineHeight: lineHeight.base,
        ...style
      }
    }, title && /*#__PURE__*/React.createElement("div", {
      style: { fontWeight: fontWeight.strong, marginBottom: children ? space.xs : 0 }
    }, title), children, actions && /*#__PURE__*/React.createElement("div", {
      style: { marginTop: space.sm, display: "flex", gap: space.sm, flexWrap: "wrap" }
    }, actions));
  }

  function Toggle({
    checked,
    value,
    onChange,
    disabled = false,
    ariaLabel,
    label,
    style
  }) {
    const [hovered, setHovered] = useState(false);
    const isChecked = checked !== undefined ? !!checked : !!value;

    const control = /*#__PURE__*/React.createElement("button", {
      type: "button",
      role: "switch",
      "aria-checked": isChecked,
      "aria-label": ariaLabel || (typeof label === "string" ? label : undefined),
      disabled: disabled,
      onClick: () => !disabled && onChange && onChange(!isChecked),
      onMouseEnter: () => !disabled && setHovered(true),
      onMouseLeave: () => setHovered(false),
      style: {
        position: "relative",
        width: 44,
        height: 24,
        borderRadius: radius.pill,
        border: "none",
        padding: 0,
        cursor: disabled ? "default" : "pointer",
        flexShrink: 0,
        background: isChecked ? (C.pine || "#2F5D50") : (C.line || "#DED6C4"),
        opacity: disabled ? controlState.disabledOpacity : 1,
        boxShadow: !disabled && hovered ? `inset 0 0 0 999px ${controlState.hoverOverlay}` : undefined,
        transition: controlState.transition,
        ...style
      }
    }, /*#__PURE__*/React.createElement("span", {
      style: {
        position: "absolute",
        top: 2,
        left: isChecked ? 22 : 2,
        width: 20,
        height: 20,
        borderRadius: "50%",
        background: "#FFFFFF",
        boxShadow: "0 1px 2px rgba(0, 0, 0, 0.3)",
        transition: `left ${duration.fast} ease`
      }
    }));

    if (!label) return control;

    return /*#__PURE__*/React.createElement("label", {
      style: {
        display: "inline-flex",
        alignItems: "center",
        gap: space.sm + 2,
        cursor: disabled ? "default" : "pointer",
        fontSize: fontSize.base,
        color: C.ink || "#232A2E"
      }
    }, control, /*#__PURE__*/React.createElement("span", null, label));
  }

  function ProgressBar({
    segments,
    value,
    pct,
    color,
    height,
    style
  }) {
    const resolvedSegments = Array.isArray(segments)
      ? segments
      : [{ pct: value ?? pct ?? 0, color: color || C.pine || "#2F5D50" }];
    const barHeight = height || progressBarTokens.height;

    return /*#__PURE__*/React.createElement("div", {
      style: {
        width: "100%",
        height: barHeight,
        background: progressBarTokens.track,
        borderRadius: progressBarTokens.radius,
        overflow: "hidden",
        display: "flex",
        ...style
      }
    }, resolvedSegments.map((seg, idx) => {
      const clamped = Math.max(0, Math.min(100, Number(seg.pct) || 0));
      return /*#__PURE__*/React.createElement("div", {
        key: idx,
        title: seg.title,
        style: {
          width: `${clamped}%`,
          height: "100%",
          background: seg.color || C.pine || "#2F5D50",
          transition: progressBarTokens.transition
        }
      });
    }));
  }

  function LoadingState({
    message = "Chargement en cours…",
    minHeight = 260,
    style
  }) {
    return /*#__PURE__*/React.createElement("div", {
      role: "status",
      "aria-live": "polite",
      style: {
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        minHeight: minHeight,
        padding: space.xl,
        textAlign: "center",
        color: C.inkSoft || "#6B7278",
        fontSize: fontSize.base,
        lineHeight: lineHeight.base,
        ...style
      }
    },
    React.createElement("img", {
      src: "icons/app-splash-logo.png",
      alt: "",
      "aria-hidden": "true",
      className: "app-loading-logo"
    }),
    message);
  }

  function EmptyState({
    message = "Aucun élément à afficher.",
    icon,
    action,
    minHeight = 120,
    style
  }) {
    return /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        gap: space.sm,
        minHeight: minHeight,
        padding: space.xxl,
        textAlign: "center",
        color: C.inkSoft || "#6B7278",
        fontSize: fontSize.base,
        lineHeight: lineHeight.base,
        ...style
      }
    }, icon && /*#__PURE__*/React.createElement("div", {
      style: { fontSize: fontSize.lg }
    }, icon), /*#__PURE__*/React.createElement("div", null, message), action);
  }

  function TabBar({
    tabs = [],
    activeKey,
    onChange,
    style
  }) {
    const tabRefs = useRef([]);

    function handleKeyDown(e, index) {
      if (!tabs.length) return;
      let nextIdx = null;
      if (e.key === "ArrowRight") nextIdx = (index + 1) % tabs.length;
      else if (e.key === "ArrowLeft") nextIdx = (index - 1 + tabs.length) % tabs.length;
      else if (e.key === "Home") nextIdx = 0;
      else if (e.key === "End") nextIdx = tabs.length - 1;
      if (nextIdx !== null) {
        e.preventDefault();
        const nextTab = tabs[nextIdx];
        if (nextTab && onChange) onChange(nextTab.key);
        if (tabRefs.current[nextIdx] && typeof tabRefs.current[nextIdx].focus === "function") {
          tabRefs.current[nextIdx].focus();
        }
      }
    }

    return /*#__PURE__*/React.createElement("div", {
      role: "tablist",
      style: {
        display: "flex",
        borderBottom: `1px solid ${C.line || "#DED6C4"}`,
        marginBottom: space.xl + 2,
        gap: 0,
        flexWrap: "wrap",
        ...style
      }
    }, tabs.map((tab, idx) => {
      const isActive = tab.key === activeKey;
      return /*#__PURE__*/React.createElement("button", {
        key: tab.key,
        ref: el => { tabRefs.current[idx] = el; },
        type: "button",
        role: "tab",
        "aria-selected": isActive,
        tabIndex: isActive ? 0 : -1,
        disabled: !!tab.disabled,
        onClick: () => !tab.disabled && onChange && onChange(tab.key),
        onKeyDown: e => handleKeyDown(e, idx),
        style: {
          padding: "7px 18px",
          fontSize: fontSize.base,
          fontWeight: fontWeight.medium,
          cursor: tab.disabled ? "default" : "pointer",
          opacity: tab.disabled ? controlState.disabledOpacity : 1,
          border: "none",
          borderBottom: isActive ? `2px solid ${C.pine || "#2F5D50"}` : "2px solid transparent",
          color: isActive ? (C.pine || "#2F5D50") : (C.inkSoft || "#6B7278"),
          background: "none",
          transition: `color ${duration.fast} ease, border-color ${duration.fast} ease`
        }
      }, tab.label);
    }));
  }

  exports.Field = Field;
  exports.PercentField = PercentField;
  exports.FieldHint = FieldHint;
  exports.IconBtn = IconBtn;
  exports.SectionCard = SectionCard;
  exports.EditableTable = EditableTable;
  exports.KPI = KPI;
  exports.Button = Button;
  exports.fileButtonStyle = fileButtonStyle;
  exports.Badge = Badge;
  exports.Callout = Callout;
  exports.Toggle = Toggle;
  exports.ProgressBar = ProgressBar;
  exports.LoadingState = LoadingState;
  exports.EmptyState = EmptyState;
  exports.TabBar = TabBar;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);