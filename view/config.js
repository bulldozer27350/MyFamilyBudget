// Detection automatique du contexte plutot qu une URL absolue figee :
// - Profil "docker" (prod, mini-PC) : Spring Boot sert le front ET l API sous
//   le context-path "/myfamilybudget" (voir application-docker.yml). Des que
//   la page est chargee depuis ce prefixe, on tape en relatif dessus.
// - Profil par defaut (dev local, CI GitHub Actions) : le serveur Node
//   view/server.js sert le front en "/" et proxifie "/api/v1" vers Spring
//   Boot (voir view/server.js). On retombe alors sur ce prefixe.
// Comme c est toujours du relatif (meme origine que la page chargee), ca
// fonctionne sans changement quel que soit le reseau emprunte pour atteindre
// le serveur (wifi maison, partage de connexion telephone, Tailscale...) :
// plus besoin de choisir/decommenter une adresse a la main avant chaque usage.
window.API_BASE_URL = window.location.pathname.indexOf("/myfamilybudget") === 0
  ? "/myfamilybudget"
  : "/api/v1";

// Mode diagnostic : quand true, les appels de view/js/api.js qui echouent (backend
// injoignable ou reponse HTTP non-2xx) ne basculent plus silencieusement sur le
// service JS local (service-metier.js / localStorage). Ils remontent l'erreur dans
// la console et rejettent la Promise, pour verifier sans ambiguite que les donnees
// affichees proviennent bien de la base H2 servie par Spring Boot.
// A repasser a false une fois le diagnostic termine : sans backend actif, les
// onglets concernes (Vue d'ensemble, Tresorerie, Patrimoine, Parametres) resteront
// alors bloques sur "Chargement...".
window.DISABLE_JS_FALLBACK = false;

// Override reserve aux tests (VT-200, cf. back/doc/architecture/16-tests.md, O4) :
// un contexte Playwright pose sessionStorage["mfb.test.disableJsFallback"] = "true" AVANT le
// chargement des scripts (page.addInitScript) pour forcer DISABLE_JS_FALLBACK a true, sans
// jamais modifier la valeur ci-dessus. Sans cette cle, le comportement reste celui de la
// production (false). sessionStorage etant propre a l onglet, rien n est persiste.
try {
  if (window.sessionStorage.getItem("mfb.test.disableJsFallback") === "true") {
    window.DISABLE_JS_FALLBACK = true;
  }
} catch (e) {
  // sessionStorage inaccessible : on conserve la valeur par defaut.
}

// Mode MULTI_USER : ajoute le jeton CSRF aux écritures et renvoie vers la page de connexion
// quand la session est absente ou expirée. Sans effet en SINGLE_USER (ni cookie XSRF, ni 401).
(function () {
  if (typeof window.fetch !== "function") return;
  var nativeFetch = window.fetch.bind(window);

  window.fetch = function (input, init) {
    var url = typeof input === "string" ? input : (input && input.url) || String(input);
    var target = new URL(url, window.location.href);
    var options = init || {};
    var method = (options.method || (input && input.method) || "GET").toUpperCase();
    var sameOrigin = target.origin === window.location.origin;
    var match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);

    if (sameOrigin && match && method !== "GET" && method !== "HEAD") {
      var headers = new Headers(options.headers || (input && input.headers) || {});
      headers.set("X-XSRF-TOKEN", decodeURIComponent(match[1]));
      options = Object.assign({}, options, { headers: headers });
    }

    return nativeFetch(input, options).then(function (response) {
      if (sameOrigin && response.status === 401
          && target.pathname.indexOf("/auth/") === -1
          && !/\/login\.html$/.test(window.location.pathname)) {
        window.location.assign("login.html#connexion");
      }
      return response;
    });
  };
})();
