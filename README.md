# Retro Map Patches voor Flitsmeister (Morphe)

Een Morphe-patch die de kaart in Flitsmeister vervangt door een retro pixel-game stijl:
fel groen gras, donkere bossen, blauw water met lichte rand, gekleurde blokdaken,
dikke wegen met bruine rand en gele snelwegen. Het is een eigen ontwerp, zonder
Pokémon-art. De kaartdata komt van OpenStreetMap via OpenFreeMap (gratis, geen API-key).

## Wat de patch doet

1. Hij zet `assets/retromap/retro_style.json` in de Flitsmeister-APK.
2. Hij zoekt in de app naar de bekende kaart-SDK's (MapLibre, Mapbox v9/v10/v11).
   Die klassen zijn niet geobfusceerd. Elke aanroep die een kaartstijl laadt, wijst hij
   om naar `asset://retromap/retro_style.json`.
3. Vindt hij geen bekende SDK, dan stopt het patchen met een duidelijke foutmelding.
   Je krijgt dan dus geen kapotte app.

Optie **customStyleUrl**: hier kun je een https-link naar een andere `style.json` invullen.

## Bouwen en toevoegen aan Morphe

1. Maak een nieuwe GitHub-repo en push deze map naar de branch `main`.
2. Zet aan: Settings → Actions → General → Workflow permissions → *Read and write* +
   "Allow GitHub Actions to create and approve pull requests".
3. De workflow `release.yml` bouwt de `.mpp` en maakt een release. Je hebt geen eigen
   token nodig: de workflow gebruikt `GITHUB_TOKEN`.
4. Morphe Manager → Patch sources → *Add* → `https://github.com/<jij>/<repo>`.
5. Patch Flitsmeister met "Retro kaartstijl" aan.

Lokaal bouwen kan ook: zet `gpr.user` en `gpr.key` (een GitHub PAT met `read:packages`)
in `~/.gradle/gradle.properties` en draai daarna `./gradlew build`.

## Geanalyseerd op Flitsmeister 15.0 (1289)

- Kaartengine: MapLibre (`libmaplibre.so`).
- De stijl wordt in één centrale loader geladen, via `fromUri` en `fromJson`. Beide worden omgeleid.
- Android Auto tekent zijn kaart met dezelfde MapLibre-`MapView` en dezelfde loader.
  De retro-stijl verschijnt dus ook op het autoscherm.
- De app zoekt de lagen `highway-name-major`, `highway-shield` en `place-70tqf50` op
  om zijn eigen overlays op de juiste hoogte te leggen. De retro-stijl heeft lagen met die namen.

## Bekende risico's

- **Nog niet op een toestel getest.**
- De app bevat Google PairIP-beveiliging. Die kan een opnieuw ondertekende (gepatchte)
  app weigeren of laten sluiten bij het opstarten.
- Een gepatchte app is tegen de voorwaarden van Flitsmeister en kan bij een update stuk
  gaan. Gebruik op eigen risico.

Stijl aanpassen: `patches/src/main/resources/retromap/retro_style.json` (MapLibre style spec v8).
