# PacmanStudent

Projet universitaire : Intelligence Artificielle appliquée au jeu Pacman

## Présentation
Ce projet consiste à implémenter une version du jeu Pacman en Java, avec une intelligence artificielle pour contrôler Pacman et les fantômes. Il s'agit d'un projet pédagogique visant à explorer les concepts d'IA, de recherche d'état, et d'optimisation.

## Fonctionnalités principales
- Contrôle de Pacman et des fantômes par IA
- Génération de cartes
- Gestion des scores
- Interface graphique simple
- Système de croyances (Belief State)

## Structure du projet
- `src/logic/` : Logique du jeu (IA, entités, gestion du jeu)
- `src/data/` : Données et gestion des scores/cartes
- `src/view/` : Affichage et interface graphique
- `doc/javadoc/` : Documentation générée (Javadoc)

## Installation
1. Cloner le dépôt :
   ```bash
   git clone <url-du-repo>
   ```
2. Compiler le projet :
   ```bash
   javac -d bin src/**/*.java
   ```
3. Générer la documentation (optionnel) :
   ```bash
   ./generate_javadoc.bat
   ```

## Exécution
Lancer la classe principale :
```bash
java -cp bin logic.PacManLauncher
```

## Dépendances
- Java 11 ou supérieur

## Auteurs
- HOUARI et collaborateurs (à compléter)

## Licence
Ce projet est sous licence MIT (à adapter si besoin).

## Remarques
- Les fichiers Python présents servent à l'optimisation de l'IA (voir `optimize_weights.py`).
- Pour toute contribution, merci de documenter votre code et d'utiliser des commentaires Javadoc.
