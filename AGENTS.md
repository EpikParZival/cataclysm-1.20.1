# Cataclysm projectafspraken

- Werk standaard op `fabric+1.20.1_dev` van `EpikParZival/cataclysm-1.20.1`. Deze clone gebruikt daarvoor remote `origin`.
- Pull voor wijzigingen en opnieuw voor elke push. Behoud lokaal werk, los conflicten veilig op en gebruik geen force-push.
- Werk bij elke projectwijziging `Mod Status.md` bij met gedrag, uitgevoerde controles en bekende beperkingen; neem het mee in dezelfde commit.
- Praat Nederlands met de gebruiker; alle tekst in Minecraft moet Engels zijn.
- Gebruik `runGameTest` en `remapJar` voor verificatie. `build` en `clean` hebben finalizers voor een andere installatie: voer die niet uit.
