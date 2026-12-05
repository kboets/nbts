# nbts

## Forecast scores

For newly calculated forecasts, `totalOwnPoints` is the team's calculated
score. When the opponent's score for the same fixture is available,
`totalPoints` is `totalOwnPoints - totalOpponentPoints`. Otherwise,
`totalOpponentPoints` is null and `totalPoints` remains the team's own score.
Previously stored forecasts are not automatically recalculated.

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

For local API development, start the databases and Mongo Express with
`docker compose up -d db mongo mongo-express`, then run the API with the
environment variables from `.env` available to the process. The API connects
to MongoDB at `localhost:27017`; inside Compose it uses `mongo:27017`. The
database is named `nbts`, and the MongoDB credentials authenticate against
`admin`. MongoDB's host port is bound to localhost.

MongoDB initializes the root credentials only when its data volume is empty.
Changing credentials in `.env` later does not change the existing database user.
Back up any data before removing the volume to reinitialize it.
