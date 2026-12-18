# Démonstration rejouable : crée un agenda FICTIF et des tâches d'exemple dans l'émulateur (ou un téléphone
# de test branché), puis lance l'application. Tout est effacé et recréé à chaque exécution.
#
# Usage : .\demo\jour-type.ps1            (journée normale)
#         .\demo\jour-type.ps1 -Surcharge (ajoute des tâches pour déclencher la détection de surcharge)
#
# Ne l'exécutez PAS sur votre téléphone personnel : elle crée un calendrier « Agenda démo » et vide la liste de tâches.
param(
    [switch]$Surcharge,
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)
# adb écrit ses messages de succès sur la sortie d'erreur : on ne doit pas s'arrêter dessus (PowerShell 5.1).
$ErrorActionPreference = "Continue"
$tmp = Join-Path $env:TEMP "bras-droit-demo"
New-Item -ItemType Directory -Force $tmp | Out-Null

# Africa/Dakar = UTC+0 : le jour civil de l'application est le jour UTC.
$jour = [DateTime]::SpecifyKind([DateTime]::UtcNow.Date, [DateTimeKind]::Utc)
function Ms([int]$jours, [int]$h, [int]$m = 0) {
    [DateTimeOffset]::new($jour.AddDays($jours).AddHours($h).AddMinutes($m)).ToUnixTimeMilliseconds()
}

# --- Événements fictifs (titre, début, fin, toute la journée) -------------------------------------------------
$evenements = @(
    @("Cours 2nde L", (Ms 0 8), (Ms 0 9 30), 0),
    @("Réunion de la division administrative", (Ms 0 10), (Ms 0 11), 0),
    @("Visioconférence de licence", (Ms 0 10 30), (Ms 0 11 30), 0),
    @("Cours en ligne de sciences de l’éducation", (Ms 0 14), (Ms 0 16), 0),
    @("Semaine du club d’Histoire-Géographie", (Ms 0 0), (Ms 1 0), 1)
)
$sh = @'
#!/system/bin/sh
URI="content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=demo&account_type=LOCAL"
content delete --uri "$URI" --where "account_name='demo'"
content insert --uri "$URI" --bind account_name:s:demo --bind account_type:s:LOCAL --bind name:s:demo --bind calendar_displayName:s:Agenda_demo --bind calendar_color:i:-16770003 --bind calendar_access_level:i:700 --bind visible:i:1 --bind sync_events:i:1 --bind ownerAccount:s:demo --bind calendar_timezone:s:Africa/Dakar
CAL=$(content query --uri content://com.android.calendar/calendars --projection _id --where "account_name='demo'" | sed 's/.*_id=//')
ev() { content insert --uri content://com.android.calendar/events --bind calendar_id:i:$CAL --bind title:s:"$1" --bind dtstart:l:$2 --bind dtend:l:$3 --bind eventTimezone:s:$5 --bind allDay:i:$4; }
'@
foreach ($e in $evenements) {
    $tz = if ($e[3] -eq 1) { "UTC" } else { "Africa/Dakar" }
    $sh += "`nev '$($e[0])' $($e[1]) $($e[2]) $($e[3]) $tz"
}
[IO.File]::WriteAllText("$tmp\agenda.sh", ($sh -replace "`r`n", "`n") + "`n", (New-Object Text.UTF8Encoding $false))

# --- Tâches fictives (titre, catégorie, durée, importance, énergie, échéance en ms ou NULL) ---------------------
$taches = @(
    @("Préparer la séquence de la 2nde L", 1, 90, 5, "ELEVEE", (Ms 0 17)),
    @("Corriger les copies de 3ème", 1, 120, 4, "ELEVEE", (Ms 0 20)),
    @("Valider les congés du service", 2, 45, 4, "MOYENNE", (Ms 0 15)),
    @("Passer au poulailler", 6, 20, 3, "FAIBLE", (Ms 0 18)),
    @("Envoyer le planning du club HG", 5, 30, 3, "MOYENNE", (Ms -1 12)),
    @("Rédiger le chapitre 2 du mémoire", 4, 120, 4, "ELEVEE", (Ms 3 18)),
    @("Réviser le cours de sciences de l’éducation", 3, 60, 3, "MOYENNE", (Ms 1 18)),
    @("Demander le devis de la maison", 7, 30, 2, "FAIBLE", (Ms 5 18))
)
if ($Surcharge) {
    $taches += , @("Rédiger le rapport annuel du personnel", 2, 300, 5, "ELEVEE", (Ms 0 19))
    $taches += , @("Préparer la formation IA des enseignants", 5, 240, 4, "ELEVEE", (Ms 0 19))
    $taches += , @("Ranger les archives du service", 2, 120, 1, "FAIBLE", (Ms 0 19))
}
$maintenantMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$sql = "DELETE FROM tache;`n"
foreach ($t in $taches) {
    $titre = $t[0].Replace("'", "''")
    $sql += "INSERT INTO tache (titre, categorieId, echeanceMs, dureeMinutes, importance, faite, creeLeMs, energie, nbReports) " +
        "VALUES ('$titre', $($t[1]), $($t[5]), $($t[2]), $($t[3]), 0, $($maintenantMs - 172800000), '$($t[4])', 0);`n"
}
[IO.File]::WriteAllText("$tmp\taches.sql", $sql, (New-Object Text.UTF8Encoding $false))

# --- Envoi et exécution --------------------------------------------------------------------------------------
& $Adb shell am force-stop app.brasdroit
& $Adb push "$tmp\agenda.sh" /data/local/tmp/agenda.sh | Out-Null
& $Adb push "$tmp\taches.sql" /data/local/tmp/taches.sql | Out-Null
& $Adb shell pm grant app.brasdroit android.permission.READ_CALENDAR
& $Adb shell sh /data/local/tmp/agenda.sh | Out-Null
& $Adb shell "run-as app.brasdroit sqlite3 databases/bras-droit.db < /data/local/tmp/taches.sql"
& $Adb shell am start -n app.brasdroit/.MainActivity | Out-Null
Write-Output "Démo prête : $($evenements.Count) événements fictifs, $($taches.Count) tâches. Surcharge : $Surcharge"
