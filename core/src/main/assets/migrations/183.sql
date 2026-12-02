# Add UserDataStore table to support /api/userDataStore (ANDROSDK-2346)
CREATE TABLE UserDataStore(namespace TEXT NOT NULL, key TEXT NOT NULL, value TEXT, syncState TEXT, deleted INTEGER, PRIMARY KEY(namespace, key));

# Index on Event.enrollment: its foreign key makes every upsert or delete of an enrollment scan the whole Event table (ANDROSDK-2443)
CREATE INDEX event_enrollment ON Event(enrollment);

# Event limits of the program settings and the limits used by each tracked entity sync (ANDROSDK-2443)
ALTER TABLE ProgramSetting ADD COLUMN repeatableEventsDownload INTEGER;
ALTER TABLE ProgramSetting ADD COLUMN repeatableEventDateDownload TEXT;
ALTER TABLE TrackedEntityInstanceSync ADD COLUMN eventLimitsHash INTEGER;
