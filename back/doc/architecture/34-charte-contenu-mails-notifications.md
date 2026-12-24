# 34 — Charte du contenu des mails de notification

Statut : 🟢 validé (règle tranchée le 19 décembre 2026, prête à passer en patch d'implémentation)

Portée : tout mail envoyé par l'application à un utilisateur à l'occasion d'une alerte ou d'une
notification, quel que soit le silo d'origine (Trésorerie, Objectifs, Crédit, Patrimoine,
Fiscalité, Retraite, Analyse, Banque/Pointage...) et quel que soit le canal technique utilisé
pour l'envoi. Ce document ne couvre pas l'interface web de l'application (affichage des alertes
dans l'écran Notifications), où le détail chiffré et nommé reste affiché normalement : la
restriction porte uniquement sur ce qui **sort** de l'application par mail.

## 1. Pourquoi ce document

Le canal mail fait sortir de l'application une information qui échappe ensuite entièrement à son
contrôle : une fois envoyé, le contenu du mail est stocké chez le fournisseur de messagerie du
destinataire (décision du 19 décembre 2026 : ce point reste hors périmètre de l'application — la
boîte mail du destinataire est « son » problème, pas celui de l'application). La seule maîtrise
possible porte donc sur **ce qui est écrit dans le mail avant son envoi**.

Ce document fixe une règle unique, valable pour toute alerte existante et pour toute alerte à
venir, afin qu'ajouter une nouvelle notification ne puisse pas, par oubli, faire sortir une donnée
chiffrée ou nommée par mail.

## 2. Règle cardinale (immuable)

**Un mail de notification ne contient jamais de valeur chiffrée ni de donnée nommée propre à
l'utilisateur.** Il ne peut mentionner que le **type d'alerte**, exprimé de façon générique.

Sont donc strictement interdits dans le corps et l'objet d'un mail de notification :

- tout montant, solde, seuil, taux ou pourcentage (y compris le seuil configuré qui a déclenché
  l'alerte) ;
- tout nom ou identifiant de compte (bancaire, de placement, de catégorie) ;
- tout nom d'objectif (`SavingsGoal.label`) ou valeur cible d'objectif ;
- tout nom de prêt, de bien immobilier, ou toute autre entité nommée par l'utilisateur ;
- le nom, prénom ou identifiant de l'utilisateur ou d'un membre du foyer ;
- le nom d'un établissement bancaire ou tout identifiant technique (IBAN, numéro de compte,
  identifiant interne) ;
- plus généralement, toute information qui permettrait à un tiers lisant le mail de reconstituer
  la situation financière précise visée par l'alerte, au-delà de son type générique.

## 3. Ce qui est autorisé

- Le **type d'alerte**, dans une formulation générique et stable (catalogue fermé de libellés,
  voir §4) — par exemple « un de vos comptes est en dessous du seuil critique configuré », ou
  « un objectif configuré est désormais atteignable », sans jamais préciser lequel ni sa valeur.
- Les éléments de décoration et de ton : logo de l'application, mise en forme soignée, formule de
  politesse, message de remerciement ou de mise en avant de l'application (contenu générique,
  identique pour tous les utilisateurs et toutes les occurrences d'un même type d'alerte — jamais
  personnalisé à partir d'une donnée de l'utilisateur).
- Un appel à l'action générique invitant à se connecter à l'application pour consulter le détail
  (sans lien profond vers la ressource concernée si ce lien révèle un identifiant dans l'URL).

## 4. Exemples de référence

Ces deux formulations, validées le 19 décembre 2026, servent de gabarit à toute nouvelle alerte :

> L'application MyFamilyBudget vous informe qu'un de vos comptes est en dessous du seuil critique
> configuré. Merci de votre confiance.

> L'application MyFamilyBudget vous informe qu'un objectif configuré est désormais atteignable.

Dans les deux cas : aucun montant, aucun seuil, aucun solde, aucun nom de compte ni d'objectif.
Toute nouvelle alerte doit produire un libellé du même type — une phrase fixe décrivant la
catégorie d'alerte, sans variable métier interpolée.

## 5. Portée organisationnelle

Cette règle s'applique **par construction**, et pas seulement par relecture, à toute notification
actuelle (seuil de débit, plancher de solde, objectif atteignable — cf.
[09-domaine-objectifs-notifications.md](09-domaine-objectifs-notifications.md)) et à toute
notification future, quel que soit le silo qui la déclenche. Toute nouvelle alerte ajoutée au
catalogue doit être revue au regard de cette charte **avant** toute implémentation de son envoi
par mail — pas après coup.

## 6. Dette identifiée — pas encore verrouillé par la CI

À la date de rédaction, aucune vérification automatisée n'empêche un futur patch d'introduire un
mail qui violerait cette charte (ex. un développeur pressé qui interpole le solde dans le corps du
mail par commodité de débogage). Cette charte ne devient une garantie qu'au moment où un patch
d'implémentation :

- fait porter le type d'alerte par une énumération fermée, sans paramètre métier transmis au
  gabarit de mail (le gabarit ne reçoit **que** la valeur de l'énumération, jamais le contexte de
  calcul qui a déclenché l'alerte) ;
- et/ou ajoute un test dédié qui verrouille le contenu produit par chaque gabarit de mail.

Ce point est à transformer en décision active (DA-17, voir
[23-registre-decisions-actives.md](23-registre-decisions-actives.md)) et en entrée de backlog au
moment où le patch d'envoi de mail sera engagé.

## 7. Historique des révisions

- 19 décembre 2026 : première version, règle tranchée en conversation (aucune donnée chiffrée ni
  nommée dans un mail de notification ; seul le type d'alerte, de façon générique, peut y figurer).
