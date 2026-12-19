/**
 * Tokens de design & fonctions utilitaires de formatage
 */
(function (exports) {
  'use strict';

  const C = {
    paper: "#F6F3EC",
    panel: "#FFFFFF",
    panelAlt: "#EFEAE0",
    ink: "#232A2E",
    inkSoft: "#6B7278",
    line: "#DED6C4",
    pine: "#2F5D50",
    pineSoft: "#E3ECE8",
    brick: "#A8503C",
    brickSoft: "#F4E4DF",
    gold: "#93802E",
    goldSoft: "#F0EAD3",
    navy: "#28394A",
    navySoft: "#E6ECF2",
    navyDark: "#1E2B38",
    navyLight: "#46586A",
    navyTextMuted: "#9FB0BE",
    navyTextSubtle: "#7C8D9B"
  };

  const radius = { sm: 4, md: 8, lg: 12, xl: 16, pill: 999 };
  const shadow = {
    sm: "0 1px 3px rgba(0, 0, 0, 0.06)",
    md: "0 4px 12px rgba(0, 0, 0, 0.08)",
    lg: "0 8px 24px rgba(0, 0, 0, 0.12)",
    drawer: "-4px 0 24px rgba(0, 0, 0, 0.15)"
  };
  const z = {
    popover: 40,
    overlayScrim: 1000,
    confirmDialog: 1100,
    toast: 1200,
    banner: 1300,
    fullscreenMedia: 1400
  };
  const overlay = {
    scrim: "rgba(35, 42, 46, 0.55)",
    blur: "blur(3px)"
  };
  const drawerWidth = { sm: 420, md: 560, lg: 720 };
  const modalWidth = { sm: 420, md: 640, lg: 880 };
  const duration = { fast: "0.15s", base: "0.2s", slow: "0.25s" };
  const space = { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, xxl: 24 };
  const controlState = {
    hoverOverlay: "rgba(0, 0, 0, 0.05)",
    activeOverlay: "rgba(0, 0, 0, 0.1)",
    disabledOpacity: 0.5,
    transition: `background-color ${duration.fast} ease`
  };
  const toast = { visibleMs: 6000 };
  const progressBar = {
    height: 10,
    radius: radius.pill,
    track: C.panelAlt,
    transition: `width ${duration.slow} ease`
  };
  const chartCategorical = [
    "#2F5D50",
    "#A8503C",
    "#93802E",
    "#28394A",
    "#D9534F",
    "#D35400",
    "#8E44AD",
    "#6B3FA0",
    "#17A2B8",
    "#4A7C59"
  ];
  const fontFamily = {
    sans: "'Source Sans Pro', 'Helvetica Neue', Arial, sans-serif",
    serif: "'Newsreader', Georgia, serif",
    mono: "'IBM Plex Mono', monospace"
  };
  const fontSize = {
    xs: 11,
    sm: 12.5,
    base: 13,
    md: 16,
    lg: 20,
    xl: 24
  };
  const fontWeight = { regular: 400, medium: 600, strong: 700 };
  const lineHeight = { tight: 1.3, base: 1.45, loose: 1.6 };
  const fmt0 = new Intl.NumberFormat("fr-FR", {
    style: "currency",
    currency: "EUR",
    maximumFractionDigits: 0
  });
  const eur = v => fmt0.format(Number(v) || 0);
  const fmt2 = new Intl.NumberFormat("fr-FR", {
    style: "currency",
    currency: "EUR",
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
  // Montant exact (2 décimales) — réservé aux transactions individuelles (relevés bancaires)
  const eurExact = v => fmt2.format(Number(v) || 0);
  const uid = () => Math.random().toString(36).slice(2, 10);
  const yearOf = iso => iso ? new Date(iso).getFullYear() : null;

  // Exposition globale & modulaire
  exports.C = C;
  exports.radius = radius;
  exports.shadow = shadow;
  exports.z = z;
  exports.overlay = overlay;
  exports.drawerWidth = drawerWidth;
  exports.modalWidth = modalWidth;
  exports.duration = duration;
  exports.space = space;
  exports.controlState = controlState;
  exports.toast = toast;
  exports.progressBar = progressBar;
  exports.chartCategorical = chartCategorical;
  exports.fontFamily = fontFamily;
  exports.fontSize = fontSize;
  exports.fontWeight = fontWeight;
  exports.lineHeight = lineHeight;
  exports.fmt0 = fmt0;
  exports.eur = eur;
  exports.fmt2 = fmt2;
  exports.eurExact = eurExact;
  exports.uid = uid;
  exports.yearOf = yearOf;
})(typeof window !== 'undefined' ? window.BudgetApp = window.BudgetApp || {} : module.exports);