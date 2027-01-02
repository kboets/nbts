# nbts

## Forecast scores

For newly calculated forecasts, `totalOwnPoints` is the team's calculated
score. When the opponent's score for the same fixture is available,
`totalPoints` is `totalOwnPoints - totalOpponentPoints`. Otherwise,
`totalOpponentPoints` is null and `totalPoints` remains the team's own score.
Previously stored forecasts are not automatically recalculated.

### Forecast algorithms

The points of the calculation rules (basic match points, next match, booster)
are stored in the MongoDB collection `forecast_algorithms`, with the name of the
algorithm as key. The API stores the algorithm `initial` at startup when
there is no algorithm at all and never overwrites it. Every round is forecasted with every stored
algorithm. A new or changed algorithm is used from the next calculated forecast
on, without a restart; existing forecasts are not changed.

To add an algorithm, use the form on the configuration page
(`POST /forecasts/algorithms`). The name and all points are required. The forecasts of past rounds can then be calculated as
described below.

The forecasts page and the reviews page show the name of the algorithm, or a choice
when there is more than one (`GET /forecasts/algorithms`). The dashboard shows
the default one. The configuration page shows the points of an algorithm
(`GET /forecasts/algorithms/{name}`); they cannot be changed there.

An algorithm can be deleted on the configuration page
(`DELETE /forecasts/algorithms/{name}`). All its forecasts and reviews are deleted
too; only a backup brings them back. The last algorithm cannot be deleted.

The name of the algorithm is part of the key of every forecast and review. The
endpoints that read them take an optional `algorithm` parameter. The default is
`initial` or, when that one is deleted, the first algorithm by name. Forecasts and reviews stored by version 1.4.0 or older get the key with
`initial` when the API starts. Those older versions cannot find the new keys: to
go back to one, restore the backup made before the update.

### Missing forecasts of past rounds

A round is only forecasted automatically before it starts. To calculate the
forecasts of past rounds that one or more algorithms missed, for the selected leagues in their
current season, trigger it manually (port 8080 when the API runs locally):

```powershell
Invoke-RestMethod -Method Post http://localhost:8090/nbts/api/forecasts/missing
```

The response lists the calculated and skipped rounds per league. Only results
from before the match are used, with the opponents' ranks from the closest stored
standings. Existing forecasts are not changed, so it can be repeated.

## Docker and local development

Create a `.env` file in the project root with the existing `DB_USERNAME`,
`DB_PASSWORD`, `RAPID_API_KEY`, and `REST_COUNTRIES_API_KEY` settings, plus:

```dotenv
MONGO_USERNAME=your_mongo_user
MONGO_PASSWORD=your_mongo_password
MONGO_EXPRESS_USERNAME=your_web_user
MONGO_EXPRESS_PASSWORD=your_web_password
```

Use unique, strong credentials. Mongo Express constructs a MongoDB connection
string without escaping the MongoDB credentials, so use only letters and
numbers for `MONGO_USERNAME` and `MONGO_PASSWORD`. The `.env` file is ignored
by Git.

Run `docker compose up -d --build` from the project root to start the
application, PostgreSQL, MongoDB, and Mongo Express. MongoDB data persists in
the `mongo-data` Docker volume. Mongo Express is available only on the host
at http://localhost:8081 and requires the web credentials above. It is intended
for private development use, not public deployment. The official Mongo Express
image is deprecated and no longer maintained.

### Updating to the newest release

```powershell
.\update.ps1
```

This backs up both databases to `backups/` (the last 5 are kept), downloads the
newest `api` and `frontend` images, replaces the containers that changed and
waits until the app answers. The databases and their data are left alone.

To go back to an older version (Docker Hub keeps the last two):

```powershell
.\update.ps1 -Version 1.0.0
```

This lasts until the next update. To stay on a version, set `NBTS_VERSION=1.0.0`
in `.env`.

An older version runs on the current database. Only when the newer version changed
the data in a way the older one cannot handle, restore a backup. This replaces the
current data:

```powershell
docker compose stop api
docker compose cp backups/<folder>/postgres.dump db:/tmp/restore.dump
docker compose exec db sh -c 'pg_restore -U $POSTGRES_USER -d nbts --clean --if-exists /tmp/restore.dump'
docker compose cp backups/<folder>/mongo.archive.gz mongo:/tmp/restore.gz
docker compose exec mongo sh -c 'mongorestore -u $MONGO_INITDB_ROOT_USERNAME -p $MONGO_INITDB_ROOT_PASSWORD --authenticationDatabase admin --drop --gzip --archive=/tmp/restore.gz'
docker compose start api
```

### Releasing

1. Merge a `feature/` or `bugfix/` pull request into `release`. The version is
   calculated and a pull request "Release x.y.z" to `main` is opened or updated.
2. Merge that pull request. The images are built and pushed to Docker Hub.
3. Run `.\update.ps1`.

Opening the pull request needs *Settings > Actions > General > Allow GitHub
Actions to create and approve pull requests* in the GitHub repository.

### Local API development

For local API development, start the databases and Mongo Express with
`docker compose up -d db mongo mongo-express`, then run the API with the
environment variables from `.env` available to the process. The API connects
to MongoDB at `localhost:27017`; inside Compose it uses `mongo:27017`. The
database is named `nbts`, and the MongoDB credentials authenticate against
`admin`. MongoDB's host port is bound to localhost.

MongoDB initializes the root credentials only when its data volume is empty.
Changing credentials in `.env` later does not change the existing database user.
Back up any data before removing the volume to reinitialize it.
