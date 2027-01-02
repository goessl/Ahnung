# Vom Taufeintrag zu Paul Huber

In dieser Anleitung legst du einen Beleg an, prüfst die Abschrift und verknüpfst den Vornamen **Paul** mit der passenden Stelle im Bild. Am Ende kannst du in Ahnung vom Namen zur Quelle zurückgehen.

**Zum Mitmachen** kannst du das [Übungsbild Taufe-1820.png](usage/Taufe-1820.png) verwenden. Der Eintrag ist erfunden und in einer Schreibschrift gesetzt. Die Abbildungen zeigen Version 0.9.1. In Version 0.9.2 sehen das Startfenster, das Schema und die Belegansicht etwas anders aus. Die Antworten von OpenAI sind simuliert und enthalten absichtlich einen Lesefehler.

![So sieht das Ergebnis aus. Links steht die Belegnotiz, in der Mitte ist Paul rot markiert und rechts steht die Person Paul Huber.](usage/ergebnis.png)

[Offline-Version mit vergrößerbaren Bildern herunterladen](Ahnung-Anleitung.html) und im Browser öffnen.

## 1. Eine Datenbank anlegen

Öffne **Ahnung-all.jar** im Ordner **dist** mit einem Doppelklick. Wähle **Create new…**, gib deiner Datenbank den Namen **Beispiel** und klicke auf **Create**. Ahnung legt dafür einen eigenen Ordner an. Zum Weiterarbeiten wählst du **Open existing…** und öffnest die angezeigte Datei im Datenbankordner.

**Look at existing…** öffnet die Datenbank schreibgeschützt. Steht im Fenstertitel „view only“, wechsle für diese Übung mit **File → Edit this database** in den Bearbeitungsmodus.

![Im Startfenster öffnest du eine Datenbank, legst eine neue an oder änderst die Einstellungen.](openai/start.png)

Für die automatische Abschrift brauchst du einen [OpenAI-API-Schlüssel](OPENAI.md). Öffne **Settings…** im Startfenster oder **File → Settings…** im Hauptfenster. Wähle **OpenAI**, füge den Schlüssel ein und klicke auf **Save**. Ahnung speichert ihn unverschlüsselt im Benutzerprofil. Die übrigen Anbieter sind noch nicht angebunden.

![In den Einstellungen wählst du den Anbieter und speicherst den Schlüssel.](openai/settings.png)

**Ohne API-Schlüssel** kannst du das Beispiel ebenfalls durchspielen. Tippe die Abschrift links in **Note** und den Namen rechts in die Personenfelder. Die Tintenmarkierung in Schritt 7 funktioniert auch offline.

## 2. Die Felder für Personen laden

Öffne in der neuen Datenbank **Edit → Edit schema…** und klicke unten links auf **Import…**. Wähle [genealogy.schema](../schemas/genealogy.schema) aus dem Ordner **schemas**. Unter **Object types** findest du in Version 0.9.2 neben **Person**, **Event**, **Location** und **Marriage** auch **Date** und **Address**. Wähle **Person**, prüfe die Felder **forename** und **surname** und bestätige mit **OK**.

![Das geladene Schema zeigt die Felder für eine Person, etwa forename und surname.](usage/schema.png)

**Bei einer bestehenden Datenbank** prüfe zuerst, welche Typen schon vorhanden sind. Ein Import ersetzt die bisherige Definition. Für eine reine Abschrift in der Notiz kannst du diesen Schritt überspringen.

## 3. Den Beleg öffnen

Wähle **File → Add images…** und öffne das Übungsbild **Taufe-1820.png**. Falls Ahnung nachfragt, wähle **Single pages**. Lass **Type** für das Übungsbild auf **None**.

Eine gespeicherte Seite öffnest du in der Liste links per Doppelklick. Gehört sie zu einem Dokument, klappe dieses zuerst mit **▸** auf. Öffne die Seite selbst, um rechts Personen einzutragen.

![Der neue Beleg hat links Platz für die Notiz, in der Mitte das Bild und rechts eine noch leere Objektliste.](usage/beleg.png)

- **Links** stehen Dateiname, Belegtyp und die Notiz zur Seite. Mit **»** blendest du den Bereich wieder ein.
- **In der Mitte** zoomst du mit dem Mausrad und verschiebst das Bild durch Ziehen. **Fit** zeigt wieder das ganze Bild.
- **Rechts** erfasst du Personen und andere Einträge. Darunter siehst du eine Vorschau des Graphen.

## 4. Die Abschrift anfordern

Zeige in der Mitte genau den Abschnitt, den du lesen lassen möchtest. Klicke unter dem Bild auf **Transcribe handwriting…**. Im Beispiel passen alle vier Zeilen in die Vorschau.

![Die Vorschau zeigt das Bild, das die Schaltfläche Send to OpenAI übermittelt.](usage/vorschau.png)

Prüfe, ob du den gesamten sichtbaren Inhalt weitergeben darfst. Mit **Cancel** kehrst du zum Bild zurück und kannst den Ausschnitt ändern. Erst **Send to OpenAI** sendet das Bild. Jede Anfrage kann Kosten verursachen.

## 5. Einen Lesefehler berichtigen

Vergleiche das Bild oben mit dem Text unten. In der zweiten Zeile des Beispiels steht **Hubcr**. Im Bild erkennst du **Huber**. Klicke in das Textfeld und ersetze das **c** durch ein **e**. Prüfe auch das Datum und alle Stellen mit `[?]`.

![Die simulierte Abschrift enthält in Zeile zwei den absichtlichen Fehler Hubcr.](usage/pruefen.png)

Klicke auf **Append to note**. Die korrigierte Abschrift steht jetzt links in **Note**. Vorhandener Text bleibt erhalten. Wenn dir die Abschrift genügt, kannst du den Beleg jetzt mit **OK** speichern.

Bei einem mehrseitigen Dokument hat jede Seite eine eigene Notiz. Öffnest du das Dokument selbst und wählst rechts eine Seite aus, landet die Abschrift in der Dokumentnotiz.

## 6. Paul Huber als Person erfassen

Die Notiz bleibt Freitext. Damit Paul Huber im Graphen erscheint, brauchst du zusätzlich eine Person. Klicke rechts unter der Liste **Objects deduced from this evidence** auf **＋** und wähle **Person**.

![Das Plus unter der rechten Liste öffnet die Auswahl der Objekttypen.](usage/person.png)

Rechts erscheint **#1 Person**. Trage bei **surname** den Familiennamen **Huber** ein. Für **forename** kannst du entweder **Paul** tippen oder das Wort wie im nächsten Schritt direkt aus dem Bild lesen lassen. Felder für unbekannte Angaben lässt du bei `<null>`.

![Neben dem Textfeld forename öffnet die kleine Feder den Tinteneditor.](usage/felder.png)

## 7. Den Vornamen mit der Schriftstelle verknüpfen

Klicke auf die **Feder ✒** neben **forename**. Wähle oben **Rectangle** und ziehe ein Rechteck um **Paul**. Lass etwas Platz für den letzten Aufstrich und spare den Nachnamen aus. Mit **Lasso** kannst du eng an benachbarten Wörtern entlangfahren.

![Die gestrichelte Auswahl umfasst nur Paul. Unten rechts ist Transcribe selection aktiv.](usage/auswahl.png)

Klicke auf **Detect ink** und prüfe die rote Markierung. Wenn sie die Buchstaben abdeckt, bestätige die Tintenmaske mit **OK**. So bleibt die Schriftstelle dem Feld zugeordnet. Wenn du den Vornamen schon selbst eingetragen hast, schließe auch den Tinteneditor mit **OK**.

![Die rote Markierung zeigt, welche Striche Ahnung dem Vornamen zuordnet.](usage/tinte.png)

Für eine automatische Eingabe wählst du im Tinteneditor **Transcribe selection…** und prüfst die Vorschau. Klicke auf **Send to OpenAI**. Das ist eine weitere API-Anfrage. Korrigiere das Ergebnis bei Bedarf und wähle **Replace text and accept ink**. Dadurch wird der bisherige Feldinhalt ersetzt und die Tintenmarkierung übernommen.

![Die zweite simulierte Antwort enthält nur den Vornamen Paul.](usage/vorname.png)

## 8. Speichern und die Quelle wiederfinden

Prüfe im Beleg die beiden Felder **forename** und **surname**. Wenn du **forename** anklickst, sollte **Paul** im Bild rot erscheinen. Ein Klick auf die markierte Schrift führt dich zurück zum Feld. Bestätige den Beleg unten rechts mit **OK**.

![Im Hauptfenster steht links die gespeicherte Bilddatei und rechts die Person mit Vor- und Nachnamen.](usage/graph.png)

Öffne **Taufe-1820.png** links erneut per Doppelklick. So kontrollierst du, ob deine Notiz, die Person und die Schriftstelle gespeichert sind. Für eine Sicherung schließt du Ahnung und kopierst den gesamten Datenbankordner.

## Wenn etwas fehlt

- **Person steht nicht im Menü.** Prüfe unter **Edit → Edit schema…**, ob der Typ **Person** vorhanden ist. Das richtige Plus steht rechts unter der Objektliste.
- **Transcribe selection… ist grau.** Markiere zuerst mit **Rectangle** oder **Lasso** eine Fläche. Die Funktion ist nur für bearbeitbare Textfelder verfügbar. Bei gesperrten Angaben links kannst du mit **✒** die Tinte ändern. Mit **✎** oben korrigierst du die gespeicherten Werte.
- **Send to OpenAI ist grau.** Wähle in **Settings…** OpenAI und hinterlege den Schlüssel. In der [Anleitung zur API-Einrichtung](OPENAI.md) findest du Hilfe zu Anmeldung und Abrechnung.
- **Der Graph bleibt leer.** Eine Belegnotiz allein erzeugt keine Person. Lege sie wie in Schritt 6 an und bestätige den Beleg mit **OK**.
