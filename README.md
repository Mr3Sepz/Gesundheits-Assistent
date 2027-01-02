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

## Auswertung ab 1.12.0

Ab 1.12.1 erscheint Alkohol in Diagrammen und PDFs blau. Bei aktiver Alkoholachse enthält auch der O₂-Nachtbericht Tagesmengen (12 Uhr bis 12 Uhr, dem Aufwachdatum am Ende des Fensters zugeordnet). Bis 30 Tage steht die blaue Reihe unter jeder Kennzahl, ab 31 Tagen einmal unter den drei gleich ausgerichteten Diagrammen. Eine blaue Nulllinie bedeutet 0 g, eine Lücke bedeutet keine Angabe.

**Tage ohne Messwerte ausblenden** ist im Diagramm standardmäßig aus. Je Diagrammpaar bestimmen die tatsächlich belegten Tage der oberen Achse die gemeinsame Zeitachse. Der Schalter verkürzt Lücken, erhält Nullwerte und verändert keine gespeicherten Zeitpunkte. Bei Schlafdauer und Alkoholkonsum erfolgt die Zuordnung zum Endtag des 12–12-Uhr-Fensters.

**WearO2 → PDF** bietet einen zweiseitigen Nachtbericht für den gewählten Zeitraum, unabhängig von Zoom, zweiter Achse und Pulsfilter. Bis 30 dargestellte Tage stehen die Diagramme nebeneinander, danach untereinander. Die Statistik berücksichtigt je Kennzahl alle verfügbaren Nächte gleich gewichtet. Für Diagramme mit Zoom oder Notizen den Nachtbericht ausschalten.

- **ODI3** zählt Abfälle um mindestens drei Prozentpunkte vom lokalen Hoch bis zum ersten Tief in 8–120 s mit Erholung um mindestens drei Punkte binnen 20 s, geteilt durch gültige Messstunden im Schlafzeitraum. Angelehnt an [Onuki et al. (2023), Tabelle 2, Modell 3](https://pmc.ncbi.nlm.nih.gov/articles/PMC10499452/) mit der Erholung nach [Nakano (2007), Abb. 6](https://www.jstage.jst.go.jp/article/ikakikaigaku/77/2/77_KJ00004534175/_pdf#page=4), ohne zusätzliches Mindestgefälle. Die [Häufigkeitsgruppen](https://www.mdpi.com/2077-0383/12/3/858) sind keine individuellen Risikostufen. CIRCS verglich ≥5 mit <5.
- **T90** bezeichnet den Anteil gültiger Messzeit mit SpO₂ unter 90 %. Die [Vergleichsgruppen von Wang et al. (2022)](https://pubmed.ncbi.nlm.nih.gov/36474481/) stammen aus der Forschung zu Schlafapnoe.
- Der eigene Sprungfilter bleibt wirksam. Für ODI3 und T90 zählen alle gültigen Abschnitte unabhängig von Puls und manueller Einstufung der HB-Ereignisse. Gültige Sekunden, Sekunden unter 90 %, Minimum, Anzahl der ODI3-Abfälle und zugehöriges Zeitfenster werden als Attribute des Schlafzeit-Eintrags gespeichert. Keine dauerhafte Speicherung der Messreihe. Für fehlende Werte nach älterem Import oder geänderten Schlafzeiten vollständige CSV erneut importieren.
- Die HBₒₓᵢ-Studie nennt eine um 15 % höhere kardiovaskuläre Sterberate je Standardabweichung des logarithmierten Wertes. Die App erläutert dies als Näherung. Unter Annahme annähernd normalverteilter Logarithmen ergibt die Schätzung aus den Quartilen exp(ln(53,8/21,7)/1,349) ≈ 1,96. Die Verdopplung ist eine eigene Schätzung. Die Beobachtungsstudien belegen keine Kausalität.
- Literaturangaben sind offline lesbar. Ein bewusst angetippter Link wird an einen externen Browser übergeben.

## WearO2 · Studienvergleich ab 1.11.1

Bei „Alle gewerteten“ zeigt die gesamte HBₒₓᵢ je Nacht auf beiden Achsen die Quartile aus Tabelle 1 (Esmaeili et al., PMID 37531573). Grenzwerte der Farbstufen sind 21,7, 34,5 und 53,8 %·min/h. Ab 1.12.0 markieren gestrichelte Linien alle drei Quartilsgrenzen. Die Farben dienen der statistischen Orientierung. Für Teilgruppen und Einzelabfälle entfällt der Vergleich. Auswertungs-PDFs mit WearO2 enthalten eine gemeinsame Methodenseite mit Quellen, unabhängig vom geöffneten Infofeld.

## WearO2 · Ordnerimport und HBₒₓᵢ

- Unter **Daten → Tabelle importieren → Ordner auswählen** alle WearO2-CSV-Dateien direkt im Ordner prüfen. Unterordner werden ausgelassen. Android- und iOS-Exporte dürfen gemischt sein.
- Die Vorschau zeigt Duplikate, Fehler und Konflikte. Zeitlich getrennte Teile einer Messnacht werden gemeinsam ausgewertet. Messlücken werden nicht interpoliert. Widersprüche am gleichen Zeitstempel sperren nur die betreffende Nacht.
- Vorhandene Nächte bleiben beim Ordnerimport zunächst erhalten. Für HBₒₓᵢ bei früheren Nächten vollständige Originaldateien auswählen und Überschreiben bestätigen. Das ersetzt die gesamte betroffene Nacht. Zuvor gelöschte Ereignisse können wieder erscheinen. Manuelle Schlafzeiten bleiben bestehen.
- **Auswertung → WearO2** bietet Anzahl, HBₒₓᵢ, ODI3 oder T90 je Nacht sowie Einzelereignisse im Zeitstrahl. Filter für O₂-Abfälle mit oder ohne Pulsbeteiligung. Einzelbalken zeigen die Fläche in %·min, Nachtbalken die Summe je Schlafstunde in %·min/h.
- Für neue Importe gilt eine andere, experimentelle Erkennung. Die Ereigniszahlen sind mit älteren Importen nicht direkt vergleichbar. Erläuterungen und Quellen unter ⓘ. Keine Schlafapnoe-Diagnostik.
- Unverändertes ZIP-Format und bestehender Entwicklungsschlüssel. Vor der Neuberechnung empfiehlt sich eine ZIP-Sicherung.

### Methode ab Version 1.11.0

Eine Nacht wird dem Aufwachdatum zugeordnet (Mittag bis Mittag). Die App erkennt in zusammenhängenden 4-s-Abschnitten einen Abfall und eine Erholung um jeweils mindestens zwei Prozentpunkte. Es gibt keine feste Mindestdauer. Fehlende SpO₂-Werte und Werte unter 40 % trennen Abschnitte. Wenn die Sättigung innerhalb von 4 s um mindestens sechs Punkte abfällt, wird der zweite Wert verworfen und die Reihe getrennt. Dies ist ein eigener, nicht validierter Filter in Anlehnung an [Andrés-Blanco et al.](https://pmc.ncbi.nlm.nih.gov/articles/PMC5703515/), die Änderungen ab vier Punkten pro Sekunde untersuchten.

Die Berechnung orientiert sich an [HBₒₓᵢ (2023)](https://pubmed.ncbi.nlm.nih.gov/37531573/). Eigene Umsetzung für WearO2: Alle erkannten Kurven einer Aufzeichnung werden am ersten Tiefpunkt ausgerichtet. In der mittleren Kurve wird pro Seite bis 60 s das erste lokale Maximum gesucht, ersatzweise der höchste verfügbare Wert. Integration der positiven Differenz zum Ausgangswert per Trapezregel, begrenzt auf Suchfenster und Ereignis. Schlafzeit und manuelle Ausschlüsse bestimmen, welche Flächen in die Summe eingehen. Bei Änderungen wird das Suchfenster beibehalten. Die geschätzte oder manuelle Schlafdauer enthält auch Messpausen. Deshalb können Lücken die Belastung unterschätzen. Die App speichert Ereigniszusammenfassungen statt der vollständigen Nacht.

Die absolute Pulsänderung wird separat ausgewiesen. Ab +6/min in Anlehnung an [Ayappa et al.](https://pubmed.ncbi.nlm.nih.gov/15716216/) gilt ein Abfall als mit Pulsbeteiligung. Der Median der letzten fünf Pulswerte vor dem Abfall und die Spitze ab Abfall innerhalb −20 bis +8 Sekunden um das erste Minimum sind App-spezifische Näherungen. Fehlt die Pulsreferenz, zählt der Abfall ohne Untergruppenzuordnung. Bei einem Neuimport bleiben manuelle F2-Bewertungen bei gleichem Beginn erhalten, bei älteren Kategorien nur manuelle Ausschlüsse mit gleichem Beginn.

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
## Gesundheits-Assistent 1.13.0

- Einzelne Einnahmen erscheinen mit identischem Anfangs- und Enddatum unter „Beendet“. Beide Planabschnitte haben eine Suche mit Mehrfachsuche über +. Eigene Labels gruppieren Medikamente.
- Auf der zweiten Achse lassen sich bis zu drei Präparate eines Labels vergleichen. „Mit Event“ berücksichtigt Tage mit mindestens einem der gewählten Präparate. „Ohne Event“ zeigt Tage ohne diese Präparate und blendet die Vergleichsdiagramme im PDF aus. Die Statistik folgt der Auswahl.
- Separate zweiseitige PDF-Berichte für Wachphase, Schlafphase und 24 Stunden mit Puls, Statistik und Quellen. Die Schlafauswertung enthält systolisches und diastolisches Dipping. Die Studiengruppen dienen nur der Orientierung.
- Die Alarmschwelle des Oximeters kann beim Import und im Tagebuch erfasst werden. Gelbe Punkte im HBₒₓᵢ-Diagramm stehen für die Schwelle, ein Punkt auf der Grundlinie für „Aus“. Bei unbekannter Schwelle fehlt der Punkt. Der Import warnt vor möglichen Fehlalarmen durch die Blutdruckmanschette.

Die App bleibt offline. Das ZIP-Sicherungsformat und der bisherige Entwicklungsschlüssel bleiben erhalten.

## Gesundheits-Assistent 1.13.1

Bei Schlafblutdruck, Schlafdauer und WearO2 zählt eine Einnahme zur Nacht, die mit dem nächsten Aufwachen endet. Die Zuordnung beginnt beim vorherigen Aufwachen und endet unmittelbar vor dem nächsten. Fehlt eine Schlafzeit, gilt die Aufwachzeit aus den Einstellungen. Eine Änderung der Schlafzeit aktualisiert die Zuordnung auch rückwirkend.

Die App wendet das Zeitfenster auf Einzelgaben, geplante Einnahmen, Labels, Filter, Statistik und PDF-Berichte an. Wach- und Schlafwerte erscheinen beim gemeinsamen Medikamentenvergleich in getrennten Diagrammen. Die Zuordnung beschreibt ein Zeitfenster und trifft keine Aussage über die Wirkungsdauer.

Ein erneuter Import ist nicht erforderlich.

## Gesundheits-Assistent 1.13.2

In den Blutdruckdiagrammen für Wachphase, Schlafphase und 24 Stunden markieren gelbe Bänder den erhöhten Bereich. Grün verblasst über 10 mmHg nach unten. Rot reicht mindestens 10 mmHg nach oben und bis mindestens 5 mmHg über die jeweilige Spitze. Der obere und der untere Blutdruckwert werden getrennt berücksichtigt. Bei einer Überschneidung hat Rot Vorrang vor Grün.

Die Farben folgen den jeweiligen Referenzgrenzen, die gestrichelten Linien weiterhin den persönlichen Zielen. Die Bänder erscheinen in der Einzelansicht jeder Phase, im PDF-Ausschnitt und im jeweiligen Bericht. Bei mehreren gemeinsam dargestellten Phasen gelten unterschiedliche Grenzen. Daher bleibt der gemeinsame Hintergrund neutral.

## Gesundheits-Assistent 1.14.0

- Unter **Einstellungen → Übersicht · Leber & Galle → Werte auswählen** lässt sich jede Kennzahl einzeln ein- und ausblenden. Die Übersicht zeigt Messdatum, Vorwert, eine maßstäbliche Farbskala bei bekannten Grenzen und eine kurze Einordnung.
- Unter **Auswertung → Galle / Leber → Leber & Galle** stehen Verlauf, einzelne Messtage und ein zweiseitiges PDF mit Statistik, Rechenwegen und Quellen zur Verfügung. Die Auswahl der Übersicht schränkt den Bericht nicht ein.
- Der De-Ritis-Quotient berücksichtigt die Referenzbereiche von AST und ALT. Sind beide im Bereich, löst das Verhältnis allein keine Warnung aus. Der R-Quotient beschreibt ein Muster bei Verdacht auf medikamentöse Leberschädigung. Beide Berechnungen setzen zusammengehörige Messungen zum gleichen Zeitpunkt voraus.
- Der Fatty Liver Index (FLI) nutzt zur GGT jeweils den zeitlich nächsten Wert für Gewicht, Taillenumfang und Triglyceride innerhalb eines Jahres davor oder danach. Bei gleichem Tagesabstand gilt der frühere Tag. Die Körpergröße stammt aus der letzten Messung bis zur GGT. Die verwendeten Daten sind einsehbar.
- Die Farben dienen der Orientierung. Die Indizes liefern keine Diagnose. Es werden keine neuen Laborwerte benötigt. Die App bleibt offline und das ZIP-Format bleibt erhalten.

Die optionale Alkoholspur zeigt Tageswerte oder den Mittelwert der dokumentierten Tage in den 30 Kalendertagen vor dem jeweiligen Labortag. Eingetragene 0 g zählen mit. Fehlende Angaben bleiben offen. Bei zeitlich weit auseinanderliegenden Messungen ist die Aussagekraft des FLI eingeschränkt.

Grundlagen sind [Bedogni et al. zum FLI](https://pmc.ncbi.nlm.nih.gov/articles/PMC1636651/), [Nyblom et al. zum AST/ALT-Verhältnis](https://pubmed.ncbi.nlm.nih.gov/15208167/) sowie die AASLD zu [Leberenzymen](https://www.aasld.org/liver-fellow-network/core-series/back-basics/how-approach-elevated-liver-enzymes) und [medikamentös bedingten Leberschäden](https://pmc.ncbi.nlm.nih.gov/articles/PMC9936988/). Die Farbabstufungen und das Jahresfenster sind Darstellungs- und Zuordnungsregeln der App.

## Gesundheits-Assistent 1.15.0

- In der Übersicht lassen sich die Themen auf- und zuklappen. Die App merkt sich die Auswahl. Unter **Einstellungen → Übersicht · Werte auswählen** kann man die einzelnen Kennzahlen ändern.
- Blutdruck und Schlafsauerstoff zeigen 7, 30 und 90 Tage sowie ein Jahr. Bei den Laborwerten stehen Datum, Skala und Einordnung nebeneinander. Ein aktueller HoloTC-Befund kann eine gekennzeichnete Schätzung von Gesamt-B12 liefern. Es gibt keine Rückrechnung.
- Über das PDF-Symbol in der Übersicht lassen sich die fünf Themen und einzelne Werte auswählen. Für Blutdruck und Sauerstoff gibt es je eine eigene Zeitspanne, für die übrigen Themen gemeinsam zunächst zehn Jahre. Leere Themen entfallen. Jedes Thema beginnt auf einer neuen Seite.
- **Übersicht → Risikorechner → GGT-Prognose** öffnet eine experimentelle Simulation nur für Männer. Bei weiblichem Profil ist der Knopf deaktiviert. Der Infoknopf erklärt die Annahmen und verlinkt die Studien. Der Plan ist vorübergehend. Es werden keine Laborwerte und keine Tagebucheinträge daraus erzeugt.
- Der bisherige Gesundheitsindex entfällt in der Übersicht und als neues Ziel. Bestehende Ziele bleiben erhalten. Datenbank, ZIP-Format, Signaturschlüssel und Offline-Betrieb bleiben erhalten.

### Hinweise zur GGT-Simulation

Die Balken zeigen die gewählten 1 bis 90 Tage und den Sieben-Tage-Plan. Ein Alkoholtag läuft von Mittag bis Mittag. Tage ohne Eingabe zählen in der Simulation einschließlich Mittelwert als 0 g. Bei fehlenden Modellparametern zeigt die Kurve die gewichteten Beiträge A / (Km + A) der jeweils letzten 90 Tage in Modellpunkten.

Km = 30 g ist ein frei gewähltes, editierbares Rechenbeispiel. Aus [Stranges et al., Tabelle 5](https://pubmed.ncbi.nlm.nih.gov/15201638/) lassen sich weder diese Sättigungsfunktion noch Km ableiten. Die Gruppenunterschiede unter Männern waren Anlass für das Experiment. Die 26 Tage aus [Orrego et al.](https://pubmed.ncbi.nlm.nih.gov/2859812/) wurden nach Abstinenz beobachtet. Ihre Anwendung auf einzelne Tage ist eine Annahme. Das Modell kann hohe Einzelmengen rechnerisch begünstigen und erfasst deren Risiken nicht. Siehe auch [Studie zu episodischem Konsum](https://pubmed.ncbi.nlm.nih.gov/30890357/).

Die hypothetische U/l-Kurve beginnt am Mittag des letzten Messtags. Bei einem älteren Befund wird der Wert zum Beginn des Rückblicks angenommen. Die App berechnet jeden Folgewert als Grundwert + (Vortageswert − Grundwert) × 2^(−1/26) + maximaler Zuwachs × A/(Km+A). Die Mitte des Laborbereichs dient, sofern unter dem Messwert, als editierbare Annahme für den Grundwert. Die drei Pläne beginnen mit demselben simulierten Wert.

Ein universeller maximaler Zuwachs ist nicht belegt. [Randell et al.](https://pubmed.ncbi.nlm.nih.gov/9524293/) beobachteten in vier Wochen bei täglich 375 ml Wein einen mittleren Anstieg von 19,6 auf 22,3 U/l. Mit angenommenen 12 Vol.-% (35,5 g), 19,6 als Grundwert, Km 30 g und q = 2^(−1/26) ergibt sich als Rechenbeispiel 2,7 × (1−q)/(1−q^28) × 65,5/35,5 ≈ 0,25 U/l pro Tag. Eine [kontrollierte Studie](https://pubmed.ncbi.nlm.nih.gov/12544006/) fand bei 40 g täglich über drei Wochen keinen signifikanten Effekt auf die Leberenzyme. Das Modell ist keine validierte Vorhersage.

Die gemeinsame Übersicht liegt in core/Overview.kt und ui/OverviewUi.kt. OverviewStyle definiert Schrift, Farben und Maße. Die Einstellungen folded, hiddenCards und liverCards sind optional. Der Gesamtexport arbeitet unabhängig von eingeblendeten Karten. Die Statistik verwendet bei B12 nur direkt gemessene Werte.

## Gesundheits-Assistent 1.15.1

- Die Themen in der Übersicht lassen sich wieder ein- und ausklappen.
- Im experimentellen GGT-Rechner zählen fehlende Tage und leere Planfelder als 0 g. Ein Hinweis zeigt die Zahl der Lücken. Das Tagebuch bleibt unverändert.
- Lp(a) hat eine gemeinsame Zeile in der Einheit des jüngsten Befundes. Der Gesamtbericht vergleicht nur gleichartige Messungen. Eine pauschale Umrechnung ist laut [EAS](https://doi.org/10.1093/eurheartj/ehac361) unzuverlässig.
- Aus HoloTC geschätztes Gesamt-B12 erhält die Farbskala für Gesamt-B12 und ein ≈. Die Statistik zählt nur Messungen.
- Der Gesamtbericht nutzt die detaillierten Blutdruck- und Sauerstoffseiten, ergänzt die Einordnung der Leberwerte und zeichnet farbige Bereiche und Grenzlinien für Laborwerte mit Referenz oder Ziel.
- Offline-Betrieb, Datenbank, Sicherungsformat und Signaturschlüssel bleiben erhalten.

## Gesundheits-Assistent 1.15.2

- Die schattierte Fläche zeigt für den eigenen Plan die Spanne zweier frei gewählter Modellvarianten (0,125 und 0,50 U/l maximaler Tageszuwachs). Die Linie verwendet 0,25 U/l. Das Band gibt keine statistische Wahrscheinlichkeit an.
- Werte und Einheiten an allen drei Skalen der GGT-Simulation.
- Der letzte gemessene GGT-Wert startet die experimentelle Kurve am Messtag. Bei einem älteren Befund zeigt die App die Übernahme am Beginn der 90 Tage als Annahme an.
- Der Sieben-Tage-Vergleich setzt den Rückblick ohne Sprung fort. Der Infoknopf erklärt die Rechnung, Studien und Unsicherheiten. Ein allgemeingültiger täglicher GGT-Anstieg ist nicht belegt.
- Modellwerte bleiben außerhalb des Tagebuchs. Datenbank, Sicherungsformat und Signaturschlüssel bleiben erhalten.

## Gesundheits-Assistent 1.15.3

- Im GGT-Rechner lässt sich der Beginn der Rückschau für 1 bis 90 Tage per Kalender wählen. Schnellwahl für 7, 30 und 90 Tage. Beim Öffnen sind 90 Tage eingestellt.
- Tagesmittel, fehlende Einträge, Diagramme und Vergleich folgen der Auswahl. Der Sieben-Tage-Plan bleibt beim Wechsel erhalten.
- Ein jüngerer Befund startet die Simulation am Messtag. Ein älterer Befund wird am gewählten Beginn als Annahme gekennzeichnet.
- Datenbank, Sicherungsformat und Offline-Betrieb bleiben unverändert.
