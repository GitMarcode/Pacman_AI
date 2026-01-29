#!/usr/bin/env python3
"""
Script d'optimisation des poids pour l'IA Pacman
Teste différentes combinaisons de paramètres pour trouver la meilleure configuration
"""

import subprocess
import os
import re
import time
import json
from itertools import product
from statistics import median
from typing import Dict, List, Tuple

class PacmanWeightOptimizer:
    def __init__(self, project_path: str):
        self.project_path = project_path
        self.results_file = os.path.join(project_path, "optimization_results.json")

        # Plages de paramètres à tester (adapter selon le temps dispo)
        self.param_ranges = {
            'SCORE_WEIGHT': [0.8, 1.0, 1.2],
            'LIFE_WEIGHT': [4000.0, 5000.0, 6000.0],
            'GOMME_WEIGHT': [10.0, 20.0, 30.0],
            'SUPER_GOMME_BONUS': [80.0, 120.0, 160.0],
            'MOBILITY_PENALTY': [50.0, 100.0, 150.0]
        }

    def modify_ai_weights(self, params: Dict[str, float]) -> None:
        """Modifie les poids dans le fichier AI.java"""
        ai_file = os.path.join(self.project_path, "src", "logic", "AI.java")

        with open(ai_file, 'r', encoding='utf-8') as f:
            content = f.read()

        for param_name, value in params.items():
            pattern = rf'private static final double {param_name} = [-\d.]+'  # cibles réelles dans AI.java
            replacement = f'private static final double {param_name} = {value}'
            new_content, subs = re.subn(pattern, replacement, content)
            if subs == 0:
                raise ValueError(f"Paramètre introuvable dans AI.java: {param_name}")
            content = new_content

        with open(ai_file, 'w', encoding='utf-8') as f:
            f.write(content)

    def compile_project(self) -> bool:
        """Compile le projet Java"""
        try:
            cmd = 'javac -cp "src" src/logic/*.java src/data/*.java src/view/*.java'
            result = subprocess.run(cmd, shell=True, cwd=self.project_path,
                                  capture_output=True, text=True, timeout=30)
            return result.returncode == 0
        except subprocess.TimeoutExpired:
            print("Compilation timeout")
            return False
        except Exception as e:
            print(f"Compilation error: {e}")
            return False

    def _summarize(self, values: List[float]) -> Dict[str, float]:
        if not values:
            return {'count': 0, 'avg': 0, 'min': 0, 'max': 0, 'median': 0}
        return {
            'count': len(values),
            'avg': sum(values) / len(values),
            'min': min(values),
            'max': max(values),
            'median': median(values),
        }

    def run_game_simulation(self, max_games: int = 3) -> Dict[str, float]:
        """Lance plusieurs parties et retourne des stats détaillées (min/max/médiane/avg/temps)"""
        scores: List[int] = []
        gommes_eaten: List[int] = []
        deaths: List[int] = []
        ghosts_eaten: List[int] = []
        durations: List[float] = []

        for game in range(max_games):
            try:
                # Lancer le jeu (vous devrez adapter cette commande selon votre launcher)
                cmd = 'java -cp "src" logic.PacManLauncher'
                t0 = time.time()
                result = subprocess.run(cmd, shell=True, cwd=self.project_path,
                                      capture_output=True, text=True, timeout=120)
                durations.append(time.time() - t0)

                # Analyser la sortie pour extraire les statistiques
                output = result.stdout + result.stderr

                # Chercher les statistiques dans la sortie
                score_match = re.search(r'Score final\s*:\s*(\d+)', output)
                gommes_match = re.search(r'Gommes mangées\s*:\s*(\d+)/200', output)
                deaths_match = re.search(r'Morts\s*:\s*(\d+)', output)
                ghosts_match = re.search(r'Fantômes mangés\s*:\s*(\d+)', output)

                if score_match:
                    scores.append(int(score_match.group(1)))
                if gommes_match:
                    gommes_eaten.append(int(gommes_match.group(1)))
                if deaths_match:
                    deaths.append(int(deaths_match.group(1)))
                if ghosts_match:
                    ghosts_eaten.append(int(ghosts_match.group(1)))

            except subprocess.TimeoutExpired:
                print(f"Game {game + 1} timeout")
                continue
            except Exception as e:
                print(f"Error running game {game + 1}: {e}")
                continue

        # Agrégation complète
        return {
            'games_completed': len(scores),
            'score_stats': self._summarize(scores),
            'gomme_stats': self._summarize(gommes_eaten),
            'death_stats': self._summarize(deaths),
            'ghost_stats': self._summarize(ghosts_eaten),
            'time_stats': self._summarize(durations),
        }

    def calculate_fitness(self, stats: Dict[str, float]) -> float:
        """Calcule le score de fitness pour une configuration"""
        if stats['games_completed'] == 0:
            return 0

        # Formule de fitness : privilégie le score, pénalise les morts
        fitness = stats['score_stats']['avg'] * 1.0
        fitness += stats['gomme_stats']['avg'] * 10.0  # Bonus pour les gommes mangées
        fitness += stats['ghost_stats']['avg'] * 200.0  # Bonus pour les fantômes mangés
        fitness -= stats['death_stats']['avg'] * 1000.0  # Pénalité pour les morts

        return fitness

    def optimize(self, max_iterations: int = 20, games_per_config: int = 3) -> Dict:
        """Optimise les paramètres par recherche par grille"""
        print("🚀 DÉBUT DE L'OPTIMISATION DES POIDS")
        print(f"Test de {max_iterations} configurations...")

        results = []
        best_config = None
        best_fitness = float('-inf')

        # Générer toutes les combinaisons (produit cartésien simplifié)
        configs_tested = 0

        combos = product(
            self.param_ranges['SCORE_WEIGHT'],
            self.param_ranges['LIFE_WEIGHT'],
            self.param_ranges['GOMME_WEIGHT'],
            self.param_ranges['SUPER_GOMME_BONUS'],
            self.param_ranges['MOBILITY_PENALTY'],
        )

        for combo in combos:
            if configs_tested >= max_iterations:
                break

            params = {
                'SCORE_WEIGHT': combo[0],
                'LIFE_WEIGHT': combo[1],
                'GOMME_WEIGHT': combo[2],
                'SUPER_GOMME_BONUS': combo[3],
                'MOBILITY_PENALTY': combo[4]
            }

            print(f"\n📊 Test configuration {configs_tested + 1}/{max_iterations}")
            print(f"Paramètres: {params}")

            # Modifier les poids
            self.modify_ai_weights(params)

            # Compiler
            if not self.compile_project():
                print("❌ Erreur de compilation, configuration ignorée")
                configs_tested += 1
                continue

            # Tester
            stats = self.run_game_simulation(max_games=games_per_config)
            fitness = self.calculate_fitness(stats)

            config_result = {
                'params': params,
                'stats': stats,
                'fitness': fitness
            }

            results.append(config_result)

            ss, gs, ds, hs, ts = (stats['score_stats'], stats['gomme_stats'], stats['death_stats'], stats['ghost_stats'], stats['time_stats'])
            print(f"Score avg/med/min/max: {ss['avg']:.1f}/{ss['median']:.1f}/{ss['min']:.1f}/{ss['max']:.1f}")
            print(f"Gommes avg/med/min/max: {gs['avg']:.1f}/{gs['median']:.1f}/{gs['min']:.1f}/{gs['max']:.1f}")
            print(f"Morts avg/med/min/max: {ds['avg']:.1f}/{ds['median']:.1f}/{ds['min']:.1f}/{ds['max']:.1f}")
            print(f"Fantômes avg/med/min/max: {hs['avg']:.1f}/{hs['median']:.1f}/{hs['min']:.1f}/{hs['max']:.1f}")
            print(f"Temps moyen: {ts['avg']:.2f}s (med {ts['median']:.2f}s, min {ts['min']:.2f}s, max {ts['max']:.2f}s)")

            if fitness > best_fitness:
                best_fitness = fitness
                best_config = config_result
                print("👑 Nouvelle meilleure configuration!")

            configs_tested += 1

        # Classement final
        ranked = sorted(results, key=lambda r: r['fitness'], reverse=True)
        top3 = ranked[:3]

        # Sauvegarder les résultats
        self.save_results(results, best_config)

        print("\n🎉 OPTIMISATION TERMINÉE")
        print(f"Meilleure configuration trouvée avec fitness: {best_fitness:.1f}")
        print("\nTop 3:")
        for i, cfg in enumerate(top3, 1):
            p = cfg['params']
            ss, gs, ds, hs, ts = (cfg['stats']['score_stats'], cfg['stats']['gomme_stats'], cfg['stats']['death_stats'], cfg['stats']['ghost_stats'], cfg['stats']['time_stats'])
            print(f" {i}. fit={cfg['fitness']:.1f} | score avg/med/min/max={ss['avg']:.1f}/{ss['median']:.1f}/{ss['min']:.1f}/{ss['max']:.1f} | morts avg={ds['avg']:.1f} | gommes avg={gs['avg']:.1f} | ghosts avg={hs['avg']:.1f} | t_avg={ts['avg']:.2f}s | params={p}")

        return best_config

    def save_results(self, results: List[Dict], best_config: Dict) -> None:
        """Sauvegarde les résultats dans un fichier JSON"""
        ranked = sorted(results, key=lambda r: r['fitness'], reverse=True)

        data = {
            'timestamp': time.time(),
            'results': results,
            'best_config': best_config,
            'top3': ranked[:3]
        }

        with open(self.results_file, 'w', encoding='utf-8') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)

        print(f"📁 Résultats sauvegardés dans: {self.results_file}")

def main():
    # Chemin vers le projet Pacman
    project_path = r"c:\Users\HOUARI\OneDrive\Documents\IA\Projet\PacmanStudent"

    optimizer = PacmanWeightOptimizer(project_path)
    # Pour un run plus rapide, réduisez games_per_config ou max_iterations
    best_config = optimizer.optimize(max_iterations=20, games_per_config=10)

    if best_config:
        print("\n🏆 MEILLEURE CONFIGURATION TROUVÉE:")
        print("Paramètres:")
        for param, value in best_config['params'].items():
            print(f"  {param} = {value}")
        print("Performances:")
        print(f"  Score: {best_config['stats']['score']:.1f}")
        print(f"  Gommes mangées: {best_config['stats']['gommes']:.1f}")
        print(f"  Fantômes mangés: {best_config['stats']['ghosts']:.1f}")
        print(f"  Morts: {best_config['stats']['deaths']:.1f}")
        print(f"  Fitness: {best_config['fitness']:.1f}")
if __name__ == "__main__":
    main()