-- ForecastCollectedEvent moved from the datacollector package to forecasts.ingestion.
-- Publications stored with the old class name can no longer be loaded (Spring Modulith logs
-- "Event ... of unknown type ... found" each time it reads them) and are never processed or cleaned up.
-- They are not needed: the next data ingestion run collects the forecast data again.
DELETE FROM EVENT_PUBLICATION
WHERE EVENT_TYPE = 'boets.be.nbts.datacollector.models.ForecastCollectedEvent';
