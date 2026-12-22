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
