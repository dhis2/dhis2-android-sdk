# Add UserDataStore table to support /api/userDataStore (ANDROSDK-2346)
CREATE TABLE UserDataStore(namespace TEXT NOT NULL, key TEXT NOT NULL, value TEXT, syncState TEXT, deleted INTEGER, PRIMARY KEY(namespace, key));

# Index on Event.enrollment: its foreign key makes every upsert or delete of an enrollment scan the whole Event table (ANDROSDK-2443)
CREATE INDEX event_enrollment ON Event(enrollment);
