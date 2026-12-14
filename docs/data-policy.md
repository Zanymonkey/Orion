# Data policy
Public code is separate from personal data. Do not commit provider datasets unless redistribution is expressly permitted. Local registry import accepts JSON with assets containing name, ticker, market and optional isin/cik. Browser localStorage is not encrypted or synchronized. Import only authorized data. Automated private collection and authenticated cloud storage remain pending. SEC collector requires a declared contact and must be run privately. Nasdaq Trader and other providers require review of automated personal-use rights before integration. Existing public radar and alert exports require source-by-source review; no personal portfolio data may enter them.

## Private SEC registry export
`python3 asset_registry.py --output ~/orion-private/assets.json` requires a privately configured `SEC_CONTACT` environment variable containing a declared contact email. Do not put that value in GitHub variables, logs, command history or the repository. The exporter now requires a destination outside Git worktrees (including resolved symlinks), makes one bounded request, validates and deduplicates identities by CIK/ticker/market, and replaces the file atomically. Import the authorized JSON using the PWA local import; do not copy it into the public `data/` directory. This is a safeguard against accidental publication, not encryption or a guarantee of filesystem security. No automatic request or public export is enabled. SEC coverage is not worldwide; this does not add prices or guarantee current listings. Review the [SEC access guidance](https://www.sec.gov/search-filings/edgar-application-programming-interfaces) and [developer policy](https://www.sec.gov/about/developer-resources) before private use. No new redistribution rights are asserted.

14 December 2026: five deterministic Python tests passed locally using synthetic fixtures and mocked HTTP; no live SEC request, provider data, or contact was used. Run `python3 -m unittest test_asset_registry -v` to reproduce. Next: ensure CI runs for registry changes and validate the private import with authorized data without exposing any contact or dataset. Android development proceeds on separate branches.

Integration reprise le 14 décembre : le candidat `8204dbfc` a passé la [CI Python 49280953609](https://github.com/Zanymonkey/Orion/actions/runs/49280953609). Les fichiers du collecteur et des tests sont repris à l’identique sur la branche principale actualisée ; le déclencheur Python conserve les contrôles du radar et couvre aussi l’import CSV. La CI d’intégration doit réussir avant fusion. Aucun appel SEC réel ni nouvelle donnée dans le dépôt.

## Pilote : déclarations réglementaires TWSE (2330)

Le radar réutilise son horaire existant pour consulter le
[jeu 18415 — Daily Important Information of Listed Companies](https://data.gov.tw/en/datasets/18415),
Taiwan Stock Exchange / Securities and Futures Bureau (FSC), jeu publié en
2015, sous [Open Government Data License v1.0](https://data.gov.tw/en/license).
ORION sélectionne uniquement les avis du code 2330, convertit leurs dates
et heures de Taipei en UTC, génère un libellé neutre et déduplique à partir
du code, de l’heure et de la clause. Il ne copie ni les noms de personnes,
ni les sujets, ni les descriptions. Le lien renvoie au jeu officiel, pas
à une édition historique garantie. Le fichier est temporaire ; aucun CSV
ni liste d’intérêts privée n’est publiée. Une déclaration n’est ni une
alerte prioritaire, ni un signal. Une édition vide pour ce titre n’indique
pas qu’il n’y a jamais eu de déclaration.
