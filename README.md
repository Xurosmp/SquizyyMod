# SquizyyMod (NexoSMP, Fabric 26.3)

## 1. Mod bauen
Einfach: Ordnerinhalt (auch .github) in ein GitHub-Repo laden -> Tab "Actions" -> Lauf öffnen -> Artefakt "SquizyyMod" herunterladen.
Lokal: Java 25 + Gradle 9.6.0 installieren, `gradle build`, Jar liegt in build/libs.

## 2. Installieren
Fabric Loader 0.19.5 für 26.3, Fabric API und die Jar in den mods-Ordner.

## 3. Chat/Freunde-Server (Node 18+)
    cd server && npm install && npm start
Adresse in .minecraft/config/squizyymod_server.txt eintragen (gehostet: wss://deine-adresse), dann Spiel neu starten.
friends.json braucht beim Hoster dauerhaften Speicher.

## Bedienung
M oder /sq Menü | /gc Text | /cc Text | /preis diamond | /nstats Name
