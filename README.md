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

## Herz-Kreislauf-Risiko ab Version 1.4

Die Risikoregion ist Deutschland (moderat). Die App verwendet die publizierten Koeffizienten der europäischen Modelle. Die Rechenwege stehen in `Equations.kt`, die Auswahl und Prüfung der Daten in `Cardio.kt`. Die Ergebnisse sind Schätzungen ohne klinische Validierung dieser App.

- [SCORE2](https://doi.org/10.1093/eurheartj/ehab309) von 40 bis 69 und [SCORE2-OP](https://doi.org/10.1093/eurheartj/ehab312) von 70 bis 89 Jahren.
- [SCORE2-Diabetes](https://doi.org/10.1093/eurheartj/ehad260) für Typ 2 von 40 bis 69 Jahren, nach [ESC 2023](https://doi.org/10.1093/eurheartj/ehad192).
- [LIFE-CVD2](https://doi.org/10.1093/eurjpc/zwae174) in dieser App für 35 bis 39 Jahre bis zum Alter von 80 Jahren. Aus diesem Risiko wird kein LDL-Ziel abgeleitet.
- [ESC/EAS 2025](https://doi.org/10.1093/eurheartj/ehaf190) für die LDL-Risikokategorien. Klinische Sonderfälle können eine direkte Einordnung oder eine individuelle ärztliche Festlegung erfordern. Weitere Risikomodifikatoren werden zur ärztlichen Einordnung angezeigt.

Für die automatische Auswahl verlangt die App Gesamtcholesterin und HDL am gleichen Tag. Sie bevorzugt Praxisblutdruck innerhalb von 90 Tagen vor oder nach dem Befund. Für HbA1c und eGFR gilt bei Bedarf das gleiche Zeitfenster. Das Fenster ist eine Auswahlhilfe der App. Der zuletzt an diesem Tag gültige Raucherstatus kommt aus „Zigaretten pro Tag“. Bei Therapie ist der Stichtag der unbehandelte Befund. Medikamentennamen liefern nur Vorschläge. Eine Behandlung muss im Profil angegeben oder ihr Beginn aus dem Plan gewählt werden.

Die App speichert die Auswahl und das jeweils aktive Modell mit der letzten Risikoklasse lokal. Persönliche Angaben, Sicherungen und Messreihen gehören nie in das Repository.

### Zusätzliche Risikofaktoren ab Version 1.5

Die zweite Bewertungsstufe orientiert sich an Box 1 und den Empfehlungen zur Bildgebung im [ESC/EAS-Update 2025](https://doi.org/10.1093/eurheartj/ehaf190). Sie zeigt bei passenden SCORE2- oder SCORE2-OP-Werten einen Vergleich mit der nächsthöheren Klasse. Das ist eine Anzeigeentscheidung der App. Die Leitlinie enthält keinen pauschalen Aufschlag. Individueller LDL-Wert, ärztlich festgelegte Klasse und automatisches Ziel haben in dieser Reihenfolge Vorrang.

Die App nutzt die letzten Lp(a)-Befunde je Einheit, Größe und Gewicht, Bewegungseinträge der letzten sieben Tage, hs-CRP und den Agatston-Score. Einzelmessungen und Lücken werden bei der Beurteilung einer dauerhaften Entzündung oder von Bewegungsmangel nicht als Beleg gewertet. Eine frühere Angabe zur familiären Vorbelastung muss wegen der abweichenden Altersgrenzen bestätigt werden.

Für die FH-Verdachtsprüfung gelten die [DLCN-Kriterien der ESC/EAS 2019, Tabelle 12](https://doi.org/10.1093/eurheartj/ehz455). Pro Gruppe wird nur der höchste zutreffende Befund ausgewählt. Die App verwendet die LDL-Grundwerte in mg/dl mit Schwellen von 155, 191, 251 und 325. Ein nicht durchgeführter Gentest kann ausdrücklich angegeben werden. Unbekannte Antworten bleiben offen. Der Fragebogen ändert weder die FH-Angabe noch die klinische Risikoklasse automatisch.

### LDL-Ziel und Blutdruck ab Version 1.6

Das Informationssymbol am Ergebnis erklärt die Quelle, Risikoklasse und Grenzwerte. Historische und eingeschränkt aussagekräftige Ergebnisse bleiben Orientierungswerte im Rechner. Die Beispielklasse bei Schlafapnoe verändert weder die Risikoberechnung noch das Ziel. Ärztliche Ziele und Klassen haben Vorrang. Der optionale Befundtext wird mit den übrigen lokalen Angaben auch in der ZIP-Sicherung gespeichert.

Ab 1.6.1 nutzt die historische Schätzung alle geeigneten Tagesmessungen innerhalb von ±365 Tagen um den letzten geeigneten oder manuell gewählten unbehandelten Laborbefund. Die Grenzen zählen mit. Auch Messungen nach Beginn der Lipidsenkung zählen. Fehlen Tagesmessungen, nutzt die App die übrige Quelle mit den meisten Messtagen. Eine ausdrücklich gewählte Praxismessung hat Vorrang. Das Infosymbol zeigt die berücksichtigten systolischen Werte und die Tagesmittel. Gesamtcholesterin und HDL bleiben vom selben Labortag.

Für aktuelle Auswertungen bis heute erweitert die App je Quelle das Zeitfenster von 30 auf 90, 180 und höchstens 365 Tage, bis mindestens zehn Messtage vorliegen. Sie mittelt erst pro Tag und dann über alle Tage des Fensters. Eine manuelle Praxiswert-Auswahl bleibt möglich. Bei weniger als zehn Tagen verwendet die App die ergiebigste verfügbare Quelle und weist auf die eingeschränkte Aussagekraft hin.

Praxismessungen, Tagesmessungen, manuelle Tages- und 24-Stunden-Mittel bleiben getrennt. Automatisch abgeleitete Mittel und einzelne Nachtmessungen zählen nicht erneut. Die Fenster und die Zehn-Tage-Regel sind Auswahlhilfen der App. Die Verwendung von Heimmessungen ist keine validierte Umrechnung in Praxiswerte.

## WearO2 · Filter E

- Die neue Auswertung prüft Sauerstoffabfall, Dauer, zeitversetzte Pulsreaktion und Schlafzeit. Die Info-Taste erklärt die experimentelle Regel und ihre Grenzen.
- Im Tagebuch stehen besonders auffällige, auffällige und nicht gewertete Ereignisse mit Begründung. Manuelle Bewertung und Löschen sind möglich. Beide Diagrammachsen unterstützen die Auswahl der Gruppe.
- Die App speichert die Messabschnitte mit maximal drei Minuten Vorlauf und einer Minute Nachlauf lokal in der bestehenden Datenbank und in der ZIP-Sicherung. Eine geänderte Schlafzeit aktualisiert die Wertung. Unter Einstellungen → Oxymeter können gespeicherte Abschnitte erneut bewertet werden.
- Frühere Nächte bleiben lesbar. Für Filter E die ursprüngliche CSV erneut importieren und das Überschreiben bestätigen. Gelöschte Ereignisse können dabei wieder erscheinen. Manuelle Schlafzeiten und manuelle Bewertungen mit gleichem Ereignisbeginn bleiben erhalten.
- Persönliche Verlaufsbeobachtung. Die Ergebnisse können eine Schlafapnoe weder diagnostizieren noch ausschließen.

Eine Messnacht reicht lokal von Mittag bis Mittag und zählt zum Aufwachdatum. Filter E vergleicht mit dem Median der vorigen 30 Messpaare (120 s). Ein Abfall ab 2 Prozentpunkten startet den Abschnitt, die Rückkehr bis auf einen Punkt unter die Referenz beendet ihn. Für eine Wertung sind mindestens 4 Punkte Abfall, 24 s Dauer und ein Pulsanstieg von mindestens 15 % erforderlich. Pulsreferenz ist der Median der 15 Messungen von 90 bis 30 s vor Beginn. Das Pulsmaximum wird von 20 s vor bis 8 s nach dem ersten Minimum gesucht. Der vollständige Abschnitt muss in der Schlafzeit liegen. Messlücken trennen Abschnitte.

Mindestens zwei von drei Merkmalen bedeuten „Besonders auffällig“ (Minimum ≤ 91 %, Dauer ≥ 40 s, Pulsanstieg ≥ 25 %). Abfälle unter 93 % bleiben auch bei fehlender Qualifikation zur Kontrolle erhalten. Eine manuelle Entscheidung bleibt bei Neubewertung bestehen, außerhalb der Schlafzeit ruht die Wertung. Neue Ereignisse außerhalb gespeicherter Ausschnitte erfordern einen Neuimport. Für beide Betriebssysteme wird dieselbe Regel verwendet.

### WearO2, Blutdruckimport und Alkohol ab Version 1.8

- WearO2 bietet wahlweise die Anzahl je Messnacht oder sekundengenaue, unverbundene Markierungen der Ereignisstarts an. Bereits gespeicherte Ereignisdetails der Version 1.7 werden direkt verwendet; keine Datenbankmigration nötig.
- Die zweite Y-Achse kann WearO2-Nachtsummen oder Einzelereignisse darstellen. In der WearO2-Auswertung lassen sich Alkohol oder Medikamentendosis ergänzen. Beide Diagramme nutzen dieselbe Zeitachse. Einzelereignisse erlauben auch einen minutengenauen Zoom; Antippen zeigt die Sekunden.
- Bis einschließlich 1.8.3 standen Ergänzen und vollständiges Ersetzen zur Wahl. Beim Ersetzen nur vollständige Nachtdateien verwenden: Auch eine neue Nacht ohne qualifiziertes Ereignis ersetzt den alten Zähler und seine Details. Andere Nächte bleiben unverändert. Keine Rohdaten werden gespeichert.
- Beim Blutdruckimport werden identische Messungen (Zeit auf Minuten genau, systolischer und diastolischer Wert, Puls) übersprungen; abweichende Werte zur gleichen Minute bleiben separate Messungen. Die Vorschau der automatisch berechneten Durchschnitte berücksichtigt nun auch bereits vorhandene Messungen. Manuelle Durchschnitte behalten Vorrang.
- Alkohol-Tagesmengen werden in beiden Diagrammen als Balken von 12 Uhr des gewählten Tages bis 12 Uhr des Folgetags dargestellt. Vorhandene Tagesdaten behalten ihr Datum; neue manuelle Einträge werden auf 12 Uhr gesetzt. Fehlende Angaben ergeben eine Lücke, ausdrücklich eingetragene 0 g eine Nulllinie. Die Menge ist eine Tagessumme, keine zeitaufgelöste Trinkmenge.

### WearO2-CSV aus Android und iOS ab Version 1.8.1

Beide Exportformate werden automatisch erkannt. iOS enthält sechs Spalten und verwendet englische Monatsnamen; Android enthält vier Spalten (Zeit, Sauerstoff Stufe, Pulsfrequenz, Bewegung) und verwendet `HH:mm:ss dd/MM/yyyy`. Beide liefern lokale Zeitstempel im Viersekundentakt. Fehlende Messwerte (`--` oder `- -`) unterbrechen die Auswertung.

Die Android-Datei enthält keine O₂- und Pulsalarmspalten. Die Ereignisdetails kennzeichnen diese Zusatzinformationen als „Nicht verfügbar“. Beim Ergänzen identischer Ereignisse bleiben zuvor importierte Alarmangaben erhalten; beim ausdrücklich gewählten vollständigen Ersetzen wird der neu berechnete Stand übernommen. Ereigniskriterien, Datenbank und Sicherungsformat bleiben unverändert.

### Vitamin B12 ab Version 1.8.3

„Vitamin B12“ filtert Gesamt-B12 und Vitamin B12 HoloTC gemeinsam. In Eingabe, Tabelle, Tagebuch und Export bleiben Originalmessungen und Referenzbereiche getrennt. Lila ↑ bedeutet oberhalb, Rot ↓ unterhalb und Grün ✓ innerhalb des jeweiligen Referenzbereichs. Der Info-Knopf erklärt die Farben.

Die voreingestellte HoloTC-Skala für Erwachsene ist eine persönliche Anzeigevorgabe in pmol/l. Unter 35 rot, 35–50 gelb (?), über 50 bis einschließlich 151 grün, über 151 lila. Keine allgemeingültigen klinischen Schwellen. Individuelle Laborgrenzen haben Vorrang. Alte HoloTC-Einträge ohne gültigen Bereich erhalten beim Laden eine Anzeige-Referenz. Keine automatische Umklassifizierung der Messart.

Die Linie verbindet gemessenes Gesamt-B12 (rot) und grobe Schätzungen aus HoloTC × 4 (blau) chronologisch in pmol/l. Das grüne Band zeigt die Gesamt-B12-Referenz. Schätzpunkte dienen nur der visuellen Orientierung. Die Annahme eines festen Anteils von 25 % ist individuell unsicher, siehe [BOND Vitamin B-12 Review](https://doi.org/10.1093/jn/nxy201). Die Bewertung der HoloTC-Werte verwendet ausschließlich die Originalwerte.

### Schlafzeiten ab 1.9.0

- Einzelne O₂-Ereignisse im Tagebuch löschen. Eine erneute Übernahme derselben Messnacht nach Bestätigung ersetzt die Ereignisse vollständig.
- Schlafzeiten unter Alltag bearbeiten. WearO2 schätzt Beginn und Ende aus der Aufzeichnung, anfangs mit +10 und −5 Minuten. Die Korrekturen sind einstellbar. Manuelle Zeiten haben Vorrang.
- Blutdruckimport mit Abfrage für fehlende Nächte. Zeitänderungen aktualisieren automatisch berechnete Mittelwerte. Für vorhandene Blutdruck- und WearO2-Daten ohne Schlafzeiten wird beim Update die gespeicherte Voreinstellung ergänzt.
- Schlafdauer als Balkendiagramm auf beiden Achsen. Mint für Voreinstellung, Hellblau für Oxymeter, Mittelblau für manuelle Eingabe. Alle Quellen zählen im Durchschnitt.
- Vor der Aktualisierung empfiehlt sich eine ZIP-Sicherung. Die Tragedauer liefert eine Schätzung, keine direkte Schlafmessung.

Schlafbalken reichen vom Mittag des Vortags bis Mittag am Aufwachdatum. Ihre Höhe ist die Schlafdauer. Beginn und Ende stehen in den Details. Die Statistik enthält auch die vorbelegten Zeiten und weist darauf hin. Ein Schlafzeitraum pro Aufwachdatum, lokale Uhrzeit ohne Zeitzonenwechsel. Lücken innerhalb der Aufzeichnung werden überbrückt. Liefert eine Datei nach Korrektur keine positive Dauer mit passendem Aufwachdatum, bleibt die bisherige Schlafzeit oder die Voreinstellung bestehen.

Das Nachtmittel trägt das Aufwachdatum, der Tag reicht vom Aufwachen bis zum nächsten Schlafbeginn. Für das 24-Stunden-Profil bleiben Tag und nachfolgende Nacht zusammen. Manuelle und vom Gerät gelieferte Durchschnittswerte behalten ihre Zuordnung. Vorhandene gespeicherte Einstellungen bleiben unverändert. Ohne gespeicherte Zeiten gilt 23–07 Uhr. Die ursprünglichen Aufzeichnungsgrenzen werden für spätere Korrekturen gespeichert.

### Auswertung ab 1.9.1

- Blutdruck und Puls unterscheiden Einzelmessungen, Wachphase, Schlafphase und 24 Stunden. Fehlende Mittelwerte unterbrechen auch die geglättete Linie.
- Einen Mittelwert antippen und über das Info-Symbol die Einzelmessungen und passenden Tagebuchnotizen ansehen. Übernommene Mittelwerte bleiben als solche erkennbar.
- PDF im A4-Hochformat speichern oder teilen. Höchstens zwei vollständige Diagramme pro Seite, Statistik optional und Notizen nur auf Wunsch im Anhang. PNG und CSV bleiben verfügbar.
- Berechnungsregeln, Datenbank, Sicherungsformat und Offline-Betrieb bleiben unverändert.

Die PDF übernimmt den Zoom und die zweite Achse. Die Kennzahlen zählen die Punkte der Hauptreihen im sichtbaren Zeitfenster. Der separat wählbare Notizanhang umfasst den gesamten ausgewählten Zeitraum. Bei zu vielen Beschriftungen für eine einzelne Seite fordert die App zur kleineren Auswahl auf.
