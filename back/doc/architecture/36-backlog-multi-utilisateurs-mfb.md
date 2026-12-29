# 36 --- Backlog fonctionnel et technique : gestion multi-utilisateurs de MyFamilyBudget

**Version :** 4 --- mise à jour du 29 décembre 2026\
**Statut :** cadrage fonctionnel consolidé, prêt à être découpé en
tickets d'implémentation.

**Historique des décisions (v3)** : les notes de cadrage ajoutées dans
cette version tracent des choix assumés en connaissance de cause lors
de la revue du 29 décembre 2026 (session unique par Workspace,
association `user_workspace` non scindée, délai de grâce de 7 jours,
absence de transfert de compte entre Workspaces). Elles sont marquées
« assumé » plutôt que « résolu » : elles restent ouvertes à révision si
l'usage réel le justifie.

**Décisions d'architecture (v4)** : emplacement de l'identité, du service
d'envoi SMTP et statut des données de marché (section 2, points 12 à 14).
Le découpage en Epics figure dans
[37-decoupage-epics-multi-utilisateurs.md](37-decoupage-epics-multi-utilisateurs.md).

## 1. Objectif et périmètre

Ce backlog définit les exigences pour permettre à MyFamilyBudget (MFB)
de fonctionner en mode mono-utilisateur ou multi-utilisateurs, avec une
sélection du mode de déploiement indépendante de la base de données.

Il couvre : - les modes de déploiement et leur configuration ; - les
comptes, Workspaces, invitations et sessions ; - l'authentification, la
validation des adresses e-mail et la sécurité ; - l'envoi des e-mails
via un serveur SMTP configurable par environnement ; - l'isolation des
données ; - l'import/export entre déploiements ; - les tests et
exigences opérationnelles.

Le présent document décrit les résultats attendus et les critères
d'acceptation. Il ne prescrit pas prématurément toutes les décisions
d'implémentation.

## 2. Principes d'architecture et décisions structurantes

1.  Le mode mono-utilisateur ou multi-utilisateurs est un **paramètre de
    déploiement**, défini en dehors de la base de données.
2.  Le mode est chargé au démarrage depuis la configuration de
    l'application (variables d'environnement et/ou fichier de
    configuration). Il n'est pas modifiable depuis l'interface
    utilisateur.
3.  Le choix du mode ne doit pas être déduit du moteur de base de
    données : PostgreSQL peut être utilisé en mode mono-utilisateur
    comme en mode multi-utilisateurs.
4.  Le mode de déploiement et la configuration SMTP sont propres à
    chaque environnement. Une préproduction et une production peuvent
    utiliser des fournisseurs SMTP différents sans modifier le modèle de
    données.
5.  Le mode multi-utilisateurs ne doit pas être conditionné à
    l'existence d'un serveur de messagerie auto-hébergé : tout serveur
    SMTP compatible et autorisé peut être configuré.
6.  La validation de l'adresse e-mail demeure obligatoire en mode
    multi-utilisateurs. L'absence de serveur SMTP configuré doit être
    traitée comme une erreur de configuration, pas comme une validation
    implicite.
7.  Le modèle métier et les règles de persistance doivent rester aussi
    communs que possible entre les modes.
8.  En mode mono-utilisateur, un Workspace unique est implicite. En mode
    multi-utilisateurs, le Workspace est un périmètre explicite
    d'appartenance et d'isolation.
9.  L'architecture actuelle utilise une base PostgreSQL commune,
    JPA/Hibernate, Spring Data, Liquibase et un gestionnaire de
    transactions partagé. La séparation logique des domaines est
    prioritaire sur une séparation physique des bases.
10. Aucune migration automatique de mode mono-utilisateur vers
    multi-utilisateurs n'est prévue. Le transfert s'effectue par export
    JSON puis import dans le déploiement cible.
11. *(ajout du 29/12/2026)* La cible de déploiement est un hébergement
    accessible depuis Internet, dans une logique proche d'un SaaS. Le
    niveau d'exigence retenu pour l'isolation et la sécurité (RLS,
    tests PostgreSQL réels via Testcontainers, gestion de session,
    etc.) est proportionné à ce contexte d'exposition publique et n'est
    pas considéré comme du sur-dimensionnement par rapport à l'usage
    familial visé.
12. *(décision du 29/12/2026)* L'identité, les comptes et les Workspaces
    sont portés par un nouveau dépôt satellite
    `myfamilybudget-domain-identity` (modules `identity-api` /
    `identity-core`).
13. *(décision du 29/12/2026)* L'envoi SMTP est une capacité technique
    transverse de `MyFamilyBudget` (ex. `back/infra-mail`), et non une
    extension du domaine `notifications`. Aucun silo ne dépend d'un autre
    silo pour envoyer un e-mail (principe D1).
14. *(décision du 29/12/2026)* Les données de
    `myfamilybudget-domain-market` (cours de marché) sont des données de
    référence partagées : pas de `workspace_id`.

## 3. Modes de déploiement

### DEP-001 --- Sélection externe du mode

L'application doit proposer une configuration de déploiement, par
exemple :

``` yaml
mfb:
  deployment:
    mode: MULTI_USER # SINGLE_USER | MULTI_USER
```

La valeur effective doit pouvoir être fournie par variable
d'environnement dans un conteneur Docker, par exemple
`MFB_DEPLOYMENT_MODE`.

**Critères d'acceptation** - Le mode est déterminé avant
l'initialisation des composants applicatifs concernés. - Le mode n'est
pas stocké dans PostgreSQL et ne dépend d'aucune donnée de la base. -
Une valeur absente ou inconnue provoque un comportement explicite et
documenté ; aucun basculement silencieux vers un mode moins sécurisé. -
Le mode effectif est consultable dans les informations de diagnostic non
sensibles. - Les secrets et paramètres propres à l'environnement ne sont
pas inscrits dans l'image Docker.

### DEP-002 --- Mode SINGLE_USER

-   Une instance est destinée à un seul utilisateur/propriétaire.
-   Aucun parcours de création de compte, invitation, validation
    d'e-mail ou gestion de session multi-utilisateur n'est requis.
-   Le Workspace unique est implicite ou initialisé automatiquement.
-   L'application peut utiliser H2 ou PostgreSQL selon les besoins du
    déploiement.
-   Les règles de domaine et le schéma doivent rester compatibles autant
    que possible avec le mode MULTI_USER.

**Critères d'acceptation** - L'interface ne présente pas les fonctions
de gestion des comptes et invitations. - Les données du propriétaire
sont accessibles sans parcours de connexion multi-utilisateur. - Le
Workspace implicite est déterministe et ne peut pas être confondu avec
celui d'un autre déploiement.

### DEP-003 --- Mode MULTI_USER

-   Les comptes, authentifications, Workspaces, associations et
    invitations sont activés.
-   Chaque utilisateur appartient à un seul Workspace à un instant
    donné.
-   Plusieurs utilisateurs peuvent appartenir au même Workspace.
-   Tous les membres d'un Workspace disposent des mêmes pouvoirs
    fonctionnels en version initiale ; aucun système de rôles n'est
    prévu.
-   Le mode peut être utilisé même si l'instance n'a qu'un seul
    utilisateur réel (ex. préproduction personnelle).

**Critères d'acceptation** - Les parcours multi-utilisateurs sont actifs
quel que soit le nombre de membres. - Le mode n'impose pas qu'il y ait
effectivement plusieurs utilisateurs. - Les règles d'isolation sont
appliquées même lorsqu'un seul compte existe.

### DEP-004 --- Compatibilité base de données / mode

-   Le choix SINGLE_USER/MULTI_USER est indépendant du choix
    H2/PostgreSQL.
-   PostgreSQL est la base de référence pour valider les migrations et
    les mécanismes de sécurité avancés.
-   H2 peut être utilisé pour des tests rapides, mais ne remplace pas
    les tests PostgreSQL, notamment pour RLS.

**Critères d'acceptation** - Un déploiement PostgreSQL en SINGLE_USER
est supporté. - Un déploiement PostgreSQL en MULTI_USER est supporté. -
Les limitations éventuelles d'un couple mode/base sont documentées et
testées.

## 4. Configuration d'environnement et Docker

### CFG-001 --- Configuration externalisée

Les paramètres d'environnement doivent être injectables par variables
d'environnement, fichier de configuration monté ou mécanisme de secrets
de la plateforme.

**Critères d'acceptation** - Les images Docker sont génériques et ne
contiennent aucun secret. - Deux déploiements issus de la même image
peuvent utiliser des modes, bases, SMTP et secrets différents. - Les
valeurs par défaut ne compromettent pas la sécurité. - La documentation
fournit un exemple de fichier `.env` sans secret réel.

### CFG-002 --- Séparation configuration / secrets

-   Les paramètres non sensibles (mode, hôte SMTP, port, protocole,
    identifiant expéditeur) peuvent être configurés par environnement.
-   Les mots de passe SMTP, mots de passe d'application, clés et autres
    secrets sont injectés depuis l'environnement ou un gestionnaire de
    secrets.
-   Le fichier `.env` est un mécanisme de commodité pour les
    déploiements contrôlés, pas un coffre-fort.

**Critères d'acceptation** - `.env` est exclu du dépôt Git (ex.
`.gitignore`). - Un `.env.example` documente les noms de variables et
valeurs fictives, sans identifiant ni secret utilisable. - Les
permissions du fichier contenant les secrets sont restreintes sur
l'hôte. - Les secrets ne sont jamais journalisés, affichés dans les
diagnostics, exposés par une API ou inclus dans une image. - La rotation
d'un secret SMTP est possible sans reconstruire l'image Docker
(redémarrage/rechargement selon le mécanisme retenu).

## 5. Service d'envoi d'e-mails (SMTP)

### MAIL-001 --- Fournisseur SMTP configurable par déploiement

L'application doit pouvoir envoyer des e-mails via un serveur SMTP
configuré indépendamment pour chaque environnement.

Exemples de fournisseurs possibles : - Gmail / Google Workspace en
préproduction ; - serveur Zimbra fourni par l'hébergeur du site en
production ; - tout autre fournisseur SMTP compatible.

Le choix du fournisseur n'est pas codé en dur dans l'application.

**Critères d'acceptation** - Le fournisseur SMTP est déterminé par la
configuration du déploiement, pas par la base de données. - La
préproduction et la production peuvent utiliser des hôtes, ports,
comptes et secrets différents. - Le changement de fournisseur ne
nécessite ni migration de base ni modification du code métier. - Le
service prend en charge les paramètres usuels : hôte, port,
authentification, TLS/STARTTLS selon le fournisseur, identifiant, secret
et adresse expéditeur. - Les erreurs SMTP sont gérées et journalisées
sans divulguer les secrets.

**Note d'architecture (29/12/2026)** - Chaque silo ayant besoin d'envoyer
un e-mail exprime ce besoin par un port de son module `*-api` (ou par un
résultat traité par `back/application`). `MyFamilyBudget` fournit
l'adaptateur SMTP. Les silos ne dépendent ni les uns des autres, ni du
dépôt hôte.

### MAIL-002 --- Variables de configuration SMTP

Noms indicatifs à adapter à la convention de configuration Spring/MFB :

``` dotenv
MFB_MAIL_ENABLED=true
MFB_MAIL_HOST=smtp.example.net
MFB_MAIL_PORT=587
MFB_MAIL_USERNAME=compte-smtp
MFB_MAIL_PASSWORD=secret-a-injecter
MFB_MAIL_AUTH=true
MFB_MAIL_STARTTLS=true
MFB_MAIL_SSL=false
MFB_MAIL_FROM=no-reply@example.net
MFB_MAIL_FROM_NAME=MyFamilyBudget
```

**Critères d'acceptation** - Les propriétés sont validées au démarrage
lorsque l'envoi d'e-mails est requis. - Les combinaisons incohérentes
(ex. TLS implicite et STARTTLS simultanés si non supportés) sont
refusées ou explicitement normalisées. - Les identifiants sont propres à
l'environnement. - La documentation précise que Gmail nécessite
généralement un mot de passe d'application lorsque le compte et les
politiques Google le permettent ; le mot de passe habituel du compte ne
doit pas être utilisé. - La documentation mentionne les limites d'envoi
et politiques anti-abus du fournisseur Gmail.

### MAIL-003 --- Comportement si SMTP absent ou indisponible

En MULTI_USER, les parcours nécessitant un e-mail ne doivent pas être
considérés comme terminés si l'e-mail n'a pas pu être envoyé.

**Critères d'acceptation** - En MULTI_USER, si l'envoi d'e-mails est
activé comme exigence obligatoire mais que la configuration est
absente/invalide, l'application échoue au démarrage ou désactive
explicitement les fonctions concernées avec un état opérationnel visible
; aucun compte n'est marqué vérifié par défaut. - Une panne temporaire
SMTP produit une erreur contrôlée et permet une nouvelle tentative. -
Les opérations métier ne laissent pas une invitation ou un compte dans
un état incohérent. - Les messages d'erreur côté utilisateur ne révèlent
pas les détails techniques ou secrets. - Les tentatives d'envoi peuvent
être suivies par des journaux techniques et/ou un état de livraison,
sans journaliser le contenu sensible inutilement.

### MAIL-004 --- Tests de connexion SMTP

**Critères d'acceptation** - Un test d'intégration vérifie l'envoi via
un serveur SMTP de test. - Un diagnostic de configuration peut vérifier
la connectivité sans exposer le secret. - Les tests automatisés ne
dépendent pas d'un compte Gmail ou Zimbra réel. - Un test manuel de
recette documente la validation sur les fournisseurs retenus.

### MAIL-005 --- File d'envoi et résilience

L'envoi d'e-mails ne doit pas fragiliser les transactions métier.

**Critères d'acceptation** - Les demandes d'envoi importantes
(validation, invitation, suppression, rappels) sont traitées de façon
résiliente. - Une panne temporaire ne provoque pas de perte silencieuse
d'un e-mail à envoyer. - Le mécanisme retenu évite de maintenir une
transaction métier ouverte pendant un échange réseau SMTP. - Les
tentatives, délais et erreurs sont observables. - Le mécanisme de
reprise évite les envois multiples indésirables ; les liens et
opérations associées restent à usage unique.

## 6. Identité, comptes et Workspaces

### ID-001 --- Modèle utilisateur

Un utilisateur représente l'identité d'une personne et possède notamment
: - un identifiant ; - une adresse e-mail unique ; - un état de
validation de l'adresse ; - les éléments d'authentification nécessaires
; - les dates de création et de dernière authentification réussie.

**Critères d'acceptation** - Une adresse e-mail ne peut être associée
qu'à un seul compte. - L'adresse doit être validée avant activation
complète du compte. - Les changements d'adresse nécessitent une
validation de la nouvelle adresse. - Les mots de passe sont stockés sous
forme de hash adapté, jamais en clair.

### ID-002 --- Modèle Workspace

Un Workspace représente le périmètre de données partagées entre ses
membres.

**Critères d'acceptation** - Un Workspace possède un identifiant
stable. - Un utilisateur appartient à un seul Workspace à la fois. - Un
Workspace multi-utilisateurs possède au moins un membre actif. - Les
données privées sont rattachées au Workspace. - Aucun rôle n'est
introduit dans la version initiale.

### ID-003 --- Association utilisateur / Workspace / session

Une association `user_workspace` peut porter l'appartenance et la
session active associée.

Champs indicatifs : - `id`, `user_id`, `workspace_id`, `session_id`
nullable ; - `enabled`, `created_at`, `updated_at`.

**Critères d'acceptation** - Unicité de l'association
`(user_id, workspace_id)`. - Une seule session active est autorisée par
Workspace. - La contrainte d'unicité partielle porte sur `workspace_id`
lorsque `session_id IS NOT NULL`. - La cohérence entre session et
utilisateur associé est garantie par contrainte adaptée ou validation
transactionnelle. - Les responsabilités combinées de cette association
sont documentées.

**Note de cadrage (assumé, 29/12/2026)** - Le regroupement de
l'appartenance (`user_workspace`) et de la session active dans une même
association est conservé pour la V1, plutôt que de scinder en deux
tables, en l'absence de besoin avéré justifiant ce découpage aujourd'hui
(le coût de scinder maintenant n'est pas jugé significativement
inférieur à celui de scinder plus tard). - Ce choix sera reconsidéré si
la combinaison des responsabilités (appartenance + session) complique
sensiblement une évolution future (ex. sessions multiples, changement du
modèle de session exclusive de SESS-001).

### ID-004 --- Inscription libre

**Critères d'acceptation** - L'inscription est libre en MULTI_USER. - Un
Workspace est créé automatiquement pour le nouvel utilisateur lors du
parcours initial, selon une transaction cohérente. - L'utilisateur ne
peut accéder aux fonctionnalités protégées avant validation de son
adresse e-mail. - Les erreurs de création partielle ne laissent pas de
compte ou Workspace orphelin.

### ID-005 --- Un compte, un Workspace

**Critères d'acceptation** - Un compte ne peut pas rejoindre un deuxième
Workspace. - Une adresse e-mail déjà connue ne peut pas être invitée
dans un autre Workspace. - Pour rejoindre un autre Workspace,
l'utilisateur doit d'abord quitter le Workspace courant, ce qui entraîne
la suppression de son compte selon la règle retenue ; il pourra ensuite
se réinscrire et accepter une nouvelle invitation. - Cette règle est
appliquée côté serveur, pas seulement dans l'interface.

## 7. Authentification et sécurité

### AUTH-001 --- Connexion et mots de passe

**Critères d'acceptation** - Authentification par adresse e-mail et mot
de passe. - Politique de mot de passe robuste et vérification contre les
attaques courantes. - Protection contre les tentatives répétées
(limitation de débit, temporisation ou verrouillage contrôlé). -
Messages d'erreur qui ne permettent pas d'énumérer les comptes. -
Réinitialisation de mot de passe via lien à usage unique et durée
limitée envoyé par e-mail.

### AUTH-002 --- Validation d'adresse e-mail

**Critères d'acceptation** - Un lien de validation unique et limité dans
le temps est envoyé à l'adresse déclarée. - Le compte ne devient actif
qu'après validation réussie. - Le jeton est aléatoire, à usage unique,
stocké sous forme non réversible/hashée si applicable, et expire. - Une
nouvelle demande de validation invalide ou rend inopérants les anciens
jetons selon la règle retenue. - Une adresse non validée ne peut pas
être remplacée par une autre personne pour activer le compte. - Le
compte ne peut pas être créé via une invitation destinée à une autre
adresse.

### AUTH-003 --- Gestion des sessions

Une session indépendante porte notamment : - identifiant ; - utilisateur
; - hash du jeton opaque ; - date de création ; - dernière activité ; -
expiration ; - révocation.

**Critères d'acceptation** - Le jeton de session est cryptographiquement
aléatoire et stocké sous forme hashée. - Cookie sécurisé : HttpOnly,
Secure en HTTPS, SameSite adapté ; protection CSRF selon le mode
d'authentification. - Expiration après inactivité et expiration
absolue. - Déconnexion et révocation effectives. - Changement de mot de
passe et changement d'adresse e-mail révoquent les sessions selon la
politique de sécurité. - Les sessions ne sont jamais partagées entre
utilisateurs.

### AUTH-004 --- Authentification multifacteur (MFA)

La MFA est proposée mais facultative dans la première version.

**Critères d'acceptation** - Une méthode MFA standard et documentée est
sélectionnée (par exemple TOTP via application d'authentification). -
L'activation nécessite une étape de vérification. - Des codes de
récupération à usage unique sont proposés et stockés de manière
sécurisée. - La désactivation et la récupération sont protégées contre
la prise de contrôle du compte. - L'utilisateur peut utiliser MFB sans
MFA. - La complexité opérationnelle et les parcours de récupération sont
évalués avant implémentation.

### AUTH-005 --- Révocation globale et audit

**Critères d'acceptation** - L'utilisateur peut révoquer ses autres
sessions. - Les événements de sécurité importants sont journalisés :
connexion, échec répété, révocation, changement de mot de passe/e-mail,
activation MFA. - Les journaux ne contiennent ni mot de passe, ni jeton,
ni secret SMTP.

## 8. Sessions exclusives par Workspace

### SESS-001 --- Une session active par Workspace

**Critères d'acceptation** - Un seul utilisateur peut détenir la session
active du Workspace à un instant donné. - Les autres membres peuvent
être connectés à leur compte mais ne peuvent pas prendre le contrôle du
Workspace simultanément. - Une nouvelle prise de session propose de
clôturer l'ancienne session. - Le remplacement nécessite une
confirmation explicite. - L'ancien utilisateur est déconnecté et, si
possible, informé. - L'expiration ou la révocation libère le Workspace.

**Note de cadrage (assumé, 29/12/2026)** - L'usage simultané depuis
plusieurs terminaux est jugé rare dans le contexte d'un budget familial.
La contrainte de session unique est assumée pour la V1 : elle simplifie
la gestion de la concurrence et de l'état applicatif, au prix de ne pas
permettre une consultation/saisie strictement simultanée par deux
membres. - Ce choix pourra être rouvert ultérieurement si un besoin
d'accès simultané émerge réellement à l'usage.

### SESS-002 --- Cohérence concurrente

**Critères d'acceptation** - L'exclusivité de session ne remplace pas
les mécanismes de concurrence sur les données. - Les entités sensibles
conservent un verrouillage optimiste (`@Version`) ou un mécanisme
équivalent. - Les conflits de mise à jour sont traités explicitement.

## 9. Invitations

### INV-001 --- Création d'invitation

**Critères d'acceptation** - Tout membre peut inviter une adresse
e-mail. - L'adresse invitée ne doit correspondre à aucun compte MFB
existant. - Si l'adresse est déjà connue, l'invitation est refusée et
aucun e-mail n'est envoyé. - L'invitation est liée à l'adresse exacte
destinataire. - Le lien est unique et expire après 7 jours. - Le jeton
est à usage unique et ne peut pas être réutilisé après acceptation,
expiration ou révocation. - **Le nombre d'invitations envoyées par un
même Workspace est limité (ex. 2 par jour) afin de prévenir les abus et
la sollicitation excessive du service SMTP** *(décision du
29/12/2026 ; valeur indicative à confirmer en implémentation)*. - Le
dépassement de cette limite produit un message explicite, sans
divulguer de détail technique.

### INV-002 --- Acceptation et création de compte

**Critères d'acceptation** - Si l'invité ne possède pas de compte, il
peut créer son compte uniquement avec l'adresse e-mail visée par
l'invitation. - La validation de l'adresse constitue la preuve de
contrôle de cette boîte mail. - Si l'adresse saisie ne correspond pas à
l'adresse invitée, la création du compte via cette invitation est
refusée. - L'acceptation rattache le nouvel utilisateur au Workspace de
l'invitation. - Si l'invitation est expirée, révoquée ou déjà utilisée,
l'acceptation est refusée avec un message explicite.

### INV-003 --- Suivi et révocation

**Critères d'acceptation** - Les membres peuvent consulter les
invitations en cours et leur état. - Les états au minimum : en attente,
acceptée, expirée, révoquée. - Une invitation en attente peut être
révoquée par un membre. - La révocation rend immédiatement le lien
inutilisable. - Les événements de création, révocation et acceptation
sont traçables.

## 10. Suppression, départ et cycle de vie

### DEL-001 --- Suppression d'un Workspace

**Critères d'acceptation** - Tout membre peut demander la suppression du
Workspace. - La suppression n'est pas immédiate : une période de grâce
de 7 jours démarre. - Tous les autres membres reçoivent un e-mail les
informant de la demande et du délai dont ils disposent pour
récupérer/annuler la suppression. - Tout membre peut annuler la demande
pendant la période de grâce. - Les membres sont informés de
l'annulation. - À l'issue du délai, la suppression définitive intervient
si elle n'a pas été annulée. - L'interface indique clairement l'état et
la date prévue de suppression. - Les actions sont journalisées.

**Note de cadrage (assumé, 29/12/2026)** - Le délai de grâce de 7 jours,
annulable par tout membre, est jugé suffisant comme garde-fou de V1 pour
permettre la récupération des données même en cas de demande malveillante
au sein d'un Workspace partagé. - Un renforcement (ex. quorum de
confirmation entre membres avant déclenchement effectif) pourra être
évalué ultérieurement si des retours d'usage montrent que ce garde-fou
est insuffisant.

### DEL-002 --- Suppression d'un compte

**Critères d'acceptation** - Un utilisateur peut demander la suppression
de son compte. - Si le Workspace ne comporte que cet utilisateur, le
Workspace est placé en suppression selon le délai de grâce défini. - Si
d'autres membres restent, le compte et l'association du demandeur sont
supprimés ; le Workspace et les données partagées restent accessibles
aux autres membres. - Un compte supprimé pourra être recréé
ultérieurement avec la même adresse si elle est de nouveau disponible. -
Les obligations légales et la politique de conservation/suppression des
données doivent être spécifiées.

### DEL-003 --- Départ d'un Workspace partagé

**Critères d'acceptation** - Quitter un Workspace entraîne la
suppression du compte utilisateur. - Il n'existe pas d'état utilisateur
sans Workspace. - L'utilisateur pourra se réinscrire ultérieurement et
rejoindre un Workspace via une nouvelle invitation, sous réserve que son
adresse ne soit plus rattachée à un compte existant. - Les données du
Workspace restent disponibles pour les membres restants.

**Note de cadrage (assumé, 29/12/2026)** - Aucun mécanisme de transfert
de compte (préférences, configuration MFA, historique de connexion)
entre Workspaces n'est prévu en V1 : quitter un Workspace signifie
repartir d'un compte neuf. - Ce choix est assumé ; l'utilisateur
souhaitant conserver une trace de ses données avant de quitter un
Workspace peut réaliser un export (cf. MIG-001) de son côté.

### DEL-004 --- Suppression et récupération

**Critères d'acceptation** - Les demandes de suppression sont
réversibles pendant la période de grâce. - L'annulation est accessible à
tout membre du Workspace. - Une fois la suppression définitive
effectuée, la récupération n'est possible que depuis une sauvegarde ou
un export disponible, selon la politique de conservation. - Les
notifications et confirmations évitent toute ambiguïté entre
désactivation, demande de suppression et suppression définitive.

## 11. Inactivité et adresse e-mail

### LIFE-001 --- Rappels d'inactivité

**Critères d'acceptation** - L'inactivité est calculée depuis la
dernière authentification réussie. - Premier rappel après 4 mois sans
authentification. - Deuxième rappel 4 mois après le premier (soit
environ 8 mois après la dernière authentification, si aucune
reconnexion). - Puis rappel annuel. - Les messages proposent de se
reconnecter ou de demander la suppression du compte. - Une reconnexion
réinitialise le cycle de rappels. - Les envois sont idempotents pour
éviter les doublons.

### LIFE-002 --- Adresse e-mail non joignable

**Critères d'acceptation** - Un échec de livraison ou un rebond SMTP ne
déclenche pas à lui seul la suppression d'un compte ou de données
financières. - Les erreurs de distribution sont distinguées d'une
demande de suppression. - Une adresse déclarée invalide peut déclencher
un parcours de revalidation ou une restriction, à spécifier. - Les
utilisateurs sont avertis avant toute suspension ou suppression fondée
sur l'état de l'adresse.

## 12. Isolation des données et persistance

### DATA-001 --- Workspace comme périmètre de données

**Critères d'acceptation** - Les données privées sont rattachées à un
`workspace_id`. - Les tables concernées appliquent l'isolation au niveau
applicatif et, en MULTI_USER sur PostgreSQL, par Row-Level Security
(RLS) lorsque retenu. - Les tables partagées de référence et tables
techniques disposent d'une politique explicite. - Les traitements
asynchrones, imports, exports, caches et tâches planifiées sont
Workspace-scoped.

**Note de cadrage (29/12/2026)** - Les tables de
`myfamilybudget-domain-market` relèvent de la politique « table partagée »
: pas de `workspace_id` ni d'isolation RLS par Workspace. Cela ne concerne
que les données de référence ; toute donnée propre à un foyer (ex.
positions détenues) reste rattachée à un Workspace.

### DATA-002 --- RLS PostgreSQL

**Critères d'acceptation** - Les tables privées activent et forcent RLS
lorsque cela est applicable. - Les politiques contrôlent `workspace_id`
avec le contexte de transaction. - Le contexte est initialisé sur la
même connexion et dans la même transaction, par exemple via
`set_config('app.workspace_id', ..., true)`. - Le rôle applicatif n'est
ni superuser, ni `BYPASSRLS`, ni propriétaire des tables lorsque cela
permettrait de contourner les politiques. - L'identité et l'appartenance
sont toujours vérifiées côté backend : le GUC n'est pas un mécanisme
d'authentification. - Les accès SQL natifs sont couverts par les
tests. - Les limites de RLS (notamment `TRUNCATE`, contraintes FK/unique
et accès privilégiés) sont documentées.

### DATA-003 --- Contexte Workspace

**Critères d'acceptation** - Une abstraction `WorkspaceContext` fournit
le Workspace courant. - SINGLE_USER fournit le Workspace unique
implicite. - MULTI_USER résout le Workspace depuis l'identité et
l'association authentifiées. - Aucun endpoint ne peut choisir librement
un Workspace arbitraire sans contrôle d'appartenance.

### DATA-004 --- Architecture de persistance

**Critères d'acceptation** - Chaque silo métier reste propriétaire de
ses entités, repositories et migrations. - Pas de FK inter-silos. - Les
transactions multi-domaines passent par le mécanisme transactionnel
partagé prévu. - Liquibase demeure le système de migration. - Les
changements sont réalisés par patches courts et testés avec
PostgreSQL. - Les entités historiques centrales/hub ne sont pas
réintroduites comme racines relationnelles transverses.

## 13. Import / export et migration entre modes

### MIG-001 --- Export JSON depuis SINGLE_USER

**Critères d'acceptation** - Un utilisateur peut exporter les données de
son Workspace dans un format JSON documenté et versionné. - L'export
inclut les données métier nécessaires et les métadonnées permettant de
préserver les relations logiques. - Les secrets d'authentification et
sessions ne sont pas exportés. - L'export est protégé comme une donnée
financière sensible.

### MIG-002 --- Import JSON dans MULTI_USER

**Critères d'acceptation** - Un utilisateur authentifié peut importer un
export valide dans son Workspace cible selon les règles de propriété. -
Le format et sa version sont vérifiés avant écriture. - Les erreurs de
validation sont explicites. - L'import est transactionnel ou reprend de
façon contrôlée sans doublons. - Les données importées ne peuvent pas
écraser celles d'un autre Workspace. - La procédure de sauvegarde
préalable est documentée. - **Les identifiants présents dans le JSON exporté n'ont qu'une valeur
relationnelle locale au document : ils servent uniquement à relier entre
eux les éléments d'un même export, et ne doivent en aucun cas être
considérés comme de véritables clés techniques à réinjecter telles
quelles en base de données.** - **L'import ne réutilise jamais un
identifiant du JSON comme clé primaire cible : il navigue dans la
structure du document pour retrouver les relations (quel élément
référence quel autre) et reconstruit ces relations avec les identifiants
réellement attribués par la base de données cible au moment de
l'écriture.** - **Le `workspace_id` de la cible remplace systématiquement
toute valeur de Workspace présente dans l'export ; aucune valeur du JSON
ne peut désigner un Workspace déjà existant dans la base cible.** -
**Cette navigation par relations (plutôt que par réinjection de clés)
s'applique de façon cohérente même lorsque les relations traversent
plusieurs silos métier (cf. DATA-004), chaque silo import import ses
propres éléments en résolvant ses propres références internes au
document.** - **D'éventuelles règles de rapprochement/déduplication
(par exemple par clé naturelle comme une référence externe ou un IBAN)
sont définies explicitement et ne reposent jamais sur un identifiant
technique présent dans le JSON.** *(précisé le 29/12/2026 : le JSON est
traité comme un graphe de relations à parcourir, pas comme un jeu de
clés primaires à restaurer ; la mécanique précise de parcours/résolution
reste un point d'implémentation à spécifier, cf. section 15.)*

### MIG-003 --- Pas de migration automatique du mode

**Critères d'acceptation** - Le changement de `MFB_DEPLOYMENT_MODE` ne
déclenche pas une conversion implicite des données. - Le passage d'un
déploiement SINGLE_USER à MULTI_USER se fait par export/import. - La
procédure manuelle est documentée et testée.

## 14. Tests, sécurité et exploitation

### TEST-001 --- Tests d'isolation multi-Workspace

**Critères d'acceptation** - Deux Workspaces A et B sont créés. - Les
lectures, créations, modifications et suppressions de A ne permettent
jamais d'accéder aux données de B. - Les tests couvrent repositories,
services, endpoints, SQL natif, tâches planifiées, imports/exports et
caches. - Les tests RLS sont exécutés sur PostgreSQL réel, idéalement
via Testcontainers.

### TEST-002 --- Tests de sessions et invitations

**Critères d'acceptation** - Un seul détenteur de session active par
Workspace. - Le remplacement requiert confirmation. - Les liens
d'invitation et de validation expirés, révoqués ou déjà consommés sont
rejetés. - Une adresse différente de celle de l'invitation ne peut pas
créer de compte via ce lien. - Une adresse déjà connue ne peut pas
recevoir une nouvelle invitation.

### TEST-003 --- Tests SMTP

**Critères d'acceptation** - Tests automatisés sur serveur SMTP
simulé/de test. - Tests de configuration invalide, indisponibilité,
timeout, rejet d'authentification et reprise. - Vérification qu'aucun
secret ne figure dans les logs. - Recette manuelle documentée sur Gmail
en préproduction et Zimbra en production, si ces fournisseurs sont
retenus.

### TEST-004 --- Tests de configuration de déploiement

**Critères d'acceptation** - Tests des modes SINGLE_USER et MULTI_USER
avec PostgreSQL. - Tests du mode SINGLE_USER avec H2 si cette
combinaison est maintenue. - Vérification que deux conteneurs issus de
la même image peuvent avoir des configurations distinctes. -
Vérification qu'aucun secret n'est embarqué dans l'image.

### OPS-001 --- Sauvegarde et restauration

**Critères d'acceptation** - La sauvegarde PostgreSQL et la restauration
sont documentées. - La restauration préserve la cohérence entre comptes,
Workspaces et données. - Les sauvegardes sont protégées et leur
rétention est définie. - La suppression définitive et la période de
grâce sont compatibles avec la stratégie de sauvegarde.

### OPS-002 --- Observabilité

**Critères d'acceptation** - État SMTP, erreurs d'envoi et reprises sont
observables sans divulgation de secrets. - Les tâches de rappels
d'inactivité et de suppression sont traçables. - Les événements de
sécurité sont journalisés avec minimisation des données personnelles. -
Les diagnostics indiquent le mode de déploiement actif et les composants
opérationnels.

## 15. Points à spécifier avant implémentation

Les décisions fonctionnelles principales sont prises. Les éléments
suivants nécessitent encore une spécification technique ou produit au
moment de la réalisation :

1.  Durée d'inactivité et durée absolue des sessions.
2.  Politique de conservation des données après suppression définitive
    et articulation avec les sauvegardes.
3.  Format JSON versionné, stratégie de validation et comportement en
    cas d'import partiel. Mécanique précise de parcours/résolution des
    relations à l'import (cf. MIG-002) : structure retenue pour
    représenter les relations dans le JSON (références locales au
    document plutôt que clés techniques), ordre de traitement entre
    silos métier, gestion des échecs partiels.
4.  Choix final de la méthode MFA (TOTP recommandé comme première
    option), parcours de récupération et stockage des codes.
5.  Politique de revalidation d'une adresse e-mail après rebond
    permanent.
6.  Mécanisme de file d'envoi (outbox transactionnelle ou solution
    équivalente), politique de retry et supervision.
7.  Valeurs et noms définitifs des propriétés Spring/variables
    d'environnement.
8.  Expéditeur et règles SPF, DKIM et DMARC pour les domaines utilisés
    en production.

## 16. Notes de déploiement SMTP --- préproduction et production

Configuration d'exemple indicative (ne pas utiliser ces valeurs telles
quelles) :

**Préproduction** - `MFB_DEPLOYMENT_MODE=MULTI_USER` - PostgreSQL de
préproduction - SMTP Gmail configuré avec un compte dédié et un mot de
passe d'application lorsque disponible - secrets fournis au conteneur
via environnement protégé ou gestionnaire de secrets

**Production** - `MFB_DEPLOYMENT_MODE=MULTI_USER` - PostgreSQL de
production - SMTP Zimbra fourni par l'hébergeur, avec les paramètres et
identifiants dédiés - secrets distincts de ceux de la préproduction

Les deux environnements peuvent utiliser exactement la même image Docker
et le même schéma applicatif. Seule leur configuration d'exécution
diffère.

**Précautions Gmail** - Ne pas utiliser le mot de passe principal du
compte Google. - Utiliser une méthode d'authentification autorisée par
le compte et les politiques Google, généralement un mot de passe
d'application si les conditions d'éligibilité sont réunies. - Préférer
un compte dédié à la préproduction plutôt qu'une boîte personnelle. -
Respecter les quotas et conditions d'utilisation ; Gmail est adapté à
des tests et à un faible volume, mais n'est pas nécessairement un
service d'envoi transactionnel de production. - Ne pas confondre SMTP
authentifié et validation d'adresse : la validation est réalisée par le
lien à usage unique envoyé à la boîte du destinataire.

## 17. Volet commercial à traiter ultérieurement

Après stabilisation du backlog technique et fonctionnel, prévoir un
cadrage distinct : - modèle économique ; - éventuelles offres et limites
; - coûts d'hébergement et d'exploitation ; - conditions d'utilisation
et politique de confidentialité ; - support, sauvegardes et engagements
de service.
