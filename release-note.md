## [0.3.0] - 2026-12-13

### Type de release
Nouvelle fonctionnalité majeure

### Résumé
Cette version intègre la connexion bancaire automatique via Enable Banking directement dans
les Paramètres de MyFamilyBudget (parcours guidé, test de connexion, réinitialisation et
synchronisation configurable), à la place de l'outil de test séparé utilisé jusqu'ici. Elle
corrige aussi un bug qui empêchait l'import automatique de certaines charges certaines (comme
une mensualité de prêt) dans les opérations en cours.

### Ce qui change pour vous
- Connexion bancaire automatique (Enable Banking) : un nouvel onglet « Connexion bancaire »
  dans les Paramètres propose un parcours guidé en 3 étapes (connexion à votre Control Panel
  Enable Banking, création de votre application personnelle, consentement auprès de votre
  banque), avec détails de sécurité, test de connexion et réinitialisation en un clic.
- Après le passage par votre banque, vous revenez automatiquement sur l'onglet Paramètres ;
  une page de confirmation s'affiche brièvement avant la redirection.
- Un nouveau tutoriel vidéo dédié explique pas à pas la mise en place de la connexion bancaire.
- Mensualités de prêt et autres charges certaines sans mois d'échéance fixés apparaissent
  désormais correctement proposées à l'import des opérations en cours (elles étaient à tort
  ignorées).
- Correctif d'affichage : l'onglet Connexion bancaire ne s'affiche plus mélangé avec les
  notifications.

### Important à savoir avant d'activer la connexion bancaire
La connexion bancaire automatique nécessite de créer votre propre compte développeur Enable
Banking (gratuit pour un usage personnel) ; MyFamilyBudget ne mutualise aucun compte. Une fois
votre application créée depuis l'écran guidé, une unique action manuelle sur le site d'Enable
Banking (bouton « Link accounts ») reste nécessaire pour l'activer avant de pouvoir lier votre
banque — cette étape ne peut pas être automatisée, elle est imposée par Enable Banking.

### Compatibilité
Aucune action de votre part sur vos données existantes : tout reste compatible. La connexion
bancaire automatique est optionnelle ; si vous ne la configurez pas, rien ne change pour vous.

---

## [0.2.0] - <date>

### Type de release
Nouvelles fonctionnalités

### Résumé
Cette version ajoute la gestion des charges qui ne tombent pas tous les mois (assurances,
impôts...), avec une mise de côté automatiquement suivie, et un nouveau bouton pour
préremplir les opérations en cours chaque mois. L'application prévient aussi avant
l'échéance d'une charge et quand une mise à jour est disponible. L'import des relevés
bancaires est plus fiable (recherche, tri et filtres corrigés).

### Ce qui change pour vous
- Dépenses périodiques et mise de côté : indiquez qu'une charge ne tombe pas tous les mois
  et suivez combien a déjà été mis de côté (nouvel onglet « Provisions » dans Analyse).
- Importer les prévisions : un bouton préremplit le mois en cours à partir des charges
  connues, avec aperçu et sélection ; les lignes importées sont repérables, et vous êtes
  averti si la charge d'origine a changé ou disparu depuis.
- Alerte avant échéance : notification avant qu'une charge périodique arrive à échéance.
- Mise à jour de l'application : elle vous prévient quand une nouvelle version est
  disponible, avec sauvegarde automatique avant de mettre à jour.
- Import bancaire plus fiable : recherche, tri et filtres (date, montant, catégorie)
  fonctionnent désormais correctement sur toutes les pages, pas seulement la première.
- Rapprochement bancaire plus fiable, cases à cocher plus réactives, diverses corrections
  de confort.

### Compatibilité
Aucune action de votre part : vos données existantes restent compatibles.