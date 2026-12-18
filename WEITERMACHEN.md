# Cloud auf einem anderen PC bauen

Auf dem Entwicklungs-PC ist der Fabric-Server (`maven.fabricmc.net`) blockiert. Deshalb wird die JAR auf
einem anderen PC gebaut.

1. **Java 21** installieren (PowerShell): `winget install EclipseAdoptium.Temurin.21.JDK`, danach PowerShell neu öffnen.
2. Das ZIP entpacken und im Ordner `FlayStreamMinigames` PowerShell öffnen.
3. `.\gradlew.bat build`
4. Fertige Mod: `build\libs\flay-stream-minigames-2.1.0.jar`
5. Die **alte** JAR aus `%APPDATA%\.minecraft\mods` löschen, die neue hineinkopieren. Fabric API für 1.21.11 muss dort auch liegen.
6. Minecraft starten, **G** drücken.

## Wenn der Build Fehler zeigt

Die Fehlermeldungen kopieren. Diese Version ist hier nur gegen Platzhalter für Minecraft kompiliert worden,
nicht gegen das echte 1.21.11. Wurden für Version 1.0.0 auf dem anderen PC Fehler im Code behoben, müssen
dieselben Änderungen auch hier hinein.
