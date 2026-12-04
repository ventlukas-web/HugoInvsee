# HugoInvSee

Fabric-Client-Mod für **HugoSMP** (Minecraft 1.21.11).

Spieler mit dem Fadenkreuz anschauen → Taste **I** drücken → die Mod schickt `/invsee <Name>`.

- Reichweite bis 64 Blöcke, nicht durch Wände
- Taste änderbar: Optionen → Steuerung → Tastenbelegung → "Verschiedenes"
- Kurzer Cooldown (0,5 s), damit kein Befehls-Spam entsteht
- Rückmeldung über der Hotbar ("/invsee Name" bzw. "Kein Spieler im Blick")

Ob `/invsee` funktioniert, entscheidet der Server (Rechte).

## Auto-Update
Bei jedem Push auf `main` baut GitHub Actions automatisch eine neue Release (`v1.0.<Build-Nummer>`).
Beim Spielstart schaut die Mod nach der neuesten Release, lädt sie in den `mods`-Ordner und
löscht die alte Jar beim Beenden. Ab dem nächsten Start läuft die neue Version; im Chat kommt ein Hinweis.

## Bauen (lokal)
Am einfachsten: fertige Jar unter **Releases** herunterladen. Lokal: Gradle-Wrapper aus einem bestehenden Fabric-1.21.11-Projekt kopieren und `./gradlew build` starten. Die Jar liegt dann in `build/libs/` → in den `mods`-Ordner (Fabric API wird benötigt).
