# Gesundheits-Assistent

Gesundheitstagebuch für Android, das vollständig offline arbeitet. Kotlin, Jetpack Compose, Material You.

Die App besitzt **keine Internetberechtigung** und schließt ihre Daten von Cloud-Sicherungen aus.

## Funktionen

- **Blutdruck:** Einzelmessungen sowie Tages-, Nacht- und 24-Stunden-Durchschnitt. Durchschnitte werden aus den Einzelmessungen berechnet oder von Hand eingetragen.
- **Blutfette:** LDL, HDL, Triglyceride, Gesamtcholesterin, Lipoprotein(a), Apolipoprotein B
- **Vitamine:** 25-OH-Vitamin D, B12 und weitere
- **Weitere Werte:** Blutzucker, Gewicht, Taille, Größe, Temperatur, Körperfett, Körperwasser, Bewegung, Rauchen, Stuhlgang, Wasserlassen, Notizen und eigene Felder
- **Medikamente:** Einnahmepläne mit Erinnerungen
- **Impfungen:** Angaben wie im Impfausweis, nächste Termine mit Erinnerung, Vergleich mit den STIKO-Empfehlungen für Erwachsene
- **Auswertung:** zoombare Diagramme, Tabellen, Vergleich zweier Zeiträume, BMI, FINDRISC, Herz-Kreislauf-Einordnung, Ziele, Meldungen
- **Import:** CSV, TSV und XLSX mit anpassbaren, speicherbaren Profilen
- **Sicherung:** von Hand oder automatisch in einen Ordner, CSV-Export, Übernahme von Sicherungen der App „Health Assistant“
- **Themen:** Material You, Classic (graue Fenster), angelehnt an die alte App

Die App ist kein Medizinprodukt und ersetzt keine ärztliche Beratung.

## Bauen

```
./gradlew testReleaseUnitTest assembleRelease
```

GitHub Actions baut jede Änderung und legt die APK als Artefakt ab. Ein Tag wie `v1.0.0` erzeugt eine Veröffentlichung mit APK.

`app/dev.keystore` ist ein **öffentlicher Entwicklungsschlüssel**. Er sorgt dafür, dass sich neue Fassungen über alte installieren lassen, beweist aber nicht die Herkunft. Installiere nur APKs aus diesem Repository.

## Aufbau

- `core/` – Rechenkern ohne Android-Abhängigkeit, mit Tests
- `data/` – Speicherung, Sicherung, Erinnerungen
- `ui/` – Oberfläche

## Gesundheitsdaten

Ins Repository gehören keine echten Messwerte. Tests verwenden erfundene Werte, und `.gitignore` sperrt Tabellen, Datenbanken und Sicherungen.

## Referenzbereiche ab 1.2

Auto liefert allgemeine Orientierungswerte für Erwachsene und keine Diagnose oder individuellen Therapieziele. Ohne bekannten Geburtstag wird ein erwachsenes Profil angenommen. Für Kinder sowie bei fehlender belastbarer Vorgabe bleibt die Bewertung leer. Geschlechtsabhängige Bereiche verwenden das gewählte Profil. Indiv übernimmt die Eingabe aus dem Befund für diesen und zukünftige Werte. Alte Messungen ohne gespeicherte Referenz werden nicht nachträglich bewertet. Qualitative Befunde werden im Wortlaut dokumentiert.

Quellen für die Offline-Tabelle in Labs.kt (Dezember 2026)

- MedlinePlus [Laborübersicht](https://medlineplus.gov/ency/article/003468.htm), [Gamma-GT](https://medlineplus.gov/ency/article/003458.htm), [Amylase](https://medlineplus.gov/ency/article/003464.htm), [Bilirubin](https://medlineplus.gov/ency/article/003479.htm), [Ferritin](https://medlineplus.gov/ency/article/003490.htm)
- MedlinePlus [Transferrinsättigung](https://medlineplus.gov/ency/article/003488.htm), [IgG](https://medlineplus.gov/ency/article/003544.htm), [Folat](https://medlineplus.gov/ency/article/003686.htm), [Glukose](https://medlineplus.gov/ency/article/003482.htm), [Triglyceride](https://medlineplus.gov/ency/article/003493.htm)
- MedlinePlus [Blutfette](https://medlineplus.gov/cholesterollevelswhatyouneedtoknow.html), [Vitamin B12](https://medlineplus.gov/ency/article/003705.htm), NIH [Vitamin D](https://ods.od.nih.gov/factsheets/VitaminD-HealthProfessional/)

Bei neuen Plänen sind Erinnerungen und tägliche Bestätigungen optional. Die vier Uhrzeiten des Schemas stehen in den Einstellungen. Beim alten Health-Assistant-Import werden zusammengehörige bestätigte Einträge zu bearbeitbaren Zeiträumen verdichtet. Die Originaldatei bitte separat aufbewahren.

## Medikamentenplan und Diagramme ab 1.3

Die Suche kombiniert Namensteile mit `+` als ODER. Die Sortierung bleibt je Liste gespeichert. Im vierteiligen Schema zeigt die Liste die Summe der vier Teilmengen mal Stärke pro Stück. Für eine Dosisänderung erhält die bisherige Dosierung ein Enddatum, wenn beim Speichern „Neuer Zeitraum“ gewählt wird.

Die Auswertung ordnet Pläne nach Name und Einheit zu. Pro Kalendertag summiert sie die im Zeitraum geplanten Einzelmengen, auch am Tag eines Wechsels. Die Darstellung kann daher am ersten und letzten Tag von einem vollständigen Einnahmetag abweichen. Tage ohne vorgesehenen Termin innerhalb eines bekannten Plans sowie volle Tage zwischen einem expliziten Ende und einem erneuten Beginn gelten als Planpausen. Zwischen unsicheren Altimporten bleiben Lücken. Prozentuale Konzentrationen ohne Mengenangabe, fehlende Stärken und überlappende Pläne werden nicht zu einer Tagesmenge verrechnet.

Der Dosisverlauf ist keine Bestätigung der Einnahme. Vor dem Teilen eines Diagramms prüfen, welche Daten sichtbar sind. Mit „Keines“ wird die Medikamentenkurve wieder ausgeblendet.
