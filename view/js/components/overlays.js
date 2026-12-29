/**
 * Composants overlay et feedback partagés (Modal, Drawer, ConfirmDialog, ToastProvider/useToast, Popover, Banner)
 * Conformes à la charte graphique UI (document 31).
 */
(function (exports) {
  'use strict';

  const {
    useState,
    useEffect,
    useRef,
    useCallback,
    createContext,
    useContext
  } = React;
  const safeCreateContext = createContext || (def => ({ Provider: ({ children }) => children, _defaultValue: def }));
  const safeUseContext = useContext || (ctx => ctx && ctx._defaultValue ? ctx._defaultValue : { showToast: () => {}, hideToast: () => {} });

  const BA = typeof window !== 'undefined' ? (window.BudgetApp = window.BudgetApp || {}) : exports;
  const C = exports.C || BA.C || {};
  const radius = exports.radius || BA.radius || { sm: 4, md: 8, lg: 12, xl: 16, pill: 999 };
  const shadow = exports.shadow || BA.shadow || {
    sm: "0 1px 3px rgba(0, 0, 0, 0.06)",
    md: "0 4px 12px rgba(0, 0, 0, 0.08)",
    lg: "0 8px 24px rgba(0, 0, 0, 0.12)",
    drawer: "-4px 0 24px rgba(0, 0, 0, 0.15)"
  };
  const z = exports.z || BA.z || {
    popover: 40,
    overlayScrim: 1000,
    confirmDialog: 1100,
    toast: 1200,
    banner: 1300,
    fullscreenMedia: 1400
  };
  const overlay = exports.overlay || BA.overlay || {
    scrim: "rgba(35, 42, 46, 0.55)",
    blur: "blur(3px)"
  };
  const drawerWidth = exports.drawerWidth || BA.drawerWidth || { sm: 420, md: 560, lg: 720 };
  const modalWidth = exports.modalWidth || BA.modalWidth || { sm: 420, md: 640, lg: 880 };
  const space = exports.space || BA.space || { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, xxl: 24 };
  const controlState = exports.controlState || BA.controlState || {
    hoverOverlay: "rgba(0, 0, 0, 0.05)",
    activeOverlay: "rgba(0, 0, 0, 0.1)",
    disabledOpacity: 0.5,
    transition: "background-color 0.15s ease"
  };
  const toastTokens = exports.toast || BA.toast || { visibleMs: 6000 };
  const fontFamily = exports.fontFamily || BA.fontFamily || {
    sans: "'Source Sans Pro', 'Helvetica Neue', Arial, sans-serif",
    serif: "'Newsreader', Georgia, serif",
    mono: "'IBM Plex Mono', monospace"
  };
  const fontSize = exports.fontSize || BA.fontSize || { xs: 11, sm: 12.5, base: 13, md: 16, lg: 20, xl: 24 };
  const fontWeight = exports.fontWeight || BA.fontWeight || { regular: 400, medium: 600, strong: 700 };
  const lineHeight = exports.lineHeight || BA.lineHeight || { tight: 1.3, base: 1.45, loose: 1.6 };

  function getFocusableElements(container) {
    if (!container || typeof container.querySelectorAll !== 'function') return [];
    return Array.from(container.querySelectorAll(
      'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
    ));
  }

  function useDialogAccessibility(open, containerRef, onClose) {
    const previousFocusRef = useRef(null);

    // Les appelants passent souvent `onClose` sous forme de fonction fléchée, recréée à chaque
    // rendu. On la lit via une ref pour qu'elle ne soit pas une dépendance de l'effet ci-dessous :
    // sinon chaque frappe dans un champ rejouait l'effet et déplaçait le focus hors du champ.
    const onCloseRef = useRef(onClose);
    onCloseRef.current = onClose;

    useEffect(() => {
      if (!open || typeof document === 'undefined') return undefined;
      previousFocusRef.current = document.activeElement;

      const focusTimer = setTimeout(() => {
        const container = containerRef.current;
        // Ne pas déplacer le focus s'il est déjà dans le dialogue (champ `autoFocus`, saisie).
        if (container && typeof container.contains === 'function' && container.contains(document.activeElement)) return;
        const focusables = getFocusableElements(containerRef.current);
        if (focusables.length > 0 && typeof focusables[0].focus === 'function') {
          focusables[0].focus();
        }
      }, 0);

      function handleKeyDown(e) {
        if (e.key === 'Escape') {
          if (onCloseRef.current) {
            e.stopPropagation();
            onCloseRef.current();
          }
          return;
        }
        if (e.key === 'Tab' && containerRef.current) {
          const focusables = getFocusableElements(containerRef.current);
          if (focusables.length === 0) return;
          const first = focusables[0];
          const last = focusables[focusables.length - 1];
          if (e.shiftKey) {
            if (document.activeElement === first || !containerRef.current.contains(document.activeElement)) {
              e.preventDefault();
              last.focus();
            }
          } else {
            if (document.activeElement === last || !containerRef.current.contains(document.activeElement)) {
              e.preventDefault();
              first.focus();
            }
          }
        }
      }

      if (typeof document.addEventListener === 'function') {
        document.addEventListener('keydown', handleKeyDown);
      }

      return () => {
        clearTimeout(focusTimer);
        if (typeof document.removeEventListener === 'function') {
          document.removeEventListener('keydown', handleKeyDown);
        }
        if (previousFocusRef.current && typeof previousFocusRef.current.focus === 'function') {
          previousFocusRef.current.focus();
        }
      };
    }, [open, containerRef]);
  }

  function Modal({
    open = true,
    onClose,
    title,
    subtitle,
    size = "md",
    footer,
    children,
    zIndex,
    bodyStyle,
    contentStyle
  }) {
    const dialogRef = useRef(null);
    useDialogAccessibility(open, dialogRef, onClose);
    if (!open) return null;

    const targetWidth = typeof size === "number" ? size : (modalWidth[size] || modalWidth.md);
    const effectiveZ = zIndex ?? z.overlayScrim;

    return /*#__PURE__*/React.createElement("div", {
      onClick: e => {
        if (e.target === e.currentTarget && onClose) onClose();
      },
      style: {
        position: "fixed",
        inset: 0,
        zIndex: effectiveZ,
        background: overlay.scrim,
        backdropFilter: overlay.blur,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        padding: space.lg,
        animation: "fadeIn 0.2s ease-out"
      }
    }, /*#__PURE__*/React.createElement("div", {
      ref: dialogRef,
      role: "dialog",
      "aria-modal": "true",
      "aria-label": typeof title === "string" ? title : undefined,
      style: {
        background: C.panel || "#FFFFFF",
        border: `1px solid ${C.line || "#DED6C4"}`,
        borderRadius: radius.lg,
        boxShadow: shadow.lg,
        width: targetWidth,
        maxWidth: "92vw",
        maxHeight: "88vh",
        display: "flex",
        flexDirection: "column",
        overflow: "hidden",
        ...contentStyle
      }
    }, (title || onClose) && /*#__PURE__*/React.createElement("div", {
      style: {
        padding: `${space.lg}px ${space.xxl}px`,
        borderBottom: `1px solid ${C.line || "#DED6C4"}`,
        background: C.paper || "#F6F3EC",
        display: "flex",
        justifyContent: "space-between",
        alignItems: "flex-start",
        gap: space.md
      }
    }, /*#__PURE__*/React.createElement("div", null, title && /*#__PURE__*/React.createElement("h3", {
      style: {
        margin: 0,
        fontFamily: fontFamily.serif,
        fontSize: fontSize.lg,
        fontWeight: fontWeight.medium,
        lineHeight: lineHeight.tight,
        color: C.ink || "#232A2E"
      }
    }, title), subtitle && /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: fontSize.xs,
        color: C.inkSoft || "#6B7278",
        marginTop: space.xs
      }
    }, subtitle)), onClose && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: onClose,
      "aria-label": "Fermer",
      style: {
        border: "none",
        background: "transparent",
        fontSize: fontSize.lg,
        lineHeight: 1,
        cursor: "pointer",
        color: C.inkSoft || "#6B7278",
        padding: space.xs,
        borderRadius: radius.sm
      }
    }, "✕")), /*#__PURE__*/React.createElement("div", {
      style: {
        flex: 1,
        overflowY: "auto",
        padding: `${space.xl}px ${space.xxl}px`,
        ...bodyStyle
      }
    }, children), footer && /*#__PURE__*/React.createElement("div", {
      style: {
        padding: `${space.md}px ${space.xxl}px`,
        borderTop: `1px solid ${C.line || "#DED6C4"}`,
        background: C.paper || "#F6F3EC",
        display: "flex",
        justifyContent: "flex-end",
        alignItems: "center",
        gap: space.sm,
        flexWrap: "wrap"
      }
    }, footer)));
  }

  function Drawer({
    open = true,
    onClose,
    title,
    subtitle,
    size = "md",
    footer,
    children,
    bodyStyle,
    headerRight
  }) {
    const dialogRef = useRef(null);
    useDialogAccessibility(open, dialogRef, onClose);
    if (!open) return null;

    const targetWidth = typeof size === "number" ? size : (drawerWidth[size] || drawerWidth.md);

    return /*#__PURE__*/React.createElement("div", {
      onClick: e => {
        if (e.target === e.currentTarget && onClose) onClose();
      },
      style: {
        position: "fixed",
        inset: 0,
        zIndex: z.overlayScrim,
        background: overlay.scrim,
        backdropFilter: overlay.blur,
        display: "flex",
        justifyContent: "flex-end",
        animation: "fadeIn 0.2s ease-out"
      }
    }, /*#__PURE__*/React.createElement("div", {
      ref: dialogRef,
      role: "dialog",
      "aria-modal": "true",
      "aria-label": typeof title === "string" ? title : undefined,
      style: {
        width: targetWidth,
        maxWidth: "92vw",
        height: "100%",
        background: C.panel || "#FFFFFF",
        borderLeft: `1px solid ${C.line || "#DED6C4"}`,
        boxShadow: shadow.drawer,
        display: "flex",
        flexDirection: "column",
        animation: "slideInRight 0.25s cubic-bezier(0.16, 1, 0.3, 1)"
      }
    }, (title || onClose || headerRight) && /*#__PURE__*/React.createElement("div", {
      style: {
        padding: `${space.lg}px ${space.xxl}px`,
        borderBottom: `1px solid ${C.line || "#DED6C4"}`,
        background: C.paper || "#F6F3EC",
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        gap: space.md
      }
    }, /*#__PURE__*/React.createElement("div", null, title && /*#__PURE__*/React.createElement("h3", {
      style: {
        margin: 0,
        fontFamily: fontFamily.serif,
        fontSize: fontSize.lg,
        fontWeight: fontWeight.medium,
        lineHeight: lineHeight.tight,
        color: C.ink || "#232A2E"
      }
    }, title), subtitle && /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: fontSize.xs,
        color: C.inkSoft || "#6B7278",
        marginTop: space.xs
      }
    }, subtitle)), /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", alignItems: "center", gap: space.sm }
    }, headerRight, onClose && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: onClose,
      "aria-label": "Fermer",
      style: {
        border: "none",
        background: "transparent",
        fontSize: fontSize.lg,
        lineHeight: 1,
        cursor: "pointer",
        color: C.inkSoft || "#6B7278",
        padding: space.xs,
        borderRadius: radius.sm
      }
    }, "✕"))), /*#__PURE__*/React.createElement("div", {
      style: {
        flex: 1,
        overflowY: "auto",
        padding: space.xxl,
        ...bodyStyle
      }
    }, children), footer && /*#__PURE__*/React.createElement("div", {
      style: {
        padding: `${space.md}px ${space.xxl}px`,
        borderTop: `1px solid ${C.line || "#DED6C4"}`,
        background: C.paper || "#F6F3EC",
        display: "flex",
        justifyContent: "flex-end",
        alignItems: "center",
        gap: space.sm,
        flexWrap: "wrap"
      }
    }, footer)));
  }

  function ConfirmDialog({
    open = true,
    onConfirm,
    onCancel,
    title = "Confirmation",
    message,
    confirmLabel = "Confirmer",
    cancelLabel = "Annuler",
    danger = true
  }) {
    if (!open) return null;

    const btnBase = {
      padding: `${space.sm}px ${space.md + 2}px`,
      borderRadius: radius.md,
      fontSize: fontSize.sm,
      fontWeight: fontWeight.medium,
      cursor: "pointer",
      transition: controlState.transition
    };

    return /*#__PURE__*/React.createElement(Modal, {
      open: open,
      onClose: onCancel,
      title: title,
      size: "sm",
      zIndex: z.confirmDialog,
      footer: /*#__PURE__*/React.createElement(React.Fragment, null, /*#__PURE__*/React.createElement("button", {
        type: "button",
        onClick: onCancel,
        style: {
          ...btnBase,
          background: C.panel || "#FFFFFF",
          color: C.ink || "#232A2E",
          border: `1px solid ${C.line || "#DED6C4"}`
        }
      }, cancelLabel), /*#__PURE__*/React.createElement("button", {
        type: "button",
        onClick: onConfirm,
        style: {
          ...btnBase,
          background: danger ? (C.brick || "#A8503C") : (C.pine || "#2F5D50"),
          color: "#FFFFFF",
          border: "none"
        }
      }, confirmLabel))
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        fontSize: fontSize.base,
        color: C.ink || "#232A2E",
        lineHeight: lineHeight.base
      }
    }, message));
  }

  const ToastContext = safeCreateContext({
    showToast: () => {},
    hideToast: () => {}
  });

  function ToastProvider({ children }) {
    const [currentToast, setCurrentToast] = useState(null);
    const timerRef = useRef(null);

    const hideToast = useCallback(() => {
      if (timerRef.current) {
        clearTimeout(timerRef.current);
        timerRef.current = null;
      }
      setCurrentToast(null);
    }, []);

    const showToast = useCallback((messageOrOpts, options) => {
      if (timerRef.current) {
        clearTimeout(timerRef.current);
        timerRef.current = null;
      }
      const normalized = typeof messageOrOpts === "string"
        ? { message: messageOrOpts, ...(options || {}) }
        : (messageOrOpts || {});
      if (!normalized.message) return;

      setCurrentToast({
        message: normalized.message,
        type: normalized.type || "info",
        actionLabel: normalized.actionLabel || null,
        actionFn: normalized.actionFn || null
      });

      const delay = normalized.durationMs || toastTokens.visibleMs;
      timerRef.current = setTimeout(() => {
        timerRef.current = null;
        setCurrentToast(null);
      }, delay);
    }, []);

    useEffect(() => {
      return () => {
        if (timerRef.current) clearTimeout(timerRef.current);
      };
    }, []);

    const bgByType = {
      info: C.navy || "#28394A",
      success: C.pine || "#2F5D50",
      warning: C.gold || "#93802E",
      error: C.brick || "#A8503C"
    };

    return /*#__PURE__*/React.createElement(ToastContext.Provider, {
      value: { showToast, hideToast }
    }, children, currentToast && /*#__PURE__*/React.createElement("div", {
      role: "status",
      "aria-live": "polite",
      style: {
        position: "fixed",
        bottom: space.xxl,
        right: space.xxl,
        zIndex: z.toast,
        background: bgByType[currentToast.type] || bgByType.info,
        color: "#FFFFFF",
        padding: `${space.md}px ${space.lg + 2}px`,
        borderRadius: radius.md,
        boxShadow: shadow.lg,
        display: "flex",
        alignItems: "center",
        gap: space.md + 2,
        fontSize: fontSize.base,
        maxWidth: "92vw",
        animation: "fadeIn 0.2s ease-out"
      }
    }, /*#__PURE__*/React.createElement("div", null, currentToast.message), currentToast.actionLabel && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: () => {
        if (currentToast.actionFn) currentToast.actionFn();
        hideToast();
      },
      style: {
        background: "rgba(255, 255, 255, 0.2)",
        color: "#FFFFFF",
        border: "1px solid rgba(255, 255, 255, 0.35)",
        borderRadius: radius.sm,
        padding: `${space.xs}px ${space.sm + 2}px`,
        fontSize: fontSize.sm,
        fontWeight: fontWeight.strong,
        cursor: "pointer"
      }
    }, currentToast.actionLabel), /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: hideToast,
      "aria-label": "Fermer la notification",
      style: {
        background: "none",
        border: "none",
        color: C.navyTextMuted || "#9FB0BE",
        cursor: "pointer",
        fontSize: fontSize.md,
        lineHeight: 1,
        padding: space.xs
      }
    }, "✕")));
  }

  function useToast() {
    return safeUseContext(ToastContext);
  }

  function Popover({
    open = true,
    onClose,
    style,
    width = 360,
    children
  }) {
    const popRef = useRef(null);

    useEffect(() => {
      if (!open || typeof document === 'undefined') return undefined;
      function handleOutside(e) {
        if (popRef.current && !popRef.current.contains(e.target) && onClose) {
          onClose();
        }
      }
      function handleKey(e) {
        if (e.key === 'Escape' && onClose) onClose();
      }
      if (typeof document.addEventListener === 'function') {
        document.addEventListener('mousedown', handleOutside);
        document.addEventListener('keydown', handleKey);
      }
      return () => {
        if (typeof document.removeEventListener === 'function') {
          document.removeEventListener('mousedown', handleOutside);
          document.removeEventListener('keydown', handleKey);
        }
      };
    }, [open, onClose]);

    if (!open) return null;

    return /*#__PURE__*/React.createElement("div", {
      ref: popRef,
      style: {
        width: width,
        maxWidth: "92vw",
        border: `1px solid ${C.line || "#DED6C4"}`,
        borderRadius: radius.lg,
        background: C.panel || "#FFFFFF",
        display: "flex",
        flexDirection: "column",
        position: "fixed",
        boxShadow: shadow.md,
        zIndex: z.popover,
        overflow: "hidden",
        ...style
      }
    }, children);
  }

  function Banner({
    variant = "info",
    title,
    children,
    actions,
    onDismiss,
    sticky = false,
    role,
    style
  }) {
    const palette = {
      info: { bg: C.panelAlt || "#EFEAE0", fg: C.navy || "#28394A", border: C.line || "#DED6C4" },
      success: { bg: C.pineSoft || "#E3ECE8", fg: C.pine || "#2F5D50", border: C.pine || "#2F5D50" },
      warning: { bg: C.goldSoft || "#F0EAD3", fg: C.gold || "#93802E", border: C.gold || "#93802E" },
      error: { bg: C.brickSoft || "#F4E4DF", fg: C.brick || "#A8503C", border: C.brick || "#A8503C" }
    };
    const tone = palette[variant] || palette.info;
    const effectiveRole = role || (variant === "error" ? "alert" : "status");

    return /*#__PURE__*/React.createElement("div", {
      role: effectiveRole,
      style: {
        background: tone.bg,
        color: tone.fg,
        border: `1px solid ${tone.border}`,
        borderRadius: radius.md,
        padding: `${space.md}px ${space.lg}px`,
        marginBottom: space.lg,
        fontSize: fontSize.base,
        lineHeight: lineHeight.base,
        ...(sticky ? {
          position: "sticky",
          top: 0,
          zIndex: z.banner,
          boxShadow: shadow.md
        } : {}),
        ...style
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: {
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
        gap: space.md,
        flexWrap: "wrap"
      }
    }, /*#__PURE__*/React.createElement("div", {
      style: { flex: 1, minWidth: 200 }
    }, title && /*#__PURE__*/React.createElement("div", {
      style: { fontWeight: fontWeight.strong, marginBottom: children ? space.xs : 0 }
    }, title), children), (actions || onDismiss) && /*#__PURE__*/React.createElement("div", {
      style: { display: "flex", alignItems: "center", gap: space.sm, flexWrap: "wrap" }
    }, actions, onDismiss && /*#__PURE__*/React.createElement("button", {
      type: "button",
      onClick: onDismiss,
      "aria-label": "Fermer le bandeau",
      style: {
        background: "transparent",
        border: "none",
        color: tone.fg,
        cursor: "pointer",
        fontSize: fontSize.md,
        lineHeight: 1,
        padding: space.xs
      }
    }, "✕"))));
  }

  exports.Modal = Modal;
  exports.Drawer = Drawer;
  exports.ConfirmDialog = ConfirmDialog;
  exports.ToastProvider = ToastProvider;
  exports.useToast = useToast;
  exports.Popover = Popover;
  exports.Banner = Banner;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);
