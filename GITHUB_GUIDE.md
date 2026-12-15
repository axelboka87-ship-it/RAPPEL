# Publier Rappel en public sur GitHub et distribuer les mises à jour

Ce guide explique pas à pas comment créer votre dépôt public **`Rappel`** depuis Google AI Studio afin que **tous vos amis reçoivent automatiquement vos futures mises à jour** avec une notification et un bouton **« Mettre à jour »**.

---

## Étape 1 — Créer et pousser le dépôt public `Rappel` depuis AI Studio

1. Dans Google AI Studio, cliquez sur le menu **GitHub** (icône GitHub ou menu en haut à droite).
2. Connectez votre compte GitHub si ce n'est pas déjà fait.
3. Choisissez **Créer un nouveau dépôt** :
   - **Nom du dépôt** : `Rappel`
   - **Visibilité** : sélectionnez impérativement **Public** *(indispensable pour que les téléphones de vos amis puissent télécharger les mises à jour sans se connecter à GitHub)*.
4. Confirmez le **Push**.

> **Déjà poussé en Privé par erreur ?**  
> Sur `github.com`, ouvrez votre dépôt `Rappel` → **Settings** → tout en bas dans **Danger Zone** → **Change repository visibility** → **Change to public**.

---

## Étape 2 — Laisser GitHub fabriquer le premier APK officiel

Dès que votre code est poussé sur `main` :

1. Ouvrez votre dépôt sur `github.com/axelboka87-ship-it/Rappel`.
2. Cliquez sur l'onglet **Actions** en haut.
3. Patientez 2 à 4 minutes que le workflow **Build & Publish Rappel APK Release** affiche une coche verte ✅.
4. Cliquez ensuite sur **Releases** (colonne de droite sur la page principale du dépôt) : vous verrez votre première version (`Rappel v1.1.1`) avec le fichier `Rappel-v1.1.1.apk`.

---

## Étape 3 — Partager l'APK officiel à vos amis

- **Pour les nouveaux téléphones (recommandé)** : téléchargez `Rappel-vX.Y.Z.apk` depuis **Releases** (`https://github.com/axelboka87-ship-it/Rappel/releases/latest`) et envoyez-le à vos amis (WhatsApp, Xender, lien direct de la Release…).  
  Cet APK contient déjà automatiquement l'adresse `axelboka87-ship-it/Rappel` et est signé avec la clé du projet : vos amis n'ont **rien à régler**.
- **Pour les amis qui ont déjà installé une copie locale** : dans l'application, ils peuvent ouvrir **Paramètres → Mises à jour → Guide GitHub & liaison du dépôt**, saisir `axelboka87-ship-it/Rappel` et toucher **Relier et vérifier**.

---

## Étape 4 — Publier une nouvelle mise à jour plus tard

1. Modifiez l'application ici dans Google AI Studio.
2. Cliquez simplement sur **Push to GitHub**.
3. GitHub Actions génère automatiquement la version suivante (`v1.1.2`, `v1.1.3`…) avec la **même signature** :
   - Les téléphones de vos amis vérifient automatiquement toutes les 2 heures (et à l'ouverture de l'app).
   - Ils reçoivent une notification et une carte épurée avec le bouton **« Mettre à jour »** en un clic, sans perdre aucune tâche ni aucun réglage.
