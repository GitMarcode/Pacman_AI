# Script PowerShell pour lancer 50 parties de Pacman et analyser les statistiques

$scores = @()
$times = @()

Write-Host "Lancement de 50 parties de Pacman..." -ForegroundColor Green

for ($i = 1; $i -le 50; $i++) {
    Write-Host "Partie $i/50..." -NoNewline

    # Lancer le jeu et capturer la sortie
    $output = & java -cp src logic.PacManLauncher 2>&1

    # Extraire le score et le temps de la sortie
    $scoreLine = $output | Where-Object { $_ -match "SCORE:\s*(\d+)" }
    $timeLine = $output | Where-Object { $_ -match "TIME:\s*([\d.]+)" }

    if ($scoreLine -match "SCORE:\s*(\d+)") {
        $score = [int]$matches[1]
        $scores += $score
        Write-Host " Score: $score" -ForegroundColor Yellow -NoNewline
    }

    if ($timeLine -match "TIME:\s*([\d.]+)") {
        $time = [double]$matches[1]
        $times += $time
        Write-Host " Time: $([math]::Round($time, 2))s" -ForegroundColor Cyan
    }
}

Write-Host "`nAnalyse des résultats :" -ForegroundColor Green
Write-Host "=" * 50 -ForegroundColor White

# Statistiques des scores
$sortedScores = $scores | Sort-Object
$minScore = ($scores | Measure-Object -Minimum).Minimum
$maxScore = ($scores | Measure-Object -Maximum).Maximum
$avgScore = [math]::Round(($scores | Measure-Object -Average).Average, 2)
$medianScore = if ($sortedScores.Count % 2 -eq 0) {
    ($sortedScores[$sortedScores.Count/2 - 1] + $sortedScores[$sortedScores.Count/2]) / 2
} else {
    $sortedScores[[math]::Floor($sortedScores.Count/2)]
}

# Statistiques des temps
$sortedTimes = $times | Sort-Object
$minTime = [math]::Round(($times | Measure-Object -Minimum).Minimum, 2)
$maxTime = [math]::Round(($times | Measure-Object -Maximum).Maximum, 2)
$avgTime = [math]::Round(($times | Measure-Object -Average).Average, 2)
$medianTime = if ($sortedTimes.Count % 2 -eq 0) {
    [math]::Round(($sortedTimes[$sortedTimes.Count/2 - 1] + $sortedTimes[$sortedTimes.Count/2]) / 2, 2)
} else {
    [math]::Round($sortedTimes[[math]::Floor($sortedTimes.Count/2)], 2)
}

Write-Host "STATISTIQUES DES SCORES :" -ForegroundColor Yellow
Write-Host "  Minimum: $minScore"
Write-Host "  Maximum: $maxScore"
Write-Host "  Moyenne: $avgScore"
Write-Host "  Médiane: $medianScore"

Write-Host "`nSTATISTIQUES DES TEMPS :" -ForegroundColor Cyan
Write-Host "  Minimum: ${minTime}s"
Write-Host "  Maximum: ${maxTime}s"
Write-Host "  Moyenne: ${avgTime}s"
Write-Host "  Médiane: ${medianTime}s"

Write-Host "`nNombre total de parties: $($scores.Count)" -ForegroundColor White
Write-Host "Parties réussies: $($scores.Count)/50" -ForegroundColor Green