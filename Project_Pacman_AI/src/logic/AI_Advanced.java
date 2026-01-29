package logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.TreeSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;

class Plans {
    ArrayList<Result> results;
    ArrayList<ArrayList<String>> actions;

    public Plans() {
       this.results = new ArrayList<Result>();
       this.actions = new ArrayList<ArrayList<String>>();
    }

    public void addPlan(Result beliefBeliefState, ArrayList<String> action) {
       this.results.add(beliefBeliefState);
       this.actions.add(action);
    }

    public int size() {
       return this.results.size();
    }

    public Result getResult(int index) {
       return this.results.get(index);
    }

    public ArrayList<String> getAction(int index) {
       return this.actions.get(index);
    }
}

class Result {
    private ArrayList<BeliefState> beliefStates;

    public Result(ArrayList<BeliefState> states) {
       this.beliefStates = states;
    }

    public int size() {
       return this.beliefStates.size();
    }

    public BeliefState getBeliefState(int index) {
       return this.beliefStates.get(index);
    }

    public ArrayList<BeliefState> getBeliefStates() {
       return this.beliefStates;
    }
}

public class AI_Advanced {
    private static GhostBeliefTracker ghostTracker = new GhostBeliefTracker(6, 0.82, 0.75, 0.003);

    private static final int MAX_DEPTH = 7;
    private static final long TIME_LIMIT_MS = 100;

    public static double SCORE_WEIGHT = 1.0;
    public static double LIFE_WEIGHT = 4000.0;
    public static double GOMME_WEIGHT = 10.0;
    public static double GOMME_DISTANCE_WEIGHT = 15.0;
    public static double SUPER_GOMME_BONUS = 120.0;
    public static double GHOST_DANGER_PENALTY = 100.0;
    public static double GHOST_SCARED_BONUS = 120.0;
    public static double MOBILITY_PENALTY = 100.0;

    private static final int HISTORY_SIZE = 30;
    private static ArrayDeque<Long> positionHistory = new ArrayDeque<>();
    private static ArrayDeque<String> actionHistory = new ArrayDeque<>();
    private static String lastAction = "";
    private static int samePositionCount = 0;
    private static long lastPositionHash = -1;
    private static int moveCounter = 0;

    private static int[][] visitCount = null;

    private static final int LONG_CYCLE_THRESHOLD = 20;
    private static int cycleDetectionCounter = 0;

    private static final int MAX_CYCLE_REPETITIONS = 3; // Casser après 3 répétitions
    private static int lastCycleSize = -1;
    private static int samePatternCount = 0;

    private static final int MAX_CACHE_SIZE = 300;
    private static Map<Long, CacheEntry> evaluationCache = new HashMap<>();

    private static long searchStartTime;
    private static int lastSuperGommesCount = -1;

    private static int totalGommesEaten = 0;
    private static int totalGhostsEaten = 0;
    private static int totalDeaths = 0;
    private static int totalSuperGommesUsed = 0;
    private static long gameStartTime = 0;
    private static int previousLifeCount = 3; // Supposons 3 vies au départ

    private static int mapSize = -1;

    public static String findNextMove(BeliefState b) {

        ghostTracker.update(b);
        initSpatialMemory(b); // ✨ SYSTÈME COMPLET D'EXPLORATION
        int currentsuper = b.getNbrOfSuperGommes();

        String gamePhase = getGamePhase(b);
        switch (gamePhase) {
            case "EARLY":

                GHOST_DANGER_PENALTY = 500.0;
                GOMME_WEIGHT = 20.0;
                break;

            case "MIDDLE":

                GHOST_DANGER_PENALTY = 350.0;
                GOMME_WEIGHT = 25.0;
                break;

            case "LATE":

                GHOST_DANGER_PENALTY = 250.0;
                GOMME_WEIGHT = 35.0;
                break;

            case "ENDGAME":

                GHOST_DANGER_PENALTY = 150.0;
                GOMME_WEIGHT = 50.0;
                break;
        }

        int currentGommes = b.getNbrOfGommes();
        int currentLife = b.getLife();

        if (lastSuperGommesCount != -1) {
            int gommesEaten = lastSuperGommesCount - currentGommes;
            if (gommesEaten > 0) totalGommesEaten += gommesEaten;
        }

        if (previousLifeCount > 0 && currentLife < previousLifeCount) {
            totalDeaths++;
        }

        previousLifeCount = currentLife;

        if (lastSuperGommesCount != -1 && currentsuper < lastSuperGommesCount) {
            evaluationCache.clear();
        }
        lastSuperGommesCount = currentsuper;
        searchStartTime = System.currentTimeMillis();
        moveCounter++;

        int cycleSize = detectLongCycle();

        if (cycleSize == 0) {
            cycleSize = detectFuzzyCycle();
        }

        boolean inLongCycle = (cycleSize > 0);
        boolean stagnating = isStagnating();

        if (inLongCycle) {
            if (cycleSize == lastCycleSize) {
                samePatternCount++; // Même cycle qu'avant
            } else {
                samePatternCount = 1; // Nouveau cycle détecté
                lastCycleSize = cycleSize;
            }
            cycleDetectionCounter++;
        } else if (stagnating) {

            cycleDetectionCounter++;
            samePatternCount++;
            cycleSize = 15; // Taille arbitraire
            inLongCycle = true;
        } else {
            cycleDetectionCounter = 0;
            samePatternCount = 0;
            lastCycleSize = -1;
        }

        if (evaluationCache.size() > MAX_CACHE_SIZE) {
            evaluationCache.clear();
        }

        Position pacPos = b.getPacmanPosition();

        visitCount[pacPos.getRow()][pacPos.getColumn()]++;
        long currentPosHash = computePositionHash(pacPos.getRow(), pacPos.getColumn());

        LoopInfo loopInfo = detectLoopAdvanced(currentPosHash);

        Plans plans = b.extendsBeliefState();
        if (plans.size() == 0) {
            return "UP";
        }

        String autoTurnAround = shouldTurnAroundForScaredGhost(b, lastAction);
        if (autoTurnAround != null) {

            boolean actionExists = false;
            for (int i = 0; i < plans.size(); i++) {
                if (plans.getAction(i).get(0).equals(autoTurnAround)) {
                    actionExists = true;
                    break;
                }
            }
            
            if (actionExists && !isSuicideMove(b, autoTurnAround)) {
                updateHistory(computePositionHash(b.getPacmanPosition().getRow(),
                                             b.getPacmanPosition().getColumn()),
                         autoTurnAround);
                return autoTurnAround; // RETOUR IMMÉDIAT
            }
        }

        List<ActionValue> candidates = new ArrayList<>();

        String bestGommeDirection = findSafestGommeDirection(b); // Au lieu de findBestGommeDirection
        boolean chased = isBeingChased(b);
        String bestSuperDir = (chased && (b.getNbrOfSuperGommes() > 0)&& (b.getNbrOfGhost() > 0)) ? findBestSuperGommeDirection(b) : null;
        String eatBehind = eatScaredGhostBehind1or2(b, plans);

        char[][] map = b.getMap();
        int mapSize = map.length;

        Map<String, Integer> actionToIdx = new HashMap<>();
        actionToIdx.put("UP", 0);
        actionToIdx.put("DOWN", 1);
        actionToIdx.put("LEFT", 2);
        actionToIdx.put("RIGHT", 3);

        int[][] deltas = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

        int[][] futurePos = new int[4][2];
        for (int d = 0; d < 4; d++) {
            futurePos[d][0] = pacPos.getRow() + deltas[d][0];
            futurePos[d][1] = pacPos.getColumn() + deltas[d][1];
        }

        boolean endGame = b.getNbrOfGommes() <= 20;

        for (int i = 0; i < plans.size(); i++) {
            Result result = plans.getResult(i);
            ArrayList<String> actions = plans.getAction(i);
            String action = actions.get(0);

            if (isSuicideMove(b, action)) {
                candidates.add(new ActionValue(action, Double.NEGATIVE_INFINITY));
                continue;
            }

            if (isImmediateDeath(result)) {
                candidates.add(new ActionValue(action, Double.NEGATIVE_INFINITY));
                continue;
            }

            double value = andNodeValue(result, 1, new HashSet<>());

            int lifeNow = b.getLife();
            int lifeAfter = estimateLifeAfter(result);

            if (lifeAfter < lifeNow) {
                double phase = Math.min(1.0, b.getNbrOfGommes() / 200.0);
                value -= 15000 * (0.5 + phase);
            }
            value -= trapPenaltyAfterAction(b, action);
            value -= safetyDistancePenalty(b, action);

            Integer actionIdx = actionToIdx.get(action);
            if (actionIdx != null) {
                int nr = futurePos[actionIdx][0];
                int nc = futurePos[actionIdx][1];

                if (nr >= 0 && nr < mapSize && nc >= 0 && nc < mapSize) {
                    if (map[nr][nc] == '*') {

                        if (! shouldEatSuperGomme(b)) {
                            value -= 500;

                        } else {
                            value += 150; // Augmenté de 100 à 150

                        }
                    }
                }
            }

            if (inLongCycle) {

                if (action.equals(bestGommeDirection)) {

                    double multiplier = Math.pow(2, Math.min(4, samePatternCount));
                    value += 1500 * multiplier;
                    }

                    if (isPartOfCycle(action, cycleSize)) {

                        double penalty = 800 * Math.min(5, samePatternCount);
                        value -= penalty;
                    }
                }

            if (actionIdx != null) {
                int targetRow = futurePos[actionIdx][0];
                int targetCol = futurePos[actionIdx][1];

                if (targetRow >= 0 && targetRow < mapSize && targetCol >= 0 && targetCol < mapSize) {
                    int visits = visitCount[targetRow][targetCol];

                    if (visits == 0) {
                        value += 50; // Bonus zone jamais visitée
                    } else if (visits < 3) {
                        value += 20; // Bonus zone peu visitée
                    } else if (visits > 10) {
                        value -= 30; // Pénalité zone très visitée
                    }
                }
            }

            if (bestSuperDir != null && action.equals(bestSuperDir)) {
                value += 450;
            }
            if (eatBehind != null && action.equals(eatBehind)) {
                value += 500; // Au lieu de 200 → priorité forte !
            }

            if (action.equals(bestGommeDirection)) {
                value += endGame ? 2000 : 200;
            }

            boolean coordinationDetected = detectGhostCoordination(b);
            if (coordinationDetected) {

                double futureRisk = ghostTracker.riskAt(
                    futurePos[actionToIdx.get(action)][0],
                    futurePos[actionToIdx.get(action)][1]
                );
                if (futureRisk > 0.3) {
                    value -= 300; // Forte pénalité pour rester près des fantômes coordonnés
                } else {
                    value += 100; // Bonus pour s'éloigner
                }
            }

            if (action.equals(lastAction)) {
                value -= loopInfo.inLoop ? 100 : 10;
            }

            if (isOscillatingPattern(action)) {
                value -= 300;
            }

            candidates.add(new ActionValue(action, value));
        }

        if (candidates.isEmpty()) {
            return "UP";
        }

        candidates.sort((a1, a2) -> Double.compare(a2.value, a1.value));

        boolean allBad = true;
        double bestNonInfiniteValue = Double.NEGATIVE_INFINITY;

        for (ActionValue av : candidates) {
            if (av.value > Double.NEGATIVE_INFINITY) {
                allBad = false;
                bestNonInfiniteValue = Math.max(bestNonInfiniteValue, av.value);
            }
        }

        if (allBad) {
            String safestAction = findSafestAction(b, plans);
            updateHistory(computePositionHash(b.getPacmanPosition().getRow(),
                            b.getPacmanPosition().getColumn()),
                    safestAction);
            return safestAction;
        }

        String bestAction = candidates.get(0).action;

        if (isSuicideMove(b, bestAction) && candidates.get(0).value > Double.NEGATIVE_INFINITY) {

            for (ActionValue av : candidates) {
                if (!isSuicideMove(b, av.action) && av.value > Double.NEGATIVE_INFINITY) {
                    bestAction = av.action;
                    break;
                }
            }

            if (isSuicideMove(b, bestAction)) {
                bestAction = findSafestAction(b, plans);
            }
        }
        if (loopInfo.severity >= 3 && bestGommeDirection != null) {
            for (ActionValue av : candidates) {
                if (av.action.equals(bestGommeDirection) && av.value > Double.NEGATIVE_INFINITY) {
                    bestAction = bestGommeDirection;
                    break;
                }
            }
        }

        if (inLongCycle && samePatternCount >= MAX_CYCLE_REPETITIONS) {

            ZoneInfo stagnationZone = computeStagnationZone();
            
            if (stagnationZone != null && cycleDetectionCounter > 10) {

                System.err.println("🚨 MODE ÉVASION ACTIVÉ (zone " + 
                                  (stagnationZone.maxRow - stagnationZone.minRow) + "x" +
                                  (stagnationZone.maxCol - stagnationZone.minCol) + ")");
                
                String escapeAction = findEscapeDirection(b, stagnationZone, plans);
                
                if (escapeAction != null) {

                    double escapeRisk = 0.0;
                    int nr = pacPos.getRow(), nc = pacPos.getColumn();
                    
                    switch (escapeAction) {
                        case "UP":    nr--; break;
                        case "DOWN":  nr++; break;
                        case "LEFT":  nc--; break;
                        case "RIGHT": nc++; break;
                    }
                    
                    if (nr >= 0 && nr < b.getMap().length && nc >= 0 && nc < b.getMap()[0].length) {
                        escapeRisk = ghostTracker.riskAt(nr, nc);
                    }


                    double riskThreshold;
                    
                    if (cycleDetectionCounter > 20) {

                        riskThreshold = 0.90;
                    } else if (cycleDetectionCounter > 15) {

                        riskThreshold = 0.80;
                    } else {

                        riskThreshold = 0.70;
                    }
                    
                    if (escapeRisk < riskThreshold) {
                        bestAction = escapeAction;
                        samePatternCount = 0;
                        lastCycleSize = -1;
                        cycleDetectionCounter = 0;
                        
                        positionHistory.clear();
                        
                        updateHistory(computePositionHash(pacPos.getRow(), pacPos.getColumn()), bestAction);
                        return bestAction;
                    } else {

                        if (cycleDetectionCounter > 25) {
                            bestAction = escapeAction;
                            samePatternCount = 0;
                            lastCycleSize = -1;
                            cycleDetectionCounter = 0;
                            positionHistory.clear();
                            
                            updateHistory(computePositionHash(pacPos.getRow(), pacPos.getColumn()), bestAction);
                            return bestAction;
                        }
                    }
                }
            }

            ActionValue bestNonCycle = null;
            
            for (ActionValue av : candidates) {
                if (av.value == Double.NEGATIVE_INFINITY) continue;
                if (isSuicideMove(b, av.action)) continue;
                if (cycleSize > 0 && isPartOfCycle(av.action, cycleSize)) continue;
                
                if (bestNonCycle == null || av.value > bestNonCycle.value) {
                    bestNonCycle = av;
                }
            }
            
            if (bestNonCycle != null) {
                bestAction = bestNonCycle.action;
                samePatternCount = 0;
                lastCycleSize = -1;
            } else {

                ActionValue leastBad = null;
                for (ActionValue av : candidates) {
                    if (av.value == Double.NEGATIVE_INFINITY) continue;
                    if (cycleSize > 0 && isPartOfCycle(av.action, cycleSize)) continue;
                    
                    if (leastBad == null || av.value > leastBad.value) {
                        leastBad = av;
                    }
                }
                
                if (leastBad != null) {
                    bestAction = leastBad.action;
                    samePatternCount = 0;
                    lastCycleSize = -1;
                } else if (bestGommeDirection != null) {
                    bestAction = bestGommeDirection;
                    samePatternCount = 0;
                }
            }
        }

        updateHistory(currentPosHash, bestAction);

        return bestAction;
    }

    private static double andNodeValue(Result result, int depth, Set<Long> visitedStates) {
        if (result.size() == 0)
            return Double.NEGATIVE_INFINITY;

        int maxSamples = Math.max(1, 4 - depth);
        int samples = Math.min(result.size(), maxSamples);

        double minValue = Double.POSITIVE_INFINITY;
        double sumValue = 0;
        int count = 0;

        for (int i = 0; i < samples && i < result.size(); i++) {
            BeliefState bs = result.getBeliefState(i);
            double value = orNodeValue(bs, depth, visitedStates);

            minValue = Math.min(minValue, value);
            sumValue += value;
            count++;

            if (System.currentTimeMillis() - searchStartTime > TIME_LIMIT_MS) {
                break;
            }
        }

        if (count == 0)
            return Double.NEGATIVE_INFINITY;

        double avgValue = sumValue / count;
        return 0.8 * minValue + 0.2 * avgValue;
    }

    private static double orNodeValue(BeliefState bs, int depth, Set<Long> visitedStates) {
        if (bs.getLife() <= 0) {
            return -LIFE_WEIGHT * 10;
        }

        if (bs.getNbrOfGommes() == 0) {
            return LIFE_WEIGHT * 100;
        }

        if (System.currentTimeMillis() - searchStartTime > TIME_LIMIT_MS) {
            return heuristic(bs);
        }

        if (depth >= MAX_DEPTH) {
            return heuristic(bs);
        }

        long stateHash = computeStateHash(bs);

        if (visitedStates.contains(stateHash)) {
            return heuristic(bs) - 1000;
        }

        CacheEntry cached = evaluationCache.get(stateHash);
        if (cached != null && cached.depth >= MAX_DEPTH - depth) {
            return cached.value;
        }

        Plans plans = bs.extendsBeliefState();
        if (plans.size() == 0) {
            return heuristic(bs);
        }

        Set<Long> newVisited = new HashSet<>(visitedStates);
        newVisited.add(stateHash);

        double bestValue = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < plans.size(); i++) {
            Result result = plans.getResult(i);
            double value = andNodeValue(result, depth + 1, newVisited);

            bestValue = Math.max(bestValue, value);

            if (bestValue > LIFE_WEIGHT * 50) {
                break;
            }

            if (System.currentTimeMillis() - searchStartTime > TIME_LIMIT_MS) {
                break;
            }
        }

        evaluationCache.put(stateHash, new CacheEntry(bestValue, MAX_DEPTH - depth));

        return bestValue;
    }

    private static double heuristic(BeliefState bs) {
        double score = bs.getScore();
        double life = bs.getLife();
        int gommes = bs.getNbrOfGommes();
        int superGommes = bs.getNbrOfSuperGommes();

        double gommeDistance = computeGommeDistance(bs);
        double ghostDanger = computeGhostDanger_Aplus(bs);

        double gommeMultiplier = 1.0;

        if (gommes <= 10) {

            gommeMultiplier = 5.0;
            ghostDanger *= 0.5; // Réduire peur des fantômes
        } else if (ghostDanger > 200 && ghostDanger < 1000) {
            gommeMultiplier = 2.5; // 2.5x plus important !
        }

        double superGommeBonus = 0;
        if (superGommes > 0 && ghostDanger > 20 && ghostDanger < 150) {
            double superGommeDistance = computeSuperGommeDistance(bs);
            if (superGommeDistance < 10) {
                superGommeBonus = SUPER_GOMME_BONUS / (superGommeDistance + 1);
            }
        }

        double mobilityPenalty = computeMobilityPenalty(bs);

        double value = SCORE_WEIGHT * score
                + LIFE_WEIGHT * life
                + GOMME_WEIGHT * (180 - gommes) * gommeMultiplier
                - GOMME_DISTANCE_WEIGHT * gommeDistance * gommeMultiplier
                - ghostDanger
                + superGommeBonus
                - mobilityPenalty;

        return value;
    }

    private static class CacheEntry {
       double value;
       int depth;

       CacheEntry(double value, int depth) {
          this.value = value;
          this.depth = depth;
       }
    }

    private static class LoopInfo {
        boolean inLoop;
        int severity;

        LoopInfo(boolean inLoop, int severity) {
            this.inLoop = inLoop;
            this.severity = severity;
        }
    }

    private static class ActionValue {
        String action;
        double value;

        ActionValue(String action, double value) {
            this.action = action;
            this.value = value;
        }
    }

    private static final class GhostBeliefTracker {
        private final int H;
        private final double gamma;
        private final double pChase;
        private double[] workA;
        private double[] workB;

        private final double baseEps;

        private int rows = -1, cols = -1, n = -1, G = -1;

        private double[][] p;
        private double[][] tmp;

        private double[] risk;
        private double[] occ;

        private int[] distToPac;

        private int[] q;
        private int[] seen;
        private int stamp = 1;

        GhostBeliefTracker(int horizon, double gamma, double pChase, double baseEps) {
            this.H = horizon;
            this.gamma = gamma;
            this.pChase = pChase;
            this.baseEps = baseEps;
        }

        void ensure(BeliefState bs) {
            char[][] map = bs.getMap();
            int r = map.length;
            int c = map[0].length;
            int ghosts = bs.getNbrOfGhost();

            if (r == rows && c == cols && ghosts == G && p != null)
                return;

            rows = r;
            cols = c;
            n = rows * cols;
            G = ghosts;

            p = new double[G][n];
            tmp = new double[G][n];
            risk = new double[n];
            occ = new double[n];

            distToPac = new int[n];
            q = new int[n];
            seen = new int[n];
            workA = new double[n];
            workB = new double[n];

            stamp = 1;

            for (int g = 0; g < G; g++) {
                resetFromBeliefUniform(bs, g);
            }
        }

        void update(BeliefState bs) {
            ensure(bs);

            bfsDistFromPacman(bs);

            for (int g = 0; g < G; g++) {
                if (bs.getCompteurPeur(g) > 0) {
                }
                observe(bs, g);
            }

            buildRiskMap(bs);
        }

        double riskAt(int row, int col) {
            if (row < 0 || col < 0 || row >= rows || col >= cols)
                return 1.0;
            return risk[id(row, col)];
        }

        private void resetFromBeliefUniform(BeliefState bs, int g) {
            Arrays.fill(p[g], 0.0);
            TreeSet<Position> set = bs.getGhostPositions(g);
            if (set == null || set.isEmpty())
                return;

            int count = 0;
            for (Position gp : set) {
                int r = gp.getRow(), c = gp.getColumn();
                if (inBounds(r, c) && bs.getMap()[r][c] != '#') {
                    p[g][id(r, c)] += 1.0;
                    count++;
                }
                if (count >= 300)
                    break;
            }
            if (count > 0) {
                double inv = 1.0 / count;
                for (int i = 0; i < n; i++)
                    p[g][i] *= inv;
            }
        }

        private void observe(BeliefState bs, int g) {
            TreeSet<Position> set = bs.getGhostPositions(g);
            if (set == null || set.isEmpty())
                return;

            Position pac = bs.getPacmanPosition();
            int pr = pac.getRow(), pc = pac.getColumn();

            boolean anyVisible = false;

            int scanned = 0;
            for (Position gp : set) {
                if (BeliefState.isVisible(gp.getRow(), gp.getColumn(), pr, pc)) {
                    anyVisible = true;
                    break;
                }
                if (++scanned >= 180)
                    break;
            }

            double sum = 0.0;
            Arrays.fill(tmp[g], 0.0);

            scanned = 0;
            for (Position gp : set) {
                int r = gp.getRow(), c = gp.getColumn();
                if (!inBounds(r, c) || bs.getMap()[r][c] == '#')
                    continue;

                if (anyVisible) {
                    if (!BeliefState.isVisible(r, c, pr, pc))
                        continue;
                }

                int idx = id(r, c);
                double val = p[g][idx];
                if (val <= 0.0)
                    val = 1.0;

                tmp[g][idx] = val;
                sum += val;

                if (++scanned >= 320)
                    break;
            }

            if (sum <= 1e-12) {
                resetFromBeliefUniform(bs, g);
                return;
            }

            double inv = 1.0 / sum;
            for (int i = 0; i < n; i++) {
                p[g][i] = tmp[g][i] * inv;
            }
        }

        private void predictOneStep(BeliefState bs, int g, double[] src, double[] dst) {
            Arrays.fill(dst, 0.0);
            char[][] map = bs.getMap();

            for (int idx = 0; idx < n; idx++) {
                double mass = src[idx];
                if (mass <= 0.0)
                    continue;

                int r = idx / cols;
                int c = idx % cols;
                if (map[r][c] == '#')
                    continue;

                int[] nbr = neighbors(map, r, c);
                int deg = nbr[4];
                if (deg == 0) {
                    dst[idx] += mass;
                    continue;
                }

                int bestD = Integer.MAX_VALUE;
                for (int k = 0; k < deg; k++)
                    bestD = Math.min(bestD, distToPac[nbr[k]]);
                int chaseCount = 0;
                for (int k = 0; k < deg; k++)
                    if (distToPac[nbr[k]] == bestD)
                        chaseCount++;
                if (chaseCount == 0)
                    chaseCount = deg;

                double mChase = mass * pChase;
                double mRand = mass * (1.0 - pChase);

                double shareRand = mRand / deg;
                for (int k = 0; k < deg; k++)
                    dst[nbr[k]] += shareRand;

                double shareChase = mChase / chaseCount;
                for (int k = 0; k < deg; k++)
                    if (distToPac[nbr[k]] == bestD)
                        dst[nbr[k]] += shareChase;
            }
        }

        private void buildRiskMap(BeliefState bs) {
            Arrays.fill(risk, 0.0);
            Arrays.fill(occ, 0.0);

            double progress = estimateProgress(bs);
            double eps = baseEps * (1.2 - progress);

            double[] prodSafe = new double[n];
            Arrays.fill(prodSafe, 1.0);

            for (int g = 0; g < G; g++) {
                if (bs.getCompteurPeur(g) > 0)
                    continue;

                Arrays.fill(occ, 0.0);

                for (int i = 0; i < n; i++) {
                    workA[i] = p[g][i];
                }
                Arrays.fill(workB, 0.0);

                double weight = 1.0;
                double[] bufA = workA;
                double[] bufB = workB;

                for (int t = 0; t <= H; t++) {
                    for (int i = 0; i < n; i++) {
                        double add = bufA[i] * weight;
                        if (add > 0.0) {
                            double v = occ[i] + add;
                            occ[i] = (v > 1.0) ? 1.0 : v;
                        }
                    }
                    if (t == H)
                        break;

                    predictOneStep(bs, g, bufA, bufB);

                    double[] tmpSwap = bufA;
                    bufA = bufB;
                    bufB = tmpSwap;

                    weight *= gamma;
                }

                for (int i = 0; i < n; i++) {
                    double o = occ[i];
                    if (o <= 0.0)
                        continue;

                    int d = distToPac[i];
                    double epsLocal = eps;

                    if (d <= 4)
                        epsLocal *= 0.35;
                    else if (d <= 7)
                        epsLocal *= 0.65;
                    else if (d >= 12)
                        epsLocal *= 1.6;

                    if (o <= epsLocal)
                        continue;

                    if (o > 1.0)
                        o = 1.0;
                    prodSafe[i] *= (1.0 - o);
                }
            }

            for (int i = 0; i < n; i++) {
                double r = 1.0 - prodSafe[i];
                if (r < 0.0)
                    r = 0.0;
                if (r > 1.0)
                    r = 1.0;
                risk[i] = r;
            }
        }

        private void bfsDistFromPacman(BeliefState bs) {
            final int INF = 1_000_000;
            Arrays.fill(distToPac, INF);

            char[][] map = bs.getMap();
            Position pac = bs.getPacmanPosition();
            int sr = pac.getRow(), sc = pac.getColumn();

            stamp++;
            if (stamp == Integer.MAX_VALUE) {
                Arrays.fill(seen, 0);
                stamp = 1;
            }

            int head = 0, tail = 0;
            int s = id(sr, sc);
            q[tail++] = s;
            distToPac[s] = 0;
            seen[s] = stamp;

            while (head < tail) {
                int u = q[head++];
                int ur = u / cols, uc = u % cols;
                int nd = distToPac[u] + 1;

                if (ur > 0 && map[ur - 1][uc] != '#')
                    tail = tryPush(ur - 1, uc, nd, tail);
                if (ur + 1 < rows && map[ur + 1][uc] != '#')
                    tail = tryPush(ur + 1, uc, nd, tail);
                if (uc > 0 && map[ur][uc - 1] != '#')
                    tail = tryPush(ur, uc - 1, nd, tail);
                if (uc + 1 < cols && map[ur][uc + 1] != '#')
                    tail = tryPush(ur, uc + 1, nd, tail);
            }
        }

        private int tryPush(int r, int c, int nd, int tail) {
            int v = id(r, c);
            if (seen[v] == stamp)
                return tail;
            seen[v] = stamp;
            distToPac[v] = nd;

            if (tail >= q.length)
                return tail;

            q[tail] = v;
            return tail + 1;
        }

        private int[] neighbors(char[][] map, int r, int c) {
            int[] out = new int[5];
            int deg = 0;
            if (r > 0 && map[r - 1][c] != '#')
                out[deg++] = id(r - 1, c);
            if (r + 1 < rows && map[r + 1][c] != '#')
                out[deg++] = id(r + 1, c);
            if (c > 0 && map[r][c - 1] != '#')
                out[deg++] = id(r, c - 1);
            if (c + 1 < cols && map[r][c + 1] != '#')
                out[deg++] = id(r, c + 1);
            out[4] = deg;
            return out;
        }

        private boolean inBounds(int r, int c) {
            return r >= 0 && c >= 0 && r < rows && c < cols;
        }

        private int id(int r, int c) {
            return r * cols + c;
        }

        private double estimateProgress(BeliefState bs) {
            int g = bs.getNbrOfGommes();
            if (g <= 20)
                return 1.0;
            if (g >= 200)
                return 0.0;
            return 1.0 - (Math.min(200, Math.max(20, g)) - 20) / 180.0;
        }
    }
    
    
    private static LoopInfo detectLoopAdvanced(long currentPosHash) {
       if (currentPosHash == lastPositionHash) {
          samePositionCount++;
       } else {
          samePositionCount = 0;
       }

       int posCount = 0;
       for (Long hash : positionHistory) {
          if (hash == currentPosHash) {
             posCount++;
          }
       }

       int oscillationCount = 0;
       if (actionHistory.size() >= 4) {
          String[] recent = actionHistory.toArray(new String[0]);
          int len = recent.length;
          for (int i = Math.max(0, len - 8); i < len - 3; i++) {
             if (isOpposite(recent[i], recent[i + 1]) &&
                   recent[i].equals(recent[i + 2]) &&
                   recent[i + 1].equals(recent[i + 3])) {
                oscillationCount++;
             }
          }
       }

       int severity = 0;
       if (posCount >= 2)
          severity = 1;
       if (posCount >= 3)
          severity = 2;
       if (posCount >= 4 || oscillationCount >= 2)
          severity = 3;
       if (samePositionCount >= 2)
          severity = Math.max(severity, 2);
       if (samePositionCount >= 3)
          severity = 3;

       boolean inLoop = severity >= 1;

       return new LoopInfo(inLoop, severity);
    }

    private static boolean isOpposite(String a1, String a2) {
       return (a1.equals("UP") && a2.equals("DOWN")) ||
             (a1.equals("DOWN") && a2.equals("UP")) ||
             (a1.equals("LEFT") && a2.equals("RIGHT")) ||
             (a1.equals("RIGHT") && a2.equals("LEFT"));
    }

    private static boolean isOscillatingPattern(String action) {
       if (actionHistory.size() < 3)
          return false;

       String[] recent = actionHistory.toArray(new String[0]);
       int len = recent.length;

       if (len >= 3) {
          String prev1 = recent[len - 1];
          String prev2 = recent[len - 2];
          String prev3 = recent[len - 3];

          if (isOpposite(action, prev1) &&
                action.equals(prev2) &&
                prev1.equals(prev3)) {
             return true;
          }
       }

       return false;
    }

    private static double applyLoopPenaltyAdvanced(double value, String action,
          Position pacPos, BeliefState bs,
          LoopInfo loopInfo) {
       int newRow = pacPos.getRow();
       int newCol = pacPos.getColumn();

       switch (action) {
          case "UP":
             newRow--;
             break;
          case "DOWN":
             newRow++;
             break;
          case "LEFT":
             newCol--;
             break;
          case "RIGHT":
             newCol++;
             break;
       }

       long newPosHash = computePositionHash(newRow, newCol);

       int historyCount = 0;
       for (Long hash : positionHistory) {
          if (hash == newPosHash) {
             historyCount++;
          }
       }

       double basePenalty = 300 * loopInfo.severity;

       if (historyCount > 0) {
          value -= basePenalty * historyCount;
       }

       if (newPosHash == lastPositionHash && loopInfo.severity >= 2) {
          value -= 500;
       }

       double gommeBonus = computeGommeDirectionBonusAdvanced(bs, action, newRow, newCol);
       value += gommeBonus * (1 + loopInfo.severity * 0.5);

       return value;
    }

    private static double computeGommeDirectionBonusAdvanced(BeliefState bs, String action,
          int startRow, int startCol) {
       char[][] map = bs.getMap();
       int size = map.length;

       if (startRow < 0 || startRow >= size || startCol < 0 || startCol >= size) {
          return 0;
       }
       if (map[startRow][startCol] == '#') {
          return 0;
       }

       boolean[][] visited = new boolean[size][size];
       Queue<int[]> queue = new LinkedList<>();
       queue.add(new int[] { startRow, startCol, 0 });
       visited[startRow][startCol] = true;

       double bonus = 0;
       int gommesFound = 0;

       while (!queue.isEmpty() && gommesFound < 5) {
          int[] current = queue.poll();
          int r = current[0], c = current[1], d = current[2];

          if (d > 8)
             continue;

          char cell = map[r][c];
          if (cell == '.') {
             bonus += 40.0 / (d + 1);
             gommesFound++;
          } else if (cell == '*') {
             bonus += 100.0 / (d + 1);
             gommesFound++;
          }

          int[][] directions = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };
          for (int[] dir : directions) {
             int nr = r + dir[0];
             int nc = c + dir[1];
             if (nr >= 0 && nr < size && nc >= 0 && nc < size
                   && map[nr][nc] != '#' && !visited[nr][nc]) {
                visited[nr][nc] = true;
                queue.add(new int[] { nr, nc, d + 1 });
             }
          }
       }

       return bonus;
    }

    private static int detectLongCycle() {
        if (actionHistory.size() < LONG_CYCLE_THRESHOLD) {
            return 0;
        }
        
        String[] history = actionHistory.toArray(new String[0]);
        int len = history.length;

        for (int cycleSize = 6; cycleSize <= 30; cycleSize++) {
            if (len < cycleSize * 2) continue;
            
            boolean isCycle = true;
            for (int i = 0; i < cycleSize; i++) {
                if (! history[len - cycleSize + i].equals(history[len - cycleSize * 2 + i])) {
                    isCycle = false;
                    break;
                }
            }
            
            if (isCycle) {
                return cycleSize;
            }
        }
        
        return 0;
    }

    private static int detectFuzzyCycle() {
        if (actionHistory.size() < 20) {
            return 0;
        }
        
        String[] history = actionHistory.toArray(new String[0]);
        int len = history.length;

        for (int cycleSize = 12; cycleSize <= 30; cycleSize++) {
            if (len < cycleSize * 2) continue;
            
            int differences = 0;
            int tolerance = Math.max(1, cycleSize / 10); // 10% de tolérance
            
            for (int i = 0; i < cycleSize; i++) {
                if (!  history[len - cycleSize + i].equals(history[len - cycleSize * 2 + i])) {
                    differences++;
                    if (differences > tolerance) {
                        break;
                    }
                }
            }
            
            if (differences <= tolerance) {
                return cycleSize; // Cycle détecté avec tolérance
            }
        }
        
        return 0;
    }

    private static class ZoneInfo {
        long minRow, maxRow, minCol, maxCol;
        long centerRow, centerCol;
        
        ZoneInfo(long minRow, long maxRow, long minCol, long maxCol) {
            this.minRow = minRow;
            this.maxRow = maxRow;
            this.minCol = minCol;
            this.maxCol = maxCol;
            this.centerRow = (minRow + maxRow) / 2;
            this.centerCol = (minCol + maxCol) / 2;
        }
    }

    private static ZoneInfo computeStagnationZone() {
        if (positionHistory.size() < 30) return null;
        
        long minRow = Long.MAX_VALUE, maxRow = Long.MIN_VALUE;
        long minCol = Long.MAX_VALUE, maxCol = Long.MIN_VALUE;
        
        for (Long hash : positionHistory) {
            long row = hash / 1000;
            long col = hash % 1000;
            minRow = Math.min(minRow, row);
            maxRow = Math.max(maxRow, row);
            minCol = Math.min(minCol, col);
            maxCol = Math.max(maxCol, col);
        }
        
        long rowSpan = maxRow - minRow;
        long colSpan = maxCol - minCol;
        
        if (rowSpan <= 8 && colSpan <= 8) {
            return new ZoneInfo(minRow, maxRow, minCol, maxCol);
        }
        
        return null;
    }

    private static String findEscapeDirection(BeliefState bs, ZoneInfo zone, Plans plans) {
        Position pacPos = bs.getPacmanPosition();
        int pr = pacPos.getRow(), pc = pacPos.getColumn();

        long deltaRow = pr - zone.centerRow;
        long deltaCol = pc - zone.centerCol;

        String[] escapeActions = new String[4];
        int escapeCount = 0;

        if (deltaRow < 0) {
            escapeActions[escapeCount++] = "UP"; // S'éloigner vers le haut
        } else if (deltaRow > 0) {
            escapeActions[escapeCount++] = "DOWN"; // S'éloigner vers le bas
        }
        
        if (deltaCol < 0) {
            escapeActions[escapeCount++] = "LEFT"; // S'éloigner vers la gauche
        } else if (deltaCol > 0) {
            escapeActions[escapeCount++] = "RIGHT"; // S'éloigner vers la droite
        }

        if (Math.abs(deltaRow) > Math.abs(deltaCol)) {

            escapeActions[escapeCount++] = "LEFT";
            escapeActions[escapeCount++] = "RIGHT";
        } else {

            escapeActions[escapeCount++] = "UP";
            escapeActions[escapeCount++] = "DOWN";
        }

        char[][] map = bs.getMap();
        int size = map.length;
        
        for (int i = 0; i < escapeCount; i++) {
            String action = escapeActions[i];
            if (action == null) continue;

            boolean actionExists = false;
            for (int p = 0; p < plans.size(); p++) {
                if (plans.getAction(p).get(0).equals(action)) {
                    actionExists = true;
                    break;
                }
            }
            
            if (!actionExists) continue;

            int nr = pr, nc = pc;
            switch (action) {
                case "UP":     nr--; break;
                case "DOWN":  nr++; break;
                case "LEFT":  nc--; break;
                case "RIGHT": nc++; break;
            }

            if (nr < 0 || nr >= size || nc < 0 || nc >= size || map[nr][nc] == '#') {
                continue;
            }

            if (nr < zone.minRow || nr > zone.maxRow || nc < zone.minCol || nc > zone.maxCol) {
                return action;
            }
        }

        String bestEscape = null;
        double maxDist = -1;
        
        for (String action : new String[]{"UP", "DOWN", "LEFT", "RIGHT"}) {
            boolean actionExists = false;
            for (int p = 0; p < plans.size(); p++) {
                if (plans.getAction(p).get(0).equals(action)) {
                    actionExists = true;
                    break;
                }
            }
            
            if (!actionExists) continue;
            
            int nr = pr, nc = pc;
            switch (action) {
                case "UP":    nr--; break;
                case "DOWN":  nr++; break;
                case "LEFT":  nc--; break;
                case "RIGHT": nc++; break;
            }
            
            if (nr < 0 || nr >= size || nc < 0 || nc >= size || map[nr][nc] == '#') {
                continue;
            }
            
            double dist = Math.sqrt(Math.pow(nr - zone.centerRow, 2) + Math.pow(nc - zone.centerCol, 2));
            if (dist > maxDist) {
                maxDist = dist;
                bestEscape = action;
            }
        }
        
        if (bestEscape != null) {

        }
        
        return bestEscape;
    }

    private static boolean isStagnating() {
        if (positionHistory.size() < 30) return false;

        long minRow = Long.MAX_VALUE, maxRow = Long.MIN_VALUE;
        long minCol = Long.MAX_VALUE, maxCol = Long.MIN_VALUE;
        
        for (Long hash : positionHistory) {
            long row = hash / 1000;
            long col = hash % 1000;
            
            minRow = Math.min(minRow, row);
            maxRow = Math.max(maxRow, row);
            minCol = Math.min(minCol, col);
            maxCol = Math. max(maxCol, col);
        }

        long rowSpan = maxRow - minRow;
        long colSpan = maxCol - minCol;

        if (rowSpan <= 8 && colSpan <= 8) {
            return true;
        }
        
        return false;
    }

    private static boolean isPartOfCycle(String action, int cycleSize) {
        if (actionHistory.size() < cycleSize) return false;
        
        String[] history = actionHistory.toArray(new String[0]);
        String expectedAction = history[history.length - cycleSize];
        return action.equals(expectedAction);
    }

    private static String findBestGommeDirection(BeliefState bs) {
       Position pacman = bs.getPacmanPosition();
       char[][] map = bs.getMap();
       int size = map.length;
       int pr = pacman.getRow();
       int pc = pacman.getColumn();

       boolean[][] visited = new boolean[size][size];
       Queue<int[]> queue = new LinkedList<>();

       String[] dirNames = { "UP", "DOWN", "LEFT", "RIGHT" };
       int[][] dirDeltas = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

       visited[pr][pc] = true;

       for (int d = 0; d < 4; d++) {
          int nr = pr + dirDeltas[d][0];
          int nc = pc + dirDeltas[d][1];
          if (nr >= 0 && nr < size && nc >= 0 && nc < size
                && map[nr][nc] != '#' && !visited[nr][nc]) {
             visited[nr][nc] = true;
             queue.add(new int[] { nr, nc, 1, d });
          }
       }

       while (!queue.isEmpty()) {
          int[] current = queue.poll();
          int r = current[0], c = current[1], dist = current[2], firstDir = current[3];

          char cell = map[r][c];
          if (cell == '.' || cell == '*') {
             return dirNames[firstDir];
          }

          if (dist > 20)
             continue;

          for (int d = 0; d < 4; d++) {
             int nr = r + dirDeltas[d][0];
             int nc = c + dirDeltas[d][1];
             if (nr >= 0 && nr < size && nc >= 0 && nc < size
                   && map[nr][nc] != '#' && !visited[nr][nc]) {
                visited[nr][nc] = true;
                queue.add(new int[] { nr, nc, dist + 1, firstDir });
             }
          }
       }

       return null;
    }

    private static double computeGommeDistance(BeliefState bs) {
        Position pacman = bs.getPacmanPosition();
        char[][] map = bs.getMap();
        int size = map.length;

        boolean[][] visited = new boolean[size][size];
        Queue<int[]> queue = new LinkedList<>();
        queue.add(new int[] { pacman.getRow(), pacman.getColumn(), 0 });
        visited[pacman.getRow()][pacman.getColumn()] = true;

        while (!queue.isEmpty()) {
            int[] current = queue.poll();
            int r = current[0], c = current[1], d = current[2];

            char cell = map[r][c];
            if (cell == '.' || cell == '*') {
                return d;
            }

            if (d > 15)
                continue;

            int[][] directions = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };
            for (int[] dir : directions) {
                int nr = r + dir[0];
                int nc = c + dir[1];
                if (nr >= 0 && nr < size && nc >= 0 && nc < size
                        && map[nr][nc] != '#' && !visited[nr][nc]) {
                    visited[nr][nc] = true;
                    queue.add(new int[] { nr, nc, d + 1 });
                }
            }
        }

        return 50;
    }

    private static double computeSuperGommeDistance(BeliefState bs) {
        Position pacman = bs.getPacmanPosition();
        char[][] map = bs.getMap();
        int size = map.length;

        boolean[][] visited = new boolean[size][size];
        Queue<int[]> queue = new LinkedList<>();
        queue.add(new int[] { pacman.getRow(), pacman.getColumn(), 0 });
        visited[pacman.getRow()][pacman.getColumn()] = true;

        while (!queue.isEmpty()) {
            int[] current = queue.poll();
            int r = current[0], c = current[1], d = current[2];

            if (map[r][c] == '*') {
                return d;
            }

            if (d > 20)
                continue;

            int[][] directions = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };
            for (int[] dir : directions) {
                int nr = r + dir[0];
                int nc = c + dir[1];
                if (nr >= 0 && nr < size && nc >= 0 && nc < size
                        && map[nr][nc] != '#' && !visited[nr][nc]) {
                    visited[nr][nc] = true;
                    queue.add(new int[] { nr, nc, d + 1 });
                }
            }
        }

        return 100;
    }


    private static void updateHistory(long posHash, String action) {
       positionHistory.addLast(posHash);
       if (positionHistory.size() > HISTORY_SIZE) {
          positionHistory.removeFirst();
       }

       actionHistory.addLast(action);
       if (actionHistory.size() > HISTORY_SIZE) {
          actionHistory.removeFirst();
       }

       lastPositionHash = posHash;
       lastAction = action;
    }

    private static long computePositionHash(int row, int col) {
       return row * 1000L + col;
    }

    private static boolean isImmediateDeath(Result result) {
       if (result.size() == 0)
          return true;

       for (int i = 0; i < result.size(); i++) {
          BeliefState bs = result.getBeliefState(i);
          if (bs.getLife() > 0) {
             return false;
          }
       }
       return true;
    }
    
    private static long computeStateHash(BeliefState bs) {
       Position pos = bs.getPacmanPosition();
       int pr = pos.getRow(), pc = pos.getColumn();

       long hash = pr * 10000L + pc * 100L;
       hash += bs.getScore();
       hash += bs.getNbrOfGommes() * 1000000L;

       int riskQ = (int) Math.min(255, Math.max(0, ghostTracker.riskAt(pr, pc) * 255.0));
       hash += riskQ * 1000000000L;

       char[][] map = bs.getMap();
       int n = map.length;
       double near = 0.0;
       if (pr > 0 && map[pr - 1][pc] != '#')
          near = Math.max(near, ghostTracker.riskAt(pr - 1, pc));
       if (pr + 1 < n && map[pr + 1][pc] != '#')
          near = Math.max(near, ghostTracker.riskAt(pr + 1, pc));
       if (pc > 0 && map[pr][pc - 1] != '#')
          near = Math.max(near, ghostTracker.riskAt(pr, pc - 1));
       if (pc + 1 < n && map[pr][pc + 1] != '#')
          near = Math.max(near, ghostTracker.riskAt(pr, pc + 1));
       int nearQ = (int) Math.min(255, Math.max(0, near * 255.0));
       hash += nearQ * 100000000000L;

       return hash;
    }
    
    private static double computeMobilityPenalty(BeliefState bs) {
       Position pacman = bs.getPacmanPosition();
       char[][] map = bs.getMap();
       int r = pacman.getRow();
       int c = pacman.getColumn();
       int size = map.length;

       int freeDirections = 0;
       if (r > 0 && map[r - 1][c] != '#')
          freeDirections++;
       if (r < size - 1 && map[r + 1][c] != '#')
          freeDirections++;
       if (c > 0 && map[r][c - 1] != '#')
          freeDirections++;
       if (c < size - 1 && map[r][c + 1] != '#')
          freeDirections++;

       if (freeDirections <= 1) {
          double ghostDist = getClosestGhostDistance(bs);
          if (ghostDist < 4) {
             return MOBILITY_PENALTY * 3;
          }
          return MOBILITY_PENALTY;
       }

       return 0;
    }


    private static double trapPenaltyAfterAction(BeliefState bs, String action) {
       Position p = bs.getPacmanPosition();
       int r = p.getRow(), c = p.getColumn();
       int nr = r, nc = c;
       switch (action) {
          case "UP":
             nr--;
             break;
          case "DOWN":
             nr++;
             break;
          case "LEFT":
             nc--;
             break;
          case "RIGHT":
             nc++;
             break;
       }

       char[][] map = bs.getMap();
       int n = map.length;
       if (nr < 0 || nc < 0 || nr >= n || nc >= n || map[nr][nc] == '#')
          return 1e6;

       int exits = 0;
       if (nr > 0 && map[nr - 1][nc] != '#')
          exits++;
       if (nr + 1 < n && map[nr + 1][nc] != '#')
          exits++;
       if (nc > 0 && map[nr][nc - 1] != '#')
          exits++;
       if (nc + 1 < n && map[nr][nc + 1] != '#')
          exits++;

       int br = nr, bc = nc;
       switch (action) {
          case "UP":
             br++;
             break;
          case "DOWN":
             br--;
             break;
          case "LEFT":
             bc++;
             break;
          case "RIGHT":
             bc--;
             break;
       }
       double riskBehind = ghostTracker.riskAt(br, bc);

       int fr1r = nr, fr1c = nc;
       int fr2r = nr, fr2c = nc;
       switch (action) {
          case "UP":
             fr1r--;
             fr2r -= 2;
             break;
          case "DOWN":
             fr1r++;
             fr2r += 2;
             break;
          case "LEFT":
             fr1c--;
             fr2c -= 2;
             break;
          case "RIGHT":
             fr1c++;
             fr2c += 2;
             break;
       }
       double riskFront = Math.max(
             ghostTracker.riskAt(fr1r, fr1c),
             0.85 * ghostTracker.riskAt(fr2r, fr2c));

       if (exits <= 2 && riskBehind > 0.08 && riskFront > 0.08) {
          return 1200.0 * (riskBehind + riskFront) * (3 - exits);
       }

       if (exits == 2 && riskBehind > 0.12) {
          return 700.0 * riskBehind;
       }

       if (exits <= 1 && (riskBehind > 0.05 || riskFront > 0.05)) {
          return 2000.0;
       }

       return 0.0;
    }

    private static double getClosestGhostDistance(BeliefState bs) {
       Position pacman = bs.getPacmanPosition();
       double minDist = Double.MAX_VALUE;

       for (int g = 0; g < bs.getNbrOfGhost(); g++) {
          if (bs.getCompteurPeur(g) > 0)
             continue;

          TreeSet<Position> ghostPositions = bs.getGhostPositions(g);
          if (ghostPositions == null)
             continue;

          for (Position ghostPos : ghostPositions) {
             double dist = manhattanDistance(pacman, ghostPos);
             minDist = Math.min(minDist, dist);
          }
       }

       return minDist;
    }

    private static double manhattanDistance(Position a, Position b) {
       return Math.abs(a.getRow() - b.getRow()) + Math.abs(a.getColumn() - b.getColumn());
    }
    

    private static double computeGhostDanger_Aplus(BeliefState bs) {
       Position p = bs.getPacmanPosition();
       int r = p.getRow(), c = p.getColumn();

       double here = ghostTracker.riskAt(r, c);
       double near = 0.0;

       char[][] map = bs.getMap();
       int n = map.length;

       if (r > 0 && map[r - 1][c] != '#')
          near = Math.max(near, ghostTracker.riskAt(r - 1, c));
       if (r + 1 < n && map[r + 1][c] != '#')
          near = Math.max(near, ghostTracker.riskAt(r + 1, c));
       if (c > 0 && map[r][c - 1] != '#')
          near = Math.max(near, ghostTracker.riskAt(r, c - 1));
       if (c + 1 < n && map[r][c + 1] != '#')
          near = Math.max(near, ghostTracker.riskAt(r, c + 1));

       double risk = Math.max(here, 0.7 * near);
       double factor = (bs.getNbrOfGommes() <= 10) ? 250.0 : 500.0;
return factor * risk;

    }

    private static String findBestSuperGommeDirection(BeliefState bs) {
       Position pac = bs.getPacmanPosition();
       char[][] map = bs.getMap();
       int n = map.length;
       int pr = pac.getRow(), pc = pac.getColumn();

       boolean[][] vis = new boolean[n][n];
       Queue<int[]> q = new LinkedList<>();

       String[] dirNames = { "UP", "DOWN", "LEFT", "RIGHT" };
       int[][] dirDeltas = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

       vis[pr][pc] = true;

       for (int d = 0; d < 4; d++) {
          int nr = pr + dirDeltas[d][0], nc = pc + dirDeltas[d][1];
          if (nr >= 0 && nc >= 0 && nr < n && nc < n && map[nr][nc] != '#') {
             vis[nr][nc] = true;
             q.add(new int[] { nr, nc, 1, d });
          }
       }

       while (!q.isEmpty()) {
          int[] cur = q.poll();
          int r = cur[0], c = cur[1], dist = cur[2], fd = cur[3];

          if (map[r][c] == '*')
             return dirNames[fd];
          if (dist > 25)
             continue;

          for (int d = 0; d < 4; d++) {
             int nr = r + dirDeltas[d][0], nc = c + dirDeltas[d][1];
             if (nr >= 0 && nc >= 0 && nr < n && nc < n && map[nr][nc] != '#' && !vis[nr][nc]) {
                vis[nr][nc] = true;
                q.add(new int[] { nr, nc, dist + 1, fd });
             }
          }
       }
       return null;
    }

    private static String eatScaredGhostBehind1or2(BeliefState b, Plans plans) {
       if (lastAction == null || lastAction.isEmpty())
          return null;

       String behindAction;
       int dr = 0, dc = 0;
       switch (lastAction) {
          case "UP":
             behindAction = "DOWN";
             dr = +1;
             break;
          case "DOWN":
             behindAction = "UP";
             dr = -1;
             break;
          case "LEFT":
             behindAction = "RIGHT";
             dc = +1;
             break;
          case "RIGHT":
             behindAction = "LEFT";
             dc = -1;
             break;
          default:
             return null;
       }

       Result behindRes = null;
       for (int i = 0; i < plans.size(); i++) {
          if (behindAction.equals(plans.getAction(i).get(0))) {
             behindRes = plans.getResult(i);
             break;
          }
       }
       if (behindRes == null || isImmediateDeath(behindRes))
          return null;

       Position pac = b.getPacmanPosition();
       int pr = pac.getRow(), pc = pac.getColumn();
       char[][] map = b.getMap();
       int n = map.length;

       int r1 = pr + dr, c1 = pc + dc;
       if (r1 < 0 || c1 < 0 || r1 >= n || c1 >= n || map[r1][c1] == '#')
          return null;

       int r2 = r1 + dr, c2 = c1 + dc;
       boolean ok2 = !(r2 < 0 || c2 < 0 || r2 >= n || c2 >= n || map[r2][c2] == '#');

       for (int g = 0; g < b.getNbrOfGhost(); g++) {
          if (b.getCompteurPeur(g) <= 0)
             continue;
          TreeSet<Position> set = b.getGhostPositions(g);
          if (set == null)
             continue;

          for (Position gp : set) {
             int gr = gp.getRow(), gc = gp.getColumn();
             if ((gr == r1 && gc == c1) || (ok2 && gr == r2 && gc == c2)) {
                if (ghostTracker.riskAt(r1, c1) < 0.55)
                   return behindAction;
             }
          }
       }

       return null;
    }
    
    private static boolean isBeingChased(BeliefState bs) {
       if (lastAction == null || lastAction.isEmpty())
          return false;

       Position p = bs.getPacmanPosition();
       int r = p.getRow(), c = p.getColumn();

        int br = r, bc = c;
       switch (lastAction) {
          case "UP":
             br = r + 1;
             bc = c;
             break;
          case "DOWN":
             br = r - 1;
             bc = c;
             break;
          case "LEFT":
             br = r;
             bc = c + 1;
             break;
          case "RIGHT":
             br = r;
             bc = c - 1;
             break;
          default:
             return false;
       }

       double behind1 = ghostTracker.riskAt(br, bc);
       int br2 = br, bc2 = bc;
       switch (lastAction) {
          case "UP":
             br2 = r + 2;
             bc2 = c;
             break;
          case "DOWN":
             br2 = r - 2;
             bc2 = c;
             break;
          case "LEFT":
             br2 = r;
             bc2 = c + 2;
             break;
          case "RIGHT":
             br2 = r;
             bc2 = c - 2;
             break;
       }
       double behind2 = ghostTracker.riskAt(br2, bc2);

        return (behind1 > 0.12) || (behind2 > 0.18);

    }

    private static boolean detectGhostCoordination(BeliefState bs) {
        Position pacPos = bs.getPacmanPosition();
        int pr = pacPos.getRow(), pc = pacPos.getColumn();

        int ghostsInQuadrants = 0;
        boolean[] quadrantOccupied = new boolean[4]; // 0:NE, 1:SE, 2:SW, 3:NW

        for (int dr = -3; dr <= 3; dr++) {
            for (int dc = -3; dc <= 3; dc++) {
                if (dr == 0 && dc == 0) continue; // Pas la position de Pacman

                int r = pr + dr, c = pc + dc;
                if (r < 0 || r >= bs.getMap().length || c < 0 || c >= bs.getMap()[0].length) continue;

                double risk = ghostTracker.riskAt(r, c);
                if (risk > 0.15) { // Fantôme détecté

                    int quadrant = -1;
                    if (dr < 0 && dc > 0) quadrant = 0;      // NE
                    else if (dr > 0 && dc > 0) quadrant = 1; // SE
                    else if (dr > 0 && dc < 0) quadrant = 2; // SW
                    else if (dr < 0 && dc < 0) quadrant = 3; // NW

                    if (quadrant >= 0 && !quadrantOccupied[quadrant]) {
                        quadrantOccupied[quadrant] = true;
                        ghostsInQuadrants++;
                    }
                }
            }
        }

        boolean encirclement = ghostsInQuadrants >= 3;

        boolean linearPattern = checkLinearGhostPattern(bs, pr, pc);

        return encirclement || linearPattern;
    }

    private static boolean checkLinearGhostPattern(BeliefState bs, int pr, int pc) {

        boolean horizontalThreat = false, verticalThreat = false;

        int leftGhosts = 0, rightGhosts = 0;
        for (int dc = 1; dc <= 4; dc++) {
            if (pc - dc >= 0 && ghostTracker.riskAt(pr, pc - dc) > 0.2) leftGhosts++;
            if (pc + dc < bs.getMap()[0].length && ghostTracker.riskAt(pr, pc + dc) > 0.2) rightGhosts++;
        }
        if (leftGhosts >= 2 || rightGhosts >= 2) horizontalThreat = true;

        int upGhosts = 0, downGhosts = 0;
        for (int dr = 1; dr <= 4; dr++) {
            if (pr - dr >= 0 && ghostTracker.riskAt(pr - dr, pc) > 0.2) upGhosts++;
            if (pr + dr < bs.getMap().length && ghostTracker.riskAt(pr + dr, pc) > 0.2) downGhosts++;
        }
        if (upGhosts >= 2 || downGhosts >= 2) verticalThreat = true;

        return horizontalThreat || verticalThreat;
    }

    private static String findEscapeFromCoordination(BeliefState bs, Plans plans) {
        Position pacPos = bs.getPacmanPosition();
        int pr = pacPos.getRow(), pc = pacPos.getColumn();

        String[] directions = {"UP", "DOWN", "LEFT", "RIGHT"};
        double[] escapeScores = new double[4];

        for (int i = 0; i < directions.length; i++) {
            String dir = directions[i];
            int nr = pr, nc = pc;

            switch (dir) {
                case "UP": nr--; break;
                case "DOWN": nr++; break;
                case "LEFT": nc--; break;
                case "RIGHT": nc++; break;
            }

            if (nr < 0 || nr >= bs.getMap().length || nc < 0 || nc >= bs.getMap()[0].length) {
                escapeScores[i] = Double.NEGATIVE_INFINITY;
                continue;
            }

            boolean actionValid = false;
            for (int j = 0; j < plans.size(); j++) {
                if (plans.getAction(j).get(0).equals(dir)) {
                    actionValid = true;
                    break;
                }
            }
            if (!actionValid) {
                escapeScores[i] = Double.NEGATIVE_INFINITY;
                continue;
            }

            double risk = ghostTracker.riskAt(nr, nc);
            double distanceToGhosts = calculateDistanceToNearestGhost(bs, nr, nc);

            escapeScores[i] = distanceToGhosts * 100 - risk * 500;

            if (visitCount != null && nr >= 0 && nr < visitCount.length && nc >= 0 && nc < visitCount[0].length) {
                int visits = visitCount[nr][nc];
                if (visits < 5) escapeScores[i] += 50;
            }
        }

        int bestIndex = 0;
        for (int i = 1; i < escapeScores.length; i++) {
            if (escapeScores[i] > escapeScores[bestIndex]) {
                bestIndex = i;
            }
        }

        return escapeScores[bestIndex] > Double.NEGATIVE_INFINITY ? directions[bestIndex] : null;
    }

    private static double calculateDistanceToNearestGhost(BeliefState bs, int r, int c) {
        double minDistance = Double.MAX_VALUE;

        for (int dr = -5; dr <= 5; dr++) {
            for (int dc = -5; dc <= 5; dc++) {
                int gr = r + dr, gc = c + dc;
                if (gr >= 0 && gr < bs.getMap().length && gc >= 0 && gc < bs.getMap()[0].length) {
                    double risk = ghostTracker.riskAt(gr, gc);
                    if (risk > 0.1) {
                        double distance = Math.sqrt(dr * dr + dc * dc);
                        minDistance = Math.min(minDistance, distance);
                    }
                }
            }
        }

        return minDistance == Double.MAX_VALUE ? 10.0 : minDistance; // Distance par défaut si aucun fantôme
    }

    private static double safetyDistancePenalty(BeliefState bs, String action) {
       Position p = bs.getPacmanPosition();
       int r = p.getRow(), c = p.getColumn();
       int nr = r, nc = c;
       switch (action) {
          case "UP":
             nr--;
             break;
          case "DOWN":
             nr++;
             break;
          case "LEFT":
             nc--;
             break;
          case "RIGHT":
             nc++;
             break;
       }
       char[][] map = bs.getMap();
       int n = map.length;
       if (nr < 0 || nc < 0 || nr >= n || nc >= n || map[nr][nc] == '#')
          return 1e6;

       int safe = 4;

        double localRisk = ghostTracker.riskAt(nr, nc);
       if (localRisk > 0.25)
          safe = 6;

       int exits = 0;
       if (nr > 0 && map[nr - 1][nc] != '#')
          exits++;
       if (nr + 1 < n && map[nr + 1][nc] != '#')
          exits++;
       if (nc > 0 && map[nr][nc - 1] != '#')
          exits++;
       if (nc + 1 < n && map[nr][nc + 1] != '#')
          exits++;
       if (exits <= 2)
          safe += 1;

       int br = nr, bc = nc;
       switch (action) {
          case "UP":
             br++;
             break;
          case "DOWN":
             br--;
             break;
          case "LEFT":
             bc++;
             break;
          case "RIGHT":
             bc--;
             break;
       }
       if (ghostTracker.riskAt(br, bc) > 0.10)
          safe += 1;

       double maxRiskInRadius = maxRiskWithinRadius(bs, nr, nc, safe);
       if (maxRiskInRadius <= 0.0)
          return 0.0;

       return 900.0 * maxRiskInRadius;
    }

    private static double maxRiskWithinRadius(BeliefState bs, int sr, int sc, int R) {
       char[][] map = bs.getMap();
       int n = map.length;

       boolean[][] vis = new boolean[n][n];
       ArrayDeque<int[]> q = new ArrayDeque<>();
       q.add(new int[] { sr, sc, 0 });
       vis[sr][sc] = true;

       double maxRisk = 0.0;

       while (!q.isEmpty()) {
          int[] cur = q.poll();
          int r = cur[0], c = cur[1], d = cur[2];
          maxRisk = Math.max(maxRisk, ghostTracker.riskAt(r, c));
          if (d == R)
             continue;

          if (r > 0 && map[r - 1][c] != '#' && !vis[r - 1][c]) {
             vis[r - 1][c] = true;
             q.add(new int[] { r - 1, c, d + 1 });
          }
          if (r + 1 < n && map[r + 1][c] != '#' && !vis[r + 1][c]) {
             vis[r + 1][c] = true;
             q.add(new int[] { r + 1, c, d + 1 });
          }
          if (c > 0 && map[r][c - 1] != '#' && !vis[r][c - 1]) {
             vis[r][c - 1] = true;
             q.add(new int[] { r, c - 1, d + 1 });
          }
          if (c + 1 < n && map[r][c + 1] != '#' && !vis[r][c + 1]) {
             vis[r][c + 1] = true;
             q.add(new int[] { r, c + 1, d + 1 });
          }
       }
       return maxRisk;
    }

    private static boolean isSuicideMove(BeliefState bs, String action) {
        Position pacPos = bs.getPacmanPosition();
        int r = pacPos.getRow();
        int c = pacPos.getColumn();

        int newR = r, newC = c;
        switch (action) {
            case "UP":    newR = r - 1; break;
            case "DOWN":  newR = r + 1; break;
            case "LEFT":  newC = c - 1; break;
            case "RIGHT": newC = c + 1; break;
        }

        char[][] map = bs.getMap();
        int size = map.length;

        if (newR < 0 || newR >= size || newC < 0 || newC >= size || map[newR][newC] == '#') {
            return false;
        }

        double riskAtNewPos = ghostTracker.riskAt(newR, newC);

        if (riskAtNewPos > 0.75) {
            return true;
        }

        int exits = 0;
        if (newR > 0 && map[newR - 1][newC] != '#') exits++;
        if (newR + 1 < size && map[newR + 1][newC] != '#') exits++;
        if (newC > 0 && map[newR][newC - 1] != '#') exits++;
        if (newC + 1 < size && map[newR][newC + 1] != '#') exits++;

        if (exits <= 1 && riskAtNewPos > 0.45) {
            return true;
        }

        double riskAtCurrentPos = ghostTracker.riskAt(r, c);
        if (riskAtNewPos > 0.55 && riskAtNewPos > riskAtCurrentPos * 1.5) {
            return true;
        }

        return false;
    }

    private static String findSafestAction(BeliefState bs, Plans plans) {

        Position pacPos = bs.getPacmanPosition();
        char[][] map = bs.getMap();
        int size = map.length;

        double minRisk = Double.MAX_VALUE;
        String safestAction = null;

        for (int i = 0; i < plans.size(); i++) {
            String action = plans.getAction(i).get(0);

            int r = pacPos.getRow(), c = pacPos.getColumn();
            switch (action) {
                case "UP":    r--; break;
                case "DOWN":  r++; break;
                case "LEFT":  c--; break;
                case "RIGHT": c++; break;
            }

            if (r < 0 || c < 0 || r >= size || c >= size || map[r][c] == '#') {
                continue;
            }

            double risk = ghostTracker.riskAt(r, c);

            int exits = 0;
            if (r > 0 && map[r - 1][c] != '#') exits++;
            if (r + 1 < size && map[r + 1][c] != '#') exits++;
            if (c > 0 && map[r][c - 1] != '#') exits++;
            if (c + 1 < size && map[r][c + 1] != '#') exits++;

            if (exits <= 1) {
                risk += 0.3;
            }

            if (risk < minRisk) {
                minRisk = risk;
                safestAction = action;
            }
        }

        return safestAction;
    }

    private static int estimateLifeAfter(Result result) {
        int min = Integer.MAX_VALUE;
        for (int i = 0; i < result.size(); i++) {
            min = Math.min(min, result.getBeliefState(i).getLife());
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    public static void initGame() {
        totalGommesEaten = 0;
        totalGhostsEaten = 0;
        totalDeaths = 0;
        totalSuperGommesUsed = 0;
        gameStartTime = System.currentTimeMillis();
        previousLifeCount = 3; // Supposons 3 vies au départ
    }

    public static void printGameStats(BeliefState finalState) {
        long gameTime = System.currentTimeMillis() - gameStartTime;

        System.err.println("\n═══════════════════════════════════");
        System.err.println("       STATISTIQUES DE PARTIE");
        System.err.println("═══════════════════════════════════");
        System.err.println("Score final        : " + finalState.getScore());
        System.err.println("Gommes mangées     : " + totalGommesEaten + "/200");
        System.err.println("Fantômes mangés    : " + totalGhostsEaten);
        System.err.println("Morts              : " + totalDeaths);
        System.err.println("Super-gommes       : " + totalSuperGommesUsed + "/4");
        System.err.println("Temps total        : " + (gameTime / 1000.0) + "s");
        System.err.println("Actions            : " + moveCounter);
        System.err.println("Efficacité gommes  : " + String.format("%.1f", (100.0 * totalGommesEaten / 200)) + "%");
        System.err.println("═══════════════════════════════════\n");
    }

    private static String getGamePhase(BeliefState bs) {
        int gommes = bs.getNbrOfGommes();
        int totalGommes = 200; // Ajuster selon votre carte

        double progress = 1.0 - (gommes / (double) totalGommes);

        if (progress < 0.3) return "EARLY";      // 0-30% : Début
        if (progress < 0.7) return "MIDDLE";     // 30-70% : Milieu
        if (progress < 0.9) return "LATE";       // 70-90% : Fin
        return "ENDGAME";                         // 90-100% : End-game
    }

    private static String shouldTurnAroundForScaredGhost(BeliefState b, String lastMove) {
        if (lastMove == null || lastMove.isEmpty()) return null;
        
        Position pacPos = b.getPacmanPosition();
        int pr = pacPos.getRow(), pc = pacPos.getColumn();
        char[][] map = b.getMap();
        int n = map.length;

        int br = pr, bc = pc;
        String behindAction = "";
        
        switch (lastMove) {
            case "UP":    br++; behindAction = "DOWN"; break;
            case "DOWN":   br--; behindAction = "UP"; break;
            case "LEFT":  bc++; behindAction = "RIGHT"; break;
            case "RIGHT":  bc--; behindAction = "LEFT"; break;
            default:  return null;
        }
        
        if (br < 0 || bc < 0 || br >= n || bc >= n || map[br][bc] == '#') {
            return null;
        }

        for (int g = 0; g < b.getNbrOfGhost(); g++) {
            int fearCounter = b.getCompteurPeur(g);
            
            if (fearCounter <= 5) continue; // Ignorer si bientôt fini
            
            TreeSet<Position> ghostPos = b.getGhostPositions(g);
            if (ghostPos == null) continue;
            
            for (Position gp : ghostPos) {
                if (gp.getRow() == br && gp.getColumn() == bc) {

                    System.err.println("  👻 DEMI-TOUR AUTOMATIQUE :  " + behindAction + " (fantôme effrayé à 1 case)");
                    return behindAction;
                }
            }
        }
        
        return null;
    }

    private static boolean shouldEatSuperGomme(BeliefState bs) {
        Position pacPos = bs.getPacmanPosition();
        char[][] map = bs.getMap();
        int pr = pacPos.getRow(), pc = pacPos.getColumn();

        if (map[pr][pc] != '*') return false;

        int scaredGhosts = 0;
        int totalGhosts = bs.getNbrOfGhost();
        
        for (int g = 0; g < totalGhosts; g++) {
            if (bs.getCompteurPeur(g) > 10) { // Au moins 10 ticks restants
                scaredGhosts++;
            }
        }

        if (scaredGhosts > 0) {
            System.err.println("  🚫 Super-gomme bloquée : " + scaredGhosts + " fantôme(s) déjà effrayé(s)");
            return false;
        }

        double currentRisk = ghostTracker.riskAt(pr, pc);
        if (currentRisk > 0.15) {
            return true; // Manger pour se protéger
        }

        int superGommes = bs.getNbrOfSuperGommes();
        int gommes = bs.getNbrOfGommes();

        if (superGommes == 1 && gommes <= 60) {
            return true; // Ne pas garder la dernière trop longtemps
        }

        if (gommes <= 30) {
            return true; // Ne pas garder pour plus tard
        }

        if (isBeingChased(bs)) {
            System.err.println("  ⭐ Manger super-gomme :  CHASSÉ !");
            return true; // Manger pour inverser la situation
        }

        double maxRiskNearby = 0.0;
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                int r = pr + dr, c = pc + dc;
                if (r >= 0 && c >= 0 && r < map.length && c < map[0].length) {
                    maxRiskNearby = Math.max(maxRiskNearby, ghostTracker.riskAt(r, c));
                }
            }
        }

        if (maxRiskNearby > 0.25) {
            return true; // Zone dangereuse, manger par précaution
        }

        return false;
    }


    private static void initSpatialMemory(BeliefState bs) {
        char[][] map = bs.getMap();
        int size = map.length;

        if (visitCount == null || visitCount.length != size) {
            visitCount = new int[size][size];
        }
    }

    private static String findSafestGommeDirection(BeliefState bs) {
        Position pacman = bs.getPacmanPosition();
        char[][] map = bs.getMap();
        int size = map.length;
        int pr = pacman.getRow(), pc = pacman.getColumn();

        class SearchNode {
            int row, col, dist, firstDir;
            double cumulativeRisk;
            
            SearchNode(int row, int col, int dist, int firstDir, double cumulativeRisk) {
                this.row = row;
                this.col = col;
                this.dist = dist;
                this.firstDir = firstDir;
                this.cumulativeRisk = cumulativeRisk;
            }

            double priority() {




                return dist + cumulativeRisk * 10.0;
            }
        }

        boolean[][] visited = new boolean[size][size];
        PriorityQueue<SearchNode> queue = new PriorityQueue<>(
            (a, b) -> Double.compare(a.priority(), b.priority())
        );

        String[] dirNames = {"UP", "DOWN", "LEFT", "RIGHT"};
        int[][] dirDeltas = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

        visited[pr][pc] = true;

        for (int d = 0; d < 4; d++) {
            int nr = pr + dirDeltas[d][0];
            int nc = pc + dirDeltas[d][1];
            
            if (nr >= 0 && nr < size && nc >= 0 && nc < size
                    && map[nr][nc] != '#' && !visited[nr][nc]) {
                visited[nr][nc] = true;
                double risk = ghostTracker.riskAt(nr, nc);
                queue.add(new SearchNode(nr, nc, 1, d, risk));
            }
        }

        while (!queue. isEmpty()) {
            SearchNode current = queue.poll();
            int r = current.row;
            int c = current.col;
            int dist = current.dist;
            int firstDir = current.firstDir;
            double cumulRisk = current.cumulativeRisk;

            char cell = map[r][c];

            if (cell == '.' || cell == '*') {
                double cellRisk = ghostTracker.riskAt(r, c);

                int gommes = bs.getNbrOfGommes();

                double riskThreshold;
                if (gommes <= 10) {
                    riskThreshold = 0.40; // End-game :  accepter plus de risque
                } else if (gommes <= 30) {
                    riskThreshold = 0.30;
                } else {
                    riskThreshold = 0.25; // Début :  très prudent
                }




                if (cellRisk < riskThreshold || 
                    (dist < 5 && cellRisk < 0.35) ||
                    gommes <= 10) {
                    
                    return dirNames[firstDir];
                }
            }

            if (dist > 30) continue;

            for (int d = 0; d < 4; d++) {
                int nr = r + dirDeltas[d][0];
                int nc = c + dirDeltas[d][1];
                
                if (nr >= 0 && nr < size && nc >= 0 && nc < size
                        && map[nr][nc] != '#' && !visited[nr][nc]) {
                    visited[nr][nc] = true;
                    double risk = ghostTracker.riskAt(nr, nc);
                    queue.add(new SearchNode(nr, nc, dist + 1, firstDir, cumulRisk + risk));
                }
            }
        }

        System.err.println("⚠️ Aucune gomme sûre → fallback");
        return findBestGommeDirection(bs);
    }

}

