$cp = "target/classes"

# Nettoyage des anciens journaux et sorties
Remove-Item journal-*.txt, *-out.txt -ErrorAction SilentlyContinue

# Fichier vide pour l'entrée du broker (sa console lit System.in)
New-Item -ItemType File -Force vide.txt | Out-Null

# 1. Broker
$broker = Start-Process java -ArgumentList "-cp $cp tickbus.broker.MainBroker" `
    -PassThru -NoNewWindow `
    -RedirectStandardInput "vide.txt" -RedirectStandardOutput "broker-out.txt"
Start-Sleep -Seconds 2

# 2. Cinq terminaux (abonnes AVANT les sources)
$terminaux = @(
    @("T1","SFBT"), @("T2","BIAT"), @("T3","ATB"),
    @("T4","SFBT,BIAT"), @("T5","SFBT,BIAT,ATB")
)
$procT = @()
foreach ($t in $terminaux) {
    $procT += Start-Process java -ArgumentList "-cp $cp tickbus.client.MainTerminal $($t[0]) localhost 5050 $($t[1])" `
        -PassThru -NoNewWindow -RedirectStandardOutput "$($t[0])-out.txt"
}
Start-Sleep -Seconds 3

# 3. Trois sources, 200 cotations chacune
$procS = @()
foreach ($i in 1..3) {
    $procS += Start-Process java -ArgumentList "-cp $cp tickbus.client.MainSource PUB$i localhost 5050 SFBT,BIAT,ATB 50 $i 200" `
        -PassThru -NoNewWindow
}
$procS | Wait-Process
Start-Sleep -Seconds 2

"Sources terminees. Comptage des TICK recus par terminal :"
foreach ($t in $terminaux) {
    $n = (Select-String -Path "$($t[0])-out.txt" -Pattern "stamp=" | Measure-Object).Count
    "{0} ({1}) : {2} cotations" -f $t[0], $t[1], $n
}

# 4. Arret
$procT | Stop-Process -Force -ErrorAction SilentlyContinue
$broker | Stop-Process -Force
"Journaux : journal-BROKER.txt ... voir broker-out.txt pour les stats"