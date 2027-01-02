# Handschrift in Ahnung mit OpenAI lesen

Du brauchst einen OpenAI-API-Schlüssel für die automatische Abschrift. Die manuelle Erfassung und die Tintenwerkzeuge funktionieren weiter ohne Schlüssel. [OpenAI rechnet die API gesondert ab](https://help.openai.com/en/articles/9039756-managing-billing-for-chatgpt-and-the-api-platform). Prüfe vor dem ersten Einsatz die [Abrechnung deines API-Kontos](https://platform.openai.com/settings/organization/billing/overview).

## 1. Einen Schlüssel erstellen

1. Melde dich auf der [API-Keys-Seite von OpenAI](https://platform.openai.com/api-keys) an. Falls du mehrere Projekte hast, wähle das Projekt, über das die Nutzung abgerechnet werden soll.
2. Klicke oben rechts auf **+ Create new secret key**.

   ![Die Schaltfläche „Create new secret key“ neben „API Key Usage“](openai/keys.png)

3. Wähle **You** als Besitzer, falls du danach gefragt wirst. Gib als Namen beispielsweise **Ahnung** ein und prüfe das Projekt.
4. Wähle **Restricted**, um die Rechte zu begrenzen. Öffne **Model capabilities** und erlaube Schreibzugriff auf **Responses** (`POST /v1/responses`). Das Projekt braucht Zugriff auf [GPT-6 Luna](https://developers.openai.com/api/docs/models/gpt-6-luna). Ahnung benötigt keinen Zugriff auf die Files-API.

   **Der Screenshot zeigt, wo du die Rechte findest.** Im Beispiel von OpenAI ist „Files“ freigegeben. Für Ahnung öffnest du stattdessen den Pfeil neben „Model capabilities“.

   ![OpenAI-Berechtigungen mit dem aufklappbaren Eintrag „Model capabilities“](openai/permissions.png)

5. Klicke auf **Create secret key** und anschließend auf **Copy**. Der vollständige Schlüssel ist nur jetzt sichtbar. Bewahre ihn sicher auf und teile ihn mit niemandem. Das folgende Beispiel zeigt einen fiktiven Schlüssel aus der OpenAI-Hilfe.

   <img src="openai/copy.png" width="510" alt="Dialog Save your key mit der Schaltfläche Copy und einem Beispielschlüssel">

Die drei Abbildungen stammen aus der [OpenAI-Hilfe zur Projektverwaltung](https://help.openai.com/en/articles/9186755-managing-projects-in-the-api-platform). Die Oberfläche kann je nach Konto abweichen.

## 2. Den Schlüssel in Ahnung speichern

Starte **Ahnung-all.jar** im Ordner **dist** mit einem Doppelklick. Alternativ führe im Projektordner `java -jar dist/Ahnung-all.jar` aus. Wähle im Startfenster **Settings…**. Ist eine Datenbank geöffnet, findest du dieselben Einstellungen unter **File → Settings…**.

<img src="openai/start.png" width="359" alt="Startfenster von Ahnung mit Settings unten">

Wähle unter **Provider** den Eintrag **OpenAI**, füge den Schlüssel in **OpenAI API key** ein und klicke auf **Save**. Damit ist noch kein Bild gesendet worden.

<img src="openai/settings.png" width="436" alt="Anbieterauswahl OpenAI und leeres Schlüsselfeld in Ahnung">

Ahnung speichert den Schlüssel **unverschlüsselt** in den Java-Einstellungen deines Benutzerkontos. Er bleibt nach dem Neustart verfügbar und gilt für alle Datenbanken dieses Benutzers. Er ist weder Bestandteil der Datenbank noch des Berichts oder der JAR-Datei. Wer Zugriff auf deine Benutzereinstellungen hat, kann ihn lesen.

- **Ändern:** Wähle OpenAI, klicke auf **Clear**, füge den neuen Schlüssel ein und klicke auf **Save**.
- **Entfernen:** Wähle OpenAI, klicke auf **Clear** und dann auf **Save**. Zum Sperren lösche den Schlüssel zusätzlich [bei OpenAI](https://platform.openai.com/api-keys).
- **Andere Anbieter:** Claude, Gemini und Custom API (z. B. Llama) sind auswählbar, aber noch nicht angebunden. Bei dieser Auswahl bleibt der OpenAI-Schlüssel gespeichert und die Schaltfläche zum Senden ist deaktiviert.

## 3. Handschrift erkennen

[Schritt für Schritt mit Übungsbild und Screenshots](USAGE.md) zeigt den gesamten Ablauf vom neuen Beleg bis zur Person im Graphen.

Öffne eine Datenbank mit **Open existing…** oder erstelle eine mit **Create new…**. Das Startfenster bietet seit Version 0.9.2 zusätzlich **Look at existing…** für den Lesemodus. Die Abbildung oben zeigt noch Version 0.9.1. Im Lesemodus kannst du mit **File → Edit this database** zur Bearbeitung wechseln.

Lade über **File → Add images…** einen Scan oder öffne eine vorhandene Seite per Doppelklick. Klappe mehrseitige Dokumente links mit **▸** auf, um die einzelnen Seiten zu sehen.

### Einen Abschnitt an die Notiz anhängen

1. Zoome mit dem Mausrad und verschiebe das Bild, bis die gewünschte Stelle sichtbar ist. Wenn die ganze Seite sichtbar ist, umfasst die Vorschau die ganze Seite.
2. Klicke unter dem Bild auf **Transcribe handwriting…**. Prüfe den Ausschnitt. Bei Bedarf gehe mit **Cancel** zurück und ändere den Zoom.
3. Erst **Send to OpenAI** übermittelt das Vorschaubild zur kostenpflichtigen Erkennung. Sende nur Inhalte, die du weitergeben darfst.

   <img src="openai/preview.png" width="584" alt="Vorschau des handgeschriebenen Namens Paul mit Send to OpenAI">

4. Vergleiche die Abschrift mit dem Original. Korrigiere Namen, Jahreszahlen und mit `[?]` markierte Stellen. Auch scheinbar eindeutige Wörter können falsch sein.
5. Mit **Append to note** hängst du den Text an die Notiz der geöffneten Seite an. Hast du das Dokument selbst geöffnet, verwendet Ahnung das Bild der ausgewählten Seite und ergänzt die Notiz des Dokuments. **OK** speichert die Änderung.

### Ein einzelnes Textfeld ausfüllen

Klicke neben einem bearbeitbaren Textfeld auf **✒**, etwa bei **forename** einer Person. Bei gesperrten Angaben zum Beleg kannst du mit der Feder nur die Tinte ändern. Um einen gespeicherten Wert von Hand zu korrigieren, klicke links oben auf **✎**.

Markiere ein Wort mit **Rectangle** oder **Lasso**. Nur die ausgewählten Pixel werden übernommen, der übrige Bereich wird weiß. Wenn du auch die Tinte markieren möchtest, verwende vor der Abschrift **Detect ink**.

Klicke auf **Transcribe selection… → Send to OpenAI**. Prüfe und korrigiere den Text. **Replace text and accept ink** ersetzt den bisherigen Feldinhalt und übernimmt die Änderungen an der Tinte. Bei einzeiligen Feldern werden Zeilenumbrüche zu Leerzeichen. Bestätige den Beleg mit **OK**.

Ahnung überträgt den Ausschnitt als PNG mit maximal 2048 Pixeln an der längsten Seite, zusammen mit der Anweisung zur Abschrift. Dateiname, Notizen und Datenbankeinträge werden nicht mitgeschickt. Die Anfrage verwendet `store: false`. Es gelten die [Aufbewahrungsregeln der OpenAI-API](https://developers.openai.com/api/docs/guides/your-data). Abbrechen kann eine bereits übertragene Anfrage nicht zurückholen.

## Wenn es nicht klappt

| Problem | Was du prüfen kannst |
| --- | --- |
| Senden ist grau | Ist OpenAI ausgewählt und der Schlüssel gespeichert? |
| Transcribe selection… ist grau | Ziehe zuerst im Tintenfenster eine Auswahl auf. Die Funktion ist nur für bearbeitbare Textfelder verfügbar. |
| Ungültiger Schlüssel (401) | Erstelle bei Bedarf einen neuen Schlüssel und ersetze den bisherigen in Ahnung. |
| Fehlender Zugriff (403) | Prüfe Projekt, Modellfreigabe und Schreibrecht für Responses. |
| Anfragelimit oder Guthaben (429) | Prüfe die API-Abrechnung und das Nutzungslimit. Warte bei vielen Anfragen kurz. |
| Abschrift unvollständig oder schwer lesbar | Wähle wenige Zeilen mit etwas Rand und einem möglichst scharfen Schriftbild. |
