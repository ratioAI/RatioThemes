# RatioThemes

Eigene HyperOS-Themes fürs Xiaomi 18 Pro anwenden, gestalten, verwalten und automatisch wechseln – ohne Root, mit [Shizuku](https://shizuku.rikka.app/).

Plan: siehe Doc „RatioThemes – Softwareplan“.

## Stand: Meilenstein 0 (Machbarkeitstest)

Die Test-App prüft auf dem echten Gerät, welche Wege zum Anwenden funktionieren:

| Test | Was passiert |
| --- | --- |
| 0 · Diagnose | HyperOS- und Designs-App-Version, Editor-Einstieg, Bibliothek, Lizenzen |
| 1 · Hintergrund | Setzt Test-Hintergründe über die offizielle Android-Schnittstelle |
| 2 · Volles Test-Theme | Baut eine .mtz (grüner Hintergrund, gelbe Icons, Sperrbildschirm „RATIOTHEMES TEST“) und versucht, sie anzuwenden |
| 3 · Icons und Lizenz | Liest aus, ob die Icons angekommen sind und was die Lizenzprüfung meldet |

**Download:** https://github.com/ratioAI/RatioThemes/releases/latest/download/RatioThemes.apk

## Bauen

GitHub Actions baut bei jedem Push, führt die Tests aus und veröffentlicht die APK von `main` als Release `test`.
Optional: Secret `KEYSTORE_PASSWORD` anlegen, dann wird mit einem festen Schlüssel signiert.
